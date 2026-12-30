# 中央 AI 助手（全能本地 Agent）

AI 入口围绕「提问 / `/` 快捷指令 / `@` 引用零轮预注入 / 识图 → 零轮次预激活与按需动态加载 Toolset → 并行只读查询与 16 步自主执行 → 思考与步骤可追溯（完整 / 精简 / 关闭三档切换）→ 原生生成式卡片（资产 Aurora 卡 / 可直接勾选待办卡 / 账单与生活卡）→ 分级自治执行或批量 Diff 审批 → 账本纪元绑定的同步安全『时光机』一键撤回与重做」组织。回答可回到真实原记录；模型生成的文字绝不充当已执行操作的证明。

## 实现约定

- **全 App 五大 Toolset（32+ 工具，按资料范围、历史轮次与自治模式动态装配）**：
  - **Core 核心常驻**：`get_live_context`（今日实时上下文与当前货币符号）、`search_all`（跨模块全局检索）、`load_toolset`（按需加载业务域工具包，控制单轮活跃工具数在最佳窗口）、`memory_manage`（本机透明长期记忆直接读写，不触发 Room 全表快照）、`trash_manage`（统一回收站查看/恢复/彻底清理）。
  - **`assets`（资产与账单）**：`read_assets`（按前日收盘口径计算变动并渲染对齐当前货币单位的原生 Aurora 资产卡片）、`read_flows_and_bills`（覆盖全部 10 类流水、自定义分类及退款/报销冲销净支出汇总）、`read_snapshot_detail`、`manage_bill`（新增/修改/删除，支持退款冲销目标支出分类）、`manage_flow`（转账/还款/借款/申购/赎回/分红/外部转入转出 CRUD）、`record_valuation_or_stocktake`（单账户估值与多账户盘点快照）、`manage_account_and_group`（账户与分组 CRUD/停启用）、`set_net_worth_goal`（及兼容旧 `read_bills`/`propose_bill`）。
  - **`todos`（待办与清单）**：`read_todos`（返回编辑/完成时间戳及子清单时间戳，同时渲染可直接勾选的原生待办卡）、`create_todos`（单条与批量，含提醒/强提醒/重复规则/子清单）、`update_todos`（标题/备注/改期/提醒/重复/清单/重排/聚合/并入/拆解）、`complete_or_reopen_todos`（完成/取消完成/跳过/稍后提醒）、`manage_todo_checklists`、`manage_todo_lists_and_sections`（清单/分区 CRUD 及软删待办；兼容旧 `propose_todo`/`propose_complete_todo`）。
  - **`life`（日记、习惯、健康、饮食与倒数日）**：`read_diary`、`read_diaries_range`、`search_diaries`、`read_life_summary`（含生活健康卡片，准确区分免热量记录与 0 卡饮品）、`write_diary`（心情 1–5、正文全文预览实时微调与软删）、`manage_habits`（今日打卡/休息日与自定义习惯 CRUD）、`manage_health_and_body`（健康档案与体重体脂 CRUD）、`manage_food_logs`（支持免热量纯名称快记、0 卡饮品、按份数或每 100g/ml 换算及营养素 CRUD/再来一份）、`manage_countdowns`（支持公历及农历每年重复、提前提醒与置顶；兼容旧 `propose_diary`）。
  - **`notes`（笔记与主题）**：`search_notes`、`read_note`、`write_note`（新建、追加、精准片段 `patch` 与全文 `replace` 均带行级 Diff 与「查看全文」预览弹窗）、`organize_notes`（置顶、批量归类主题、重排、软删）、`manage_note_topics`（主题 CRUD；兼容旧 `propose_note`）。
  - **`web`（可选只读联网，默认关闭）**：`fetch_web_page`（仅在全局联网与「联网参考」双开时激活，绑定协程取消，校验文本 `Content-Type` 与字符集，拦截 IPv4/IPv6 内网、回环、CGNAT、ULA、NAT64、6to4、Teredo、IPv4 映射/兼容及文档地址防 SSRF，只读抓取公开网页正文）。
