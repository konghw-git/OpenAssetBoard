# 日盈视觉规范（Android 与 Web）

日盈帮助使用者在一分钟内盘点资产，也承载日常待办与写作。打开资产页，先能读准净资产、看清与上次盘点的变化，再决定是否盘点。进入写作页，正文占据主要空间，编辑工具随任务出现。下文用于设计、实现和评审 Jetpack Compose 界面。

## 第一屏与信息顺序

| 场景 | 先让用户看到 | 后续内容放在哪里 |
| --- | --- | --- |
| 资产总览 | 艺术字「资产」涂鸦顶栏、macOS 清透玻璃完整净资产主卡（含货币单位、总资产/总负债、配置条、可用现金与目标）、紧凑饮食与健康双卡、单行本月账单摘要条 | 下方紧接紧凑单卡分组账户列表（精美渐变图标、纯单行水滴占比与左右对齐金额） |
| 盘点与记账 | 正在改哪个账户、金额及其含义、保存动作 | 可选信息随后提供。完成盘点后交代本次结果和回看入口 |
| 待办 | 当前视图、今天要处理的事项、新建入口 | 清单和视图切换保持可达。紧凑模式优先给事项留空间 |
| AI 助手 | 当前对话、资料范围、提问入口 | 来源直接回原记录；日记修改在全文预览确认后应用，生成中可停止 |
| 日记与笔记 | 日期或标题、正文、保存状态 | 编辑时显示工具，阅读时将提炼、草稿处理和后续行动放在相应内容旁 |

同一屏选一个主要操作，带图标和文字的强调按钮复用 `PrimaryActionButton`。以「盘点」和「记一笔」为例，盘点属于资产主卡，记账可以保留在页头或记账区，用较轻的样式。设置、搜索、展开等辅助操作维持稳定位置。空页提供能直接完成第一步的按钮。只有一次盘点时说明基准已经建立、下一次可比较。

## 色彩与表面

| 用途 | Compose 取值 | 用法 |
| --- | --- | --- |
| 主要操作与选中状态 | `MaterialTheme.colorScheme.primary / onPrimary` | 浅色为深青绿、深色为亮薄荷绿。实心按钮用配对前景，低强调的选项用 `primaryContainer / onPrimaryContainer` 或文字按钮 |
| 页面与正文 | `surface / onSurface`、`onSurfaceVariant` | 正文、余额和字段名用高对比前景。日期、单位和辅助说明降一级 |
| 资产品牌主卡 | `AppTheme.extra.aurora`、`OnAurora` | macOS 清透毛玻璃质感（浅色冷白通透微折射、深色烟熏黑曜晶莹玻璃）配顶部镜面高光与方向斜角描边；卡内「盘点」主操作采用高对比炭墨/浅霜胶囊按钮 |
| 数据与分类 | `AppTheme.extra.gain / loss`、`group(index)`、`chartGrid` | 盈亏跟随用户的涨跌色偏好，分组颜色沿用账户分组。增减配正负号或文字，分类色配名称。持平可用中性前景 |
| 错误与破坏性操作 | `error / onError`、`errorContainer / onErrorContainer` | 说明哪一项有问题、用户如何处理。财务亏损使用数据语义，删除金额记录使用操作语义 |

普通列表沿用 `SectionCard`、`ListRow` 和 `SectionHeader`。严格区分「内容层」与「功能浮层」：内容卡片采用高不透明洁净表面、极细发丝描边（约 0.5–0.75 dp）与轻柔斜角顶光，不堆叠厚重毛玻璃或粗边框，确保浅深两色与两种玻璃偏好下正文和数字始终清晰；真正采用实时模糊与斜角高光边（`frosted`）的仅限于悬浮导航栏、页头操作芯片和撤销胶囊等功能浮层，并在内容滚入悬浮栏下方时叠加柔和的边缘渐隐（Scroll Edge）。深色模式以沉静基底层与清晰抬升层构建层次，而非纯黑配亮灰硬边框。编辑面板用 `GlassSheet` 的大圆角实底、柔和抓手与遮罩。颜色、字体和扩展主题的定义集中维护。[主题源码](../app/src/main/java/com/assetboard/ui/theme/Theme.kt) · [玻璃与层次](../app/src/main/java/com/assetboard/ui/components/Glass.kt) · [卡片与列表](../app/src/main/java/com/assetboard/ui/components/Common.kt) · [页面与面板](../app/src/main/java/com/assetboard/ui/components/GlassPage.kt)

## 排版、尺寸与触达

