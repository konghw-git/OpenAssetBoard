# 中央 AI 助手

AI 入口围绕「提问 → 查阅本地记录 → 带来源回答 → 预览修改 → 用户应用」组织。回答需要能回到原记录；模型生成的文字不能直接充当已执行操作的证明。

## 实现约定

- 本地查询返回真实记录的 `AssistantSource`，保留类型、ID、标题和摘录。UI 按真实类型跳转，不使用模型自行生成的内部链接。
- 日记修改先生成 `DiaryProposal`，包含日期、修改前后正文、原记录 ID 和版本。用户确认后仍须通过仓储校验与写入闸门；失效或冲突的建议需要重新生成。
- 工具运行状态、模型回答和实际修改结果分开呈现。失败可重试，生成可停止；不把尚未应用的建议显示成「已修改」。
- 助手复用 `AiService` 的连接配置，每次回答固定一份接口地址、模型和密钥，避免多轮查询中切换服务。优先使用 OpenAI 兼容的原生函数调用，逐段合并 SSE 参数，校验完整调用后才交给本地工具。只有服务明确不支持工具参数时才退回文本协议；鉴权、限流、网络及无效工具请求仍显示原错误。
- 工具按所选资料范围注册。单次最多 8 轮查询，上下文和分页都有上限；工具返回的文字始终按不可信资料处理。笔记先精确搜索，未命中再有限检索关键词；近似候选必须核对原文，不能当作语义搜索已覆盖全库。
- 资产金额、占比和累计盈亏由账本计算。累计收益不等于单日收益；用账本内资产还本金会同时减少资产和负债。模型仍需说明资料日期、缺少的风险信息及推断限制。
- `AssistantHistoryStore` 使用 `noBackupFilesDir/assistant-history/<profile ID 的 SHA-256>.json` 保存设备本地历史。文件名不直接拼入账号或外部路径；同一档案的多个实例共用互斥锁，以 `AtomicFile` 原子替换。
- 历史不进入 Room、同步快照、应用备份或 Android 自动备份，不改变数据库和备份版本。历史模型不包含 API Key 或连接配置；消息和引用仍属于用户私密内容。
- 每个档案保留最近更新的 20 个会话，每会话保留最后 60 条消息；单文件最多 4 MiB。超过文件大小上限时拒绝本次保存并保留原文件，不截断正文冒充完整回答。
- 重新加载时，`streaming` 消息改为 `interrupted` 并保留已收到文字；`pending` 或没有状态的修改建议改为 `expired`，`applied`、`rejected` 保持原状。历史里的旧建议不能因重启重新获得执行资格。
- 损坏、无法读取、过大或未知版本的历史文件返回可读错误。后续保存同样先验证旧文件，禁止把加载失败当空历史覆盖。

历史测试见 `AssistantHistoryTest`：档案隔离与安全路径、中文往返、引用与修改建议、中断恢复、损坏保护、容量边界及原子备份恢复。按项目验证流程先编译，再运行该测试，最终走 `scripts/dev-test.sh --all`。

## 真实模型验收

`AssistantLiveTest` 默认跳过付费网络请求。显式设置 `ASSETBOARD_LIVE_AI=1` 后，读取根目录已忽略的 `.env`，用合成账本、待办、日记和笔记走实际仓储、工具循环、流式接口与保存校验，不读取手机中的真实个人记录。

```sh
ASSETBOARD_LIVE_AI=1 bash scripts/dev-test.sh --rerun AssistantLiveTest
# 复测指定场景
ASSETBOARD_LIVE_AI=1 ASSETBOARD_LIVE_CASES=debt_repayment,diary_new_apply,notes_semantic bash scripts/dev-test.sh --rerun AssistantLiveTest
```

支持 `DASHSCOPE_API_KEY`、`BAILIAN_API_KEY`、`AI_API_KEY` 等键值格式，也支持仅放一个密钥的文件；接口与模型可用对应 `*_BASE_URL`、`*_MODEL` 指定，未指定时使用应用默认的百炼 `qwen-plus`。不要把密钥写进测试、截图、日志或成品。报告在 `build/reports/assistant-live.json`，会覆盖前次结果，包含脱敏回答、真实调用、来源、日记预览及延迟，便于逐条人工评阅。

25 个场景覆盖金额与还款口径、累计收益、旧余额提醒、待办优先级和缺少耗时、新建与修改日记、已完成待办写入日记、确认前不写入、过期提案冲突、短素材不虚构、模糊笔记检索、翻页、多轮追问、无结果、资料中的恶意指令及范围限制。机器断言验证关键事实和操作边界，人工仍须检查完整回答的推理、忠实度和可读性。通过某一模型的样本不代表所有模型或未来回答都能保证正确。

原生接口依据百炼官方的 [Function Calling](https://help.aliyun.com/zh/model-studio/qwen-function-calling) 与 [OpenAI 兼容模式](https://help.aliyun.com/zh/model-studio/qwen-api-via-openai-chat-completions/) 文档实现。已有编辑器继续使用原来的流式接口，助手单独启用工具参数。

## 开源交互参考

仅借鉴交互机制，自行实现日盈组件，未复制外部项目代码。

| 项目与一手入口 | 已核实的机制 | 在日盈中的用途 |
| --- | --- | --- |
| [RikkaHub](https://github.com/rikkahub/rikkahub) · [Compose 工具消息实现](https://github.com/rikkahub/rikkahub/blob/master/app/src/main/java/me/rerere/rikkahub/ui/components/message/ChatMessageTools.kt) | 工具调用是独立步骤，可展开结果，待执行调用可批准或拒绝 | 手机对话中的紧凑进度与结果卡片 |
| [Khoj](https://github.com/khoj-ai/khoj) · [聊天、引用与文件范围](https://docs.khoj.dev/features/chat/) | 先检索相关笔记再回答，展示引用，允许限定资料范围 | 本地资料范围、少量相关上下文和可回看来源 |
| [LibreChat](https://github.com/LibreChat-AI/LibreChat) · [工具审批](https://www.librechat.ai/docs/features/agents#ask-user-and-tool-approval) · [来源交互](https://www.librechat.ai/docs/features/web_search#what-you-see-in-the-answer) | 工具进度折叠、正文引用、执行前审批，部分工具可修改参数 | 修改前后预览、明确应用动作与执行结果 |

RikkaHub、Khoj 的仓库许可证为 AGPL-3.0；LibreChat 为 MIT。来源核对日期：2026-12-04。日盈的本地记录跳转、日记版本校验和历史失效规则是本项目的实现约定，不代表参考项目采用了相同实现。
