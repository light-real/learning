# Meridian

> 多市场交易 App · 加密货币 / A 股 / 美股 / 港股
> 一个 App 内按 Tab 切换市场，真实行情 + 虚拟资金，不涉及真实资金。

## 市场

四个市场不做成独立 App，全部装在同一个 App 里，通过 Tab 切换；账户、下单、盈亏、持仓、记录共用一套引擎。

| 市场 | 状态 | 行情来源 |
|------|------|----------|
| 加密货币 · USDT 永续合约 | 已实现 | Binance USDⓈ-M 公开接口 |
| A 股 · 沪深京 | 基础版已实现 | 新浪涨幅榜 / 腾讯报价 / 东方财富搜索，经 `gbrilliant.xyz` 中转 |
| 美股 | 规划中 | 待定 |
| 港股 | 规划中 | 待定 |

当前版本已实现加密货币和 A 股基础版；A 股先做现货、T+1、市价单，涨停/跌停和手续费按 A 股规则计算。美股、港股后续作为新的 Tab 加入同一个 App。

> Binance 的 USDT 永续里除了币圈合约，还有 TradFi 永续（美股、港股、韩股、商品等）。App 会读取 `underlyingType` 给这些合约打上「美股 / 港股 / 商品…」标签，并在「全部」里支持币圈 / 美股 / 其他筛选；它们和币圈合约共用同一个 USDT 合约账户与交易引擎。

## 交易复盘（网站）

App 端只负责下单和平仓，不写理由。理由、删除和复盘都在网站 `/trading/` 上做：

- 每笔成交右侧有「理由」，点开填写 / 修改，保存到 `trade_notes` 表
- 每笔成交和整组仓位都能删除（`deleted_trades` 表），App 下次同步也不会把它加回来
- 「交易复盘」按仓位分组：同一笔仓位分成多单开、多单平，会自动合并统计开仓量 / 均价、平仓量 / 均价、剩余、净盈亏、收益率、手续费
- 合约表、A 股表、CSV 导出都会带上网站写的理由
- 旧记录没有 `positionId`，网站按「同币种、开仓后到下一次开仓前」自动补配对

删除只影响网站归档和统计，不改 App 里的账户余额和持仓。

## 当前实现：加密货币

加密货币部分是一个本地优先的合约交易盘：行情、K 线、盘口来自 Binance USDⓈ-M 永续合约公开接口，下单和盈亏全部在本地计算。适合用来练习杠杆、仓位和强平，不需要注册交易所账户，也不会产生真实资金往来。

- 当前版本：**1.0.30**（versionCode 31）
- 包名：`com.meridian.app`
- 系统要求：Android 8.0（API 26）及以上
- 安装包：https://gbrilliant.xyz/meridian/ ，也可以按下方「构建」自行编译

首次启动可选择游客模式（仅本机）或登录同步；游客数据只存本机，登录后可通过 Supabase 同步到云端。

## 功能