- 字号和行高用 `sp`，布局、点击范围与圆角用 `dp`。遵循光学字距纪律：大标题与大号数字收紧负字距，正文保持自然字距与舒适行高（长文留足段间距），最小辅助字号不低于 11 sp 且不使用 Light/Thin 字重。层级优先靠字重、字号与灰阶对比建立，不靠粗框线或装饰性彩色竖条。
- 金额复用 `MoneyText` 和 `NumberStyle` 的等宽数字，同列金额右对齐。长账户名可以换行或在可进入详情的摘要中省略，金额的负号、小数位和单位应当完整。窄屏优先把金额移到下一行。金额隐藏时，同步处理变化额、图例、无障碍描述和能推算金额的图形。[金额显示](../app/src/main/java/com/assetboard/ui/components/Common.kt)
- 间距用 `AppTheme.spacing`。图标与标签的细小间隔用 `xs`（4 dp），行内元素用 `sm`（8 dp），相关区块用 `md`（12 dp），手机页边距优先 `lg`（16 dp），较宽松的卡片内距用 `xl`（20 dp）。列表项内部使用 0.5 dp 低对比发丝分割线（`RowDivider`），按前导图标宽度缩进对齐文字。基础卡片用 `AppTheme.elevation.card`（0 dp，仅带极克制环境微影），浮动层可用 `floating`（14 dp）。字段使用主题的小圆角。
- 独立操作至少提供 48 × 48 dp 的触达区域。页头可把 20 dp 图标置于 36 dp 可视玻璃圆面中，分段控件可视滑槽保持精致紧凑（约 34–36 dp），均由不小于 48 dp 的外层接收点击。纯图标按钮提供动作名称，文字旁的装饰图标设空描述。手势操作提供可点的等价入口。正文与实际背景的对比度目标为 4.5∶1，表达操作的图标与背景目标为 3∶1。[页头组件](../app/src/main/java/com/assetboard/ui/components/Chrome.kt) · [Android 无障碍设计](https://developer.android.com/design/ui/mobile/guides/foundations/accessibility)
- 根据组件可用宽度和系统字号判断何时换行。资产页、待办页在可用宽度达到 600 dp 时已有双栏布局。新增双栏应保持手机端相同的任务顺序。测试窄屏、折叠屏、大字号与键盘弹出后的可用高度，确保主操作和取消入口都能触达。

## 输入、反馈与动效

日记首页优先给正文留空间。「每日指标」首层显示完成数和应做数，整行可展开。明细沿同一列对齐名称与完成、未完成、休息状态，大字号下允许名称换行。选项、按钮和只读记录用不同的视觉处理，仅给可以操作的元素提供按压反馈。

五个主页的页头按标题、副标题与操作的实际宽度排版，并统一建立在 `AmbientPage` 氛围画布之上（包括 AI 助手页）。副标题被挤压时移到下一行，标题与操作也放不下时，操作独占一行。日记摘要的网格在窄屏大字号下转为列表，日期导航可以换行。测试同时检查真实渲染的文字和触控动作。

表单字段复用 `FieldShape` 与 `glassFieldColors()`，保留聚焦、禁用和错误态。按钮写具体动作，如「保存盘点」「创建待办」，主强调按钮采用全圆角胶囊样式。金额字段随账户说明余额、市值或欠款，日期显示明确的生效日。校验失败时保留输入并标出原因，保存中防止连续提交，成功后显示真实的落库结果。日记和笔记沿用自动保存。保存冲突时提供读草稿、复制或恢复的入口。可撤销的删除给出撤销动作，永久丢弃草稿前确认。

动效以「即时响应、物理弹簧、可随时打断、空间路径对称」为原则：按下瞬间给出缩放反馈；普通界面切换与控件回弹使用临界阻尼弹簧（无多余过冲），仅在带手势动量的拖拽/拨动释放时引入轻微弹性与速度投影；页面进入与返回保持对称路径。沿用 `Motion.SHORT`（150 ms）、`MEDIUM`（240 ms）、`LONG`（340 ms）及对应弹簧预设。普通列表复用稳定键，避免键盘输入、页面重组或滚回原位触发整屏重播。关闭系统动画后，自动跳过非必要位移与扫光，选择、保存、撤销和焦点移动仍应完整可用。[动效定义](../app/src/main/java/com/assetboard/ui/components/Motion.kt)

## Web 端视觉同源

网页端（`web/`，定位为只读资产看板）与 Android 端保持同一视觉家族：采用系统原生字体栈与光学字距、清透浅矿物底与深色抬升表面、品牌深青绿与暖色 Aurora 净资产主卡、发丝分割线与双层柔影；液态玻璃仅用于滚动粘性顶栏、操作芯片、登录卡、只读详情弹窗与悬浮提示，且零内联样式以兼容严格 `style-src 'self'` CSP，并提供 `@supports not (backdrop-filter)`、`prefers-reduced-transparency`、`prefers-reduced-motion` 和 `prefers-contrast` 完整兜底。

## 界面改动如何验收

1. 先运行 `scripts/dev-test.sh --compile`，再跑相关 Compose 行为、布局与对比度测试。例如 `scripts/dev-test.sh OverviewPresentationTest` 覆盖 320 dp 宽、1.3 倍字号下的大额数字排版、对比度与隐藏金额；输入、焦点、撤销、双击保存与横屏建账（`WelcomeLandscapeTest`）均通过语义、坐标或数据断言验证。
2. 通过 `./gradlew installDebug` 或 WSL Android Studio `Run` + Live Edit 在本地 `Gain_Pixel_API36` 模拟器实时验收，重点检查首屏信息顺序、长中文/极值/空数据、浅深主题、动效手感、浮层是否遮住内容，以及打开键盘后主操作是否可达。
3. 需要核对核心页像素基线时，按需运行 `scripts/dev-test.sh --shots` 检查 `app/build/outputs/roborazzi/*_actual.png` / `*_compare.png`，确认有意改动后再用 `scripts/dev-test.sh --accept` 接纳。最后运行 `scripts/dev-test.sh --all` 通过自动化交付门禁。[窄屏与呈现测试](../app/src/test/java/com/assetboard/ui/OverviewPresentationTest.kt) · [项目验证流程](../.github/CONTRIBUTING.md)

## 设计方法参考

日盈综合吸收了 Impeccable、VoltAgent `awesome-design-md` 以及开源 Apple Design Skills（跨平台 Apple HIG 审查、Liquid Glass 两层材质规范、WWDC 流体物理弹簧交互与 Material Design 3 融合规则），所有原则均落到本项目的 Android Compose / Web 源码与截图验证中。[Impeccable](https://github.com/pbakaus/impeccable) · [VoltAgent awesome-design-md](https://github.com/VoltAgent/awesome-design-md) · [dickwu/apple-design-skill](https://github.com/dickwu/apple-design-skill) · [emilkowalski/skills](https://github.com/emilkowalski/skills) · [xenitV1/liquid-glass-skill](https://github.com/xenitV1/liquid-glass-skill)
