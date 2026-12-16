# OpenAssetBoard 工程避雷手册与分级验证清单（多 Agent 共用）

**最后更新**：2026-12-16
**定位**：按改动粒度的**分级验证清单**与已踩过的**工程深坑原则（`P01–P10`）**。不可违背的顶层底线见 [AGENTS.md](../AGENTS.md)，架构事实与代码地图见 [docs/PROJECT_MEMORY.md](PROJECT_MEMORY.md)。

---

## 1. 按改动粒度的分级验证清单

> 按实际改动范围选择最近环路迭代，收尾前统一走唯一交付门禁 `scripts/dev-test.sh --all`：

| 改动类型 | 迭代验证动作 |
| :--- | :--- |
| `domain/` 纯计算逻辑 | `scripts/dev-test.sh <DomainTest>`（纯 JVM，约 8 秒） |
| `data/` 仓储 / 备份 / 同步 / 迁移 | `scripts/dev-test.sh <DataTest>`（Robolectric，约 12 秒）；改 Schema 必跑 `MigrationTest`、`BackupFixtureTest`、`RestoreTest` |
| `ui/` 页面 / 手势 / 视觉 / 主题 | 先跑对应 Compose 行为/布局测试（如 `OverviewPresentationTest`、`AppShellTest`、`RowGestureTest`、`WidgetRenderTest`），再经 `./gradlew installDebug` 或 Android Studio `Run` + Live Edit 在本地 `Gain_Pixel_API36` 模拟器亲自验收；需要像素基线对比时按需跑 `scripts/dev-test.sh --shots` |
| 中央 AI 助手 | `AssistantHistoryTest`、`AssistantToolsTest`、`NativeAssistantGatewayTest`、`AssistantAgentTest`、`AssistantScreenTest`、`AssistantMarkdownTest`；涉及提示词或工具协议变更时按需跑 `ASSETBOARD_LIVE_AI=1 bash scripts/dev-test.sh --rerun AssistantLiveTest` |
| `web/` 只读资产看板 | `cd web && npm run check && npm test`（`npm run check` 覆盖 `public/app.js` 语法，不可跳过） |
| `server/` Go 同步服务 | `cd server && go test ./...` |
| 提交 / 发版前全检 | `scripts/dev-test.sh --all`（一次覆盖 Android 全量逻辑/仓储/UI 行为与布局测试、`AppClock` 守卫、`lintRelease`、`web` 语法与单测、`server` `go test`，已解耦 Roborazzi 像素比对） |

---

## 2. Android 与 Jetpack Compose 深坑（`P01–P04`）

- **`P01` Compose 撤销条（Snackbar）与语义树测量**：
  - 含 Snackbar 超时的 UI 测试需设 `mainClock.autoAdvance = false` 并手动逐帧推进，避免挂起超时；
  - 可点击卡片会自动合并子节点语义，测量子元素坐标或断言内部文本时使用 `useUnmergedTree = true`；
  - `HorizontalPager` 页内焦点越界或文本框横向溢出都会把整页带偏（参考 `RowGestureTest`）。
- **`P02` Compose 颜色常量与 R8/ART 校验**：
  - `Color(...)` 始终使用 `0xAARRGGBB` 整型字面量（如 `Color(0xFF1E5B4F)`），避免触发 R8 / ART 校验风险。
- **`P03` 时间与时钟来源**：
  - 应用生产代码严禁直接调用 `System.currentTimeMillis()`、`LocalDate.now()` 等墙钟接口，必须经 `domain/AppClock` 读取；测试中 `PinnedClock` 将「今天」固定在 `2026-10-25 20:30`（Asia/Shanghai）并基于 `System.nanoTime()` 单调推进，防止宿主时钟回拨导致截图或用例漂移。
- **`P04` 错误提示双通道**：
  - 业务规则校验失败（`LedgerException`）经 `ActionViewModel.action` 弹 ErrorDialog；
  - 非规则类操作失败（AI 请求、网络异常等）走 Snackbar / `message` 提示，不弹全屏对话框。

---

## 3. 数据模型、备份与同步深坑（`P05–P06`）

