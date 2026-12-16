# OpenAssetBoard（日盈 · Gain）工程规范与渐进式文档入口（多 Agent 共用）

本地优先的个人生活与资产看板一体化仓库，包含三个协同交付部分，Claude Code / Codex / Antigravity 共用本文件：

- `app/` — Android 客户端（Kotlin + Jetpack Compose，资产 / 待办 / AI / 日记 / 笔记五大模块，本地 SQLite，同步可选）
- `web/` — 只读「日盈资产看板」（Node.js 24+ 代理 + 原生前端，严格无写入接口，线上 `https://gain.magnusk.top/`）
- `server/` — 可选自建 Go 同步服务（账号认证 + 哑快照存储 + 同步 AI 配置）

> **核心工程目标**：把一次盘点做到 60 秒以内，把资产、待办、AI 辅助、日记与笔记做到**本地优先、数据零损、口径诚实、交互克制**。一切架构取舍、性能优化、视觉打磨与测试门禁均以此为准——不因贪省事留技术债，也不堆砌偏离核心体验的冗余代码。

---

## 1. 六条不可违背的工程底线

1. **数据安全与写入闸门**：所有业务写入必须经 `data/` 仓储方法与 `WriteGate.write`（严禁界面层或 Worker 直调 DAO）；恢复、导入、同步落库前全量校验，失败整体回滚。任何数据模型或备份结构变更，必须同步推进 `AppDatabase.SCHEMA_VERSION`、`Migrations`、`MigrationTest`、`BackupManager.FORMAT_VERSION` 与 `BackupFixtureTest`（编译自动导出 `app/schemas/`）。
2. **纯计算单源口径**：余额、净投入、累计盈亏、净值趋势、健康与热量换算一律写在 `domain/` 纯函数中并配纯 JVM 单测；严禁在 UI 层自行计算或引入第二套口径。
3. **固定时间与界面验收纪律**：应用代码一律经 `domain/AppClock` 读取时间（门禁自动拦截直接调用 `System.currentTimeMillis()` / `LocalDate.now()` 等）。视觉、动效与交互体验由维护者在本地 WSL Android Studio + `Gain_Pixel_API36` 模拟器（Live Edit）亲自验收；Roborazzi `--shots` 严格按需运行，只比对、严禁擅自运行 `-Proborazzi.test.record=true` 盲录基准，确认是有意视觉改动后仅通过 `scripts/dev-test.sh --accept` 收纳。
4. **测试护栏只增不弱 & 先复现再修复**：修 Bug 必须先写失败复现测试、确认改动前失败后再修复；完整保留既有行为/布局断言，严禁未经用户明确批准删除或放宽测试断言与 `lintRelease` 门禁。
5. **Web 严格只读、零内联样式与线上部署保护**：`web/` 严禁暴露任何写入路由（如 `PUT /api/sync`），并强制 `style-src 'self'`（前端禁止内联 `style=""` 属性，由 `web/test/server.test.mjs` 守卫）。更新线上 `us-vps:/opt/assetboard-web/` 时只替换 `package.json`、`server.mjs` 与 `public/`，严禁删改预置 `node` 二进制。
6. **隐私、凭据与仓库安全**：严禁提交真实备份文件、`.env`、签名密钥（`*.jks` / `keystore.properties`）或线上运维文档（`SERVER-OPS.md`）。**未经用户明确指令绝不 `git push` 或发布 Release**；对照旧实现用 `git show HEAD:<path>`，不用 `git stash` / `checkout` 动工作区；提交信息用英文简明祈使句。

---

## 2. 按改动粒度的分级验证（避免盲跑全量，但收尾必过唯一门禁）

| 改动范围 | 建议验证命令 |
| :--- | :--- |
| 语法快速校验 | `scripts/dev-test.sh --compile` |
| 单模块 / 单测迭代（纯 JVM 或 Robolectric） | `scripts/dev-test.sh <TestClass> ['<Class.method>']` |
| 中途批量回归（跳过 lint / Web / Go） | `scripts/dev-test.sh --fast` |
| 仅改 Web 看板 / 仅改 Go 同步服务 | `(cd web && npm run check && npm test)` · `(cd server && go test ./...)` |
| **唯一自动化交付门禁（提交 / 发版前必跑）** | `scripts/dev-test.sh --all`（Android 全量逻辑/仓储/UI 行为与布局测试 + `AppClock` 守卫 + `lintRelease` + `web` + `server`，已解耦慢速 Roborazzi 像素比对） |
| 按需核心页像素截图 / 品牌横幅 | `scripts/dev-test.sh --shots`（按需渲染/比对 5 张核心页截图，或点名用例）· `scripts/dev-test.sh --brand`（重绘 README 横幅与图标） |
| **本地模拟器实时验收（界面改动 / 发版前）** | `./gradlew installDebug` 或 WSL Android Studio `Run` + Live Edit，在 `Gain_Pixel_API36` 模拟器亲自验收视觉与交互后再发版 |