- **行情**：USDT 永续合约列表、24h 涨跌幅、搜索（保留最近 8 条本地搜索历史）、自选；美股 / 港股 / 商品等 TradFi 合约带类别标签，可按币圈 / 美股 / 其他筛选
- **自选资讯 / AI 研判**：自选列表里点「AI 研判」，浮层展示最近相关新闻和中短线研判。App 先在本地计算 4 小时 / 日线指标（EMA、RSI、MACD、ATR、量比、区间位置、摆动结构）并连同资金费率、OI、当前仓位提交给服务端，DeepSeek 给出偏多 / 偏空 / 观望、置信度、setup、关键位、失效条件、事件风险与情绪提示，并结合持仓给出开仓 / 调仓方案（入场、止损、止盈、杠杆与风险比例）；开多 / 开空方案可一键按最新价直接开仓。浮层内价格跟随实时行情，方案价位标注「距现价 ±x%」，现价越过止损 / 触及第一止盈 / 偏离入场价过多时会提示方案已失效；关键位按「阻力在上、现价居中、支撑在下」排列。关键位和方案价位会同步画到 K 线图上。重要消息可在 App 运行期间发系统通知。A 股暂为纯资讯研判，界面会标注「仅资讯」并弱化置信度
- **盘口**：实时买卖盘（depth5 推送，1 秒刷新）
- **K 线**：交易页右上角进入独立横屏页，带成交量副图，WebSocket 实时更新；图上有一个可拖动的圆形按钮，点一下把当前周期、可视区间和十字线选中的那根 K 线交给大模型，给出这段图的解读（结构、观察、支撑阻力、失效条件）。标题行左侧是周期栏，只放勾选的周期（默认 15m / 1h / 4h），点「更多」可从 5m / 15m / 30m / 1h / 4h / 8h / 1d / 1w / 1M 里切换并勾选常驻项（至少保留一个）；右侧是指标栏，默认只显示第一个已启用指标的名称和最新值，多个时显示 +N，点开可开关 MA / EMA / BOLL 并进参数设置（自定义周期和 BOLL 倍数，默认 MA5/10/20、EMA12/26、BOLL 20,2），参数会记住
- **交易**：做多 / 做空、1–150x、逐仓 / 全仓、按名义价值下单
- **风控**：开仓/平仓手续费、维持保证金、强平价预估、实时强平
- **持仓**：未实现盈亏、占用保证金、部分平仓 / 全部平仓、逐仓调整保证金、止盈止损（显示触发价对应的预计盈亏和保证金收益率）
- **记录**：开仓 / 平仓 / 强平 / 资金费流水，按类型筛选
- **我的**：合约 / A 股账户总览、资产走势曲线（带时间和资产刻度，长按拖动查看具体时间、资产和较起点变化；收益率、最大回撤、已实现盈亏、胜率，支持近 7 天 / 30 天 / 全部）、涨跌颜色与主题设置、检查更新
- **账户**：游客模式（仅本地）/ 邮箱登录（Supabase 云同步）、手动同步、重置合约账户

## A 股（基础版）

A 股是独立的现货账户，初始资金 100,000 CNY，与 USDT 合约账户完全隔离。

- **行情**：涨幅榜（前 100）、自选、代码 / 名称搜索（含本地搜索历史）、最新价、涨跌幅、今开 / 最高 / 最低 / 昨收 / 涨跌停
- **交易**：市价买入 / 卖出，数量按 100 股整数倍
- **规则**：T+1（当天买入次日可卖）、主板 10% / 创业板与科创板 20% / 北交所 30% / ST 5% 涨跌停、新股 N/C 不设涨跌停
- **费用**：佣金 0.025%（最低 5 元）、卖出印花税 0.05%、过户费 0.001%
- **账户**：独立资金、持仓、交易记录，可在「设置」页单独重置
- **自选**：本地保存，和合约自选分开
- **暂未实现**：限价单、公司行动（拆股 / 分红）、自选分组排序、Level-2 盘口

行情不直接在 App 内请求上游，而是走 `gbrilliant.xyz/a-share/` 中转，避免手机开启代理/VPN 时被上游断开。中转代码和地址记录在 `OPS.md`。

## 技术栈

| 模块 | 选型 |
|------|------|
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose（BOM 2024.12.01）+ Material 3 |
| 导航 | Navigation Compose |
| 状态 | ViewModel + StateFlow |
| 本地存储 | Room 2.6.1（KSP） |
| 网络 | OkHttp 4.12（REST + WebSocket） |
| 图表 | TradingView Lightweight Charts 4.0.0（WebView） |
| 序列化 | kotlinx.serialization |
| 异步 | Kotlin Coroutines |
| 云端 | Supabase Auth + REST（直接 HTTP，不引 SDK） |
| 构建 | AGP 8.13.0 / Gradle 8.14.3 / JDK 17 |

## 项目结构

Android 工程位于 `android-native/`：

