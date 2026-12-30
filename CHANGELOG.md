# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.7.1] - 2026-12-30

- **修复 Android 12+ 真机冷启动 `RenderNode` 硬件图层循环崩溃**：彻底隔离 `AppNav`、`GlassScaffold` 与各主页的 `LocalBackdrop` 作用域（新增独立 `LocalHostShell` 协议并在 `backdropSource` 子树内严格置空 `LocalBackdrop`），消除内部带独立 `graphicsLayer` 的浮层组件对父级 `Backdrop` 的自引用显示列表循环，并在 `Modifier.backdropSource` / `Modifier.frosted` 内置 `ModifierLocal` 树级循环防护与零尺寸图层保护；同步加固全站 `radialGradient` 动态半径下限与桌面小组件应用上下文引用。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.7.0] - 2026-12-30

- **全站 Liquid Glass 界面、统一底部面板与 48dp 无障碍触达升级**：全站弹窗、列表选择器、确认框与日期/时间面板统一升级为带顶部色彩微光与单次原子防丢收起动画的 `GlassSheet` / `GlassDialog`（消除多层弹窗嵌套并彻底下线冗余 3D 环绕卡叠模式）；净值走势、收支、饮食代谢与健康趋势全面引入 Fritsch–Carlson 单调三次样条平滑曲线与触感点选；全站核心交互芯片、计算器运算符、习惯电池帽与操作按钮补齐 `48×48dp` 触控热区、`11sp` 字号底线与 `ReducedMotion` 减动画降级；五大主页氛围画布零接缝对齐，饮食、健康、日历与云同步升级专属色彩玻璃主卡，重绘锁屏全屏强提醒与小组件面板雕塑预览。
- **账单自定义/隐藏分类、退款报销冲销与盘点/流水深度进化**：新增同步安全的自定义与隐藏账单分类管理（数据库升至 Schema v18，备份升至格式 v20），收入「退款 / 报销」支持关联冲销指定支出分类并在月度净支出、分类占比与明细徽章中诚实扣减；流水编辑支持精确到 `HH:mm` 时刻选择及普通收支账单与外部流入/流出/转账无损互转；全部非负债账户开放「锁定至」到期日，含历史盘点账户删除前主动预警净值重算并引导优先停用；盘点页聚焦自动全选、一键清空、支持盘点备注与仅看已改/折叠未改分组，删除盘点与流水均支持跨页底部撤销。
- **饮食免热量精确区分、7 天习惯补打卡/休息日、农历倒数日提醒与 2027 法定节假日**：饮食记录精确区分「未记热量待补」与「真实 0 千卡饮品」并支持「再记一笔」连续快记，健康体重自动记住「斤 / kg」单位偏好；每日指标支持近 7 天补打卡、休息日免打标记（不断连击）与最高连击展示；倒数日支持农历每年重复（自动换算下次公历日期）、到期提前提醒通知与删除撤销；日记新增全文复制、单篇/整月 Markdown 导出及月历心情与节气节日双显；待办内联编辑接入 `EditorRegistry` 防切换或同步丢字，待办/日记/笔记支持空格多关键词组合检索，并内置国务院 2027 年法定节假日与调休数据。
- **AI 助手全文预览、光标级 `@` 引用与全站隐私遮罩加固**：AI 笔记修改提案新增行级 Diff 全文预览面板，日记微调草稿跨重组持久保留，光标感知 `@` 引用自动忽略邮箱地址并支持句中插入与托盘关闭记忆，纯文本模型挂载图片时主动提示切换视觉模型；全面封堵隐藏金额模式下的 AI 发送通道、操作时光机/回执/财务记忆脱敏（含删除确认框），以及资产、账单、走势、饮食与健康模块的图形比例和排序侧信道。
- **多端同步 LWW 合并加固、只读 Web 看板口径对齐与 Go 同步服务安全升级**：保护备份目录重装同名冲突不自动覆写历史备份，支持查看同步合并前自动副本，收紧离线模式底层网络守卫与多账号切换隔离；只读 Web 资产看板完整对齐前日收盘多周期对比、盘点间真实外部流向核对、退款冲销展示、货币切换与中文输入法搜索体验；Go 同步服务端升级可信代理真实客户端 IP 限流防绕过、并发会话刷新幂等容错、SQLite 读写连接池分离与 64 MiB 快照上限。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.8] - 2026-12-25

- **待办检查项自由拖出为独立待办并按落位插入**：移除旧版需一路拖至屏幕顶部悬浮框的拆出方式，长按检查项拖至任意卡片间隙/边缘热区或卡片外空白（含详情页拖出检查项卡片外）即可实时亮起主色插入指示线并就地拆成独立待办；松手精准插入目标列表位置（支持清单内跨分区落位与底部一键撤销），同时完整保留原卡片内排序与拖入其他待办卡片主体跨待办移动（预览提示胶囊自适应避开手指与底栏）。
- **日记心情概览面板集成倒数日管理**：在日记首页心情概览卡的「每日指标」下方新增紧凑单行倒数日摘要条（置顶或最近优先，查看历史日记时自动高亮当天命中的纪念日/目标日），点击即可展开全部倒数日列表与时间进度条，支持一键点击图钉置顶至桌面小组件、点击直达编辑/删除弹窗及快捷新建倒数日；收起今日概览时单行摘要同步联动展示主倒数日。
- **四款桌面小组件全面视觉与功能重构**：吸收现代 Jetpack Glance 与 Bento 小组件设计实践并与日盈 1.6.7 视觉完全统一，升级四款清透浅/深玻璃外框、统一 14dp 精致子卡片圆角、扁平高对比按钮与四张全新高清选择器预览图——净资产小组件对齐 macOS 清透玻璃主卡、青碧走势曲线与炭墨「盘点」胶囊；今日待办小组件升级双轨进度条（任务 + 细项）、圆角方框勾选、重要/逾期语义竖条与细项进度胶囊；倒数日小组件移除旧版红头横幅，重塑为暖玉雕塑主卡配高 DPI 进度圆环/底部进度轨与分栏 Bento 列表；笔记小组件升级象牙手账纸感卡片与黄铜置顶色条。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.7] - 2026-12-20

- **待办页顶部双轨水晶流光进度条**：当今日待办包含检查项时，顶部进度条自动展开为左右像素级对齐的上下双轨——上轨翡翠流光呈现「任务」进度（顶层待办），下轨清岚湖蓝流光呈现「细项」进度（每条检查项算作一个小待办，无检查项的待办自身计 1 项）；今日无检查项时自动收拢为经典单条，保持清爽。
- **待办卡片左右排版优化与编辑/打勾时间戳**：收紧左侧检查项轨道使正文与待办标题垂直齐平、多行检查项勾选节点对齐首行中线；在检查项右侧整齐展示等宽时间戳（已打勾显示翡翠徽章完成时刻，未完成显示最近编辑/创建时间），并同步在已完成待办行、未完成待办标题下方与详情页展示具体打勾与编辑时间（数据库升至 Schema v17、备份升至格式 v19，旧数据迁移后保持空值不编造历史时间）。
- **「记一笔饮食」面板精简与免热量纯记录**：大幅瘦身记饮食弹窗，移除常驻占位大热量卡，将日期选择融入紧凑顶栏、「吃了什么」输入框置顶、「最近吃过」改作紧凑胶囊流，热量、单行份数步进与折叠营养素收纳于一张轻量卡片内实现一屏直达保存；支持仅填食物名称、热量留空直接保存，列表标记为「未记热量 · 点此补充」并随时可点开补填热量。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.6] - 2026-12-17

- **待办卡片右上角独立拖动排序按钮**：在可排序待办的标题行最右侧新增专用拖动排序手柄（原有 `○ x/y` 检查项进度胶囊保留在其左侧），支持按住即刻上下拖动排序（含多选堆叠排序、跨分区拖动与边缘自动滚动），只有拖动该手柄才能给待办排序，避免长按卡片主体时与多选或合并误触冲突。
- **待办直接拖动并入为检查项（取消右滑手势）**：移除旧版需先拖到目标下方再右滑的并入方式，改为长按待办卡片主体直接拖到任意其他未完成待办上松手即可并入其检查项（支持单条及多选批量并入、目标卡片高亮、浮层预览、边缘自动滚动与一键撤销；长按不动松手仍切换多选，已有检查项继续支持直接拖动重排、跨待办移动与拖到顶部拆出为独立待办）。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.5] - 2026-12-17

- **日记「每日指标」双列微卡片对齐优化**：将展开后的指标明细重塑为等宽等高圆角微卡网格，已完成项配柔和习惯色微晕染与细边框，展开/收起增加平滑动效；指标名称启用单行自适应字号避免 5–6 字名称出现孤字折行，四瓣星花打卡天数徽章统一宽度并严格右缘对齐（极窄屏或大字号自动切换单列）。
- **AI 初始欢迎面板轻量化重塑**：精简为居中紧凑品牌页头与自适应单行标题，将原 5 行通栏大卡改为等宽等高 2×2 快捷微卡网格加底部单行笔记检索胶囊，大幅减少首屏空间占用、释放呼吸留白。
- **AI 对话归档、恢复与删除管理**：对话历史新增「对话 / 已归档」分段视图，活跃对话（保留 20 条）与归档对话（独立保留 30 条）互不挤压；支持在历史面板一键归档、从已归档列表中恢复或彻底删除，点击已归档对话可回看并在顶部横幅快捷恢复或删除（继续发消息自动解除归档）。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.4] - 2026-12-17

- **笔记 Markdown 表格原生渲染**：完整支持 GFM 表格解析（含表头、列对齐与转义管道符），阅读态原生渲染带表头底色、斑马纹、细边框、单元格行内富文本、页内查找高亮与宽表横滑的表格卡片，同时保持表格前后待办勾选、大纲与搜索跳转可用；编辑态淡化管道符与分隔行并绘制柔和表格底框。
- **资产页与盘点页账户层级视觉优化**：资产页各账户分组独立成卡，展开后的子账户收纳于内缩沉降圆角子槽并配分组色导轨与紧凑图标，与分组本身条目一眼区分；盘点页各分组独立成卡配着色标题带，组内多个账户条目拆分为带清晰间距与独立描边的输入子卡，大幅提升连续盘点时的辨识度。
- **AI 助手模型上下文占用百分比显示**：在输入框操作栏常驻迷你环形进度与百分比徽章，优先采用接口返回的真实 `usage` 统计并自动兼容不支持 `stream_options` 的服务商（本地回退双语 Token 估算与主流模型窗口识别）；点击徽章可展开上下文明细面板查看用量、轮数并一键开启新对话释放空间。
- **日记「每日指标」打卡天数成长徽章**：在每日指标展开明细的各项指标后方新增区别于水滴的四瓣星花进度徽章，按累计打卡天数依次点亮花瓣并由浅入深平滑加深色彩（满 100 天解锁暖金花蕊），直观呈现长期坚持进度。
- **饮食与健康快记弹窗动效与界面美化**：升级 `GlassSheet` 玻璃顶冠柔光、斜角高光边与丝滑入场动效，关闭按钮改走平滑收起动画并延迟健康弹窗首帧聚焦以消除键盘抢高跳动；全面重构饮食与健康快记弹窗为氛围图标页头、顶部实时数字主卡（含内嵌日期切换、热量公式/营养素或 BMI/较上次变化/体成分、健康上次体重快捷微调）及分组圆角输入卡片。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.3] - 2026-12-16

