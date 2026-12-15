# 中央 AI 助手

AI 入口围绕「提问 → 并行查阅本地记录 → 思考与步骤可追溯 → 带来源回答 → 差异预览/微调或动作确认 → 用户应用」组织。回答可回到真实原记录；所有写入操作必须先生成待确认提案，模型生成的文字绝不充当已执行操作的证明。

## 实现约定

- **本地来源与跳转**：查询或确认写入后返回真实记录的 `AssistantSource`（保留类型、ID、标题与摘录），UI 按真实类型跳转，不使用模型自行生成的内部链接。
- **扩展数据视野（14 个工具，按资料范围按需注册）**：
  - `assets`（资产）：`read_assets`（账本资产/负债/占比/累计盈亏/净资产目标/近期盘点趋势）、`read_bills`（账单收支明细与分类汇总）、`propose_bill`（起草支出/收入记账提案）。
  - `todos`（待办）：`read_todos`（支持状态、日期、关键词筛选与清单列表）、`propose_todo`（起草新建待办提案）、`propose_complete_todo`（起草标记完成待办提案）。
  - `diary`（日记）：`read_diary`（含当日心情、天气、每日指标打卡、体重体脂、饮食热量）、`read_diaries_range`（一次读取最多 31 天日记与生活概览）、`search_diaries`（精确 + 近似词检索）、`read_life_summary`（区间打卡统计、健康、饮食、倒数日与周复盘）、`propose_diary`（起草日记修改预览）。
  - `notes`（笔记）：`search_notes`（精确 + 近似关键词兜底 + 主题名）、`read_note`、`propose_note`（起草新建笔记或向已有笔记追加内容）。
- **写前确认与冲突校验**：
  - 日记修改生成 `DiaryProposal`，预览弹窗支持行级 Diff 对比和确认前微调正文，确认后仍须经仓储校验、原文保留草稿与写入闸门；失效或冲突的建议需重新生成。
  - 新建/完成待办、记账、新建/追加笔记生成 `AssistantActionProposal`，仅在用户点击「确认执行」后经 `WriteGate` 与对应仓储落库，并防重复提交。
- **模型网关与协议（`NativeAssistantGateway` + `AssistantAgent`）**：
  - 复用 `AiService` 的连接配置，每次回答固定一份接口地址、模型和密钥。优先使用 OpenAI 兼容的原生 Function Calling，**支持单轮多工具并行调用**与标准 `assistant(tool_calls)` + 逐条 `role="tool"` 消息序列（并行结果末尾保留任务重申与终轮停工具指令）；仅当服务明确不支持工具参数时退回文本协议（并支持非流式多行 JSON 响应兜底）。
  - **支持推理/思考模型流式输出**：解析并分离 `reasoning_content` / `reasoning` 与正文流，在多轮工具循环的 `assistant(tool_calls)` 消息中回传 `reasoning_content`（兼容 DeepSeek `deepseek-reasoner` 等思考模型），多轮思考完整累加且通过可折叠过程胶囊实时展示思考过程与每一步工具调用状态。
  - 普通正文、代码花括号、普通 JSON 代码块与只读日记回顾保持流畅流式，仅对工具信封与虚假预览声明做精准拦截；保留不可信资料隔离与核心业务口径边界。
- **移动端交互与渲染**：
  - 独立聊天专用 `AssistantMarkdown` 渲染器支持标题、列表、任务清单、自适应全高引用竖条、真分割线、**像素级列对齐的可横滑 Markdown 表格**、可点击 HTTP(S) 链接与带语言标签和一键复制的代码块，避免零宽字符与多余空格污染剪贴板。
  - 键盘弹起时自动消除底部多余留白，发送后保持连续追问焦点；未配置 Key 时保存配置后自动续发；扩大资料范围可直接应用于当前对话，仅在缩小范围时开启新对话以保护隐私；隐藏金额模式下空对话禁用含资产发送并可一键切至非资产或直达非资产快捷提问，已有含资产对话严格隐匿；已落库执行提案的回答不允许无提醒重新生成。
- **本机历史存储（`AssistantHistoryStore`）**：
  - 使用 `noBackupFilesDir/assistant-history/<profile ID 的 SHA-256>.json` 原子保存（互斥锁 + `AtomicFile`），不进入 Room、同步快照、应用备份或 Android 自动备份。
  - 保留最近更新的 20 个会话、每会话最后 60 条消息，单文件上限 4 MiB；支持会话搜索与重命名。
  - 重新加载时，`streaming` 转为 `interrupted` 并保留已收到正文，`running` 步骤转为 `error`，所有未确认的日记与动作提案转为 `expired`。

## 测试与验收

- 单元与 UI 行为测试：`AssistantHistoryTest`、`AssistantToolsTest`、`NativeAssistantGatewayTest`、`AssistantAgentTest`、`AssistantScreenTest`、`AssistantMarkdownTest`。
- 截图回归：`AssistantScreenshotTest`、`AssistantShellScreenshotTest`。
- 真实模型验收：`AssistantLiveTest`（默认跳过，设置 `ASSETBOARD_LIVE_AI=1` 后读取根目录 `.env` 跑真实接口验收）：

```sh
ASSETBOARD_LIVE_AI=1 bash scripts/dev-test.sh --rerun AssistantLiveTest
# 复测指定场景
ASSETBOARD_LIVE_AI=1 ASSETBOARD_LIVE_CASES=debt_repayment,diary_new_apply,notes_semantic bash scripts/dev-test.sh --rerun AssistantLiveTest
```