```
android-native/
├── app/src/main/java/com/meridian/app/
│   ├── core/
│   │   ├── data/          # Room、Binance REST/WS、Supabase、会话加密
│   │   ├── domain/        # TradingEngine、OrderCalculator、格式化
│   │   ├── model/         # Account / Position / Trade / Ticker ...
│   │   ├── update/        # 检查更新：清单校验、APK 下载、安装
│   │   ├── insight/       # 自选资讯、AI 研判、资讯提醒
│   │   └── designsystem/  # 颜色、字体、通用组件
│   ├── feature/
│   │   ├── market/        # 行情、自选、搜索
│   │   ├── ashare/        # A 股行情、交易、持仓估值
│   │   ├── chart/         # 独立 K 线页（交易页右上角进入）
│   │   ├── trade/         # 盘口、下单、平仓
│   │   ├── positions/     # 持仓与盈亏
│   │   ├── history/       # 交易记录
│   │   ├── settings/      # 偏好、同步、重置、检查更新
│   │   └── auth/          # 登录 / 注册 / 游客
│   ├── navigation/        # 底部 Tab 与路由
│   ├── AppContainer.kt    # 手动依赖注入
│   └── MainActivity.kt
├── app/src/test/          # 交易引擎、资产统计、更新清单单元测试
└── gradle/libs.versions.toml
```

发布脚本和下载页生成器在根目录的 `scripts/`；自选资讯 / AI 研判服务端在 `server/meridian-ai/`。

数据流：

```
行情源（Binance 等）──► Repository ──► ViewModel(StateFlow) ──► Compose UI
                              │
                              ├──► Room（本地账户 / 持仓 / 记录）
                              └──► Supabase（可选云同步）
```

加一个新市场时，只需要在 `core/data/` 下接一个行情源、在 `feature/` 下加对应的列表和交易页，交易引擎、账户和记录直接复用，不改动已有市场。

## 交易规则（加密货币）

| 项目 | 规则 |
|------|------|
| 初始资金 | 10,000 USDT |
| 杠杆 | 1–150x，逐仓 |
| 开仓手续费 | 名义价值 × 0.1% |
| 平仓手续费 | 名义价值 × 0.1% |
| 维持保证金率 | 0.5% |
| 强平价（多） | 开仓价 × (1 − (1 − 0.5%) / 杠杆) |
| 强平价（空） | 开仓价 × (1 + (1 − 0.5%) / 杠杆) |
| 强平条件 | 未实现盈亏 ≤ −保证金 × (1 − 0.5%) |
| 加仓 | 同方向、同杠杆合并，开仓价按数量加权 |
| 反向开仓 | 拒绝，需先平掉原持仓 |
| 部分平仓 | 按比例释放保证金；盈亏扣手续费后返还，最低为 0 |

开仓时扣除 `保证金 + 开仓手续费`；平仓时返还 `释放的保证金 + 盈亏 − 平仓手续费`。强平会损失该仓位全部保证金。

## 行情与成交（加密货币）

- 行情和 K 线来自 `https://fapi.binance.com`，WebSocket 来自 `wss://fstream.binance.com`，不需要 API Key。
- K 线优先走 WebSocket 增量；部分代理 / VPN 下 fstream 能握手但收不到消息，此时自动降级为 3 秒一次的 REST 轮询。
- 交易对只保留 `PERPETUAL` + `USDT` + `TRADING` 的合约，并按 Binance 的 `tickSize` / `stepSize` / `minNotional` 校验。
- 市价单按最新成交价即时成交，**没有滑点、资金费率、限价单、止盈止损**。
- 盘口优先使用实时 depth；断线时会用最新价生成占位盘口占位，不是真实挂单。

## 自选资讯与 AI 研判

自选列表里每个标的右侧有「AI 研判」入口，点开是一个浮层：

