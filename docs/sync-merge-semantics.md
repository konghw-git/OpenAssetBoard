# 同步合并语义与不变量

适用范围：Android 多设备记录级 LWW 合并（当前格式 `formatVersion = 20` / `schemaVersion = 18`，实现位于 `data/ChangeStamps.kt`、`data/sync/Merge.kt`、`data/sync/MergeWriter.kt`、`data/sync/CanonicalJson.kt`）。Web 端自 `v1.5.6` 起为只读资产看板，不写入云端也不参与合并。

---

## 0. 核心决策

| 规则 | 定义 |
|---|---|
| 三元组比较器 | `(changedAt, kind, changeId)`，kind 等级 `repair(R:) > tombstone(T:) > row`；全同再比 canonical 内容哈希 |
| `changeId` 前缀 | 普通变更：随机唯一串（不得以 `R:`/`T:` 开头）；修复派生：`R:`；墓碑：`T:`；旧版回填：`legacy:`（按普通行比较） |
| 修复派生戳 | 合并修复改动的行必须重打戳：`changedAt = max(触发修复的各行戳, 原戳)`，`changeId = "R:" + hash(规则名, 输入)`，确保对陈旧副本收敛 |
| 败者归档 | 文本两表（`diaryEntries`、`notes`）进对应草稿表；其余表依赖服务端历史版本与本地合并前副本 |
| 离线 `replace` | 恢复/导入/重置按 `replace` 语义执行：文件行统一重新打戳，旧有而文件缺失的行写墓碑，随后经正常合并传播 |
| 父删子活 | 依赖父行的 `RESTRICT/CASCADE` 子行若内容戳晚于父墓碑，父行以 `R:` 戳复活；否则子行随父删并写墓碑（§3.2-R10） |
| 锚点吸收同刻流水 | `flow.at == valuation.at` 合并后保留双行，余额口径按估值锚定（流水不重复叠加），在 `adjustments` 如实计数（§3.2-R7） |

---

## 1. 行键规范与字段分类

### 1.1 rowKey 规范（全表统一）

- **格式**：`BackupFile` 字段名（表名，camelCase）+ `#` + 主键各分量按声明顺序以 `|` 连接；分量值用规范文本（字符串原样、整数十进制、`null` 写 `~`）；分量内 `|`、`#`、`%` 百分号转义（`%7C`/`%23`/`%25`）。
  - 例：`habitChecks#2026-11-05|meditation`、`snapshotItems#<snapshotUuid>|<accountUuid>`、`healthProfile#self`、`notes#<uuid>`。
- 墓碑、草稿归档、修复派生 `changeId` 引用行时一律使用该 `rowKey`。

### 1.2 字段分类（写路径打戳规则）

内容字段变化推进 `(changedAt, changeId)`；仅以下 4 张表的状态字段独立维护 `(stateAt, stateId)`，不抢占内容版本：

| 表 | 状态字段（只推状态戳） | 说明 |
|---|---|---|
| `diaryEntries` | `weather`, `tempMin`, `tempMax`, `city`, `lat`, `lon`, `weatherAt`, `weatherRev` | 写天气不抢正文；`mood` 属内容字段 |
| `notes` | `reviewedAt`, `pinned` | 查阅/置顶不抢正文 |
| `todos` | `remindedPeriod`, `snoozeAt` | 提醒投递/推迟不抢任务版本 |
| `countdowns` | `pinned`, `remindedTarget` | 置顶与提醒投递标记不抢内容 |

- 其余 19 张同步表无状态戳，整行共用内容戳。软删标记（`deletedAt`/`deleteBatch`/`removedOn`）与隐藏标记（`billCategories.hidden`）属于内容字段；`bodyRev`/`revision`/`stateSeq` 为并发计数器，不参与 LWW 比较。
- 顶层 `netWorthGoal` 伴随 `netWorthGoalAt` + `netWorthGoalChangeId`（清空目标置 `null` 同样保留并推进戳）；顶层展示货币 `currencyCode` 伴随 `currencyAt` + `currencyChangeId`。
- 批量整写操作（`habits` / `billCategories` 更新、分组/清单/分区/主题重排等）写回前先逐行 diff，无变化不推戳。

