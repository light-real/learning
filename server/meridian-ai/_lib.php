<?php
/**
 * Meridian 自选资讯 / AI 研判公共逻辑。
 *
 * 数据源：
 *  - 东方财富搜索：美股、A 股、加密中文资讯
 *  - Cointelegraph RSS：加密英文资讯
 *  - 东方财富代码联想：AAPL -> 苹果，600519 -> 贵州茅台
 *
 * 所有新闻都只保存在这台服务器上，按 symbol + kind 缓存 10 分钟。
 */

declare(strict_types=1);

date_default_timezone_set('Asia/Shanghai');

const CACHE_ROOT = '/var/cache/meridian-ai';
const NEWS_TTL = 600;
const ANALYSIS_TTL = 1800;
const MAX_NEWS = 12;
const MAX_SUMMARY = 180;
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 '
    . '(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Meridian/1.0';

const IMPORTANT_WORDS = [
    '财报', '业绩', '营收', '利润', '指引', '收购', '并购', '合并', '上市', '退市',
    '破产', '裁员', '回购', '分红', '加息', '降息', '美联储', 'SEC', '监管', 'ETF',
    '获批', '黑客', '被盗', '漏洞', '暴涨', '暴跌', '涨超', '跌超', '新高', '新低',
    '突破', '违约', '停牌', '复牌', '减持', '增持', '诉讼', '调查', '关税', '制裁',
];

function respond(int $code, array $data): void
{
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    header('X-Content-Type-Options: nosniff');
    header('Cache-Control: no-store');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

/** 服务器配置放在 /etc/meridian-ai.php，不进仓库。 */
function meridian_config(): array
{
    static $config = null;
    if ($config === null) {
        $file = '/etc/meridian-ai.php';
        $loaded = is_file($file) ? require $file : [];
        $config = is_array($loaded) ? $loaded : [];
    }
    return $config;
}

function require_token(): void
{
    $expected = (string) (meridian_config()['token'] ?? '');
    if ($expected === '') {
        respond(503, ['ok' => false, 'error' => 'server_not_configured']);
    }
    $token = $_SERVER['HTTP_X_MERIDIAN_TOKEN'] ?? '';
    if (!hash_equals($expected, $token)) {
        respond(401, ['ok' => false, 'error' => 'unauthorized']);
    }
}

function deepseek_key(): string
{
    $key = (string) (meridian_config()['deepseek_key'] ?? '');
    if ($key !== '') return $key;
    return (string) (getenv('DEEPSEEK_API_KEY') ?: '');
}

function cache_path(string $bucket, string $key): string
{
    $dir = CACHE_ROOT . '/' . $bucket;
    if (!is_dir($dir)) {
        @mkdir($dir, 0775, true);
    }
    return $dir . '/' . hash('sha256', $key) . '.json';
}

function cache_read(string $bucket, string $key, int $ttl): ?array
{
    $path = cache_path($bucket, $key);
    if (!is_file($path)) return null;
    $raw = @file_get_contents($path);
    if ($raw === false) return null;
    $data = json_decode($raw, true);
    if (!is_array($data) || !isset($data['__cachedAt'])) return null;
    if ((int) $data['__cachedAt'] + $ttl < time()) return null;
    unset($data['__cachedAt']);
    return $data;
}

function cache_write(string $bucket, string $key, array $data): void
{
    $path = cache_path($bucket, $key);
    $data['__cachedAt'] = time();
    $tmp = $path . '.' . getmypid() . '.tmp';
    if (@file_put_contents($tmp, json_encode($data, JSON_UNESCAPED_UNICODE)) === false) return;
    @rename($tmp, $path);
}

function http_get(string $url, array $headers = [], int $timeout = 12): ?string
{
    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_FOLLOWLOCATION => true,
        CURLOPT_MAXREDIRS => 3,
        CURLOPT_CONNECTTIMEOUT => 6,
        CURLOPT_TIMEOUT => $timeout,
        CURLOPT_SSL_VERIFYPEER => true,
        CURLOPT_USERAGENT => UA,
        CURLOPT_HTTPHEADER => array_merge(['Accept: */*'], $headers),
    ]);
    $body = curl_exec($ch);
    $status = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
    curl_close($ch);
    if ($body === false || $status < 200 || $status >= 400) return null;
    return $body;
}

function plain_text(string $value): string
{
    $value = html_entity_decode(strip_tags($value), ENT_QUOTES | ENT_HTML5, 'UTF-8');
    $value = preg_replace('/\s+/u', ' ', $value) ?? $value;
    return trim($value);
}

function shorten(string $value, int $limit = MAX_SUMMARY): string
{
    if (mb_strlen($value, 'UTF-8') <= $limit) return $value;
    return mb_substr($value, 0, $limit, 'UTF-8') . '…';
}

function is_important(string $text): bool
{
    foreach (IMPORTANT_WORDS as $word) {
        if (mb_stripos($text, $word) !== false) return true;
    }
    return false;
}