- **多周期资产对比与前日基准口径**：资产总览主卡与盘点回执不再机械对比同日上一次盘点，改为以昨日（或最近前一日）收盘盘点为基准，并新增「昨日 / 上周 / 上月 / 近 3 月 / 近 1 年 / 首次」多周期切换与全账户变动明细面板（完整遵循全局隐藏金额）；日记当日盘点摘要同步对齐前日收盘盘点变动口径。
- **饮食与健康模块原地快记与视觉重构**：修复资产页点击饮食/健康卡片 `+` 号时同时误入二级页的问题，现原地弹出快捷记录表单；全面重塑饮食页、健康页、健康档案与快速记录弹窗的排版、色彩层次、营养素卡片、连续基础代谢参考线周图及体重趋势体验。
- **盘点页账户行紧凑单行微调**：优化盘点页常规屏幕与较大字号下的单行排布阈值与控件尺寸，消除账户名与金额输入框非必要折行，显著增加单屏可见账户数。
- **待办右滑防误触、标为重要自动置顶与编辑页重设计**：调整待办行右滑阻尼停靠区与手势追踪，确保可稳定展开并点选「改期」「重要」而不再被全滑编辑抢占；将待办标为重要后自动置顶至列表最前；彻底升级待办详情编辑页（手绘涂鸦艺术字页头、语义勾选圈、串联式检查项轨道与彩色图标分组）及内联/快速新建交互。
- **设置页与全站二级界面视觉统一升级**：重塑设置页（手绘涂鸦艺术字页头、着色图标磁贴、账户分组管理直达与 Aurora 关于卡），并同步升级清单页（含沉浸式边到边状态栏）、每日打卡弹窗、账户明细/编辑、账单、净值趋势、分组管理、回收站、提醒设置检查、账号同步与搜索阅读等二级页面；同时精简冗余截图测试并升级自动化门禁工作流。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.6.1] - 2026-12-16

- **统一五大主页手绘涂鸦与艺术字页头**：为「日盈 AI」与「笔记」两个标签页补齐同家族手绘涂鸦和艺术字页头（AI 采用星轨灵感涂鸦与「松烟鎏金」衬线渐变，笔记采用折角便签与书签涂鸦与衬线渐变，浅深色与窄屏自适应完整统一）。
- **资产盘点界面全面重塑**：顶部升级为紧凑型 macOS 清透毛玻璃净资产摘要条（集成货币单位、实时差额、盘点前对比与日期切换芯片）；所有分组收敛至统一单卡并复用资产页自定义渐变分组图标与实时分组小计；账户行压缩为紧凑单行排布（28 dp 图标 + 名称与紧凑微标签 + 右侧货币前缀输入胶囊，点整行聚焦输入，仅改动行展示左侧提示竖条与行内原金额/差额），大幅提升首屏可见账户数并消除冗余换行。
- **日盈 AI 一键批量确认与精准/整批回退**：单篇日记修改建议支持卡片直出「一键确认」（保留「查看全文」微调预览）；2 项及以上待确认修改（涵盖多篇日记及笔记/待办/账单混合修改）合并为统一「待确认修改」清单卡片，支持勾选删减、单行预览/对比与「一键确认全部」，跨消息或滚离视野时在输入框上方浮现快捷确认条；确认落库后为每项生成独立同步安全撤回点，收纳为「已执行 N 项修改」统一回执卡，支持单条精准「撤回/重做」与整批「全部撤回」。

## [1.6.0] - 2026-12-16

- **资产页全面视觉与功能升级**：首页升级为手绘艺术字页头、macOS 清透毛玻璃净资产主卡（浅色冷白微折射、深色烟熏黑曜玻璃，集成总资产/总负债、资产配置条、可用现金与攒钱目标）以及紧凑饮食/健康双卡与单行账单摘要条；分组账户列表升级为渐变自定义分组图标与纯单行水滴占比行；新增多货币显示单位切换（人民币、美元、日元、欧元、港币、英镑，覆盖首页、设置与算式解析）。
- **待办页全新页头、液态进度条与纯列表选择器**：重设计待办页头与今日完成率液态水滴进度条，强化待办语义图标与重要/截止标签层级；「清单」选择器收拢为直达纯列表视图，移除冗余环绕模式切换，继续支持右滑编辑、左滑删除与长按排序。
- **AI 助手稳定性、思考展示、HTML 导出与视觉重塑**：扩大单轮并行只读工具处理能力并按日期隔离日记原文截断判断，避免大批量整理相互阻塞；新增思考过程展示模式切换（完整 / 精简 / 隐藏）与对话一键导出独立 HTML 文件；底部导航接入「日盈」品牌标识，重塑 AI 欢迎页、气泡层次、Markdown 渲染与深浅色语义色板。
- **日记页版面精炼、移除周复盘与缩进修复**：新增手绘艺术字「日记」页头，精简摘要面板为正文留出更多首屏空间；修复 AI 润色与回复中首段全角缩进丢失的问题；下线冗余的周复盘模块（数据库升至 Schema v16，备份升至格式 v18），导入旧版备份或同步旧端快照时自动剥离遗留周复盘字段，其余全部数据完好保留。
- **笔记页交互与编辑器全面重塑**：以顶部横向主题筛选栏与底部主题管理面板替代旧主题卡片堆；升级笔记卡片、任务进度徽章、列表/网格切换、紧凑回顾横幅、`#标签` 筛选与悬浮快速记录弹层；笔记详情改为阅读/编辑分离模式，新增元信息条、带实时激活态的可滚动格式栏、AI 快捷菜单、`#标签` 自动补全、页内查找、复制分享与一键转待办，并修复多行引用折行、任务复选框热区与键盘光标跟随。

1.4.7 及以上官方版可直接覆盖升级，现有数据自动迁移并兼容历史备份。

## [1.5.8] - 2026-12-16

- **AI 助手全面升级为全模块本地 Super Agent（32+ 工具、按需动态加载）**：解除原有 14 工具限制，覆盖资产全类型流水与多账户盘点、账户/分组与净资产目标、待办批量新建/改期/重复/提醒/子清单/清单分区、日记正文与心情/每日打卡/健康体重/饮食热量/倒数日/周复盘、笔记精准片段替换（Patch）/全文改写/主题归类以及统一回收站管理；支持零轮次预激活与按需加载工具包、最多 16 轮推理循环、卡死检测、历史只读观察折叠、多模态本地去 EXIF 识图、本机透明长期记忆（最多 50 条）与默认关闭且严格拦截内网/回环/CGNAT/ULA 及重定向 SSRF 的只读联网参考开关。
- **四级风险自治与多端同步安全「时光机」回退引擎**：默认「智能执行」模式下轻量可逆写入直接落库并附带一键「撤回/重做」回执卡，中/高风险改删、盘点与大批量变更弹行级 Diff 或逐项勾选确认卡，并可随时切换「只读咨询」与「步步确认」；不升数据库 Schema（保持 Schema v15 / 备份 v17），以单事务 `WriteGate.write` 与外键顺序执行单步撤回/重做、整轮撤回与时光机节点原子回退，自动重打 `ChangeStamps`（含 4 张双戳表）与同步墓碑，并检测后续手动编辑冲突（支持跳过冲突项并保护父子外键约束）。
- **旗舰级 Compose 生成式卡片与输入交互**：聊天流内原生渲染暖色 Aurora 资产快照卡（遵循全局隐藏金额）、可直接勾选完成/取消真实待办的交互待办卡、收支汇总卡与生活健康卡；输入栏集成资料范围、自治权限/联网/记忆面板、`@` 本地实体引用、`/` 快捷工作流托盘与识图入口，页头新增「操作时光机」面板；顺带修复并发负载下记账草稿恢复的 `WriteGate` 纪元缓存竞态。

## [1.5.7] - 2026-12-15

- **AI 助手底层协议与思考模型升级**：支持单轮并行调用多个只读工具与标准原生 Function Calling 消息序列，减少多源查询等待；支持推理/思考模型（如 DeepSeek 思考模型 `deepseek-reasoner`、QwQ、Qwen3）流式展示思考过程，并在多轮工具循环中回传 `reasoning_content`；放开普通花括号、JSON 代码块与只读日记回顾的流畅流式输出。
- **全面扩展 AI 数据视野与写前确认提案（7 → 14 个工具）**：新增账单收支明细与分类汇总、多天日记批量回顾、习惯打卡/健康/饮食/倒数日/周复盘区间汇总，以及净资产目标与近期盘点趋势查询；新增新建/完成待办、记一笔支出/收入、新建/追加笔记四类结构化写入提案，全部遵守「确认前不写库、确认后经写入闸门落库」边界；日记修改预览支持行级 Diff 对比与确认前正文微调。
- **聊天专用 Markdown 渲染与移动交互重塑**：原生渲染像素级列对齐的可横滑表格、全高引用竖条、可点击链接与带一键复制的代码块，避免剪贴板污染；新增可折叠思考与工具步骤胶囊、键盘弹起自动消除底部留白、保存配置后自动续发、扩大资料范围原地生效、隐藏金额空对话防误发并支持非资产快捷直发，以及历史对话搜索与原位重命名。

## [1.5.6] - 2026-12-06

- **Android 端全面引入 Apple Design 视觉与流体交互升级**：严格区分「内容层」与「功能浮层」两层玻璃材质，普通卡片采用更通透的洁净表面、0.5–0.75 dp 发丝描边与轻柔斜角高光；深色模式拉清基底层与抬升层明度对比；全站列表统一发丝分割线与细腻箭头。
- **页头、浮栏与核心页面精细打磨**：五大主页页头圆钮与「记一笔」升级为同家族 Liquid Glass 芯片；底部悬浮导航栏与盘点底栏增加 Scroll Edge 柔和边缘渐隐；设置页分段控件收紧视觉比例并保留 48 dp 触达热区；AI 助手页接入全局氛围画布、统一推荐面板、右对齐用户气泡与悬浮胶囊输入栏，与其余四个标签页完全融为一体。
- **物理弹簧与无障碍合规升级**：默认状态切换采用临界阻尼弹簧消除多余回弹，撤销条侧滑未达阈值改为平滑弹簧回位，系统关闭动画时自动跳过非必要位移与扫光。
- **Web 端彻底重塑为只读「日盈资产看板」**：移除原网页端全部非资产编辑模块与写入接口，从零重建为纯粹的只读资产看板。登录同步账号即可查看暖色 Aurora 净资产主卡、流动性与攒钱目标、可交互平滑走势图、联动资产配置环形图、分组账户搜索与只读账户/盘点快照明细，支持浅深主题、隐藏金额与涨跌配色切换，严格遵守只读安全与无障碍规范。

## [1.5.5] - 2026-12-05

- 重设计日记首页概览面板：压缩整体高度与留白，采用同心圆角玻璃层次，把更多首屏空间留给日记正文。
- 心情栏改为单行分段表情胶囊轨，选中态以圆环与药丸标签高亮；每日指标改为彩色微胶囊条，展开后按习惯配色对齐显示状态与紧凑的「去打卡」入口。
- 盘点、周复盘与完成待办改为三列轻量色调微网格，清晰区分可点击与只读状态；修复常规手机及略大字号下过早退化为三行竖排的问题，仅在极窄大字号屏幕切换为紧凑列表。
- 概览面板新增一键收起为单行毛玻璃摘要条，跨天与重启记住折叠偏好，折叠态同样遵循全局金额隐藏设置。