### 1.3 全表矩阵

Room 共 27 表 = 23 张同步表 + 1 张 `tombstones` 墓碑表 + 3 张设备本地表（`holidays`、`holiday_years`、`app_meta` 除 `net_worth_goal` 与 `currency_code` 相关键外的键）。设备本地表不进快照、不写墓碑、不参与合并。

| # | 备份字段 | rowKey 尾段 | 外键动作 | 自然键 | 旧版回填 `changedAt` 源（取 max） |
|---|---|---|---|---|---|
| 1 | `groups` | `id` | — | 无 | `0` |
| 2 | `billCategories` | `key` | — | `key` | `0`（format 20 新增，空表表示内置默认分类） |
| 3 | `accounts` | `id` | `groupId` RESTRICT | 无 | `createdAt` |
| 4 | `snapshots` | `id` | — | `at` | `at` |
| 5 | `valuations` | `id` | `accountId` RESTRICT；`snapshotId` CASCADE | `(accountId, at)` | `max(at, createdAt)` |
| 6 | `snapshotItems` | `snapshotId\|accountId` | `snapshotId`/`valuationId` CASCADE；`accountId` RESTRICT | 同主键 | 随父 `snapshot.at` |
| 7 | `flows` | `id` | `from`/`to` RESTRICT | 无 | `max(at, createdAt)` |
| 8 | `todoLists` | `id` | — | 无 | `max(archivedAt, createdAt, deletedAt)` |
| 9 | `todoSections` | `id` | `listId` CASCADE | 无 | `deletedAt ?? 0` |
| 10 | `todos` | `id` | `listId`/`sectionId`/`repeatSourceId` SET_NULL | 完成记录 `(repeatSourceId, planDate)` | `max(created, completed, deleted, snooze, repeatEnded)`；`stateAt = snoozeAt ?? 0` |
| 11 | `checklistItems` | `id` | `todoId` CASCADE | 无 | 随父 `todo` 戳 |
| 12 | `diaryEntries` | `id` | — | `date`（仅未删） | `max(created, updated, deleted)`；`stateAt = weatherAt ?? 0` |
| 13 | `diaryDrafts` | `id` | `diaryId` SET_NULL | 无 | `createdAt` |
| 14 | `habitChecks` | `date\|habit` | — | 同主键 | `checkedAt` |
| 15 | `habits` | `key` | — | `key` | `(removedOn ?? addedOn)` 零点 |
| 16 | `healthProfile` | `self` | — | `self`（单行） | `updatedAt` |
| 17 | `bodyMeasurements` | `id` | — | `date` | `max(measuredAt, createdAt, updatedAt)` |
| 18 | `foodEntries` | `id` | — | 无 | `max(eatenAt, createdAt, updatedAt)` |
| 19 | `noteTopics` | `id` | — | `name`（trim + 忽略大小写，仅未删） | `createdAt` |
| 20 | `notes` | `id` | `topicId` SET_NULL | 无 | `max(created, updated, deleted)`；`stateAt = reviewedAt ?? 0` |
| 21 | `noteSources` | `noteId\|kind\|ref` | `noteId` CASCADE | 同主键 | `createdAt` |
| 22 | `noteDrafts` | `id` | `noteId` SET_NULL | 无 | `createdAt` |
| 23 | `countdowns` | `id` | — | 无 | `max(createdAt, updatedAt)` |

默认账户分组使用固定 ID（首次初始化版本 `(0, seed)`），用户编辑与删除优先；旧版随机 ID 生成的整批默认模板若与标准模板重复且无账户（含停用账户）引用，合并时写派生墓碑去重。

---

## 2. 败者归档

### 2.1 文本两表 → 草稿

`diaryEntries`、`notes` 在 LWW 或自然键去重中落败且内容与胜者有任意差异时：

1. 整行归档到对应草稿表（`diaryDrafts`、`noteDrafts`），字段与实体严格一致；
2. 草稿 ID 确定性派生为 `syncLose:<rowKey>:<败者 changeId>`（超 120 字符时取其 SHA-256 前 32 位十六进制）；
3. `reason = "同步合并保留败者版本"`、`createdAt = 败者 changedAt`，草稿行自身带 `(败者 changedAt, "R:" + hash("archive", rowKey, 败者 changeId))` 内容戳；
4. 生成前先与对应草稿墓碑比较，用户已丢弃的草稿不会重生；完全相同的败者直接丢弃。