function news_item(
    string $title,
    string $summary,
    string $source,
    string $url,
    int $publishedAt,
    string $id = ''
): array {
    $title = plain_text($title);
    $summary = shorten(plain_text($summary));
    if ($id === '') $id = hash('sha1', mb_strtolower($title));
    return [
        'id' => $id,
        'title' => $title,
        'summary' => $summary,
        'source' => $source,
        'url' => $url,
        'publishedAt' => $publishedAt,
        'important' => is_important($title . ' ' . $summary),
    ];
}

/** 东方财富新闻搜索，返回 http(s) 链接。 */
function eastmoney_search(string $keyword, int $limit = 20): array
{
    if ($keyword === '') return [];
    $param = [
        'uid' => '',
        'keyword' => $keyword,
        'type' => ['cmsArticleWebOld'],
        'client' => 'web',
        'clientType' => 'web',
        'clientVersion' => 'curr',
        'param' => [
            'cmsArticleWebOld' => [
                'searchScope' => 'default',
                'sort' => 'default',
                'pageIndex' => 1,
                'pageSize' => $limit,
            ],
        ],
    ];
    $url = 'https://search-api-web.eastmoney.com/search/jsonp?cb=cb&param='
        . rawurlencode(json_encode($param, JSON_UNESCAPED_UNICODE));
    $body = http_get($url, [
        'User-Agent: ' . UA,
        'Referer: https://so.eastmoney.com/',
    ]);
    if ($body === null) return [];

    $json = $body;
    if (preg_match('/^[^(]*\((.*)\)\s*;?\s*$/s', $body, $m)) {
        $json = $m[1];
    }
    $decoded = json_decode($json, true);
    $rows = $decoded['result']['cmsArticleWebOld'] ?? [];
    if (!is_array($rows)) return [];

    $items = [];
    foreach ($rows as $row) {
        if (!is_array($row)) continue;
        $title = (string) ($row['title'] ?? '');
        $summary = (string) ($row['content'] ?? '');
        $url = (string) ($row['url'] ?? '');
        if ($title === '' || $url === '') continue;
        if (str_starts_with($url, 'http://')) {
            $url = 'https://' . substr($url, 7);
        }
        $date = (string) ($row['date'] ?? '');
        $publishedAt = $date !== '' ? (int) strtotime($date) * 1000 : (int) round(microtime(true) * 1000);
        $items[] = news_item(
            $title,
            $summary,
            (string) ($row['mediaName'] ?? '东方财富'),
            $url,
            $publishedAt,
            (string) ($row['code'] ?? '')
        );
    }
    return $items;
}

/** 代码联想：AAPL -> 苹果，600519 -> 贵州茅台。 */
function eastmoney_name(string $code): ?string
{
    $cacheKey = 'name:' . $code;
    $cached = cache_read('names', $cacheKey, 86400);
    if ($cached !== null && isset($cached['name'])) return (string) $cached['name'];

    $url = 'https://searchapi.eastmoney.com/api/suggest/get?input='
        . rawurlencode($code)
        . '&type=14&token=D43BF722C8E33BDC906FB84D85E326E8&count=5';
    $body = http_get($url, ['User-Agent: ' . UA]);
    if ($body === null) return null;
    $decoded = json_decode($body, true);
    $rows = $decoded['QuotationCodeTable']['Data'] ?? [];
    if (!is_array($rows)) return null;

    foreach ($rows as $row) {
        if (!is_array($row)) continue;
        $name = plain_text((string) ($row['Name'] ?? ''));
        $classify = (string) ($row['Classify'] ?? '');
        if ($name === '') continue;
        if (in_array($classify, ['UsStock', 'AStock', 'HKStock'], true)) {
            cache_write('names', $cacheKey, ['name' => $name]);
            return $name;
        }
    }
    return null;
}

function crypto_keywords(string $base): array
{
    $map = [
        'BTC' => ['比特币', 'Bitcoin'],
        'ETH' => ['以太坊', 'Ethereum'],
        'BNB' => ['币安币', 'BNB'],
        'SOL' => ['Solana'],
        'XRP' => ['瑞波币', 'XRP'],
        'DOGE' => ['狗狗币', 'Dogecoin'],
        'ADA' => ['艾达币', 'Cardano'],
        'AVAX' => ['雪崩', 'Avalanche'],
        'DOT' => ['波卡', 'Polkadot'],
        'LINK' => ['Chainlink'],
        'LTC' => ['莱特币', 'Litecoin'],
        'BCH' => ['比特现金', 'Bitcoin Cash'],
        'ETC' => ['以太经典', 'Ethereum Classic'],
        'TRX' => ['波场', 'Tron'],
        'TON' => ['Toncoin'],
        'SUI' => ['Sui'],
        'APT' => ['Aptos'],
        'NEAR' => ['Near'],
        'FIL' => ['Filecoin'],
        'OP' => ['Optimism'],
        'ARB' => ['Arbitrum'],
        'PEPE' => ['Pepe'],
        'SHIB' => ['柴犬币', 'Shiba Inu'],
        'XAU' => ['黄金', 'Gold'],
        'XAG' => ['白银', 'Silver'],
        'COPPER' => ['铜', 'Copper'],
        'CL' => ['原油', 'WTI'],
        'NATGAS' => ['天然气', 'Natural Gas'],
        'SPY' => ['标普500', 'S&P 500'],
        'QQQ' => ['纳斯达克100', 'Nasdaq 100'],
    ];
    $upper = strtoupper($base);
    return $map[$upper] ?? [$base];
}