## [1.5.4] - 2026-12-04

- 在资产、待办与日记、笔记之间新增 AI 标签。复用已有模型与 API 配置，支持连续对话、流式回答、停止生成和失败重试。
- AI 可按所选范围查询资产、待办、日记和笔记，回答附真实来源，笔记、待办和日记可打开原记录。资产分析使用账本口径，不冒充实时行情。
- 日记生成与修改先给出全文预览，用户确认后才写入；保存时检查原文是否已变，保留修改前正文到日记草稿。
- 对话历史按本机档案隔离，可切换或删除，不随账号同步；调整资料范围会开启新对话。金额隐藏也覆盖含资产资料的对话。

## [1.5.3] - 2026-12-04

- 记一笔支持本机草稿。在资产页或账单页关闭后可接着填写，编辑已有账单时单独保留输入。长按桌面日盈图标可直接打开记账数字键盘。
- 盘点发现无效金额时，点底部按钮会滚动到对应账户并聚焦输入框；修正后可继续定位下一项。
- 日记和笔记搜索可按日期筛选并继续加载结果。点击结果进入只读原文，自动定位并高亮命中段落，同篇可前后跳转，返回时保留搜索位置。
- 今日日记和紧凑待办都能直接打卡。收起打卡面板，原页面立即显示最新计数。历史日记仍按当日记录展示。
- 优化长文输入时普通段落的 Markdown 处理。调整日记指标和页头、记账分类、待办热区、笔记列表、健康饮食、备份恢复与登录等页面在窄屏和大字号下的布局。

## [1.5.2] - 2026-12-04

- 统一 Android 浅色和深色界面的卡片、按钮和表单样式，减少列表高光，让主要操作更容易辨认。
- Android 资产首页直接显示净资产，记住「资产明细」的展开状态。首次建账中途退出后可继续建账或恢复备份。新建账户选择投资分组时会带出投资类型。
- 盘点保存后可对照前次盘点，查看变动账户及期间记录；趋势中的账户明细也保留所选区间。账单支持从月份标题直接跳到有记录的月份。
- 待办的紧凑视图优先展示今天的任务。待办、日记、笔记和账单统一了搜索输入操作。写作草稿可查看与复制全文，历史周复盘可直接回到本周，也可把下一步安排为带计划日期的待办。
- AI 配置的「测试连接」使用当前表单，点「保存配置」才会修改本机和账号设置。
- 称重支持公斤和斤；历史饮食记录的周图随日期更新。无法写入公共目录时，设置会标明应用内副本的卸载风险，并提供重新选择备份目录的入口。

## [1.5.1] - 2026-12-03

- Android 手机上，资产首页优先展示账户。新账本可以直接添加第一个账户，也可以选择现有备份。盘点输入会作为本机草稿保留，确认保存才生成盘点记录。
- 账单支持跨月搜索备注、分类和账户。按分类查看时，日小计随列表更新。首页和周复盘可以打开净资产变动明细，趋势可以从分组变化追到账户。账户记录支持分别查看资金流水和余额记录。
- 待办支持跨清单搜索标题、备注与检查项，以及可记住的紧凑列表。笔记页增加直接新建和批量归类入口，日记可打开当天已经保存的盘点。
- 周复盘金额遵循全局隐藏设置。生成 AI 复盘前可以选择要发送的资料。
- 登录账号可以选择仅手动同步。设置中显示待上传改动，恢复前会说明对其他设备的影响。饮食页标明已记录摄入与估算基础代谢的差。

## [1.5.0] - 2026-12-03

- **账号一次登录长期有效**：延长云端与网页会话有效期，支持移动端弱网丢包下的幂等刷新与 401 自动续期，日常使用无需反复重新登录。
- **AI 助手升级与密钥账号绑定**：API Key、接口地址与模型现支持与登录账号加密绑定并多端自动同步；新增百炼 Qwen、DeepSeek、硅基流动、OpenAI 等一键预设面板与连接测试，自动修正常见接口地址格式；新增笔记「AI 提炼要点」及周复盘「AI 生成 / 更新 / 润色 / 排版」。
- **固定备份目录与实时同步**：默认免配置实时自动备份至 `内部存储/Documents/日盈`（兼容各品牌手机，卸载应用后备份仍保留，重装选择该目录即可一键识别恢复）；缩短本地改动后的云同步延迟，并在退后台与网络恢复时自动补传。
- **补齐账户与分组完整删除能力**：有历史估值、盘点或转账流水的账户现支持「彻底删除」（跨账户转账自动保留对方账户进出记录，确保净值与收益不失真，并支持一键撤销）；资产总览「已停用」卡片支持直接启用或彻底删除；非空分组支持迁移账户后删除或连同账户一并删除。
- **精简设置页与冗余入口**：将原 10 张分散卡片收敛为「账号与智能」「数据与备份」「外观与偏好」「提醒、小组件与更新」四大紧凑分组，合并重复的同步、备份、恢复前副本与初始化入口；分组管理移至资产页账户栏直达。
- **界面比例打磨与高刷流畅度优化**：紧凑化首页净资产卡片、记账/饮食/健康瓷砖、悬浮底栏与盘点列表比例，消除玻璃卡片内不透明色块与输入框浮动标签底块；缓存卡片玻璃绘制对象并移除空闲态无限重绘动画，大幅降低发热掉帧并提升切换流畅度。

1.4.7、1.4.8 和 1.4.9 用户可直接覆盖升级。

## [1.4.9] - 2026-12-03

- 修复多设备同步后资产页出现两套默认账户分组的问题。已有账本和旧备份会自动清理可识别的空副本，保留已有账户及盘点记录。
- 金额算式现在只在最终结果取整到分，连续乘除不会因中途舍入少算金额。
- 网页编辑负债账户保留期初金额的符号和原始时间。回补盘点按选定时刻带出余额，切换时间可找回已填金额。
- 修复网页新建待办无法保存的问题，并对齐重复待办、饮食份量、笔记与周复盘等数据的导入校验。
- 多端同时写入时，持续冲突会保留本地编辑并提示重试。修复离线重置后旧分组名称回流、特殊标识下的层级合并错误，以及切换网页账号时排队的同步请求使用错误账号的问题。
- 同步服务为新归档的历史版本保留原始更新时间。

1.4.7 和 1.4.8 可直接覆盖升级。使用 1.4.6 或更早官方版时，请先在旧版导出备份并确认可读，再卸载旧版、安装新版并恢复备份。

## [1.4.8] - 2026-11-29

- 测试强提醒可从锁屏、通知或提醒设置页停止声音和振动，15 秒后自动停止。等待测试期间可直接取消。
- 首页和盘点支持粘贴金额算式。盘点会标出需要核对的金额，切换日期可找回已填的草稿。
- 浏览历史月份时可直接补记账单，日期默认选中该月最后一天。

1.4.7 用户可直接覆盖升级。使用 1.4.6 或更早官方版时，请先在旧版导出各档案的备份并确认文件可读，再卸载旧版、安装新版并恢复备份。

## [1.4.7] - 2026-11-28

### 更换 Android 签名

- 从 1.4.6 或更早版本迁移时，请先在旧版导出备份，将文件保存到下载目录或电脑并确认可读取，然后卸载旧版、安装 1.4.7 并恢复备份。卸载会清除应用内的数据。
- 1.4.7 起使用新的签名证书，后续使用该证书的版本可以覆盖升级。
- Android 同步和网页端默认使用美国入口 `https://gain.magnusk.top`。已保存的旧官方地址自动迁移，自建服务器地址继续有效。

## [1.4.6] - 2026-11-11

### Changed

- Generate an empty diary or update an existing one using the latest editor text and fresh daily
  records, including measurements, food and bills. Preserve personal details and avoid repeating
  events in the writing instructions.
- Keep AI output visible above the editor with a live preview, character count and Stop action.
  Use one preparation indicator; unfinished output never replaces the saved text.
- Collapse diary and note formatting bars to one row of frequent actions on phones. More tools
  expand on demand; editor padding and undo notices follow the toolbar's actual height.
- Connect note formatting to the outline: organize headings from either the toolbar or the outline
  sheet, navigate while editing, and undo the completed pass in one step. Formatting can insert
  short headings while retaining the original body; selections keep their surrounding structure.

### Fixed

- Reject formatting or polishing that changes links, code or checklist completion states.
- Remove the duplicate diary progress bars and keep streaming output in view on long documents.

## [1.4.5] - 2026-11-06

### Changed

- Show both the deadline date and the remaining days and hours on todos, lists, editors and
  widgets. Date-only deadlines include the whole selected day; distances refresh while the
  screen is open and distinguish overdue dates and less than one hour remaining.
- Stream every AI writing action and connection check. Notes and diaries render Markdown as
  text arrives, then validate and apply the finished edit with undo and stale-session protection.
  Cancelled or interrupted streams do not apply a partial edit.
- Reveal list and topic cards immediately with a short transition instead of waiting for the
  decorative animation to finish.

### Fixed

- Separate saving a todo from marking it complete with explicit save and completion actions.
  Save checklist edits and an unsubmitted new checklist item before leaving the detail page.
- Wait until a newly created list appears in the page data before navigating to it, preventing
  the page from treating it as missing and switching back to Today.

## [1.4.4] - 2026-11-06

### Fixed

- **Keep stocktakes consistent across sync.** Concurrent date and balance edits choose a complete
  stocktake instead of mixing its date, valuations and items. Deleting a stocktake while another
  device edits it no longer leaves dangling references or blocks sync; legacy per-row stamps,
  adjacent deletion timestamps and repeated snapshot keys are handled on Android and the web.
- **Preserve remote text under an open web editor.** Notes, diaries and weekly reviews compare
  the loaded body as well as its revision, so independent devices reaching the same revision
  cannot make an old editor silently overwrite a newly synced body. Unsaved text becomes a draft.
- **Reset asset history without overruling unrelated edits.** Unchanged todos, notes, health
  profiles, countdowns, goals and their sync versions and tombstones stay untouched, allowing
  newer edits from another device to win normally.
- Keep an existing standalone valuation independently owned when a web stocktake adopts it;
  deleting that stocktake now preserves the original valuation.
- Serialize cloud-history reads with sync, logout and password changes so overlapping requests
  cannot rotate the same single-use refresh token and expire the device's session.
- Apply Android's 20–300 kg target-weight bounds on the web before uploading a health profile,
  preventing an out-of-range target from blocking the phone's sync.
- Honor draft tombstones when generating conflict archives or deduplicating diary and weekly
  entries, so discarded drafts do not reappear when an old copy syncs again.
- Keep web login throttling scoped to each client and show the retry delay.

## [1.4.2] - 2026-11-05

### Fixed

- **Hide amounts consistently across assets.** Allocation and debt ratios, goal progress and
  suggestions, cash breakdown and trend percentage are masked too; account and stocktake fields
  stay editable while concealing their values, including calculator results.
- Keep local edits and deletions newer than previously received sync versions, including after
  restarting the app or correcting a device clock.
- Preserve offline restore and reset intent until sync succeeds for ordinary rows and the net
  worth goal, so older cloud data unseen by this device does not reappear; keep records created
  after the restore. Web imports apply the same rule when another device updates concurrently.
