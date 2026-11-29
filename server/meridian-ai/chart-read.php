<?php
/**
 * POST /meridian-ai/chart-read.php
 *
 * K 线页「解读当前图表」：只解释用户正在看的这一段行情，
 * 不预设持仓周期、不给交易计划，和中短线研判（analyze.php）是两件事。
 *
 * 请求体（JSON）：
 * {
 *   "symbol": "BTCUSDT", "kind": "crypto", "interval": "1h",
 *   "price": 91234.5, "asOf": 1764300000000,
 *   "visible": {"from": 1764200000000, "to": 1764300000000, "bars": 120},
 *   "features": { "lastClosedOpenTime": 1764288000000, "...": "..." },
 *   "indicators": ["MA5/10/20", "EMA12/26"],
 *   "cursor": {"openTime": 1764288000000, "open": 91000, "high": 91500,
 *              "low": 90800, "close": 91234.5, "volume": 120.5, "rangePosPct": 62.4},
 *   "refresh": false
 * }
 *
 * 鉴权头 X-Meridian-Token。Key 放在 /etc/meridian-ai.php。
 */

declare(strict_types=1);

require __DIR__ . '/_lib.php';

/**
 * 注意：下面的 sanitize_timeframe / read_json_body 等辅助函数目前定义在 analyze.php 里，
 * 而不是 _lib.php——为了不动线上正在跑的 analyze.php，这里自己带一份最小实现。
 * 后续如果把这些函数挪进 _lib.php，可以删掉这一段。
 */

/** 同一根已收盘 K 线 + 同一段可视区间 + 同一根光标 K 线，只解读一次。 */
const CHART_READ_TTL = 1800;

function chart_read_json_body(): ?array
{
    $raw = file_get_contents('php://input');
    if ($raw === false || trim($raw) === '') return null;
    $data = json_decode($raw, true);
    return is_array($data) ? $data : null;
}

function chart_read_num($value): ?float
{
    return is_numeric($value) ? (float) $value : null;
}

/** 兼容模型可能输出的「91,234.5 USDT」这类字符串。 */
function chart_read_clean_number($value): ?float
{
    if (is_string($value)) {
        $value = str_replace([',', '，', ' ', 'USDT', 'usdt'], '', $value);
    }
    return is_numeric($value) ? (float) $value : null;
}

function chart_read_sanitize_bar($bar): ?array
{
    if (!is_array($bar)) return null;
    $values = array_values($bar);
    if (count($values) < 6) return null;
    $out = [];
    for ($i = 0; $i < 6; $i++) {
        if (!is_numeric($values[$i])) return null;
        $out[] = (float) $values[$i];
    }
    return $out;
}

function chart_read_sanitize_bars($bars, int $max = 10): array
{
    if (!is_array($bars)) return [];
    $out = [];
    foreach ($bars as $bar) {
        $clean = chart_read_sanitize_bar($bar);
        if ($clean !== null) $out[] = $clean;
        if (count($out) >= $max) break;
    }
    return $out;
}

/** 只保留已知字段，避免客户端传入的任意 JSON 进入 prompt。 */
function chart_read_sanitize_timeframe(array $tf): array
{
    $structure = (string) ($tf['structure'] ?? 'unknown');
    if (!in_array($structure, ['HH/HL', 'LH/LL', 'mixed', 'unknown'], true)) {
        $structure = 'unknown';
    }
    return [
        'lastClosedOpenTime' => (int) ($tf['lastClosedOpenTime'] ?? 0),
        'ema20' => chart_read_num($tf['ema20'] ?? null),
        'ema60' => chart_read_num($tf['ema60'] ?? null),
        'ema200' => chart_read_num($tf['ema200'] ?? null),
        'ema20SlopePct' => chart_read_num($tf['ema20SlopePct'] ?? null),
        'ema60SlopePct' => chart_read_num($tf['ema60SlopePct'] ?? null),
        'rsi14' => chart_read_num($tf['rsi14'] ?? null),
        'macdLine' => chart_read_num($tf['macdLine'] ?? null),
        'macdSignal' => chart_read_num($tf['macdSignal'] ?? null),
        'macdHist' => chart_read_num($tf['macdHist'] ?? null),
        'atr14' => chart_read_num($tf['atr14'] ?? null),
        'atrPct' => chart_read_num($tf['atrPct'] ?? null),
        'volVsAvg20' => chart_read_num($tf['volVsAvg20'] ?? null),
        'range20High' => chart_read_num($tf['range20High'] ?? null),
        'range20Low' => chart_read_num($tf['range20Low'] ?? null),
        'range20PosPct' => chart_read_num($tf['range20PosPct'] ?? null),
        'structure' => $structure,
        'lastChangePct' => chart_read_num($tf['lastChangePct'] ?? null),
        'bars' => chart_read_sanitize_bars($tf['bars'] ?? []),
        'forming' => chart_read_sanitize_bar($tf['forming'] ?? null),
    ];
}

