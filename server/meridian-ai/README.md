# Meridian 自选资讯 / AI 研判服务

部署在 `https://gbrilliant.xyz/meridian-ai/`，代码目录 `/var/www/typecho/meridian-ai/`。

## 接口

### GET /news.php

```
?symbol=AAPLUSDT&kind=stock[&name=苹果]
```

- `kind`: `crypto` | `stock` | `commodity` | `ashare`
- 鉴权：请求头 `X-Meridian-Token`，值与 App 的 `TRADE_SYNC_TOKEN` 一致
- 返回 `{ok, symbol, name, kind, items:[{id,title,summary,source,url,publishedAt,important}], generatedAt}`
- 新闻缓存 10 分钟，目录 `/var/cache/meridian-ai/news`

数据源：

- 东方财富新闻搜索（美股 / A 股 / 商品中文资讯）
- 东方财富代码联想（AAPL → 苹果）
- Cointelegraph RSS（加密英文资讯）

### POST /analyze.php（新版 App）

App 先在本地拉 Binance 4h / 1d K 线，算好 EMA、RSI、MACD、ATR、量比、区间位置、
摆动结构，连同资金费率和 OI 一起提交：

```json
{
  "symbol": "BTCUSDT",
  "kind": "crypto",
  "name": "",
  "change": 2.35,
  "price": 91234.5,
  "asOf": 1764300000000,
  "h4": { "lastClosedOpenTime": 1764288000000, "ema20": 90800, "...": "..." },
  "d1": { "...": "..." },
  "derivatives": { "fundingPct": 0.01, "fundingTrend": "rising", "oiChg24hPct": 3.1 },
  "position": {
    "side": "LONG", "quantity": 0.05, "entryPrice": 90000, "leverage": 5,
    "marginMode": "ISOLATED", "margin": 900, "liquidationPrice": 85000,
    "unrealizedPnl": 60, "roiPct": 6.7,
    "takeProfitPrice": null, "stopLossPrice": null
  },
  "account": { "equity": 10600, "availableCash": 8000 },
  "events": [],
  "refresh": false
}
```

- 有 `h4` / `d1` 时按中短线研判：目标持仓几小时到 3 天，日线定方向、4 小时定时机
- `position` 为当前合约仓位（无持仓传 `null`）；`account` 为账户权益和可用资金
- `events` 为预留的事件日历（`name/type/impact/at`），第一版客户端传空数组
- `refresh: true` 绕过服务端缓存，「重新分析」按钮使用
- 结果按「最后一根 4h 收盘时间 + 日线收盘时间 + 持仓快照 + 新闻 id」缓存 4 小时；
  浮盈不进缓存 key，避免每个 tick 都重新调用模型
- 没有新闻时照常做技术面研判
- 响应在基础字段外增加 `basis`（`4h+1d` / `news`）、`setup`、`keyLevels`、
  `invalidation`、`eventRisk`、`eventNote`、`sentimentNote`，以及 `plan`
- `plan` 字段：`action`（OPEN_LONG / OPEN_SHORT / ADD / HOLD / REDUCE / CLOSE / WAIT）、
  `entryType`、`entryPrice`、`stopLoss`、`takeProfits`、`leverage`、`riskPct`、`note`；
  服务端会校验动作与持仓方向，不允许反向开仓
- A 股没有 K 线数据源，仍走纯资讯路径，不接收仓位

### POST /chart-read.php

K 线页的「解读当前图表」：只解释用户正在看的这一段行情，不预设持仓周期、不给交易计划，
和 `/analyze.php` 是两件事。

```json
{
  "symbol": "BTCUSDT", "kind": "crypto", "interval": "1h",
  "price": 91234.5, "asOf": 1764300000000,
  "visible": {"from": 1764200000000, "to": 1764300000000, "bars": 120},
  "features": { "lastClosedOpenTime": 1764288000000, "...": "..." },
  "indicators": ["MA", "EMA"],
  "cursor": {
    "openTime": 1764288000000, "open": 91000, "high": 91500,
    "low": 90800, "close": 91234.5, "volume": 1200,
    "rangePosPct": 62.4
  },
  "refresh": false
}
```

- `features` 是以**当前周期**算出的特征，结构同 `/analyze.php` 的 `h4` / `d1`
- `visible` 是屏幕上的可视区间，`cursor` 是十字线停留的那根 K 线；两者都可为 `null`
- `indicators` 是图上已启用的指标标签，只作上下文，不参与计算
- 响应 `{ok, read:{stance, confidence, summary, points[], support[], resistance[], risk, interval, generatedAt, cached}}`
- 缓存 30 分钟，key 为「周期 + 最后一根已收盘 K 线 + 可视区间 + 光标 K 线」；
  `refresh: true` 绕过缓存
- 输出约束里明确禁止买卖建议、目标价、仓位和杠杆
- 只依赖 `_lib.php` 的 `require_token` / `cache_*` / `deepseek_key` / `shorten`，
  其余辅助函数在文件内自带，不依赖 `analyze.php`

### GET /analyze.php（兼容旧版）

```
?symbol=AAPLUSDT&kind=stock&change=-0.5
```

- 只依据资讯研判，结果缓存 30 分钟
- 无新闻时直接返回 `NEUTRAL`
- 未配置 Key 时返回 `503 {"error":"ai_not_configured"}`

## 服务器配置

鉴权 token 和 DeepSeek Key 都只放服务器配置，不进仓库、不进 APK：

```bash
cat > /etc/meridian-ai.php <<'PHP'
<?php return [
    'token' => '<TRADE_SYNC_TOKEN>',
    'deepseek_key' => 'sk-...',
];
PHP
chown root:www-data /etc/meridian-ai.php
chmod 640 /etc/meridian-ai.php
```

修改后不需要重启 PHP-FPM，下一次请求生效。`token` 必须与 App 的 `TRADE_SYNC_TOKEN` 一致。

## 缓存目录

```bash
mkdir -p /var/cache/meridian-ai/{news,feed,names,analysis,chartread}
chown -R www-data:www-data /var/cache/meridian-ai
```

## 注意

- 新闻来自公开接口，可能被限流或改版；抓取失败时返回空列表而不是报错
- AI 输出只作资讯解读，不构成投资建议，不自动下单
- 接口目前没有 IP 级限流，只适合个人使用；token 泄露需要及时更换
