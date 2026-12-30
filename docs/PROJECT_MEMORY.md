# OpenAssetBoard 项目级共享记忆（多 Agent 共用）

**最后更新**：2026-12-28
**收录原则**：只记**跨会话稳定且难以从代码一眼看出**的事实——权威事实源索引、三端代码地图、持久化边界与构建/部署环境真相。易变的测试总数、截图总数、行号与具体版本号以源码及测试输出为准，不在此抄录。

---

## 1. 权威事实源索引

| 查什么 | 权威位置 |
| :--- | :--- |
| 顶层工程底线、门禁命令与文档总路由 | [AGENTS.md](../AGENTS.md) |
| 踩坑避雷清单与分级验证手册 | [docs/PITFALLS.md](PITFALLS.md) |
| 版本号、SDK、签名配置与编译常量 | [app/build.gradle.kts](../app/build.gradle.kts) · [gradle/libs.versions.toml](../gradle/libs.versions.toml) · [docs/constants.md](constants.md) |
| 数据库 Schema 与备份格式契约 | [AppDatabase.kt](../app/src/main/java/com/assetboard/data/AppDatabase.kt) · [BackupManager.kt](../app/src/main/java/com/assetboard/data/backup/BackupManager.kt) · [docs/backup-format.md](backup-format.md) |
| 同步 LWW 合并与 canonical 哈希向量 | [docs/sync-merge-semantics.md](sync-merge-semantics.md) · [app/src/test/resources/sync/](../app/src/test/resources/sync/) |
| 视觉规范与组件原语 | [docs/DESIGN.md](DESIGN.md) · [ui/theme/Theme.kt](../app/src/main/java/com/assetboard/ui/theme/Theme.kt) · [ui/components/](../app/src/main/java/com/assetboard/ui/components/) |
| 贡献约束与正式发版 Runbook | [.github/CONTRIBUTING.md](../.github/CONTRIBUTING.md) · [scripts/publish-release.sh](../scripts/publish-release.sh) |
| Web 与 Go 同步服务文档 | [web/README.md](../web/README.md) · [server/README.md](../server/README.md) |

---

## 2. 三端代码地图

### 2.1 Android 客户端（`app/src/main/java/com/assetboard/`）

- **入口与依赖容器**：`AssetBoardApp.kt`（应用级依赖容器、后台备份/同步协调）、`MainActivity.kt`（五标签主壳：资产 / 待办 / AI / 日记 / 笔记）、`WidgetSheetActivity.kt`（桌面小组件快速弹层）。
- **`domain/`（纯 Kotlin 业务规则，零 Android / DAO 依赖）**：
  - 资产：`Ledger.kt`、`LedgerData.kt`、`NetWorthTrend.kt`、`Money.kt`、`Bills.kt`、`GoalProgress.kt`、`Rules.kt`、`Dates.kt`、`AppClock.kt`、`Countdowns.kt`、`Habit.kt`、`DiaryFormat.kt`
  - 子领域：`domain/health/`（`Health.kt`、`HealthTrend.kt`、`Energy.kt`）、`domain/todo/`（视图、重复规则、提醒状态、不变量）、`domain/notes/`（Markdown 与撤销历史）、`domain/calendar/`（农历/节气/调休）
  - AI 抽象：`AiEdit.kt` + `AiAgent.kt`（日记/笔记内联 AI）；`AssistantAgent.kt` + `AssistantModels.kt` + `AssistantContextMeter.kt` + `AssistantHtmlExporter.kt`（中央 AI Super Agent 多轮编排、生成式卡片/提案模型、上下文计量与 HTML 导出）