require_token();

if (strtoupper((string) ($_SERVER['REQUEST_METHOD'] ?? 'GET')) !== 'POST') {
    respond(405, ['ok' => false, 'error' => 'post_required']);
}

$input = chart_read_json_body();
if ($input === null) {
    respond(400, ['ok' => false, 'error' => 'bad json']);
}

$symbol = trim((string) ($input['symbol'] ?? ''));
$kind = strtolower(trim((string) ($input['kind'] ?? 'crypto')));
$interval = trim((string) ($input['interval'] ?? ''));
$price = is_numeric($input['price'] ?? null) ? (float) $input['price'] : 0.0;
$asOf = (int) ($input['asOf'] ?? 0);
$refresh = !empty($input['refresh']);

if ($symbol === '' || !preg_match('/^[A-Za-z0-9_.-]{1,32}$/', $symbol)) {
    respond(400, ['ok' => false, 'error' => 'bad symbol']);
}
if (!in_array($kind, ['crypto', 'stock', 'commodity', 'ashare'], true)) {
    respond(400, ['ok' => false, 'error' => 'bad kind']);
}
if ($interval === '' || !preg_match('/^[0-9]{1,3}[mhdwM]$/', $interval)) {
    respond(400, ['ok' => false, 'error' => 'bad interval']);
}
if (!isset($input['features']) || !is_array($input['features'])) {
    respond(400, ['ok' => false, 'error' => 'missing features']);
}

$features = chart_read_sanitize_timeframe($input['features']);
$visible = sanitize_visible($input['visible'] ?? null);
$cursor = sanitize_cursor($input['cursor'] ?? null);
$indicators = sanitize_indicators($input['indicators'] ?? []);

$key = deepseek_key();
if ($key === '') {
    respond(503, ['ok' => false, 'error' => 'ai_not_configured']);
}

$cursorKey = $cursor === null
    ? 'none'
    : (int) $cursor['openTime'] . '@' . $cursor['close'];
$visibleKey = $visible === null ? 'all' : (int) $visible['from'] . '-' . (int) $visible['to'];
$cacheKey = 'v1:' . $kind . ':' . $symbol . ':' . $interval . ':'
    . (int) ($features['lastClosedOpenTime'] ?? 0) . ':' . $visibleKey . ':' . $cursorKey;

if (!$refresh) {
    $cached = cache_read('chartread', $cacheKey, CHART_READ_TTL);
    if ($cached !== null && isset($cached['read'])) {
        $cached['read']['cached'] = true;
        respond(200, ['ok' => true, 'read' => $cached['read']]);
    }
}

$system = <<<'PROMPT'
你是一名行情图表解读助手，只解释用户正在看的这段 K 线，不提供投资建议、不承诺收益。
用户会给出一个标的、一个周期、该周期的预计算指标，以及屏幕上可见的区间和十字线选中的那根 K 线。