- **相关资讯**：东方财富搜索 + Cointelegraph RSS，按标的缓存 10 分钟，展示来源、时间和原文链接
- **AI 研判（中短线）**：目标持仓几小时到 3 天。App 先在本地拉 4 小时 / 日线 K 线，计算 EMA20/60/200、RSI14、MACD、ATR、量比、20 根区间位置和摆动结构，连同资金费率、OI、当前合约仓位和账户可用资金一起 POST 给服务端；服务端把特征、持仓和最近 72 小时新闻交给 DeepSeek，返回方向、置信度、setup、关键位、失效条件、事件风险、情绪提示，以及开仓 / 加仓 / 减仓 / 平仓方案（入场方式、入场价、止损、1–2 个止盈、建议杠杆和风险比例）。建议名义仓位、所需保证金和最大亏损由 App 按「权益 × 风险比例 ÷ 止损距离」计算，并用可用保证金 × 杠杆封顶，不让模型直接算金额。有持仓时模型只给同向的加仓或减仓 / 平仓建议，不会建议反向开仓。结果按「最后一根 4h / 日线收盘时间 + 持仓快照 + 新闻 id」缓存 4 小时，「重新分析」会绕过缓存。A 股暂无日 K 数据源，仍按纯资讯研判
- **本地快照**：每次研判成功后按标的存一份到本机 Room（`insight_advice` 表），杀掉进程重进也能立刻看到上次结果；超过 3 天的记录读取时丢弃。快照只用于先渲染，是否重新研判仍按 30 分钟新鲜度判断
- **一键下单**：方案是「开多 / 开空」且算出了建议名义仓位时，卡片底部出现下单按钮，名义仓位、杠杆、止损、第一个止盈全部取自 AI 方案，备注写「AI 研判」。**入场方式跟着方案走**：方案写限价就挂一张限价单（冻结保证金，到价自动开仓，可在交易页「委托」里撤单），写市价才按最新成交价直接开仓。AI 给的限价如果已经被行情越过（多单挂高了、空单挂低了），挂单价改按现价，避免在不利价位立刻成交，并在提示里说明。AI 分析时的价位可能已被行情越过，方向不对的止盈 / 止损会单独丢弃并在结果里提示，不会让整单失败。A 股没有合约仓位，不显示该按钮
- **只能应用一次**：下单成功后按钮锁定成「✓ 已开仓」（限价方案是「✓ 已挂单」），不再可点，避免连点变成反复加仓或挂出一堆单。锁定按标的记录，要重新下单得先点「重新分析」拿到新方案；市价开仓后自动触发的那次刷新不会解锁。被拒（余额不足、反向持仓等）不算成功，按钮保持可点
- **K 线标注**：最近一次 AI 研判的支撑、阻力、入场、止损、止盈会以虚线画到该标的的 K 线页，数据来自内存中的最新结果（进程重启后随下一次研判恢复）
- **提醒**：自选出现重要消息时发系统通知。第一版只在 App 进程存活时轮询，不保证 App 被杀后仍能收到；可在「设置 → 偏好设置 → 资讯提醒」关闭

服务端代码在 `server/meridian-ai/`，部署在 `gbrilliant.xyz/meridian-ai/`：

- 接口：`/news.php`、`/analyze.php`，使用和交易同步相同的 `X-Meridian-Token`
- 新闻缓存：`/var/cache/meridian-ai/`
- DeepSeek Key 只放服务器：`/etc/meridian-ai.php`（`<?php return ['deepseek_key' => 'sk-...'];`，权限 640，root:www-data）
- App 不保存模型密钥；AI 结果明确标注不构成投资建议

## 云同步（可选）

不登录也能完整使用，数据只在本机。登录后使用 Supabase 同步账户快照和自选。

### 1. 建表

在 Supabase SQL Editor 中执行：

```sql
-- 账户快照
create table if not exists public.user_data (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null unique references auth.users(id) on delete cascade,
  cash numeric default 10000,
  stocks jsonb default '[]'::jsonb,
  history jsonb default '[]'::jsonb,
  total_assets numeric default 10000,
  profit numeric default 0,
  updated_at timestamptz default now()
);

-- 自选
create table if not exists public.favorite_symbols (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null unique references auth.users(id) on delete cascade,
  symbols jsonb default '[]'::jsonb,
  updated_at timestamptz default now()
);

-- 行级权限：每个用户只能读写自己的数据
alter table public.user_data enable row level security;
alter table public.favorite_symbols enable row level security;

create policy "user_data_own" on public.user_data
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

create policy "favorite_symbols_own" on public.favorite_symbols
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);
```

