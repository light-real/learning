<?php
/**
 * GET /meridian-ai/news.php?symbol=AAPLUSDT&kind=stock&name=苹果
 *
 * 返回自选标的最近资讯。鉴权头 X-Meridian-Token。
 */

declare(strict_types=1);

require __DIR__ . '/_lib.php';

require_token();

$symbol = trim((string) ($_GET['symbol'] ?? ''));
$kind = strtolower(trim((string) ($_GET['kind'] ?? 'crypto')));
$name = trim((string) ($_GET['name'] ?? ''));

if ($symbol === '' || !preg_match('/^[A-Za-z0-9_.-]{1,32}$/', $symbol)) {
    respond(400, ['ok' => false, 'error' => 'bad symbol']);
}
if (!in_array($kind, ['crypto', 'stock', 'commodity', 'ashare'], true)) {
    respond(400, ['ok' => false, 'error' => 'bad kind']);
}

try {
    $data = build_news($symbol, $kind, $name);
    respond(200, ['ok' => true] + $data);
} catch (Throwable $error) {
    respond(500, ['ok' => false, 'error' => 'news unavailable']);
}