- **`data/`（SQLite / Room、存储、同步、备份、网络与 AI 网关）**：
  - 持久化：`AppDatabase.kt`（Schema v18）、`Migrations.kt`、`Entities.kt`（含 `BillCategoryRow`）、`TodoEntities.kt`、`FoodEntities.kt`、`TodoDao.kt` 及各域 Entity/Repository、`WriteGate.kt`、`ChangeStamps.kt`、`SettingsStore.kt`、`ProfileStore.kt`、`SessionStore.kt`、`CrashLog.kt`
  - 备份：`data/backup/BackupManager.kt`（Format v20，可读 v1–v19）、`FixedBackupStorage.kt`
  - 同步：`data/sync/`（`AccountManager.kt`、`SyncApi.kt`、`SyncDecision.kt`、`Merge.kt`、`MergeWriter.kt`、`CanonicalJson.kt`、`ServerClock.kt`、`SyncServer.kt`、`SyncWorker.kt`）
  - AI 基础设施：`data/ai/AiService.kt`（OpenAI 兼容流式底座与内联 AI 网关）、`AiDayTools.kt`（日记内联工具）、`NativeAssistantGateway.kt` + `AssistantTools.kt` + `AssistantAssetTools.kt` + `AssistantTodoTools.kt` + `AssistantLifeAndNoteTools.kt`（中央 AI Super Agent 五大动态 Toolset 共 32+ 工具）、`RollbackEngine.kt` + `AssistantUndoStore.kt`（账本纪元绑定的同步安全时光机回退引擎）、`AssistantMemoryStore.kt` + `AssistantHistory.kt` + `AssistantImageHelper.kt` + `AssistantWebFetcher.kt`（只读防 SSRF 联网抓取）
  - 网络：`data/net/Http.kt`、`AppUpdater.kt`、`WeatherService.kt`
- **`reminder/`**：精确闹钟调度、通知投递、强提醒前台响铃与全屏界面（`AlarmActivity` 为非导出组件）。
- **`ui/` & `widget/`**：按业务模块拆分页面与 ViewModel（`overview`、`stocktake`、`trend`、`account`、`bills`、`health`、`todo`、`assistant`、`diary`、`notes`、`settings`、`components`、`theme`）以及 4 个 Glance 桌面小组件。

### 2.2 只读 Web 资产看板（`web/`）

- `server.mjs`：零第三方运行时依赖的 Node.js 24+ HTTP 服务与认证代理；维护 HttpOnly `gain_session` Cookie、并发刷新去重、严格 CSP，**无任何写入端点**。
- `public/ledger.js`：与 Android `domain/Ledger.kt` 同口径的纯前端账本计算模块。
- `public/app.js` & `public/style.css`：原生 ESM 渲染与浅/深双主题样式（零内联 `style=""`）。
- `test/`：`ledger.test.mjs`（账本口径单测）与 `server.test.mjs`（认证、CSP、只读路由防回退守卫）。

### 2.3 Go 同步服务（`server/`）

- `cmd/assetboard-server/main.go`：CLI 入口（`serve` 与用户管理命令）。
- `internal/auth/`：Argon2id 密码哈希与随机令牌工具。
- `internal/store/`：SQLite 存储（用户、令牌家族、快照历史、`user_ai_configs`）。
- `internal/api/`：HTTP 路由、限流、`If-Match` / `If-None-Match` 并发控制、`Idempotency-Key` 刷新幂等与 `/v1/me/ai` 端点。

---

## 3. 持久化与隔离边界（跨模块容易混淆的事实）

- **Room 数据库（27 张表，Schema v18）** = **23 张同步表**（含自定义记账分类 `bill_categories`）+ **1 张 `tombstones` 墓碑表** + **3 张设备本地表**（`holidays`、`holiday_years`、`app_meta` 除 `net_worth_goal` 与 `currency_code` 同步键值外的本地键）。
- **多账号本地隔离**：每个登录账号对应独立的本机 SQLite 数据库；未登录时使用独立本地档案，完全离线可运行。
- **不进入 Room / 备份 / 同步的数据**：
  - `SettingsStore` 中的设备偏好（深浅色、涨跌色、玻璃风格、隐藏金额、AI 自治档位与思考显示模式等）与 Keystore 加密存储的本地刷新令牌 / AI Key；
  - 本机 AI 三件套（均按 `<profileId SHA-256>.json` 隔离存于 `noBackupFilesDir`，不随账号同步也不进备份）：`AssistantHistoryStore`（`assistant-history/`，活跃 20 条 + 归档 30 条会话、每会话 60 条、上限 4 MiB）、`AssistantMemoryStore`（`assistant-memory/`，最多 50 条透明长期记忆）、`AssistantUndoStore`（`assistant-undo/`，最多 80 个绑定 `replacedAtEpoch` 的时光机检查点）。