### 2. 配置客户端

在 `android-native/local.properties` 中填入：

```properties
SUPABASE_URL=https://<your-project>.supabase.co
SUPABASE_ANON_KEY=<your-anon-key>
```

两项留空时，App 自动退化为游客模式。`anon key` 本身设计为公开，但**必须开启 RLS**，否则别人可以读写所有用户数据。

### 3. 同步行为

- 登录成功后：云端有数据则覆盖本地；云端没有则把本地当前账户上传。
- 每笔开仓 / 平仓 / 强平后异步上传，也可以在「设置」页手动同步。
- 上传的是整份账户快照（现金 + 持仓 + 最近 1,000 条记录），采用 last-write-wins，多设备并发不会合并。

登录会话使用 Android Keystore 的 AES/GCM 加密后落盘，不保存明文 token。

## 检查更新

App 内「设置 → 关于 → 检查更新」请求 `https://gbrilliant.xyz/meridian/update.json`：

- 清单和 APK 地址锁定 HTTPS 主机 `gbrilliant.xyz` 与 `/meridian/` 前缀，只接受 `.apk`、无查询参数、无跳转
- 下载后校验大小和 `sha256`，通过 FileProvider 交给系统安装器，不做静默安装
- 首次安装需要允许 Meridian「安装未知应用」；覆盖安装要求签名一致，账户和交易记录保留
- debug / perf 包的包名带 `.debug`，不会覆盖正式包；检查更新只在 release 包上直接可用

发布流程（先改 `android-native/app/build.gradle.kts` 的 `versionCode` / `versionName`，**versionCode 必须递增**，否则客户端不认为有新版本）：

```bash
./scripts/release.sh "更新说明"              # 构建 + 上传 APK、update.json、下载页
./scripts/release.sh "更新说明" --no-publish  # 只构建，产物在 dist/
```

脚本校验正式证书 `CN=TradeSim`，生成 `dist/update.json`；下载页由 `scripts/meridian-index.py` 在服务器上按实际文件生成。

下载页：https://gbrilliant.xyz/meridian/

## 构建

### 环境要求

- JDK 17 及以上（Gradle 8.14.3 可用 JDK 21 运行）
- Android SDK Platform 36
- Android Studio（推荐）或命令行 SDK

### 配置 SDK

`android-native/local.properties`（该文件已被 `.gitignore` 忽略）：

```properties
sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk
```

> 从 macOS 迁移过来的项目，`sdk.dir` 仍是 Mac 路径，需要改成当前机器的 SDK 路径。

### 编译与测试

```bash
cd android-native

# Windows
gradlew.bat assembleDebug
gradlew.bat assemblePerf
gradlew.bat test
gradlew.bat assembleRelease

# macOS / Linux
./gradlew assembleDebug
./gradlew assemblePerf
./gradlew test
./gradlew assembleRelease
```

产物：

- Debug：`app/build/outputs/apk/debug/app-debug.apk`（可调试，但 Compose 帧耗时明显更高）
- Perf：`app/build/outputs/apk/perf/app-perf.apk`（与 Debug 同包名、同签名，可直接覆盖安装并保留数据；非 debuggable，日常使用和测流畅度装这个）
- Release：`app/build/outputs/apk/release/app-release.apk`

### 签名

Release 签名读取 `android-native/keystore.properties`：

```properties
storeFile=../meridian-release.keystore
storePassword=******
keyAlias=meridian
keyPassword=******
```

`storeFile` 相对于 `android-native/`，因此指向项目根目录的 keystore。缺失该文件时，release 构建不会使用正式签名。

> **不要把 `meridian-release.keystore`、`keystore.properties`、`local.properties` 提交到仓库或随安装包外发。** 拿到 keystore 和密码的人可以签出同包名的“更新版”。这些文件已在 `.gitignore` 中排除。

## 测试

```bash
gradlew.bat testDebugUnitTest
```

当前有 150 个单元测试，覆盖交易引擎、A 股规则、资产统计、标的分类、资讯映射、搜索历史、指标计算、中短线特征、图表解读缓存键、周期排序、相对时间和更新清单：