- **`P05` 数据模型 / 备份格式升版六步联动**：
  1. 递增 `AppDatabase.SCHEMA_VERSION` 并在 `Migrations.kt` 补齐迁移 SQL；
  2. 补齐 `MigrationTest`（含旧 Schema 升级验证）；
  3. 编译以自动导出新 `app/schemas/com.assetboard.data.AppDatabase/<N>.json`；
  4. 递增 `BackupManager.FORMAT_VERSION`，补齐旧格式兼容解析与回填逻辑；
  5. 运行 `WRITE_BACKUP_FIXTURE=1` 生成新版本样本并更新 `BackupFixtureTest`；
  6. 若新增或修改同步表/字段，同步核查 `Merge.kt` 表矩阵、`CanonicalJson.kt` 浮点白名单与 `docs/sync-merge-semantics.md`。
- **`P06` 写入闸门必须在发起处绑定纪元**：
  - ViewModel、通知令牌、小组件动作与 Worker 必须在**发起处**调用 `gate.bound()` 绑定当前纪元，绝不在落库前临时读取数据库纪元，否则恢复前发起的陈旧操作会蒙混写进新库。
  - 恢复、导入与重置的覆盖意图通过「重打戳 + 缺失行写墓碑」编码，切勿绕过该流程直接清库上传。

---

## 4. Web、Go 服务端与环境/发版深坑（`P07–P10`）

- **`P07` Web 严格 CSP 与只读防线**：
  - `web/server.mjs` 返回 `style-src 'self'`，前端 HTML/JS 中出现任何内联 `style="..."` 都会被浏览器静默丢弃并被 `web/test/server.test.mjs` 拦截；颜色、进度条与动态几何一律用 CSS 类或 SVG 属性表达；
  - 严禁为 `web/` 添加任何写接口（`PUT /api/sync`、改密、AI 配置等）；静态资源仅从 `web/public/` 提供并拦截路径穿越。
- **`P08` 线上 Web 更新切勿破坏预置 Node**：
  - `us-vps:/opt/assetboard-web/node` 是预置的 Node.js 运行时二进制；更新线上站点时**只替换 `package.json`、`server.mjs` 与 `public/`**，切勿清空目录或删改 `node`。
- **`P09` 跨 WSL / Windows 编辑的换行符与权限**：
  - `.gitattributes` 已统一要求全部文本文件使用 LF（仅 `*.bat` 为 CRLF）；经 Windows 或 `\\wsl.localhost\…` 编辑过 `scripts/*.sh` 或 `scripts/*.py` 后，需确认 LF 换行并保留 `chmod +x`，否则直接执行会报 `/usr/bin/env: 'python3\r'` 或权限错误，`CHANGELOG.md` 的 `\r` 也会污染 GitHub Release Notes。
- **`P10` 本地模拟器、JDK 与发布门禁**：
  - WSLg 下在 Android Studio 内嵌 `Running Devices` 面板运行 `Gain_Pixel_API36`（避免独立窗口黑屏或缩放错位），配合 Compose Live Edit 实时验收；
  - Android Studio Gradle JDK 必须锁死 `JAVA_HOME`（JDK 21，`~/.local/jdk/jdk-21.0.13.1+2`），**切勿**接受 IDE 建议升级或生成 `gradle/gradle-daemon-jvm.properties`（会触发在线下载 JDK 25 并拖垮离线门禁）；
  - 4K HiDPI 缩放由 `~/.config/Google/AndroidStudio2026.2.3/studio64.vmoptions` 的 `-Dsun.java2d.uiScale=1.75` 控制；`~/.config/env/wsl-toolchain.sh` 将 `$ANDROID_HOME/platform-tools` 与 `$ANDROID_HOME/emulator` 后置在 `PATH`（避免 `platform-tools` 里的旧版 `sqlite3` 遮蔽 `/usr/bin/sqlite3`）；
  - Roborazzi 像素比对按需通过 `scripts/dev-test.sh --shots` 运行，差异图在 `app/build/outputs/roborazzi/<name>_compare.png`；`FROM-CACHE` 的测试不会重绘图片，需用 `scripts/dev-test.sh --shots --rerun` 后再 `--accept`（全量 `--shots` 还会识别并清理过期基准图）；
  - `scripts/publish-release.sh` 在打 tag 前检查工作区干净、`versionCode` 严格递增、`CHANGELOG.md` 存在对应版本小节、过 `--all` 门禁，并在构建后校验 APK 签名证书 SHA-256 指纹；Mira Git 网关下会自动走网关推送，无需手工绕过。