- **同步到自建服务端的明文载荷**：整份 `BackupFile` 快照与（用户启用云端同步时的）`user_ai_configs`（含 AI Endpoint / Model / API Key），服务端均按账号隔离但磁盘明文保存（安全权衡见 [.github/SECURITY.md](../.github/SECURITY.md) 与 [server/README.md](../server/README.md)）。
- **默认自动备份路径**：v1.5.0 起默认免选目录写入 `Documents/日盈`（回退 `Download/日盈`），并结合 3 秒防抖实时自动备份、切后台落盘与每日 WorkManager 兜底。

---

## 4. 构建、签名与部署环境真相

- **WSL2 工具链**：`scripts/dev-test.sh` 自动加载 `~/.local/share/dev-dl/android-env.sh`（JDK 21 + Android SDK `platforms;android-36` & `android-37.0` + `build-tools;36.1.0`）；首次建机运行 `bash scripts/setup-toolchain.sh`。
- **本地 IDE 与界面验收**：WSL 原生 Linux 版 Android Studio Rabbit 3（`AndroidStudio2026.2.3`，安装于 `~/.local/share/android-studio`，统一入口 `~/.local/bin/android-studio`，自动加载 `~/.config/env/wsl-toolchain.sh` 与 WSLg 环境；4K HiDPI 配置在 `~/.config/Google/AndroidStudio2026.2.3/studio64.vmoptions`：`-Xmx6144m`、`-Dsun.java2d.uiScale=1.75`）；**WSL 内不安装本地 Android 模拟器**，界面视觉与交互通过真机安装（`./gradlew installDebug` / `assembleRelease` 或真机 `adb`）与按需 Roborazzi 核心页截图验收。Gradle JDK 必须保持使用 `JAVA_HOME`（JDK 21，`~/.local/jdk/jdk-21.0.13.1+2`），切勿生成 `gradle/gradle-daemon-jvm.properties`（会触发在线下载 JDK 25 并与离线工具链冲突）。
- **正式签名密钥**：仓库外保存在 `~/.config/asset-board/{release.jks,keystore.properties}`；`scripts/publish-release.sh` 用固定 SHA-256 指纹校验成品 APK 证书，防止签名漂移导致覆盖升级失败。
- **Mira Git 网关兼容**：`scripts/publish-release.sh` 已自动检测 `MIRASIM_GIT_SESSION` 或 `relay.mirasim.ai`，网关下直接走 `git push --atomic origin HEAD:main refs/tags/v<ver>`，常规终端下走 `gh auth git-credential`。
- **线上部署边界（`gain.magnusk.top`）**：US VPS 由 Docker Caddy 在 443 统一接入并分流（`/v1`、`/v1/*`、`/healthz` → Go 同步服务 `127.0.0.1:18090`；其余路径 → Web 看板 `127.0.0.1:18091` 且覆盖 `X-Gain-Client-IP`）。`us-vps:/opt/assetboard-web/node` 为预置 Node 二进制，更新 Web 时严禁删改。
- **历史兼容与关键回归资产（勿误删）**：`app/schemas/1.json..18.json`（完整迁移链回归）、`app/src/test/resources/backups/format-10..20.json` 与 `web-roundtrip.json`（跨版本反序列化回归）、`app/src/test/resources/sync/*.json`（canonical JSON 与 LWW 合并向量），以及核心 UI 布局/行为/渲染护栏（`OverviewPresentationTest`、`WidgetRenderTest`、`CoreScreensShotTest`）。