### 2.2 其余表 → 历史与副本

其余 21 张表的败者不建冲突表，由服务端历史版本（`GET /v1/sync/revisions`）与 Android 合并前本地副本（`asset-board-presync.json`）兜底，并在界面以调整计数告知。

---

## 3. 自然键与跨行不变量修复表

### 3.1 自然键矩阵

| 表 | 自然键 | 仅限未删 | 去重败者处理 |
|---|---|---|---|
| `diaryEntries` | `date` | 是 | 草稿（§2.1） |
| `noteTopics` | `name`（trim + lowercase） | 是 | 笔记重指 + 败者墓碑（R1） |
| `bodyMeasurements` | `date` | 否 | 墓碑 + 历史/副本 |
| `habitChecks` | `(date, habit)` | 否 | 墓碑 + 历史/副本 |
| `habits` | `key` | 否 | 墓碑 + 历史/副本 |
| `billCategories` | `key` | 否 | 墓碑 + 历史/副本 |
| `snapshots` | `at` | 否 | 盘点组原子去重（R8） |
| `valuations` | `(accountId, at)` | 否 | 墓碑 + 历史/副本 |
| `snapshotItems` | `(snapshotId, accountId)` | 否 | 随盘点组 |
| `noteSources` | `(noteId, kind, ref)` | 否 | 墓碑 + 历史/副本 |
| `todos`（完成记录） | `(repeatSourceId, planDate)` | 是 | 完成组原子去重（R9） |
| `healthProfile` | `self` | — | 整行 LWW（format 17 支持 `healthProfile#self` 墓碑） |

### 3.2 跨行不变量修复矩阵（迭代至 fixpoint）

所有修复改动行均按 §0 重打 `R:` 派生戳并记录 `adjustments`：

| # | 触发条件 | 确定性修复 |
|---|---|---|
| R1 | 两个未删 `noteTopics` 同名（trim + lowercase） | 高者留行；败者写 `T:` 墓碑；败者名下笔记 `topicId` 重指胜者 |
| R2 | `countdowns` 超过 1 条 `pinned=true` | 状态戳最高者保留置顶，其余改 `false`（重打 `R:` 状态戳） |
| R3 | 活跃 `habits` > 7（`MAX_ACTIVE`） | 内容戳降序留前 7 项，其余置 `removedOn = max(addedOn, UTC 日期(修复戳))` |
| R4 | `habits` 非空但活跃数为 0 | 复活内容戳最高项（`removedOn = null`）；空列表保持内置五项语义 |
| R5 | `todo.sectionId` 无效或跨清单 | `todo.sectionId = null` |
| R6 | `flow.at <= baselineAt` 或 `valuation.at < baselineAt` | 下移 `baselineAt` 至 `min(baselineAt, min(valuation.at), min(flow.at) - 1ms)`；期初估值同步前移，若撞 `(accountId, at)` 逐 1ms 前移且 `baselineAt` 跟随落点，期初成本不变 |
| R7 | 同账户同刻 `flow` 与 `valuation` 并存 | 不删不改，按估值锚点语义忽略同刻流水，fixpoint 结束后在 `adjustments` 计数一次 |
| R8 | 盘点组（`snapshot` + `snapshotItems` + 归属 `valuations`）部分存活或组内版本不齐 | 同组共享操作戳原子胜败；兼容旧写入路径：组内戳不齐或同戳异容时按完整组 canonical 派生统一 `R8` 戳；败组子行逐行写墓碑；盘点墓碑版本传播给归属明细与估值（沿用的独立估值除外） |
| R9 | 重复待办完成记录自然键冲突 | 败者完成记录及其 `checklistItems` 随组写墓碑；源待办推进字段取胜者组 |
| R10 | 父删子活 | 任一 `RESTRICT/CASCADE` 子行内容戳晚于父墓碑则父行以 `R:` 戳复活，否则子行随父写墓碑（文本子行进草稿）；`SET_NULL` 子行不触发复活而置空引用（若父已因 CASCADE 子行复活，完成记录保留 `repeatSourceId`） |
| R11 | 败者行的附属子行（`checklistItems`、`noteSources` 等） | 随败者组写墓碑 |
| R12 | 兜底残余孤儿 | 可空引用置空（`R:` 戳）；非空引用随删写墓碑 |