- Wait for an in-flight sync before uploading a debounced edit, and keep later edits from
  cancelling an upload already in progress.
- Keep deleted health profiles deleted across sync. Backup format 17 carries a profile tombstone;
  older clients must upgrade before syncing a format 17 snapshot.

## [1.4.1] - 2026-11-05

### Added

- **Sync merges records instead of asking.** Both sides can edit offline: when the snapshots
  meet, each row keeps the newer content, display state (weather, pins, read marks, reminder
  delivery) moves on its own stamp, deletions travel as tombstones, and the losing text of a
  diary entry, note or weekly review is kept as a draft. The "both sides changed — keep local or
  use the cloud?" dialog is gone; the account page only reports how many repairs a merge made.
- **A sync schedule, and cloud history on the phone.** The account page offers 5 / 15 / 30 / 60
  minutes or off (5 minutes only while the app is open), a committed edit uploads after ten quiet
  seconds, returning to the foreground syncs, and the server's retained versions can be listed
  and restored from the same page.
- **The web client stores nothing in the browser.** Data lives in page memory only: every edit
  is stamped centrally, both sides merge on a 409, uploads carry the canonical
  `X-Content-Hash`, a visible tab polls the revision every 20 seconds, and import is a replace
  whose tombstones propagate to the phone. It reads backup formats 1–16 and writes 16.

### Changed

- **Backup format 16.** Every synced row carries `changedAt`/`changeId` (four tables also
  `stateAt`/`stateId`), plus top-level `tombstones` and the net-worth goal's stamp. Older files
  are backfilled from their newest timestamps. Older app versions refuse format 16 with the
  existing upgrade prompt instead of corrupting it.
- **Restore, import and reset are replace, expressed through merge.** Their rows take one fresh
  stamp, rows the file no longer has become tombstones, and the intent reaches the cloud and
  every device; restoring a file's own tombstones re-stamps them so a newer remote row cannot
  resurrect what the restore left deleted.
- **One canonical content hash on Android and the web** (sorted keys and row keys, zeroed
  `exportedAt`, ECMAScript number text), fixing the old mismatched hash that could report a
  phantom conflict on every sync.

### Fixed

- **A download no longer trusts a stale metadata revision.** The revision and hash now come from
  the downloaded body's response headers, so a snapshot that changed between the two requests
  cannot be overwritten with an older base.
- **Clock skew between phone and server** no longer lets a device whose clock is an hour off
  lose every merge: sync stamps are corrected with the server's `Date` header, while the times
  the user sees stay local.
- **A merge interrupted by validation or a transaction failure** leaves the local database
  untouched and keeps a pre-sync copy; background sync retries with its existing backoff.

## [1.4.0] - 2026-11-04

### Added

- **Sync refuses a snapshot from a newer app.** The backup format and schema versions are
  negotiated before anything moves: a cloud snapshot written by a newer release stops the sync
  with a clear "请先升级 App" instead of failing halfway through a restore — and this version
  never overwrites such a snapshot with an older one. The quiet background sync also retries
  dropped connections and server errors with backoff, instead of waiting for the next launch.
- **The AI key is encrypted at rest.** It sits behind the same Android Keystore cipher as the
  session tokens — never in the clear on disk — and an existing key migrates itself on the first
  launch. Tapping 同步 while one is already running now says so instead of doing nothing.

### Fixed

- **生成日记 quotes the numbers right.** The net-worth tool compared a stocktake against the wrong
  predecessor whenever there were fewer than five — the change was missing or wrong — and a
  yearly countdown whose date had passed said "long ago" instead of counting to its next
  occurrence the way the countdown page does.
- **An AI pass finishing after the user left the day no longer writes into it.** The result is
  dropped with a notice instead of landing in the day that was left behind.
- **生成日记 survives strict AI endpoints and cancellations.** The forced "write now" round no
  longer stacks two user messages in a row (some services reject that outright), and cancelling a
  generation now actually stops the tool loop instead of letting it finish on.
- **AI 排版 cannot flatten a page.** A pass that merged paragraphs is rejected and the floor takes
  over; the words alone were never enough to prove the page survived.

### Changed

- **Under the hood**, the data layer is split into `ai`, `sync`, `backup` and `net` packages
  around one shared HTTP helper, and pages read their state through their ViewModels alone.

## [1.3.3] - 2026-11-04

### Added

- **Long-press hints on the format bar.** Every button — undo, the headings, the lists, the AI
  passes — says what it does when held: a small tooltip rises above the bar and fades after a
  moment, with a light haptic tap. The AI buttons' hints also spell out that a selected stretch
  is rewritten alone.
- **生成日记 reads the day through tools.** The writer is no longer handed one frozen summary:
  it pulls todos, habits, mood history, past diaries, health, food, bills, net worth,
  countdowns, the week review and the goal as often as it likes before it writes — every domain
  but the notes — each read taken fresh at the moment of asking.

### Changed

- **The diary's first line is just the first line.** The editor no longer promotes it to a big
  title the way a note does; explicit `#` headings still work. Free editing, unlike the notes.
- **The AI passes carry their weight now.** 排版 and 润色 run on separate rules per document
  kind (the diary keeps its paragraph indent and voice), the text around a selection rides along
  as context and the result lands on the selection alone, and a rewrite that changed words or
  dropped numbers is sent back once before falling back to the floor — for a diary's 排版 the
  floor is the local tidy itself, so a pass never leaves the text worse than it found it.

### Fixed

- **A selection dragged backwards was ignored.** The AI passes and the toolbar's own formats
  read a reversed range as "nothing selected" and fell back to the whole body; both ends are
  normalized now, so the selection is what gets worked on no matter which way it was dragged.
- **生成日记 went blind to what happened after the page opened.** The prompt's daily metrics
  were never collected (habits missing entirely) and completed todos froze at their first
  reading; the day's records are gathered fresh when 生成 is pressed.

## [1.3.2] - 2026-11-04

### Added

- **AI 排版 and 润色 in the editors.** The format bar gains two buttons after its own: AI 排版
  tidies layout and punctuation only, 润色 smooths the wording only (each prompt pins the model
  to its own job), and a selected stretch is rewritten alone while nothing selected takes the
  whole body. The diary's 一键排版 button is this AI pass now — the local tidy is gone — and
  生成日记 fills an empty day from what the day card gathered (completed todos, habits, mood,
  weather, the stocktake). Every result lands as one undo step or the diary's 撤销 notice, a
  body typed on while the model worked keeps what was typed, and empty text asks for words
  first instead of sending nothing.
- **An AI 助手 card in the settings.** API Key, endpoint and model (Bailian's DeepSeek by
  default) with a 测试连接 probe; the key stays on the device, outside backups and sync.
- **The decks remember how they were last opened.** 清单 and 主题 each keep their own choice of
  the carousel or the one-tap list, so the deck opens the way it was left instead of falling
  back to the old cards-count rule.
- **The one-tap list manages in place.** A swipe right renames (edits, for 清单), a swipe left
  deletes — the row turns to dust and an undo waits at the foot of the deck — and a long press
  drags the order home. 全部 and 未归类 only filter.

### Changed

- **The carousel turns like a drum.** The cards ride the drum's circle and wrap out of sight at
  the edges under two brass rims, each wearing a seal — its title's first character on a
  medallion of its own colour, ringed with the finished share of what is inside (the list's
  settled todos). What is inside moves onto the card itself, three preview lines under a brass
  hairline, and the spotlight keeps the count and the open button alone.
- **The one-tap mode is a list of entry rows, one per line**, replacing the grid of small cards.

### Removed

- **The standalone 管理主题 page.** Renaming, deleting and ordering topics now live in the 主题
  deck's one-tap list.

## [1.3.1] - 2026-11-03

### Added

- **Undo and redo in the editors.** The format bar's back button steps back through typing,
  formats and checkbox ticks one at a time (typed runs merge into a step, a pause starts the
  next), putting the text and the cursor back; the redo button walks forward again, and an
  external rewrite drops the history it could no longer apply.
- **The diary is now a live Markdown editor too.** It shares the note page's writing surface —
  rendered headings, quotes and rules, tappable checkboxes, smart list continuation, the first
  line reading as the title — keeping its own accent margin, the 提炼到笔记 selection menu and
  its footer. 一键排版 leaves Markdown block markers flush, so a tidy can no longer unmake a
  heading, quote or rule.

### Changed

- **The decks are glass, and their carousel turns like a drum.** The 清单 and 主题 decks wear
  the app's glass over the page's colour fields with brass hairlines instead of the dark gilded
  table, and swiping past either end wraps around to the other (three cards or more; a deck of
  two stops at its ends).
- **Opening a deck is quicker.** Its cards are built in one pass per data change, instead of
  scanning every todo and note once per card inside composition.
- **The format bar wraps instead of scrolling.** Every button stays on screen: the groups fold
  into two or three rows on a phone and shrink to a single row on a wide screen.

## [1.3.0] - 2026-11-03

### Added

- **Accounts can wear an icon of your own.** The account editor now shows the tile as the list
  will draw it and offers a picker (钱包, 银行卡, 银行, 储蓄, 投资, 现金, 支付, 房子, 车, 旅行,
  教育, 医疗, 保险, 黄金, 数字资产, 红包, 其他) beside 自动, which keeps matching the name and
  institution to a brand. The choice follows the account through the list, detail page,
  stocktake, bills and the backup (format 15).
- **The note page is now a live Markdown editor.** # / ## / ### render as real heading levels,
  `- [ ]` items get a tappable box and a strikethrough once done, `---` becomes a hairline
  divider, `>` a quoted paragraph with a margin bar, and bold, italic, strikethrough, inline
  code and links render in place. Syntax shows only on the line being edited, as on Obsidian
  mobile, but the body stays plain text, so autosave, sync and backup are unchanged.
- **A formatting bar above the keyboard.** Headings 1–3, checklist, bullet and numbered lists,
  quote, divider, bold, italic, strikethrough, code and indent/outdent, all acting on every
  selected line.
- **An outline.** A floating 大纲 pill opens the note's headings at their level, with a summary
  count and a shortcut to the first unfinished checklist item; tapping a heading scrolls to it.
- Enter now carries a checklist, bullet, numbered or quote marker onto the next line, and
  backspace at the start of a marker removes the whole marker instead of one hidden character.
- Notes in the list, the widget and the diary previews now show their titles and previews
  without Markdown syntax, with ☑/☐ and • marks kept.

### Changed

- The separate 资产配置 card is gone: the net worth card now carries a compact legend of each
  group's share to the right of the figure (dots, names and percentages, no ring). On a narrow
  phone, or when the figure is too long to share the line, the legend moves under it instead of
  clipping the amount.
- The 清单 and 主题 decks are a short coverflow carousel instead of one full-screen card: three
  compact cards share the screen, the neighbours lean in beside the front card, the row snaps
  one card to the middle, and a spotlight below lists what the front card holds (its open todos
  or newest notes). Decks with more than six cards open as a page of compact cards instead, and
  a header toggle swaps either layout. A tap on a neighbour brings it forward; a tap on the
  front card, or the spotlight's button, opens it. New lists and topics are still named in the
  deck, and the topic deck still links to 管理主题.

## [1.2.1] - 2026-11-02

### Changed