判断规则：
1. 只依据提供的数据说话，不要虚构数据，也不要自行重算指标。
2. 先描述「现在是什么结构」，再给关键位，最后说清什么情况下判断失效。
3. 周期越短，噪声越大：5m/15m 上不要给出高 confidence；日线以上可以更肯定。
4. 数据里的 forming 是当前未收盘 K 线，只能当盘中参考，不能当确认信号。
5. 指标数值和 K 线都来自用户设备，不要假设其它周期的情况。
6. 用户给了光标 K 线时，说明那根 K 线本身的形态（实体大小、上下影线）和它在区间中的位置。
7. 关键位必须是数字，取自实际出现过的价格（近期高低点、均线、区间边界），不要凭空给。
8. 不要输出买卖建议、目标价、仓位、杠杆，也不要提「建议买入/卖出」这类措辞。

只输出一个 JSON 对象，不要输出 markdown 代码块或额外说明。JSON 结构：
{
  "stance": "LONG|SHORT|NEUTRAL",
  "confidence": 0到100的整数,
  "summary": "不超过70字，一句话说清这段图在做什么",
  "points": ["2到4条具体观察，每条不超过50字，要带数值"],
  "support": [1到2个价格数值],
  "resistance": [1到2个价格数值],
  "risk": "不超过50字，说明什么情况下这个解读不成立"
}
PROMPT;