function cointelegraph_items(array $keywords, int $limit = 6): array
{
    $all = cache_read('feed', 'cointelegraph', 600);
    if ($all === null) {
        $xml = http_get('https://cointelegraph.com/rss', [
            'User-Agent: ' . UA,
            'Accept: application/rss+xml, application/xml, text/xml',
        ]);
        if ($xml === null) return [];
        $feed = @simplexml_load_string($xml);
        if ($feed === false) return [];

        $rows = [];
        foreach ($feed->channel->item as $item) {
            $title = plain_text((string) $item->title);
            $description = plain_text((string) $item->description);
            $link = trim((string) $item->link);
            $pubDate = (string) $item->pubDate;
            if ($title === '' || $link === '') continue;
            $rows[] = [
                'title' => $title,
                'summary' => shorten($description),
                'url' => $link,
                'publishedAt' => $pubDate !== '' ? (int) strtotime($pubDate) * 1000 : 0,
            ];
        }
        $all = ['items' => $rows];
        cache_write('feed', 'cointelegraph', $all);
    }

    $needles = array_map(static fn ($k) => mb_strtolower($k), $keywords);
    $items = [];
    foreach (($all['items'] ?? []) as $row) {
        if (!is_array($row)) continue;
        $haystack = mb_strtolower(($row['title'] ?? '') . ' ' . ($row['summary'] ?? ''));
        $matched = false;
        foreach ($needles as $needle) {
            if ($needle !== '' && mb_strpos($haystack, $needle) !== false) {
                $matched = true;
                break;
            }
        }
        if (!$matched) continue;
        $items[] = news_item(
            (string) $row['title'],
            (string) ($row['summary'] ?? ''),
            'Cointelegraph',
            (string) $row['url'],
            (int) ($row['publishedAt'] ?? 0)
        );
    }
    usort($items, static fn ($a, $b) => $b['publishedAt'] <=> $a['publishedAt']);
    return array_slice($items, 0, $limit);
}

function merge_news(array $groups): array
{
    $seen = [];
    $merged = [];
    foreach ($groups as $group) {
        foreach ($group as $item) {
            if (!is_array($item)) continue;
            $title = (string) ($item['title'] ?? '');
            if ($title === '') continue;
            $key = mb_strtolower($title);
            if (isset($seen[$key])) continue;
            $seen[$key] = true;
            $merged[] = $item;
        }
    }
    usort($merged, static fn ($a, $b) => ((int) $b['publishedAt']) <=> ((int) $a['publishedAt']));
    return array_slice($merged, 0, MAX_NEWS);
}

/**
 * 按 symbol + kind 取资讯。
 * kind: crypto | stock | commodity | ashare
 */
function build_news(string $symbol, string $kind, string $name = ''): array
{
    $symbol = strtoupper(trim($symbol));
    $kind = strtolower(trim($kind));
    if (!in_array($kind, ['crypto', 'stock', 'commodity', 'ashare'], true)) {
        $kind = 'crypto';
    }
    $cacheKey = $kind . ':' . $symbol . ':' . $name;
    $cached = cache_read('news', $cacheKey, NEWS_TTL);
    if ($cached !== null) {
        return $cached;
    }

    $base = preg_replace('/USDT$/', '', $symbol) ?? $symbol;
    $base = preg_replace('/[_\-].*$/', '', $base) ?? $base;
    $resolvedName = trim($name);
    $groups = [];

    if ($kind === 'crypto') {
        $keywords = crypto_keywords($base);
        $cnName = $keywords[0];
        $groups[] = eastmoney_search($cnName, 12);
        $groups[] = cointelegraph_items($keywords, 6);
        if ($resolvedName === '') $resolvedName = $cnName;
    } elseif ($kind === 'ashare') {
        if ($resolvedName === '') $resolvedName = eastmoney_name($symbol) ?? $symbol;
        $groups[] = eastmoney_search($resolvedName, 12);
        $groups[] = eastmoney_search($symbol, 6);
    } elseif ($kind === 'commodity') {
        $keywords = crypto_keywords($base);
        $resolvedName = $keywords[0];
        $groups[] = eastmoney_search($resolvedName, 12);
    } else {
        if ($resolvedName === '') $resolvedName = eastmoney_name($base) ?? $base;
        $groups[] = eastmoney_search($resolvedName, 12);
        if ($base !== $resolvedName) {
            $groups[] = eastmoney_search($base, 6);
        }
    }

    $result = [
        'symbol' => $symbol,
        'kind' => $kind,
        'name' => $resolvedName,
        'items' => merge_news($groups),
        'generatedAt' => (int) round(microtime(true) * 1000),
    ];
    cache_write('news', $cacheKey, $result);
    return $result;
}