- The 清单 and 主题 bars are now gilded brass over deep enamel, and the deck they open is a card
  table: a dark green felt lit from above, a short burst of light as it is dealt, and each card
  in a brushed-brass frame with a painted window, a crest, a count gemstone, a brass name plate
  and a foil sweep when it comes to the front. The brass and enamel are drawn in Compose, in the
  app's own palette.
- The 主题 bar is now as wide as the notes below it, instead of being inset a second time.

## [1.2.0] - 2026-11-02

### Added

- **Checklist items can be dragged out into todos of their own.** Long-press an item, drag it to
  the "变成独立待办" target at the top, and let go: it becomes a todo right after its parent,
  keeping the list, section, day, 以后再说, deadline and important flag (a ticked item arrives
  done). The move can be undone from the snackbar, in the list and in the detail page.
- **Lists and note topics as a 3D deck.** One compact pill replaces the row (or stack) of list
  cards and the topic filter bar. It opens a deck of cards that swing in and lean away in 3D as
  they are swiped; tapping the front card opens that list or filters the notes. New lists and
  topics are named right in the deck, and the topic deck links to 管理主题.
- **Todos write into the phone calendar.** A todo with a plan day gets 写入系统日历 in its detail
  page, and 今天's header has a calendar button that writes every todo planned for the day at
  once. The app asks for the calendar permission once, remembers which calendar was picked,
  writes a timed todo as a 30-minute block and the rest as all-day entries, and updates the same
  event instead of duplicating it; the event can be removed again from the detail page.

### Fixed

- Enter in the in-place todo editor could take an existing checklist item with it: some
  keyboards deliver one Enter as two changes, and the second was applied to whatever row moved
  into the ended item's place. Changes now find their line by its stable key, so a repeated
  Enter on an empty item leaves the rest alone.

### Changed

- The todo tab's lists no longer take one tall card each: a single 清单 pill shows the deck's
  size and the open list, and the cards live behind it. Reordering and managing a list stay in
  its own page menu (编辑清单、上移、下移、归档、删除).
- The notes tab's topic filter row is now the same one-line 主题 pill, opening the topic deck.

## [1.1.2] - 2026-10-31

### Changed

- The self-hosted account and sync server moved to the Tokyo VPS, so signing in and syncing are
  faster from mainland China. The new default address is `https://tyo.magnusk.top:9443`; the
  account database and every snapshot were moved as-is, so no re-upload is needed.
- A profile or saved server address that still points at the retired US server is rewritten to the
  new default on launch, so an existing sign-in keeps working after the upgrade instead of calling
  a server that no longer exists.

## [1.1.1] - 2026-10-27

### Added

- The account page checks the server before signing in: it shows the round trip, and an
  unreachable server is reported in seconds with "change networks" guidance instead of leaving
  the login button on 登录中 until a long request timeout. The check can be repeated from the
  page.
- The account page can change the password with the old one. The server ends every session and
  returns a fresh token pair for this device, so other devices sign out while this one stays
  signed in. A wrong old password is shown beside the dialog's fields and does not sign out.
- The server's `POST /v1/auth/password` endpoint, with the old password checked against its
  Argon2id hash and wrong attempts rate-limited per user.

### Fixed

- Leaving the account page during a sign-in left the login button on 登录中 when it was opened
  again, even after the request had failed. Leaving now cancels the wait; a failed sign-in ends
  in the error dialog, and the busy state can no longer survive the page.
- Connection failures now say what actually happened (unknown host, timeout, TLS failure,
  refused connection) instead of one generic message, and login requests use short timeouts
  rather than the long ones meant for snapshot transfers.

## [1.1.0] - 2026-10-27

### Added

- Optional, self-hosted account sync: sign in from Settings › 账号与同步 to keep the whole backup on
  your own server over HTTPS. Without an account the app stays fully local. One phone can switch
  between accounts, each with its own local database. A conflict is never merged automatically:
  the user chooses whether to keep the phone's copy or the server's.
- The server in `server/`: a Go + SQLite account and snapshot service with administrator-created
  accounts, Argon2id passwords, rotating refresh tokens, per-user snapshots and the last ten
  revisions, together with Docker and Caddy deployment files.

## [1.0.4] - 2026-10-27

### Fixed

- A new account whose save was rejected (an empty name, a bad opening amount) left 保存 disabled
  for good; the gate opens again after a failure.
- 测试强提醒 in the reminder guide rang nothing: the test now rings without naming a todo.
- Dissolving several checklists at once could give two rows the same place in the list; each
  group now reads the order it really has and takes a place of its own.
- The restore confirmation named only some of what an older backup clears: custom habits (also
  when the file keeps the built-in five), countdowns and 记账 records are called out, along with
  the fields older formats cannot carry.
- Hidden amounts still showed in sentences written outside the money components: an account's
  cost and fee, a stocktake's before and difference, the overview's undo bar, the bill list's
  delete bar, the valuation page's implied figure and the diary's stocktake tile.
- A restore whose screen went away mid-write could leave the app bound to the old data epoch,
  refusing every save until a restart: the commit and the epoch hand-over are no longer
  cancellable.
- A strong reminder re-posted after a reboot lost its "unhandled" note when its notification
  timed out first; the note no longer depends on the ringing notification still being up.
- Two quick taps on 保存 in 记一笔 or 记账 could record the same flow or bill twice; both wait for
  the write now.
- Every todo opened in the detail sheet kept a view model, and its mapping of every todo change,
  until the tab was destroyed; each now has a store that goes with the sheet.
- The diary's 连续记录 froze when the tab stayed open across midnight; the day is re-read while
  the streak is on screen.
- 导出诊断 wrote its file on the main thread and crashed if the cache could not be written; it now
  runs off the main thread and reports the failure.
- Retrying an update whose install had to wait for the foreground downloaded the package again;
  重试 installs the verified one it already has.
- Opening an account or a valuation whose account no longer exists crashed or spun forever; both
  pages now say 账户不存在.
- The bill categories' bars stayed at their minimum width after switching 支出/收入 when a share
  happened to match the old one.
- A stocktake row in an account's timeline opened the valuation page, which says to edit it in
  the stocktake; it now opens that stocktake.
- Moving a bill to today reset its time of day; it keeps its time now, as it does for any other
  day.
- Emptying a checklist item's text dropped the edit silently while completing still copied the
  old words; the row falls back to the saved text.
- A meal with only sodium recorded hid the whole nutrients card; sodium alone shows it now.
- On a wide screen the + and the dial's hub scrolled the todo list instead of the side column, so
  the field could open off screen.
- A failed holiday download still started the six-day wait; only a download that lands does, and
  the settings page says when it failed.
- Backup restore read the picked file without a size limit, and an update download had none
  either; a mis-picked file is refused and the download stops at 300 MB.
- A 200 from the update API whose JSON was not what was expected failed the check instead of
  falling back to the release page.
- The diary reminder's next alarm added 24 hours instead of a calendar day, landing wrong across
  a clock change.

### Changed

- `scripts/dev-test.sh --all --rerun` never reran the tests: the task options sat after
  `lintRelease` and bound to lint, so the script reported cached results. They follow
  `testDebugUnitTest` now.
- `docs/backup-format.md` matches the code: the export runs in a write transaction, only the
  latest pre-restore copy is kept, and the restore steps are in their real order.

## [1.0.3] - 2026-10-26

### Fixed

- On launchers that report a widget smaller than they draw it (a vivo one does), the countdown's
  card filled only part of the widget and left the rest empty, and the asset widget was laid out
  for a narrower card than it had. Widgets now offer a set of layouts and the launcher shows the
  one that fits the size it really draws; the countdown's card fills its widget whatever size is
  reported. With the system font enlarged, a narrow asset widget shows its groups too.

## [1.0.2] - 2026-10-26

### Changed

- The glass of cards in the app is clearer, after the home screen widgets: a lighter body that
  lets the page's colour through, a crisper even rim, and a shadow that only just lifts it, so
  todos, checklists, the diary's day card and notes no longer read as white slabs. The page's
  colour fields are a little stronger to show through it. Deep glass and dark mode keep their
  density; their rims are a little clearer.
- Notes are cards of their own again, spaced like the widget's tiles, with the topic and time at
  the end of the title line instead of a line of their own: a screen shows more of them.
- The asset widget's line is drawn as a monotone curve, so a jump between stocktakes no longer
  overshoots into a hook.

### Fixed

- Widgets stretched to other sizes laid out badly. The countdown widget with a single countdown
  left half of a wide card to "只有这一个" while its number and title were cut short; it now
  takes the whole card at any size, the count sized to fit, and the list sits beside it when wide
  or under it when tall. The asset widget spread its parts apart over blank space when tall; it
  now gives the extra height to its line across the card and adds as many groups as fit, and one
  cell high it sets the figure, the line and 盘点 side by side.
- With the system font enlarged, widgets cut their last row off (盘点 among it) and shortened
  the figure: every layout now budgets its lines at the system's font scale.

## [1.0.1] - 2026-10-26

### Added

- Four home-screen widgets, rebuilt from scratch on glass that follows the system light and dark
  theme, each resizable with layouts for small and wide: **今天待办** (tap the circle to finish a
  todo or undo it, tap the title for a sheet over the home screen to rename, flag, push to
  tomorrow or delete, + to add), **笔记** (one sticky note when small, a list or two columns when
  wide; a note opens for editing over the home screen and saves as it is typed), **倒数日** and
  **资产看板** (net worth on the warm glass of the app's card, the change since the last stocktake,
  a line over the stocktakes, each group's share, the goal, 盘点, and an eye that hides amounts
  here and in the app). Widgets already placed keep working after the update. They redraw just
  after midnight, and the launcher's picker shows a preview of each.
- Countdowns (倒数日): a name and a day, counted down to and up from once passed; a yearly one
  (a birthday, an anniversary) counts to its next occurrence and says which year it is. One can be
  shown large on the widget. Managed from the widget or from Settings → 倒数日.
- Settings → 桌面小组件 places a widget on the home screen in one tap, where the launcher allows it.

### Changed

- The database moves to schema 13 and backups to format 14 for the countdowns; older backups
  restore with none.

### Fixed

- Taps that act on the widget itself (ticking a todo, the eye) did nothing in the release build:
  R8 dropped the empty constructor Glance creates them through. 1.0.0's 完成 on the old todo
  widget had the same fault.

## [1.0.0] - 2026-10-26

A release about how the app looks and reads rather than what it does: nothing new to learn, and
the data, database and backup format are as they were.

### Changed

- The net worth card is warm clear glass instead of a dark green slab: amber, coral, persimmon
  and rose fields drift slowly under it, a spark of light runs round its edge, the figure is set
  in a deepening warm ink with a flame-coloured ¥, and 盘点 is a flame pill whose glow breathes.
  Cash, the goal's bar and the change since the last stocktake take the same colours, the change
  in the gain or loss colour. The trend page's figure sits on the same glass. Dark mode has its
  own deeper version.
- Todo entries read more evenly: titles, lists' names and checklist items share one size and
  weight, chips have a little more room, and a list's card has a small gem for its icon and its
  count in a pill. Checklist items under a todo lose the grey strip behind each one: the words sit
  on the card beside the thread, and an item being edited in place is marked by a hairline. On a
  todo's page the drag handle and delete are quieter and a new item is added where the circles
  stand.
- Text is centred in its line height everywhere, so Chinese no longer sits off the middle of a
  row on phones whose system font measures differently from the emulator's.