### 3.3 validate 分层

- **L1 结构/类型**：`formatVersion` / `schemaVersion` 门槛、字段合法性 → 不通过则拒绝落库。
- **L2 引用/唯一/跨行**：R1–R12 修复后理论上不可达，若仍违例则拒绝落库并报错。
- **L3 设备相关**：依赖本地节假日表的 `Recurrence.validate`、恢复期生日校验等降级处理，避免两端因本地日历不同导致一端过一端不过。

---

## 4. 删除 / 级联 / purge 墓碑矩阵

### 4.1 墓碑结构与规则

```json
{ "table": "<BackupFile 字段名>", "rowKey": "<§1.1 规范串>", "deletedAt": 0, "changeId": "T:<...>" }
```

- 墓碑随快照同步、不物理清理；同一 `rowKey` 保留三元组更高者。
- **主动物理删除**：`deletedAt = now`，`changeId = "T:" + 随机串`。
- **被动删除（去重/级联/purge）**：使用确定性派生墓碑，保留原行版本或原删除时刻（purge 不改用 purge 当刻，避免误压过期间的恢复）。
- 同版本行 vs 墓碑由 §0 比较器判**墓碑胜**。

### 4.2 逐表删除路径矩阵

软删表（`todoLists`、`todoSections`、`todos`、`diaryEntries`、`notes`）打 `deletedAt` 属内容变更、不写墓碑；真正物理删除（含立即 purge 与 30 天到期 `purgeExpired`）在同一事务写墓碑：

| 表 | 物理删除路径 | 级联 / 伴随处理 |
|---|---|---|
| `groups` | `deleteGroup`（有账户禁删） | 主动墓碑 |
| `accounts` | `deleteAccount`（无流水/≤1 估值/无明细守卫） | 账户 + 期初估值各写墓碑 |
| `snapshots` | `deleteSnapshot` | `snapshot` + 级联 `snapshotItems` 与归属 `valuations` 逐行写墓碑（不含沿用独立估值） |
| `valuations` / `snapshotItems` / `flows` | `deleteValuation` / 级联 / `deleteFlow` | 逐行墓碑 |
| `todoLists` / `todoSections` / `todos` | purge 物理删；`uncomplete` 物理删完成记录；`gather`/`dissolve`/`extract` 立即 purge | 级联 `todoSections` / `checklistItems` 逐行墓碑；`SET_NULL` 留存行不写墓碑 |
| `checklistItems` / 两草稿表 / `noteSources` | 手动删除 / 级联 / 丢弃或转正 | 逐行墓碑 |
| `diaryEntries` / `notes` | purge 物理删 | 保留原 `deletedAt` 写墓碑；草稿 `SET_NULL` 留存 |
| `habitChecks` | 取消打卡 / `deleteChecksOf` | 物理删写墓碑（否则取消打卡无法同步） |
| `habits` | 无打卡记录直接硬删；有打卡则设 `removedOn`（软标记走内容戳） | 硬删时连同被删 checks 写墓碑 |
| `billCategories` | 自定义分类硬删写墓碑；内置分类隐藏设 `hidden=true`（内容戳） | 历史流水遇未知分类键兜底显示为「其他」 |
| `healthProfile` | 覆盖保存不写墓碑；显式删除档案写 `healthProfile#self` 墓碑（format 17） | 单行自然键 `self` |
| `bodyMeasurements` / `foodEntries` / `countdowns` / `noteTopics` | 显式删除（同日覆盖体测属同行更新不写墓碑） | 逐行墓碑；删主题时笔记 `topicId` 置空推内容戳 |
| `netWorthGoal` | 清空目标置 `null` 并推进 `netWorthGoalAt/ChangeId` | 不用墓碑（`null` 为合法带戳值） |

### 4.3 墓碑去重确定性