$asOfText = date('Y-m-d H:i', (int) floor(($asOf > 0 ? $asOf : round(microtime(true) * 1000)) / 1000));
$featuresJson = json_encode($features, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
$visibleText = $visible === null
    ? '未提供'
    : date('m-d H:i', (int) floor($visible['from'] / 1000)) . ' 至 '
        . date('m-d H:i', (int) floor($visible['to'] / 1000))
        . '，共 ' . (int) $visible['bars'] . ' 根';
$cursorText = $cursor === null
    ? '未选中'
    : date('m-d H:i', (int) floor($cursor['openTime'] / 1000))
        . ' 开 ' . $cursor['open'] . ' 高 ' . $cursor['high']
        . ' 低 ' . $cursor['low'] . ' 收 ' . $cursor['close']
        . ' 量 ' . $cursor['volume']
        . ($cursor['rangePosPct'] === null
            ? ''
            : '，收盘位于近 20 根区间的 ' . $cursor['rangePosPct'] . '%');
$indicatorsText = count($indicators) > 0
    ? implode('、', $indicators)
    : '未启用';

$user = "标的：{$symbol}\n类别：{$kind}\n周期：{$interval}\n"
    . "当前价格：{$price}\n数据时间（Asia/Shanghai）：{$asOfText}\n\n"
    . "屏幕上可见区间：{$visibleText}\n"
    . "十字线选中的 K 线：{$cursorText}\n"
    . "图上已启用的指标：{$indicatorsText}\n\n"
    . "该周期特征（bars 每行是 [开盘时间ms, 开, 高, 低, 收, 量]，从旧到新；forming 是当前未收盘 K 线）：\n"
    . "{$featuresJson}";

$payload = [
    'model' => 'deepseek-chat',
    'messages' => [
        ['role' => 'system', 'content' => $system],
        ['role' => 'user', 'content' => $user],
    ],
    'temperature' => 0.3,
    // 结论 + 观察 + 关键位，1000 足够且不容易被截断成非法 JSON。
    'max_tokens' => 1000,
    'response_format' => ['type' => 'json_object'],
];

$ch = curl_init('https://api.deepseek.com/chat/completions');
curl_setopt_array($ch, [
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_CONNECTTIMEOUT => 8,
    CURLOPT_TIMEOUT => 45,
    CURLOPT_POST => true,
    CURLOPT_POSTFIELDS => json_encode($payload, JSON_UNESCAPED_UNICODE),
    CURLOPT_HTTPHEADER => [
        'Authorization: Bearer ' . $key,
        'Content-Type: application/json',
        'Accept: application/json',
    ],
]);
$body = curl_exec($ch);
$status = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
curl_close($ch);

if ($body === false || $status < 200 || $status >= 300) {
    respond(502, ['ok' => false, 'error' => 'model_unavailable', 'status' => $status]);
}

$decoded = json_decode($body, true);
$content = $decoded['choices'][0]['message']['content'] ?? '';
if (!is_string($content) || trim($content) === '') {
    respond(502, ['ok' => false, 'error' => 'empty_model_response']);
}

$content = trim($content);
$content = preg_replace('/^```(?:json)?\s*/i', '', $content) ?? $content;
$content = preg_replace('/\s*```$/', '', $content) ?? $content;
$read = json_decode($content, true);
if (!is_array($read)) {
    respond(502, ['ok' => false, 'error' => 'bad_model_json']);
}

$stance = strtoupper((string) ($read['stance'] ?? 'NEUTRAL'));
if (!in_array($stance, ['LONG', 'SHORT', 'NEUTRAL'], true)) $stance = 'NEUTRAL';
$confidence = max(0, min(100, (int) ($read['confidence'] ?? 0)));

$cleanList = static function ($value, int $max, int $limit): array {
    if (!is_array($value)) return [];
    $out = [];
    foreach ($value as $item) {
        if (!is_string($item)) continue;
        $text = trim($item);
        if ($text === '') continue;
        $out[] = shorten($text, $limit);
        if (count($out) >= $max) break;
    }
    return $out;
};

$levels = static function ($value): array {
    if (!is_array($value)) return [];
    $out = [];
    foreach ($value as $level) {
        $clean = chart_read_clean_number($level);
        if ($clean === null || $clean <= 0) continue;
        $out[] = round($clean, 8);
        if (count($out) >= 2) break;
    }
    return $out;
};

$result = [
    'stance' => $stance,
    'confidence' => $confidence,
    'summary' => shorten(trim((string) ($read['summary'] ?? '')), 140),
    'points' => $cleanList($read['points'] ?? [], 4, 100),
    'support' => $levels($read['support'] ?? []),
    'resistance' => $levels($read['resistance'] ?? []),
    'risk' => shorten(trim((string) ($read['risk'] ?? '')), 100),
    'interval' => $interval,
    'generatedAt' => (int) round(microtime(true) * 1000),
    'cached' => false,
];

cache_write('chartread', $cacheKey, ['read' => $result]);
respond(200, ['ok' => true, 'read' => $result]);

function sanitize_visible($value): ?array
{
    if (!is_array($value)) return null;
    $from = (int) ($value['from'] ?? 0);
    $to = (int) ($value['to'] ?? 0);
    $bars = (int) ($value['bars'] ?? 0);
    if ($from <= 0 || $to <= 0 || $to <= $from || $bars <= 0) return null;
    return ['from' => $from, 'to' => $to, 'bars' => min($bars, 5000)];
}

function sanitize_cursor($value): ?array
{
    if (!is_array($value)) return null;
    $openTime = (int) ($value['openTime'] ?? 0);
    $open = chart_read_clean_number($value['open'] ?? null);
    $high = chart_read_clean_number($value['high'] ?? null);
    $low = chart_read_clean_number($value['low'] ?? null);
    $close = chart_read_clean_number($value['close'] ?? null);
    if ($openTime <= 0 || $open === null || $high === null || $low === null || $close === null) {
        return null;
    }
    $pos = chart_read_clean_number($value['rangePosPct'] ?? null);
    return [
        'openTime' => $openTime,
        'open' => $open,
        'high' => $high,
        'low' => $low,
        'close' => $close,
        'volume' => chart_read_clean_number($value['volume'] ?? null) ?? 0.0,
        'rangePosPct' => $pos === null ? null : max(0.0, min(100.0, $pos)),
    ];
}

function sanitize_indicators($value): array
{
    if (!is_array($value)) return [];
    $out = [];
    foreach ($value as $item) {
        if (!is_string($item)) continue;
        $text = trim($item);
        if ($text === '' || mb_strlen($text, 'UTF-8') > 24) continue;
        $out[] = $text;
        if (count($out) >= 6) break;
    }
    return $out;
}