- **四级风险分级 × 三档自治模式 × 全局隐私遮罩**：
  - `👁 只读咨询`：仅暴露只读工具。
  - `⚡ 智能执行`（默认）：Tier 1 轻量可逆写入自动落库并立即产出带「撤回」按钮的 `ExecutionReceiptCard`；Tier 2 内容改写/盘点/批量（≥4条）与 Tier 3 破坏性删除生成带红/琥珀提示、全文预览/Diff 与逐项勾选框的确认卡，确认后同样生成可撤回回执。
  - `🛡 步步确认`：所有写操作均先生成确认卡，确认后同样支持一键撤回。
  - **隐藏金额联动脱敏**：开启全局隐藏金额后，含资产范围的对话自动遮罩并禁止盲发或导出，同时对时光机 `assets` 节点摘要、资产/账单确认卡与执行回执、以及 `finance` 财务记忆中的金额数字进行 `****` 脱敏。
- **LWW 同步安全「时光机」回退引擎（`RollbackEngine` + `AssistantUndoStore`）**：
  - 变更日志保存在设备本地 `noBackupFilesDir/assistant-undo/<profileId SHA-256>.json`（与 `AppDatabase.SCHEMA_VERSION = 18`、`BackupManager.FORMAT_VERSION = 20` 的全部 23 张同步表对齐，不触发 `restoreGeneration++` 重建 UI）。
  - 每个检查点绑定当前账本替换纪元 `WriteGate.replacedAtEpochNow()`：恢复备份或重置账本后，旧账本检查点会被安全拦截，防止跨账本复活数据。
  - 围绕每次写入捕获精确行级 Before/After 快照；支持单条撤回/重做、整轮撤回与时光机节点回退，完整保留历史 `updatedAt` 等用户时间戳。
  - 全部回退在单次 `WriteGate.write` 事务内按 23 张同步表外键顺序执行：复活硬删除行时刷新全新 `ChangeStamps.stamp(now)` 并 `deleteTombstone`；撤回新增行时子表优先删除并写入 `deletedTombstone`；对 4 张双戳状态表（`diaryEntries`、`notes`、`todos`、`countdowns`）同时刷新 `changedAt/changeId` 与 `stateAt/stateId` 防云端回弹；自动检测后续手动编辑冲突（`skip-stale` 跳过冲突项或强制还原），提交后联动重排提醒、按需刷新全部 4 款桌面小组件并同步对话内待办卡片勾选状态。
- **模型网关、多模态与防退化上下文（`NativeAssistantGateway` + `AssistantAgent`）**：
  - 支持最多 16 轮动态工具循环、单轮并行多工具、嵌套 JSON 参数（数组/对象）、`@` 引用记录前 300 字零轮预注入、OpenHands 式 `StuckDetector`（重复/乒乓/连续报错检测）、Layer-1 历史工具结果折叠（Observation Masking）、无空行 SSE 代理网关兼容、取消时 `NonCancellable` 落盘保护、OpenAI Vision `image_url` 图片识图（本地自动缩放 ≤1280px 并剥离 EXIF，纯文本模型自动提示切换视觉模型）及推理模型 `reasoning_content` 流式累加。
- **本机历史、归档导出与长期记忆（`AssistantHistoryStore` / `AssistantMemoryStore`）**：
  - 对话历史（`assistant-history/`，活跃 20 条 + 归档 30 条，支持离线导出/分享独立 HTML）、长期记忆（`assistant-memory/`，最多 50 条透明可编辑）与时光机日志（`assistant-undo/`，最多 80 个检查点）均按 Profile SHA-256 隔离存于 `noBackupFilesDir`，不进入 Room、同步快照或备份。

## 测试与验收

- 单元与行为测试：`AssistantHistoryTest`、`AssistantToolsTest`、`AssistantSuperToolsTest`、`RollbackEngineTest`、`NativeAssistantGatewayTest`、`AssistantAgentTest`、`AssistantScreenTest`、`AssistantSuperAgentUiTest`、`AssistantMarkdownTest`、`AppShellTest`。
- 视觉与交互验收：在真机实测流式渲染、生成式卡片与确认卡交互；需要核对核心页像素基线时按需运行 `scripts/dev-test.sh --shots`。
- 真实模型验收：`AssistantLiveTest`（默认跳过，设置 `ASSETBOARD_LIVE_AI=1` 后读取根目录 `.env` 跑真实接口验收）：

```sh
ASSETBOARD_LIVE_AI=1 bash scripts/dev-test.sh --rerun AssistantLiveTest
```