- 自然键去重墓碑：`changeId = "T:" + hash("dedup", rowKey, 败者 changeId)`、`deletedAt = 败者 changedAt`。
- 级联墓碑逐行生成，不写「组墓碑」占位；撤销条、回收站与账户防误删规则不变。

---

## 5. merge / replace / reset 细则

### 5.1 merge（同步默认）

```text
merge(a, b) -> (merged, adjustments[])
  1. 逐表按 rowKey 并集：内容字段取内容戳胜者，4 张状态表状态字段取状态戳胜者；墓碑参与比较（同版本墓碑胜）
  2. 自然键去重（§3.1）→ 确定性墓碑 + 文本两表败者归档（§2.1）
  3. 跨行不变量修复迭代至 fixpoint（§3.2），修复行重打 R: 戳
  4. validate L1/L2（L3 降级提示）
```

落库由 `MergeWriter`（`BackupManager.mergeFromJson`）在 `WriteGate.freeze()` 内完成：先 `flushEditors()`，另存 `asset-board-presync.json`，合并校验通过后单事务覆盖并推进 `epoch`、重排提醒与小组件；结果与远端 canonical 相同时跳过写回。`SyncDecision` 只有 `UP_TO_DATE / UPLOAD / DOWNLOAD / MERGE / REMOTE_TOO_NEW`，409 时自动重新下载-合并-上传（最多 3 轮，且以 `GET /v1/sync` 响应头里的 `X-Revision` 作为 `If-Match`）。

### 5.2 replace（恢复备份 / 导入 / 恢复历史版本）

`prepareReplace` 将整库覆盖编码为可经正常合并传播的意图：

1. 文件内全部行重新打戳：`changedAt = T = max(now, 文件最大戳 + 1, 本地最大戳 + 1)`、`changeId = "R:" + hash("replace", fileHash, rowKey, 内容)`；`netWorthGoal` 同理推戳；文件自带墓碑一并重打戳；
2. 本地旧有而文件缺失的行生成 `T:` 墓碑（`deletedAt = T`）；
3. 恢复前另存本地 `asset-board-prerestore.json`（与合并前副本独立），之后经正常同步传播至云端与其他设备。

### 5.3 reset（清空数据）

等价于 `replace(空文件)`：现存行全部写墓碑，`netWorthGoal` 置 `null` 并推戳，随后经同步传播。

### 5.4 undo / revive / restore 重新打戳

所有写回旧行对象的撤销与回收站恢复路径（待办、账户、倒数日、饮食、笔记、日记）一律视为新变更并重新打戳（`changedAt = now`、新随机 `changeId`、清理软删字段），确保撤销意图能压过远端旧删除。

### 5.5 resetLedgerHistory

`resetLedgerHistory` 走 `replace` 局部变体：历史 `flows` 全量写墓碑，账户与期初估值重打戳，生成新期初估值与「数据初始化」盘点，非账本表保持不动。

---

## 6. 迁移、兼容与校时

### 6.1 Room 迁移 14→15 与旧格式回填

- `MIGRATION_14_15` 为当时的 24 张同步表增加 `changed_at`/`change_id`（4 张状态表加 `state_at`/`state_id`），新增 `tombstones` 表与 `net_worth_goal_at`/`net_worth_goal_change_id` 元数据键；`MIGRATION_15_16` 删除已下线的 `weekly_drafts` / `weekly_reviews` 表，并清理 `note_sources` 中 `kind = 'WEEK'` 及对应墓碑；`MIGRATION_16_17` 增加待办与检查项编辑/打勾时间戳；`MIGRATION_17_18` 新增 `bill_categories` 同步表、`food_entries.energy_unrecorded`、`countdowns` 农历与提前提醒字段及 `currency_code` 同步元数据键；
- `changed_at` 按 §1.3 末列取各时间字段最大值回填，`change_id`/`state_id` 对除戳列外的全部字段做确定性哈希，加 `legacy:` 前缀；
- 解析 format 1–15 旧备份执行同款 `legacy:` 回填，解析 format 1–17 旧备份自动剥离已下线的周复盘字段、来源与墓碑，合并引擎同步忽略遗留周复盘表与墓碑，升级端首次同步自然收敛。

### 6.2 isEmpty 与 goal 元数据

