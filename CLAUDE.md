# CLAUDE.md

日盈（Gain / `OpenAssetBoard`）：本地优先的个人生活与资产看板，包含三个部分：

- `app/` — Android 客户端（Kotlin + Jetpack Compose，资产 / 待办 / AI / 日记 / 笔记五大模块，数据本地 SQLite，同步可选）
- `web/` — 只读「日盈资产看板」（Node.js 24+ 代理 + 原生前端，仅登录查看资产，**无写入接口**，线上入口 `https://gain.magnusk.top/`）
- `server/` — 可选自建 Go 同步服务（账号认证 + 哑快照存储）

## 按需查阅（渐进式披露）

不要通读全部文档，按任务主题下钻对应文件：

| 涉及主题 | 先读文档 |
|---|---|
| 测试、截图验收与发布门禁 | [CONTRIBUTING.md](CONTRIBUTING.md) |
| Android 与 Web 视觉规范、材质、动效与无障碍 | [DESIGN.md](DESIGN.md) |
| 编译期常量、默认服务地址与迁移映射 | [docs/constants.md](docs/constants.md) |
| 资产余额、净投入、盈亏与趋势口径 | [docs/calculations.md](docs/calculations.md) |
| 备份格式（v17 / Schema v15）与恢复流程 | [docs/backup-format.md](docs/backup-format.md) |
| 多设备记录级 LWW 合并、墓碑与 canonical 哈希 | [docs/sync-merge-semantics.md](docs/sync-merge-semantics.md) |
| 写入闸门与数据纪元 | [docs/write-gate.md](docs/write-gate.md) |
| 中央 AI 助手实现与 Live 验收 | [docs/ai-assistant.md](docs/ai-assistant.md) |
| 提醒投递与健康 / 饮食规则 | [docs/reminders.md](docs/reminders.md) · [docs/health.md](docs/health.md) |
| 同步服务 API、安全模型与 VPS 部署 | [server/README.md](server/README.md) |

## 验证改动

- 统一用 `scripts/dev-test.sh`（自动加载 `~/.local/share/dev-dl/android-env.sh` 的 JDK 21 / Android SDK，不要用系统 Java 11）：先 `--compile`，再跑目标测试类，看界面用 `--shots`，收尾用 `--all`（覆盖 Android 全测、166 张截图比对、`lintRelease` 与 `web` 测试）。
- Web 改动可单独先跑 `cd web && npm run check && npm test`；服务端改动在 `server/` 跑 `go test ./...`。
- 修 bug 先写复现测试并确认改动前失败。需对照旧实现时，临时取 `git show HEAD:<path>` 对比后再恢复，不要用 `stash` 或 `checkout` 动工作区。
- 截图只看 `app/build/outputs/roborazzi/*_actual.png`（无输出即与基准一致）。不要擅自重录基准（`-Proborazzi.test.record=true`）；确认有意改动后由 `scripts/dev-test.sh --accept` 收纳。

## 容易踩的坑

- **Web 只读与严格 CSP**：`web/server.mjs` 强制 `style-src 'self'` 且不暴露任何写入路由（`PUT /api/sync` 等）；前端不得写内联 `style=""` 属性，颜色与进度条一律用 CSS 类或 SVG 表达（由 `web/test/server.test.mjs` 守卫）。
- **线上 Web 部署**：`us-vps:/opt/assetboard-web/node` 是预置 Node 二进制，更新时只替换 `package.json`、`server.mjs` 与 `public/`，切勿删改 `node`。
- **Mira Git 网关下发布**：`scripts/publish-release.sh` 内 `git -c credential.helper= …` 在 `relay.mirasim.ai` 网关重写下会报无法读取用户名；若已在脚本内完成签名检验与打 tag，直接 `git push --atomic origin HEAD:main refs/tags/v<ver>` 再 `gh release create` 即可。
- **跨 WSL 边界编辑**：如经 `\\wsl.localhost\…` 编辑过 `scripts/*.sh`，需补回 `chmod +x`。
- **Compose 测试细节**：撤销条（snackbar）测试需 `mainClock.autoAdvance = false` 手动逐帧推进；可点击卡片会合并语义，量位置用 `useUnmergedTree = true`；`HorizontalPager` 页内焦点越界或文本框横向溢出都会带偏整页（见 `RowGestureTest`）。
- **Compose 颜色常量**：`Color(...)` 保持 `0xAARRGGBB` 整型字面量，避免 R8 / ART 校验风险。
- **时间读取**：应用代码一律经 `domain/AppClock` 读取时间，门禁会拦截直接调用 `System.currentTimeMillis()` / `LocalDate.now()`。
- **数据模型变更**：同时升 `AppDatabase.SCHEMA_VERSION`、`Migrations`、迁移测试、`BackupManager.FORMAT_VERSION`，并用 `WRITE_BACKUP_FIXTURE=1` 生成新样本（见 `BackupFixtureTest`）；编译会自动导出 `app/schemas/`。
