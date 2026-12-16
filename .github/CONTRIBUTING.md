# 贡献指南

感谢你愿意花时间。这个项目的目标很小：**把一次盘点做到 60 秒以内，把待办和日记做得足够本地、足够可靠**。改动请围绕这个目标。

## 提 issue 之前

- 先在 [已有 issue](https://github.com/konghw-git/OpenAssetBoard/issues) 里搜一下。
- 提醒不准时，请先看 App 内的「设置 → 提醒设置检查」，并把清单状态写进 issue。
- **不要**在 issue 里贴真实的备份文件或截图里的真实余额。用一个编造的小例子即可。

## 改动时怎么验证

Windows 上可以在仓库根目录用 PowerShell 运行 `wsl -d Ubuntu-24.04 -- bash scripts/dev-test.sh --compile`。首次配置 WSL 时，先在发行版内运行 `bash scripts/setup-toolchain.sh`，再用 `bash scripts/dev-test.sh --online --compile` 和 `bash scripts/dev-test.sh --online --all` 下载编译及测试依赖。之后可使用默认的离线模式。网页测试需要 Node.js 24 或以上以及 npm。

所有检查都走 `scripts/dev-test.sh`：每个类一行结果，失败时列出前几行堆栈（完整日志在 `/tmp/asset-board-test.log`）。由近及远，前四步只跑改动碰到的部分，最后一步是唯一的门禁：

| 步骤 | 命令 | 本机大约耗时 |
|---|---|---|
| 先编译 | `scripts/dev-test.sh --compile` | 几秒 |
| 改动所在的测试类，可以点到方法 | `scripts/dev-test.sh WeekStatsTest 'TodoNestTest.slidRightItGoesIntoTheTodoAbove'` | 纯 JVM 类约 8 秒，Robolectric 类约 12 秒 |
| 全量非截图 Android 测试（跳过 lint / Web / Go） | `scripts/dev-test.sh --fast` | 约 40 秒 |
| 本地模拟器实时验收界面与交互 | `./gradlew installDebug` 或 Android Studio `Run` + Live Edit（`Gain_Pixel_API36`） | 实时热更新 |
| 按需渲染并比对核心页像素截图（可选） | `scripts/dev-test.sh --shots`（或点名 `'CoreScreensShotTest.overview'`） | 约 20–30 秒 |
| **自动化门禁**：全量 Android 逻辑/仓储/UI 行为与布局测试、`AppClock` 守卫、`lintRelease`、Web 语法与单测、Go 同步服务测试 | `scripts/dev-test.sh --all` | 约 1 分钟；内容没变再跑直接放行 |

- **先写能复现问题的测试，在改动前跑一次确认它失败**，再改代码让它通过。计算规则放 `domain/` 的纯 JVM 测试（最快），仓储放 `data/` 的 Robolectric 测试，手势、布局、对比度与隐私遮罩用 Compose UI 行为测试（如 `OverviewPresentationTest`、`AppShellTest`、`RowGestureTest`）直接断言位置、焦点、可读性与数据结果，而不是依赖脆弱的像素比对。
- **自动化门禁只有一个**：提交前是 `--all`，`scripts/publish-release.sh` 里跑的也是它。`--all` 已解耦慢速 Roborazzi 像素比对，集中跑完所有纯 JVM、Robolectric、Compose 行为/布局/小组件测试、`AppClock` 守卫、`lintRelease`、Web 与 Go 测试。门禁通过时记下内容指纹（要提交的全部文件，排除 `*.md` 和 `docs/`），内容一样再跑 `--all` 会直接放行，提交之后也一样。之所以不靠 Gradle 缓存，是因为提交号编进了 BuildConfig，一提交缓存就失效。内容改了就交给 Gradle 缓存，没改到的部分几秒拿回。换了参数（点名、`--shots`、`--fast`）是另一组输入，各自缓存。要强制重跑加 `--rerun`。
- **截图回归按需运行，只比对、不盲录**。视觉、动效与手感优先在本地模拟器（`Gain_Pixel_API36` + Live Edit）实时验收；需要像素基线比对时运行 `scripts/dev-test.sh --shots`（默认比对 `CoreScreensShotTest` 的 5 张核心页，也可点名具体用例），新旧对比输出在 `app/build/outputs/roborazzi/<名字>_compare.png`。确认是有意改动后跑 `scripts/dev-test.sh --accept`：这次画出的图收为基准，全量 `--shots` 发现的过期基准图一并移走，旧图留在 `build/screenshots-replaced/<时间>/`；之后再跑一次 `scripts/dev-test.sh --shots` 确认即可。换机时若没有本地 `app/screenshots/`（Git 忽略），按需运行 `--shots` 检查实际画面后再 `--accept` 建立基准。
- **测试与截图里的时间是固定的**：`PinnedClock` 把「今天」定在 2026-10-25（周日）20:30，测试时区固定为 Asia/Shanghai，所以用例与基准图不会隔天过期。应用代码一律经 `domain/AppClock` 读时间，门禁会拦下直接调用 `System.currentTimeMillis()`、`LocalDate.now()` 的代码。测试里造演示数据也用 `AppClock`。
- **行为归 Compose 测试，截图只留核心页**：交互、焦点、窄屏排版与隐藏金额均由 Compose 行为测试断言；Roborazzi 仅保留核心页面基线用于按需回归，避免为细微渲染差异维护庞大截图集。
- README 的横幅和图标由核心页基准图拼成，不是基准图，需要时用 `scripts/dev-test.sh --brand` 重画（若本地尚无所需核心基准图，脚本会自动先生成它们）。
- `--fast` 跳过 `lintRelease`、Web 与 Go 测试，只用于中途迭代；收尾提交前必须过 `--all`。
- 并行多个测试 JVM 实测几乎不提速（73 秒变 65 秒左右），4 个并行时还出现过偶发失败，所以保持单进程。

## 提 PR 之前

`scripts/dev-test.sh --all` 全部通过（`--all` 不依赖本地 `app/screenshots/` 基准图，干净检出即可直接验证）。

### 改动的边界

| 改动 | 要求 |
|---|---|
| 计算规则（余额、净投入、盈亏、趋势） | 写在 `domain/` 的纯函数里，并在同目录的测试中新增用例；不要在 UI 里算 |
| 数据写入 | 必须经过 `data/` 的仓储方法与 `WriteGate.write`，不要直接调 DAO |
| 层次依赖 | `domain/` 的纯函数可以使用 `data/` 的实体数据类，但不要 import DAO / Repository；页面状态从 ViewModel 暴露的字段取，不要绕过它直读仓储 |
| 数据模型 / 备份格式 | 同时更新 `app/schemas/`、`Migrations.kt`、迁移测试；备份改动还要考虑旧版本兼容 |
| 界面 | 遵循 [视觉规范](../docs/DESIGN.md)，复用主题和 `ui/components` 中的颜色角色、间距、控件与动效 |
| 新的依赖 | 先说明为什么现有代码不够；优先能减小 APK 或已有等价实现的方案 |

### 代码风格

- 沿用周围代码的命名、注释密度和写法。注释解释「为什么」，不复述「做了什么」。
- 注释与提交信息使用英文；界面文案是中文。
- 提交信息用一句话说明改了什么，例如 `Fix restore rejecting a stale epoch`。
- 错误提示分两条通道：规则类 `LedgerException` 经 `ActionViewModel.action` 弹 ErrorDialog；非 `LedgerException` 的操作失败（AI、网络）走 snackbar / `message`，不弹全屏 dialog。

## 界面文字

目前界面是中文硬编码，没有做 i18n，也不打算在近期做。README 有中英两版，这是唯一的例外。

## 发布流程（维护者）

官方版自 1.4.7 起沿用同一把 release 密钥。在 WSL 的 `~/.config/asset-board/` 下保管 `release.jks` 和 `keystore.properties`，两份文件应一起安全备份。换机后先恢复这两份文件，确认 `storeFile` 指向恢复后的密钥路径，再构建。发布脚本会用固定的证书 SHA-256 指纹校验成品。

1. 更新 `CHANGELOG.md` 与 `app/build.gradle.kts` 里的 `versionCode` / `versionName`。先改版本号再过门禁，改了版本号就是另一份内容。
2. 运行 `scripts/dev-test.sh --all` 确认自动化门禁通过，并用 `scripts/compare-backups.py` 对比升级前后的账本。
3. **本地模拟器实时安装验收**：在 `Gain_Pixel_API36` 模拟器通过 `./gradlew installDebug`（或 Android Studio `Run` + Live Edit）亲自验收界面视觉、动效与核心流程确认体验满意；涉及发布包回归时再跑 `./gradlew assembleRelease` 覆盖安装验证。
4. 确认一切满意并提交后，由维护者运行 `bash scripts/publish-release.sh`：同一道门禁，内容和第 2 步一样就直接放行，然后签名构建、校验证书、打 tag、推送、创建 Release 并上传 `OpenAssetBoard-x.y.z.apk` 与 `mapping-x.y.z.txt`（需要 `gh auth login`）。应用内升级读的是最新一个非预发布 Release 里第一个 `.apk`，tag 必须是 `v` + `versionName`。