`BackupManager.isEmpty()` 将非空 `tombstones` 与非零 `netWorthGoalAt` 视为非空，避免仅剩删除痕迹的本地库首次登录被远端静默覆盖。

### 6.3 兼容边界与已知限制

- 升级前（< format 16）已发生的硬删除没有墓碑，首并可能复活，再删一次即正常传播；
- 离线期间两端时钟相对顺序依赖设备本地时间，极端偏移可能造成直觉外的胜负，由文本草稿、本地合并前副本与服务端历史版本兜底；
- 旧客户端遇到更高 `formatVersion` 或 `schemaVersion` 返回 `REMOTE_TOO_NEW` 并提示升级，绝不静默覆盖。

### 6.4 校时与同步调度

- `ServerClock` 从每次同步响应的 `Date` 头校准偏移（单日以内有效），`ChangeStamps.stamp()` 保持单调递增（`max(设备墙钟 + offset, lastIssued + 1)`），不影响界面展示时间；
- 同步时机：进应用 800 ms 后首次拉取、回前台（10 秒去重；前台每 30 秒轮询一次）、编辑落库经 `WriteGate.onCommitted` 触发 2.5 秒防抖上传、可配周期（`5 仅前台 / 15 / 30 / 60 分钟 / 关闭`，默认 15 分钟，后台受 WorkManager 15 分钟下限约束）及手动同步。

---

## 7. canonical JSON / contentHash 规范

用于本地变更判定与 `X-Content-Hash` 请求头（非网络传输格式约束）。

### 7.1 规范化序列化规则

1. UTF-8、无 BOM、无空白；
2. 对象键按 UTF-16 码元字典序排序；
3. 字符串仅转义 `"`、`\` 与 U+0000–U+001F 控制字符（小写 `\u00xx`），非 ASCII 与 U+2028/U+2029 原样输出，未配对代理项统一替换为 U+FFFD；
4. 数字：整数十进制无前导零；全库仅 4 个浮点字段（`diaryEntries` 的 `tempMin`/`tempMax`/`lat`/`lon`），整数值浮点（`|v| < 2^53`）按整数输出，其余按 ECMAScript `Number::toString` 最短往返文本输出（禁止 `NaN`/`Infinity`）；
5. `true`/`false`/`null` 原样输出，所有键均输出不省略 `null`；
6. 行数组与 `tombstones` 按 `rowKey`（§1.1）字典序排序；普通数组按元素 canonical 文本排序；
7. 顶层 `exportedAt` 归零为 `0`（键保留）；所有合并戳与 `tombstones` 均参与哈希。

### 7.2 哈希定义

`contentHash = lowercase_hex(SHA-256(canonical_json_utf8_bytes))`（64 位小写十六进制）。

### 7.3 实现与回归样本

- Kotlin 实现位于 `app/src/main/java/com/assetboard/data/sync/CanonicalJson.kt`（`BackupManager.contentHash` 调用此实现；旧的 `canonicalize` 仅保留给 format 16 `legacy:` 戳回填，不可改动）。
- 测试资源 `app/src/test/resources/sync/canonical-cases.json`（规范化与数字边界用例）与 `app/src/test/resources/sync/merge-cases.json`（多场景合并与固定随机种子向量）作为长期回归样本，由 `CanonicalJsonTest`、`MergeTest`、`MergeScenarioTest` 在门禁中校验交换律、幂等性、确定性与性能预算。

### 7.4 与服务端 raw hash 的关系

Android 上传 `PUT /v1/sync` 时携带 canonical `X-Content-Hash`；服务端仅在缺省时对原始请求体做 SHA-256。客户端做相等判定始终以「下载正文后本地重算的 canonical 哈希」为准，不直接信任服务端字符串。

---

## 8. Web 端边界

Web 端（`web/`）自 `v1.5.6` 起为**只读资产看板**：

- 仅调用 `GET /api/sync` 与 `GET /api/sync/meta` 拉取最新快照在页面内存渲染，不提供任何写接口、不计算 canonical 哈希、不执行客户端合并；
- 业务数据零本地持久化（仅 HttpOnly `gain_session` Cookie 保存登录态，`localStorage` 保存主题/隐藏金额/涨跌色三项界面偏好）。