- 开仓扣保证金和手续费
- 同方向加仓的加权开仓价
- 反向开仓、杠杆不一致的拒绝
- 超额平仓的数量 clamp
- 部分平仓的保证金释放
- 强平边界（90.05 触发 / 90.06 不触发）
- 总资产与未实现盈亏
- 下单预览的余额与最小名义价值校验
- 100% 保证金下单仍预留手续费
- 资产曲线：成交记录还原、采样切换、区间过滤
- 资产统计：收益率、最大回撤、胜率、强平权益影响
- 标的分类：PERPETUAL / TRADIFI_PERPETUAL、EQUITY / HK_EQUITY / KR_EQUITY / CN_EQUITY / 商品 / 盘前 / 外汇
- 搜索历史：去空白、最新在前、忽略大小写去重、数量上限
- 指标参数：MA / EMA 自定义周期、BOLL 周期和倍数、固定系列 id、参数越界兜底
- 资讯映射：合约类别到资讯类型、AI stance 解析
- 中短线特征：只使用已收盘 K 线、EMA / RSI / MACD / ATR 计算、HH/HL 结构识别、资金费率趋势、短历史兜底
- AI 关键位：研判结果发布到 K 线页、空结果清除旧标注
- AI 仓位：按权益和止损距离计算名义仓位、保证金、最大亏损，并受可用保证金封顶
- AI 快照：研判结果与仓位 JSON 往返、覆盖写、无持仓、超期丢弃、损坏数据兜底
- AI 一键下单：多空方案换算、非开仓动作不下单、缺仓位不显示、杠杆夹取、越界止盈止损单独丢弃
- AI 入场方式：限价方案挂限价、市价方案走市价、限价缺价退化为市价、限价被行情越过时按现价挂、界面标签与实际下单同源
- AI 下单按钮：首次可点、成功后锁定、按标的隔离、研判中禁用、A 股和非开仓动作不显示
- 研判刷新收敛：过期缓存必重新研判、新鲜缓存有持仓才重问、每个组合都有明确动作（不会留下永不结束的 loading）
- 相对时间：刚刚 / 分钟 / 小时 / 天、超一周退回日期、时钟偏差、非法时间戳
- 更新清单：版本比较、HTTPS 主机 / 路径锁定、拒绝非法地址和损坏字段

测试报告：`app/build/reports/tests/testDebugUnitTest/index.html`

## 已知限制

1. **行情依赖 Binance 公共接口**。中国大陆网络通常无法直连 `fapi.binance.com` / `fstream.binance.com`，需要自备网络条件；App 目前没有内置代理或备用行情源。AI 中短线研判同样需要在手机上拉到 4 小时 / 日线 K 线，失败时会退化为纯资讯研判（界面标记「仅资讯」）。
2. **强平只在「行情 / 持仓 / 交易」页收到对应币种行情时检测**。杀进程、断网、停留在「设置」页期间不会检查，也不会按历史价格补算；再次打开后按收到的最新价判断。
3. **云同步是整包覆盖、last-write-wins**。新设备登录会用云端数据覆盖本地；多设备同时交易可能互相覆盖。
4. **没有资金费率、滑点、限价单、止盈止损**。所有订单按最新价即时成交，和真实交易所的撮合仍有差距。
5. **盘口断线时会显示本地占位盘口**，不是真实挂单，仅用于界面占位。
6. 没有崩溃上报和埋点；Release 未开启代码混淆和资源压缩。
7. **检查更新依赖 `gbrilliant.xyz` 可达**，且 APK 必须用正式证书（`CN=TradeSim`）签名；更换证书后老版本无法覆盖安装，只能卸载重装。

## 免责声明

本项目仅用于学习和技术演示，所有交易均为本地虚拟记账，不涉及真实资金，不构成任何投资建议。加密资产价格波动剧烈，高杠杆会放大亏损，请勿将虚拟结果直接用于真实交易决策。

## 许可证

本项目目前为个人项目，暂未声明开源许可证。如需公开，请补充 `LICENSE` 文件。