- The diary's day card is about a quarter shorter: the habits are small tags after the count, the
  three figures share one row parted by hairlines with their note beside the figure, and the
  dashed rules are gone.
- The diary and a note are written straight on the page, no sheet around the text, in a slightly
  larger face; while typing, a slim accent bar grows down the margin. A note's title line is larger.
- The notes of a section form one pane of glass, rows parted by inset hairlines, instead of a
  stack of separate cards; a note being dragged lifts out as a card of its own, and a selected one
  is ringed inside the pane. The time and topic sit on one quiet line. The drafts notice and the
  note page's topic button are glass too.

### Fixed

- Secondary text in dark mode (placeholders, an unticked habit, 已保存, a note's time) was in a
  grey close to the background and hard to read; it is lighter now.

## [0.9.13] - 2026-10-25

### Fixed

- 检查更新 no longer rests on GitHub's API alone, which allows 60 requests an hour per network and
  is often spent on mobile data, where many phones share one address: when it refuses or fails,
  the release page gives the version and the changelog its notes. "Too many requests" is now said
  only of GitHub's own quota, with the time it comes back; a mirror or server turning a request
  down is named with its code. A download that fails through the mirror is tried straight from
  GitHub, and its progress shows even when the size was not known beforehand.
- The diagnostics no longer write the same exits again after the app crashed on start, and they
  now record a failed update check or download with its reason.

## [0.9.12] - 2026-10-25

### Added

- 记账: pulling the assets tab down records a bill on a sheet of its own: 支出 or 收入, the amount
  on its own keys (+ and − add a receipt up), a category in a tap, and the account and day
  guessed from the last bill; 再记 saves and stays open for the next. A bill is a flow out of or
  into one account, so its balance moves and a later stocktake still has the last word. A card on
  the assets tab shows the month's spending, the last seven days and the latest bills; 账单 shows
  a month at a time by category and by day, a tap edits a bill, a left swipe deletes it, both with
  an undo. An account page records one straight onto that account. New in the backup as format 13.

### Changed

- Dragging a todo is rebuilt. Today is in the hand-set order alone, so any open row can go above
  any other, overdue or important or not; edge scrolling speeds up the nearer and longer the
  finger waits and never loses the row however far it travels; a row dragged across a section's
  title in a list goes into that section. Up and down only ever reorders: resting over a card no
  longer arms a merge, which is the right slide toward the row above, the badge naming the target.
  Another todo edited in place no longer stops a row from moving.
- A checklist item being dragged opens a gap where it would land and the other items slide out of
  its way, the way todo cards trade places, instead of an insertion line; the lifted copy looks
  like the item itself.
- The assets tab's pull records a bill; 新建账户 stays in the header.

### Fixed

- The diary's 已排版 notice never went by itself and queued up behind itself on repeated taps. Its
  撤销 now stays four seconds with a countdown, a second tap offers it afresh, and it goes at once
  when typing, another day or leaving the tab makes it unable to undo.

## [0.9.11] - 2026-10-24

### Added

- Download mirrors for updates come preset: GitHub itself and six accelerators in common use on
  the mainland, each timed in a tap (测速并选最快的), the fastest picked automatically. A prefix
  of one's own still goes in the field at the bottom.
- A tap on a checklist item's text under a todo edits it where it stands, the cursor in that
  item, as a tap on the title already did; the node beside it still ticks it.
- Ticking a todo ticks its whole checklist with it (a repeat's record keeps the period's items
  all done); unticking it puts the items back as they stood.
- Deletions that had no dust get it: a batch purged from (or restored to) the trash, a health
  record, a food entry deleted from its sheet, a section, and notes deleted from a selection.

### Changed

- A todo's right swipe reveals 改期 and 重要 only; the full editor is the swipe all the way,
  the way a swipe all the way left deletes, its button spreading over the others as it arms;
  it arms a short push past the open actions (about half the width), not well past them.
- A list card deletes on a left swipe and archives on a right one, so a left swipe deletes
  everywhere in the app.
- Undo capsules on the four tab pages sit clear of the floating tab bar, which hid part of them.

- The overview puts today's food and weight right under the net worth, before the allocation,
  and the eye that hides amounts hides their figures as well (kcal, deficit, weight, change, BMI).
- Account groups are lower: a smaller tile, the count and share on one line under the name, the
  total alone at the end, and the group's share of the assets as a thin line along the card's
  foot. Accounts arrive one after another as a group unfolds.
- Settings most used first: appearance at the top, its three choices on three rows with the
  control at the end of each, and the about card at the bottom. Rows, headers and footnotes are
  tighter throughout, as are note cards.
- More motion: the net worth rolls up from zero as the overview opens; the hero and about cards
  tilt toward the finger while held; the allocation ring turns into place as it draws; a ring of
  the theme colour spreads from a check box as it is ticked; settings cards cascade in.

- The glass is back, and deeper: every tab sits on four colour fields (green, brass, blue and
  teal from the group palette) that breathe in as the page opens, and cards, chips and header
  buttons are translucent panes with a lit rim over them. The 清透 / 深色 choice in settings
  still picks how dense the glass is.
- The tab bar is a frosted pill floating over the pages, blurring what scrolls under it. Its
  highlight glides with the pager rather than stepping, and each tab's icon lifts as the
  highlight reaches it. Pages pushed over the tabs rise in from the right and grow the last few
  percent; the bar slides away under them.
- One hero surface for every showpiece card (overview, trend, health, food, week, about): a
  three-stop green gradient with a cool light in one corner, a brass glow in the other, a lit
  top edge and a single pass of light as the page settles. The overview's net worth is larger,
  with the yuan sign in brass; the cash and goal tiles are panes of lighter glass.
- The allocation card's ring is larger and each group's share is drawn as a thin bar under its
  name as well. Account groups fold and unfold on a spring, and the fold chevron has a little give.
- Shared motion vocabulary (`Motion`): emphasized easings, three durations and three springs,
  used by card entrances (a longer cascade with a slight grow), press feedback (a touch of
  bounce on release), subtitle changes and the solid segmented thumb, which now casts its colour.
- Cooler mineral neutrals and a deeper dark background; headlines heavier and tighter, labels
  firmer, corners a little rounder.

## [0.9.10] - 2026-10-24

### Added

- Drag a todo's title over another open todo and hold briefly to merge directly into its
  checklist. A quick drop still reorders; the existing right-slide shortcut remains available.
- Checklist items can be dragged within a todo or between todos, with an insertion line,
  automatic edge scrolling and undo. Their identity, text and checked state are preserved.
  The detail editor provides drag handles so dragging does not interfere with text editing.

### Changed

- Refined light and dark themes with ink green, mineral neutrals and champagne accents. Cards
  use quieter backgrounds and shadows; entrances and amount transitions are shorter, without
  continuous decorative motion in the overview, health and food hero cards.
- The overview separates net worth, allocation and account details. Allocation emphasizes
  proportions without repeating amounts, and larger text or narrow screens adapt their layout.

### Fixed

- Checklist dragging keeps control after a large initial movement and continues while the
  source scrolls off screen. Cancelled drags make no changes; stale undo cannot overwrite later edits.
- Amounts show their actual value on the first frame, interrupted updates reach the latest value,
  and large amounts remain readable on narrow screens. Custom cards inherit the dark theme's foreground.
- The health chart screenshot waits for its metric control before switching, avoiding a loading race.

## [0.9.9] - 2026-10-24

### Added

- **Drag a todo into another.** While a todo is held, sliding it right makes it go into the todo
  above as a checklist item (the one above lights up, the held one says 并入检查项); the selected
  todos riding along go in with it. It can be undone. Moving up and down still only reorders.
- **Reminders ahead of time.** A todo with a time can remind 5, 15 or 30 minutes, 1 or 2 hours or
  a day early, picked in its detail page; the row's chip and the notification say so. Backup
  format 12 carries it; database version 11 adds the column.
- **Lists as cards.** On the phone too the lists are cards, each with its deadline as a tag under
  the name; a left swipe archives a list, a right swipe deletes it, both with an undo, and a held
  card is dragged to another place.
- `scripts/dev-test.sh`: runs only the tests named and prints one line per class, renders
  screenshots without touching the baselines (`--shots`), skips the screenshot classes while
  iterating (`--fast`); see 改动时怎么验证 in `CONTRIBUTING.md`.

### Changed

- A todo's date tag (planned day, overdue, deadline) sits on the line under the title, before
  the reminder, instead of at the end of the row.

### Fixed

- **The screen shook when an account's amount was edited after a right swipe.** The amount field
  took focus while the pane was still sliding back, off the side of the page, and the tabs moved
  toward it; once focused, its end-aligned cursor sat a fraction of a pixel past the edge and kept
  the tabs creeping on toward the next one.
- **Weekly review numbers.** The net worth change counts amounts changed in place and flows, not
  only stocktakes (an account opened in the week is not a gain); the weight change compares the
  two weeks' own weigh-ins, so one weigh-in a week no longer reads 记录不足.
- **Habit names sat off the middle of their cells** in the unfolded layout, where the cells are
  short: the line box was taller than the cell and was cut off below.
- Cancelling a held todo never merges it; selected companions do not obscure the visible
  merge target. Date and early-reminder tags wrap on narrow screens instead of being clipped.
- Choosing Tomorrow from a reminder delivered the day before no longer immediately rings again.

## [0.9.8] - 2026-10-23

### Added

- **Selected todos move as one.** Long-pressing one of several selected todos and dragging it
  carries the others of its group along, folded under it with a count; they land right after it.
  Selected notes drag together the same way, and can be deleted together from the header.
- **Todos join an existing todo's checklist.** The selection's overflow menu adds 并入已有待办的
  检查项 (pick the todo from the view) and 解散检查项, which lets a checklist go as todos of their
  own in the todo's place, ticked items already done. Both can be undone.
- **Undo for a gathering, in the editor.** A todo just made from the selection shows 撤销 in its
  editor for as long as the edit lasts; the snackbar now sits above the keyboard too.
- **Habit rubrics.** Each daily habit can say what counts as done, one condition a line. Holding
  its battery cell floats the rubric beside it, gone when the finger lifts. Backup format 11
  carries the rubrics; database version 10 adds the column.
- **Pull to record** on the food page (记一笔), the health page (称重) and the diary (starts writing).

### Changed

- **Food:** every entry reads "how much · per what", a typed-in guess as "1 份 · 每份 650 kcal"
  like a label's "250 ml · 每 100 ml 40.9 kcal". A right swipe on today's portion takes one more
  portion in place (2 份 → 3 份) instead of adding a second row. 吃了什么 is folded to a line of
  names until opened. Recent foods are a grid of equal cells, two rows until 全部, narrowed by the
  name as it is typed.
- **Health:** the 7-day average is one continuous line, its windows reaching back before the chosen
  period, a lone reading standing for itself; 全部记录 is folded by default; 身体成分, 目标体重 and
  身体类型 take less room, the four body figures in one row.
- **Diary:** mood, daily habits, the stocktake, the week's review and the day's done todos sit on one
  card above the text, with the notes taken from the day and 那年今日 unfolding inside it; the
  habits line up in equal columns.
- **Notes:** 按主题看 is a grid of equal cells, counts aligned down each column.
- **Habits:** a long press no longer gives the day off; rest days already taken still show.
- The selection bar keeps 改期, 移动 and 删除 in view and the rest under ⋮.

## [0.9.7] - 2026-10-23

### Added

- **Todos edited where they sit.** Tapping a todo turns its card into fields for the title and the
  checklist: Enter adds an item, Enter on an empty one ends the edit, Backspace at the start of an
  item joins it upward, several pasted lines become several items. It is written once, when the
  edit ends (完成, Back, another row, the app leaving the screen). Notes, dates and the rest stay
  in the full editor, which a right swipe (编辑, or a full swipe) opens; 完成 left the swipe, the
  check box is a tap away.
- **Selected todos as a checklist.** With todos selected, a new button makes them the checklist of
  one new todo, in screen order, and opens it in place with the title to fill in. The new todo
  shows wherever they all showed (their list, the earliest plan date and deadline); they go to the
  trash, and the undo bar brings them back.
- **A time of day for todos.** 安排时间 picks the day and, optionally, the hour and minute, which
  is also when it reminds; quick add reads 明天下午3点, 周五 9:30, 下周一, 3天后 and the like out of the
  title, highlights them, and 不识别 keeps the text as typed.
- **The diary:** 一键排版 indents paragraphs, sets Chinese punctuation, folds blank lines and keeps
  titles and lists as they are, with an undo; a mood picked from five emoji shows in the day, the
  calendar and the week review.
- **Habit rest days.** A long press on a habit marks today 休: it does not count as missed, and the
  week review shows the rest days.
- **Amounts as sums.** Balances, valuations and flows take 12000+350 and the like, with + − × ÷
  keys under the field and the result beside it.
- **Hide amounts.** The eye next to 净资产 masks every amount on the overview, the trend and the
  widget.
- **Food:** a right swipe on an entry records it again today (再来一份, or 记到今天 from another day).
- **Diagnostics.** Crashes and the system's reasons for past exits are kept on the phone; 设置 ›
  导出诊断 shares them with the version and commit. A failed or stale backup puts a red dot on the
  settings button and a banner in settings.
- Backup format 10 carries the diary mood and habit rest days (schema 9); older backups restore
  without them.

### Changed

- **Food against the resting rate.** The day's intake is now compared with the basal metabolic
  rate alone (Mifflin–St Jeor); the × 1.2 daily burn is gone, since how much a day really burns
  cannot be measured here. The deficit is the one with no exercise at all, so any activity only
  adds to it, and the card shows how much of the resting rate was eaten, in percent.

### Fixed

- A long press on a todo selected it and also opened it; it now only selects.
- The stocktake field dropped the + of a sum.

### Development

- The release script refuses to publish unless versionCode went up, the unit tests (and the
  screenshot baselines, when recorded) and lint pass, and the APK is signed with the release key;
  it uploads the R8 mapping next to the APK. Lint runs against a baseline and fails on new issues;
  debug builds run StrictMode; a real format-10 backup is kept as a test fixture.

## [0.9.6] - 2026-10-23

### Changed

- **A new launcher icon.** The rising chart over a gold coin read as a trading app. The icon is now
  日日行动，日日有盈 drawn: one unbroken line looping three times round, a trefoil knot, with a gold
  sun in the middle, on a deep green lit from the top left. The themed icon keeps the weave, and the
  README's icon and banner and the about card in settings show the new one.

## [0.9.5] - 2026-10-23

### Added

- **Food and energy.** A 饮食 tile on the assets tab and a page of its own: copy a nutrition label
  (energy in kJ or kcal, protein, fat, carbohydrate and sodium per 100 g/ml, then how much you had)
  and it works out the portion in kcal. Most food has no label, so the sheet opens on one number,
  a guessed kcal, with − and + for how many (two eggs, half a bowl); every nutrient is optional
  and folded away, and folds up again. Energy
  left empty is estimated from the three nutrients, and a label whose energy and nutrients disagree
  is pointed out. Anything eaten before refills the form in one tap. Each day shows its intake
  against a burn estimated from the profile and that day's weight (Mifflin–St Jeor × 1.2), the
  deficit, the nutrients and the last seven days. It records; there are no targets.
- Backup format 9 carries the food entries (schema 8); older backups restore with none.

### Changed

- **Cash at hand moved into the net worth card.** Cash, the goal and the debt ratio now sit side by
  side as three small tiles instead of three stacked bars, and the allocation takes one line a
  group; tapping cash still opens the cash accounts. The food tile takes its place beside health.
- **Slimmer rows.** Account rows, group headers, todo cards and food entries take less height,
  with smaller tiles and less padding.
- The health and food pages keep one record button, on the hero card; the app bar no longer repeats it.

## [0.9.4] - 2026-10-21

### Fixed

- **Backups never break each other.** The automatic, manual and pre-install backups write the same
  file; run together, they could delete each other's side files and leave no complete copy. They
  now run one at a time, each with side files of its own, and a failed run leaves either the old
  backup or the complete new one, named in the error.
- **A weekly review's diary days wait for its last save too**, as going back and stepping weeks do.
- **清空资产历史 starts the trend today**, with a stocktake of the balances it keeps; it used to wait
  for the next manual one. A valuation dated later than today no longer passes for today's balance.
- **Restoring an older backup says what it will drop**: custom daily habits (before format 8) and
  the net worth goal (before format 7). `docs/backup-format.md` describes format 8.
- **A restore refuses** two stocktakes at one instant, two valuations of one account at one instant,
  and a note or weekly review marked deleted without its trash batch, instead of failing midway or
  breaking the trash afterwards.
- **A flow at the very instant of a valuation is refused**: the valuation already holds that day's
  flows, so the flow could never move the balance. The valuation form says so.
- **A reminder whose channel is switched off** is listed as missed instead of being marked delivered.
  The diary reminder checks its channel too.
- **Ringing checks the todo first**: a todo completed, edited or restored away no longer rings, and a
  boot-time strong reminder taken over by its alarm page is no longer cut short five minutes in.
- **Updates**: cancelling a download no longer turns into “download failed”; the installer opens
  only while the app is in front and reports when it cannot; an APK without signatures is refused;
  a mirror without a trailing slash works; with the network off, nothing is downloaded.
- **Body fat**: the 7-day average no longer breaks at a day weighed without body fat, and women
  18–39 read as standard up to 33%, as in Gallagher et al. (2000).
- The diary calendar shows Gregorian festivals (国庆节, 元旦 …) as well as traditional ones.
- An account locked until a day is unlocked on that day, as its page says.
- The account chart forgets the picked point when its range changes.
- The amount typed into an account row survives a rotation; a new account cannot be saved twice by
  a double tap; the diary cannot be deleted while its text cannot be saved.
- The alarm page's clock ticks.
- A holiday file with a bad date is refused before it replaces the table, and the current year is
  refreshed along with the next.
- A leave that cannot finish says why: a restore in progress, or typing still being saved.
- Message collectors no longer pile up when the diary, notes or weekly review switch days.
- The test suite no longer fails at random: every test now waits for its background work to stop
  before closing its database.

- **Leaving a note or a weekly review waits for its last save.** Going back, stepping to another
  week or following a note's diary source used to leave at once; if that save and its draft both
  failed, the text was gone with the page. Now the page stays until the text is saved or in a
  draft, and asks (offering to copy it) when neither worked, as the diary already did.
- **Typing on while a save conflict is written into a draft is kept.** The diary, notes and weekly
  reviews ended the session with a draft of the text as it was when the save failed; whatever was
  typed while that draft was written disappeared with the reload. The draft now holds it all.
- **Deleting a todo right after editing it keeps the edit.** The title and notes typed just before
  went nowhere, so the trash and undo brought back the older text.
- **A restore checks the daily habits' dates and names** before it replaces anything: a backup with
  a malformed date was taken in and then broke the diary and the weekly review.
- **An alarm the system delivers more than a day late is listed as missed**, as one found on
  restart is, instead of notifying or ringing for something long past.
- **A failed backup before installing an update stops the install** and says why, with 重试备份
  and 不备份，仍然安装 to choose from, instead of installing without the promised backup.
- Two places read app state in a way the screen did not follow (lint errors): the alarm screen's
  theme and a new note's first focus.

## [0.9.3] - 2026-10-21

### Added

- **Settings → 数据初始化**, two ways to start over, each saving the current data as the
  pre-restore copy first:
  - **清空资产历史** keeps the groups, the accounts and their current balances and drops every
    earlier valuation, stocktake and flow: today becomes each account's baseline, the trend
    starts today and an investment's profit starts at zero. Everything outside the ledger stays.
  - **彻底清空** removes all data, back to a fresh install. Settings and the backup folder stay.

### Fixed

- **A new install no longer offers the author's own accounts.** The welcome screen's main button
  imported fifteen accounts with real balances; it now only sets up the five empty groups.
  Anyone who imported them and has since entered their own balances can use 清空资产历史 to drop
  the numbers they started from.

## [0.9.2] - 2026-10-21

### Added

- **Daily habits are yours to set.** The battery's 每日 pill opens them: rename one, give it
  another icon or color, move it up or down, add new ones (up to seven) or take one off. A new
  habit counts from the day it is added and a removed one stays in the days it was part of, so
  the diary and the weekly review show each day with the habits it had. Backups carry them;
  older backups bring back the five built in.
- **Pull the assets list down for a new account**, as the + in the header does.
- **Slide along the bottom bar** to turn the tabs: the pages follow the finger, a tab's width per
  page, and settle on the nearest tab, or the next one on a flick.
- A slim scroll bar on the right edge of every scrolling page and sheet, while it moves and for a
  moment after.

### Changed

- A todo's checklist hangs from its check circle as a thread: each item is a node on a line
  running down from it, filling with the primary color as items are done. The column that was
  empty under the circle now carries the line.

### Removed

- The tab handles on the screen edges. A swipe on a row is the row's and anywhere else turns the
  tabs.

### Fixed

- A swipe on a row could also drag the pages behind it, and the two would fight, shaking the
  screen. The pager takes back a stroke as soon as one event of it goes unclaimed, with all the
  distance since the touch; rows now hold on to every event of a stroke they have taken, the
  still and the purely vertical ones too, until the finger lifts.
- Leaving the diary while typing (by the bar, say) ends the typing first; before, the tabs
  stayed unswipeable afterwards.

## [0.9.1] - 2026-10-21

### Added

- **Pull the todo list down for a new todo**, as the hub's + does: the field opens under the
  dial. While it is open (or while selecting or dragging) the list just stops at its top.
- **Account rows swipe.** In an open group, left turns an account to dust and deletes it, or
  disables it once it has records (it moves to 已停用); both undo. Right offers 改余额 (市值,
  欠款), and a full swipe or a tap turns the row itself into the amount field, the old amount
  selected, keyboard up; saving records it now, with an undo.
- **Tab handles**: short slivers halfway down the left and right edges of the todo and notes
  tabs. A swipe that starts on one turns the tabs, even over a row; they light up while the
  pages move. The system back gesture gives way there.

### Changed

- **A swipe on a row is the row's**, fast or slow; 0.9.0 sent quick flicks to the tabs. The tabs
  turn from the handles and from anywhere that is not a row.
- The diary's stocktake strip scrolls with the page instead of staying pinned over the text.

### Fixed

- The allocation legend on the net worth card no longer cuts group names short: each name sits
  over its amount, the share beside them.

## [0.9.0] - 2026-10-21

### Changed

- **A new name and icon: 日盈 · Gain** (日日行动，日日有盈). The icon is a gold sun cut by one
  stroke that ticks and climbs out of it, on deep green; the themed icon follows. Settings › 关于
  shows it with the slogan.
- **Glass on every page.** Pages opened over the tabs (new account and account settings, account
  details, settings and its pages, stocktake, trend, body data, records, note pages and search)
  and the bottom sheets (recording body data, the body profile, cash, topics, extract, the todo
  sheet) sit on the same colour fields, with frosted cards, fields and segmented controls.
- **Account groups are glass cards of their own** on the assets tab; opened, a group takes a wash
  of its colour and each account sits on a pane of its own.
- **Swiping across a todo or note flicks the tabs.** A quick flick over a row turns the page; a
  row only opens its actions when the finger is put down and pushed. An open row still closes
  with any stroke.
- **Checklist items delete on their own**: swipe one left under its todo (or tap × in the
  detail) and only that item turns to dust, with an undo.
- **Undo stays 3 seconds** instead of 5 (plain messages 2.5); an undo before the dust settles
  still brings the row back whole.
- **Two decimals for every percentage** (shares, debt ratio, goal, trend change), and amounts in
  万 keep two decimals where they are read ("1.80万"); under 1万 the full amount shows.
- The todo ring's labels sit together in the middle of each segment, away from its edges.

## [0.8.0] - 2026-10-20

### Added

- **A net worth goal.** Set an amount on the net worth card (tap 设个攒钱目标; "100万" works):
  the card shows a gold bar of how far along it is, what is left, and how long the stocktakes of
  the last half year say it will take. No new card; the goal is backed up (format 7).
- **Updates inside the app.** Settings › 应用更新 checks the GitHub releases (and, on its own,
  once a day while networking is on), downloads the APK, checks that it is this app, newer and
  signed with the same key, backs up, and opens the system installer; data stays as with any
  upgrade. A download mirror can be set for slow networks.
- **Todos sort by hand.** Long press a todo and drag it, in Today, Upcoming, the inbox, someday
  and lists; a long press held still still selects. Rows only trade places with rows of the same
  standing (in Today, overdue and flagged ones keep their groups). The separate sort page is gone.

### Changed

- **Glass on every tab.** The assets and diary tabs (and the diary's calendar and search) get
  the same colour fields and frosted cards as todos and notes.
- **Checklists show in full** under a todo, each item on a strip of its own; the done/total count
  moved onto the title line, next to a small progress ring.
- **The dial's labels face its middle**, turning with their segments, so none crosses the edge.
- Today no longer orders by list first: the hand-set order decides after overdue and flagged.

### Fixed

- The daily card's ⚡ count and 每日 no longer overlap the habit cells.

## [0.7.1] - 2026-10-20

### Fixed

- A todo or note deleted by swipe came back blank after undo, or after a restore from the
  trash: its card stayed hidden once the dust had settled. It now shows again as soon as the
  dust settles or the row returns.

### Changed

- **Pull down to write a note.** The 写笔记 button is gone; pulling the list down past its top
  and letting go opens a new note, in the topic being looked at.
- **Extract a selection in one tap.** While text is selected in a diary entry, a 提炼选中的 N 字
  button sits above the keyboard (the system menu puts app items last).
- **Real glass.** Todo and note cards, chips and buttons are frosted glass over colour fields:
  the page blurred into them (Android 12 and later), a lit rim and a glow inside the top edge.
  Settings › 外观 › 卡片玻璃 picks 清透 (clear) or 深色 (denser), in light and dark themes.

## [0.7.0] - 2026-10-20

### Added

- **Weekly reviews**, hung on the diary's timeline. A week's page shows the week in numbers
  (diary days, daily habits, todos done, change in weight and net worth, worked out on opening),
  its seven diary days, the notes taken from it, and the review text, which saves like a diary
  entry. Every diary day links to its week; Monday and Sunday evening bring a nudge while the
  review is empty; the calendar marks each week. Reviews go to the trash and into backups.
- **Today's note review.** One note left alone the longest (a week at least) comes back to the
  top of the notes list for the day; opening or closing it sends it to the back of the queue.
- **Extract a selection.** Selecting text in a diary entry offers 提炼到笔记 in the selection menu.
  A week's review can be extracted too; such notes link back to the week.
- **Swipe actions on notes and todos.** Left deletes, and the card breaks into dust while the
  rows close up; right reveals pin and topic (notes) or complete, reschedule and the important
  flag (todos). A long swipe runs the first action.
- **Hand-set order for notes.** Long-press a note and drag it; the sort menu also offers last
  updated and last created.
- **All topics in one sheet.** The topic row keeps a fixed button at its end that opens every
  topic in a grid, searchable once there are many; the editor files notes from the same sheet.

### Changed

- Undo and other messages show as a small frosted capsule with a countdown ring instead of a
  full-width bar, so the list stays readable.
- Todo and note cards are translucent glass over a soft colour field.
- A note extracted from the diary always gets a title line, 「10月20日 日记摘录」 unless one is
  typed, so a long paragraph no longer becomes the title.
- Database schema 6 and backup format 6 (note order, weekly reviews); older backups still
  restore, and the confirmation says when that would clear the current weekly reviews.

## [0.6.0] - 2026-10-20

### Added

- **Notes, a fourth tab.** The diary goes by day; notes go by topic: one idea per note, revised
  over time. The first line is the title and `#tags` are highlighted. One level of topics
  (filter, reorder, rename, delete into 未归类), pinning and full-text search. A note opens on
  its own page and saves itself exactly like the diary: one second after typing stops, at most
  4.5 s apart, a conflict becomes a draft, and text that cannot be saved anywhere asks before the
  page is left.
- **Extract from the diary.** A light bulb on a diary day opens its paragraphs: tick the ones
  worth keeping, then save them as a new note (with an optional title) or append them to an
  existing one. The diary itself is not changed. A note lists the days it was taken from and
  takes you back to them; each diary day lists the notes taken from it.
- Notes go to the trash for 30 days like everything else, and unhandled note drafts show on the
  notes tab.

### Changed

- Backups are format 5 (database schema 5) and carry the notes; older backups still restore,
  and the confirmation says when that would clear the current notes.
- Unsaved note text is committed before a restore, as diary text already was.

- **Switches that move instead of blink.** One segmented control everywhere (health metric and
  range, net worth range, account chart range, theme, up/down colours, fee side): the thumb slides
  on a spring, the labels take the picked colour exactly where the thumb covers them, nothing
  shifts sideways, and a pick gives a light haptic tick. The health range picker is a lighter
  variant so the two rows no longer look like one control twice.
- **Charts morph between views.** Switching a metric or a range reshapes the line out of the one
  that was there, with the axis labels and the healthy band handing over; the left-to-right
  draw-in only plays the first time. Applies to the health chart, the net worth chart and account
  charts. Figures above the chart roll to their new values.
- Stepping to the previous or next diary day slides the page in from that side, and the date rolls.

## [0.5.0] - 2026-10-20

### Added

- **Health as an asset.** A health tile on the assets tab and a health page: one weigh-in a day
  (weight required, body fat optional), weight / body fat / BMI lines over 30 days, 90 days, a year
  or everything with a rolling 7-day average, the healthy band and the target behind them; BMI
  grade (WS/T 428-2013), body-fat grade by sex and age on the day (Gallagher 2000), fat and lean
  mass, progress to the target and the scale's nine body types. Days without a weigh-in stay
  empty. A profile (sex, birthday, height, optional target) is stored with the data.
- **Cash at hand.** A tile on the assets tab with the money that can be spent now: counted asset
  accounts minus investments and balances still locked. Tapping it opens the split and every cash
  account.
- **Inline checklists.** A todo's checklist items show as small check points under its card and
  tick in place.

### Changed

- A denser assets tab. Allocation moves into the net worth card as a small ring with a row per
  group, so the total is no longer shown twice. Cash at hand and health sit side by side as two
  tinted tiles; the health tile draws its last 30 weigh-ins (a dashed level while there is only
  one). All accounts live in one card, folded by group to the subtotal, its share and a few
  account tiles; a tap opens a group, the header opens them all. The health shortcut leaves the
  header, so the date line no longer gets cut off.
- The diary opens for reading on every day; the keyboard comes up only when you tap the page.
- Database schema 4 (explicit migration from 3) and backup format 4; format 1–3 files still restore,
  with the health tables left empty.
- `LineChart` takes a background target line and band that never stretch the y range.

## [0.4.0] - 2026-10-19

First public release. The app is a personal tool and the DB schema and backup format may still change
between minor versions; backup format v3 reads v1 and v2.

### Added

- **Assets.** Net worth overview with allocation donut, batch stocktake with inline editing and
  historical backfill, net worth trend (3 months / 6 months / 1 year / all), investment accounts with
  buys, redemptions, dividends, transfers, repayments and loans, fee attribution, cumulative P&L and a
  market-value / net-invested chart, account groups, icons, include-in-net-worth switch, suspend,
  "locked until" dates and baseline edits.
- **Todo.** Inbox / today / upcoming / someday views on a radial dial, lists with sections, deadlines,
  importance, notes, checklists, one-off and repeating todos with per-occurrence reminders, strong
  reminders (full screen, ring, vibrate), snooze, catch-up after reboot, a missed-reminder banner,
  trash with 30-day retention, and a logbook for completed occurrences.
- **Diary.** One plain-text entry per day with lunar date, solar term, public holidays and make-up
  workdays, the day's weather, the day's habits and a read-only summary of completed todos and the
  stocktake; calendar browsing, full-text search and "this day in past years".
- **Daily habits.** Five habits ticked on a battery next to the todo views and shown read-only at the
  head of the diary.
- **Backup and restore.** One JSON file (`asset-board-backup.json`) in a folder you pick, overwritten
  by every backup and by the daily automatic one; versioned format; whole-database restore with an
  automatic pre-restore copy and a write gate that rejects stale operations.
- **Widgets and shortcuts.** Net worth widget with one-tap stocktake, today's-todos widget with quick
  add, and launcher shortcuts to stocktake, quick capture and the diary.
- **Settings.** Theme, up/down colours, network master switch, weather and holiday-update toggles, a
  reminder permission checklist, all-reminders-as-alarms mode and a nightly diary reminder.
- **Platform.** Foldable two-pane layout, dark mode, Android 10+ (API 29), no Google services required.

### Known limitations

- UI copy is Chinese only. No rate of return (XIRR) yet; no shares × NAV valuation.
- Reminder punctuality depends on the phone's autostart and background permissions; the in-app
  checklist walks through them.

[Unreleased]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.5.1...HEAD
[1.5.1]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.4.9...v1.5.0
[1.4.9]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.4.8...v1.4.9
[1.4.8]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.4.7...v1.4.8
[1.4.7]: https://github.com/konghw-git/OpenAssetBoard/compare/v1.4.6...v1.4.7
[0.9.11]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.9.10...v0.9.11
[0.9.10]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.9.9...v0.9.10
[0.9.9]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.9.8...v0.9.9
[0.8.0]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.7.1...v0.8.0
[0.7.1]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.7.0...v0.7.1
[0.7.0]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/konghw-git/OpenAssetBoard/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/konghw-git/OpenAssetBoard/releases/tag/v0.4.0