> 门禁带内容指纹缓存（`*.md` 与 `docs/` 改动不使缓存失效）；如需强制重跑加 `--rerun`。详细避雷清单与本地模拟器配置见 [docs/PITFALLS.md](docs/PITFALLS.md)。

---

## 3. 渐进式文档路由（按当前任务查阅，勿通读全文）

| 任务类型 | 唯一入口 |
| :--- | :--- |
| 跨会话架构事实、三端代码地图、持久化与环境真相 | [docs/PROJECT_MEMORY.md](docs/PROJECT_MEMORY.md) |
| 分级验证清单、Compose / 同步 / Web / 发版深坑避雷 | [docs/PITFALLS.md](docs/PITFALLS.md) |
| 贡献边界、代码分层规范与正式发版 Runbook | [.github/CONTRIBUTING.md](.github/CONTRIBUTING.md) |
| 编译期常量、默认服务地址与迁移映射 | [docs/constants.md](docs/constants.md) |
| Android 与 Web 视觉规范、材质、动效与无障碍 | [docs/DESIGN.md](docs/DESIGN.md) |
| 资产余额、净投入、累计盈亏与趋势口径 | [docs/calculations.md](docs/calculations.md) |
| 备份格式（v18 / Schema v16）、恢复流程与写入闸门 | [docs/backup-format.md](docs/backup-format.md) · [docs/write-gate.md](docs/write-gate.md) |
| 多设备记录级 LWW 合并、墓碑与 canonical 哈希 | [docs/sync-merge-semantics.md](docs/sync-merge-semantics.md) |
| 中央 AI 助手（工具集、思考流、写前确认与 Live 验收） | [docs/ai-assistant.md](docs/ai-assistant.md) |
| 提醒准时机制与健康 / 饮食计算规则 | [docs/reminders.md](docs/reminders.md) · [docs/health.md](docs/health.md) |
| 只读 Web 资产看板架构、严格 CSP 与 VPS 部署 | [web/README.md](web/README.md) |
| Go 同步服务 API、安全模型与 VPS 部署 | [server/README.md](server/README.md) |

---

## 4. 环境、目录速览与常用命令（WSL2 Ubuntu 24.04）

- **工具链**：统一通过 `scripts/dev-test.sh` 执行 Android 构建与测试（自动加载 `~/.local/share/dev-dl/android-env.sh` 的 JDK 21 / Android SDK，切勿用系统 Java 11）；Web 需要 Node.js 24+；服务端需要 Go 1.24+。
- **目录速览**：
  - `app/`：Android 客户端源码（`data/`、`domain/`、`reminder/`、`ui/`、`widget/`）、Room 导出 `schemas/` 与单元/UI/截图测试（含 `src/test/resources/sync/` 合并回归向量）
  - `web/`：只读 Web 资产看板（`server.mjs` + `public/` + `test/`）
  - `server/`：可选自建 Go 同步服务（`cmd/` + `internal/{api,auth,store}`）
  - `scripts/`：开发测试门禁、截图验收、备份比对、工具链与正式发版脚本
  - `docs/`：项目共享记忆、避雷手册、视觉规范、英文 README 与各领域权威规范
  - `.github/`：贡献指南（`CONTRIBUTING.md`）、安全策略（`SECURITY.md`）与 Issue/PR 模板

```bash
scripts/dev-test.sh --compile                      # 快速编译 Android 主工程与测试
scripts/dev-test.sh --fast                         # 全量非截图 Android 单测与 UI 行为测试
scripts/dev-test.sh --all                          # 唯一自动化交付门禁（Android 全量测试 + lint + Web + Go）
scripts/dev-test.sh --shots                        # 按需渲染并比对核心页 Roborazzi 截图
(cd web && npm run check && npm test)              # 单独验证只读 Web 看板
(cd server && go test ./...)                       # 单独验证 Go 同步服务
```
