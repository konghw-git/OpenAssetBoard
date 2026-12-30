# 备份与恢复

备份是这个 App 的一级需求：默认没有云同步；登录自建账号后，整份备份也会同步到自己的服务器（见 [`server/README.md`](../server/README.md)）。不登录时，手机丢了或卸载了，数据就只剩这个文件。

相关代码：`data/backup/BackupManager.kt`、`scripts/compare-backups.py`
对应测试：`RestoreTest`、`BackupReplaceTest`、`MigrationTest`

## 文件

- 一个 JSON 文件 `asset-board-backup.json`，默认零配置写入固定目录 `Documents/日盈`（系统不可写时回退至 `Download/日盈`，亦可在设置里改为自选 SAF 目录）。
- **每次备份覆盖同一个文件**，目录里不会越积越多。数据写入后触发 3 秒防抖实时自动备份，切后台时自动落盘，另配每天一次 WorkManager 兜底备份，均与手动备份写同一份文件。
- 恢复前会把当前数据另存为恢复前副本（新的覆盖旧的，只留最近一次），可以回到最近一次恢复之前的状态。

## 格式

```jsonc
{
  "formatVersion": 20,     // 备份格式版本，读取时校验（可读 v1–v19）
  "schemaVersion": 18,     // 数据库 schema 版本
  "exportedAt": 1760000000000,
  "groups": [...],
  "billCategories": [...], // 自定义或调整过的收支分类；未自定义时为空，读作内置默认分类
  "accounts": [...],
  "snapshots": [...],      // 盘点
  "valuations": [...],     // 每个账户每次估值
  "snapshotItems": [...],
  "flows": [...],          // 流水；记账支出（EXPENSE）、收入（INCOME）也在这里，refund:shopping 表示退款冲销购物支出
  "todoLists": [...],
  "todoSections": [...],
  "todos": [...],
  "checklistItems": [...],
  "diaryEntries": [...],
  "diaryDrafts": [...],    // 保存冲突时留下的草稿
  "habitChecks": [...],
  "healthProfile": {...},  // 性别、生日、身高、目标体重；可为 null
  "bodyMeasurements": [...], // 每天至多一条：体重（克）、体脂率（万分之一，可为 null）
  "foodEntries": [...],    // 吃了什么，一天任意条：含 energyUnrecorded 免热量纯名称记录标记、能量（cal = 1/1000 kcal）、营养素（mg）
  "noteTopics": [...],     // 笔记主题，一层
  "notes": [...],          // 笔记，含回收站里的；position 是手动排序的位置，小的在前
  "noteSources": [...],    // 笔记摘自哪里（note_id, kind, ref）：DAY 是某天的日记
  "noteDrafts": [...],     // 笔记保存冲突时留下的草稿
  "netWorthGoal": 100000000, // 目标资产（分）；没设为 null
  "netWorthGoalAt": 0,     // 目标资产的内容戳；null 目标 + 非零戳 = 已清空
  "netWorthGoalChangeId": "",
  "currencyCode": "CNY",   // 展示货币单位（CNY/USD/JPY/EUR/HKD/GBP）；未显式改过可为 null（默认 CNY）
  "currencyAt": 0,         // 展示货币单位的内容戳
  "currencyChangeId": "",
  "countdowns": [...],     // 倒数日（名称、日期、公历/农历每年重复、提前提醒天数、置顶、双戳）
  "habits": [...],         // 自定义的每日打卡（名称、图标、颜色、顺序、起止日）；没改过时为空，读作内置的五项
  "tombstones": [...]      // 物理删除的行：{table, rowKey, deletedAt, changeId}，随同步传播
}
```

### 合并戳与格式 16–20

- 23 张同步表（含 `billCategories`）的每一行都有 `changedAt`（Long）与 `changeId`（String）；`diaryEntries`、`notes`、`todos`、`countdowns` 另有 `stateAt`/`stateId`（天气、置顶、已读、提醒投递这类状态字段）；`healthProfile`、顶层 `netWorthGoal` 与 `currencyCode` 也有各自的内容戳。读 format 1–15 文件时按行内最新时间字段与内容回填 `legacy:` 戳，`tombstones` 为空。字段分类、墓碑矩阵和合并规则见 [`sync-merge-semantics.md`](sync-merge-semantics.md)。
- 格式 17 起允许 `tombstones` 使用 `table=healthProfile`、`rowKey=healthProfile#self` 表达健康档案已删除；较新的档案编辑可重新创建。
- 格式 18（Schema v16）移除周复盘（`weeklyReviews` / `weeklyDrafts`）、`kind="WEEK"` 的笔记来源以及对应的周复盘墓碑。读取 `formatVersion < 18` 的历史备份或旧端同步快照时，`BackupManager.parse` 会在严格解码前仅剥离上述遗留周复盘字段、来源与墓碑（其余笔记正文与 `DAY` 来源完好保留）；`formatVersion >= 18` 仍保持严格解码，拒绝任何未知字段。
- 格式 19（Schema v17）为 `todos` 增加用户编辑时间 `updatedAt`，为 `checklistItems` 增加 `createdAt`、`updatedAt`、`completedAt`（均为可空时间戳，旧版本数据与历史备份迁移后保持 `null`，不编造历史时刻）。
- 格式 20（Schema v18）新增自定义记账收支分类同步表 `billCategories`（及 `refund:<expenseKey>` 退款/报销冲销编码）、`foodEntries.energyUnrecorded` 免热量快记标记（升级时自动将旧版纯名称无标签无营养素的 0 卡记录回填为未记热量）、`countdowns` 的农历每年重复（`lunar`）与提前提醒字段（`remindDaysBefore` / `remindedTarget`），以及跨端同步展示货币代码 `currencyCode`（配 `currencyAt` / `currencyChangeId`）。
- 历史版本演进：v1 仅资产；v2 待办与日记；v3 每日指标；v4 健康档案与身体数据；v5 笔记；v6 笔记手动排序与周复盘；v7 目标资产；v8 自定义打卡；v9 饮食记录；v10 心情与休息日；v11 打卡标准；v12 提前提醒；v13 记账流水；v14 倒数日；v15 账户自选图标；v16 合并戳、`tombstones` 与目标资产戳；v17 `healthProfile` 墓碑；v18 移除周复盘与周复盘草稿；v19 待办与检查项编辑/打勾时间戳；v20 自定义收支分类、免热量饮食标记、农历倒数日提醒与多币种展示单位同步。**新版本能读全部旧版本（v1–v19）**，旧版本直接拒绝更高 `formatVersion` 且不改库。
- 导出的所有表在**一个事务**里读取（Room 的事务与写入串行，读期间没有别的写入落库），保证文件内部一致：不会出现「盘点已写、条目还没写」的半个快照。
- 备份包含回收站和日记草稿——用户删掉的东西在 30 天内还在回收站里，它也应该被备份。

## 与账号同步的关系

登录自建账号后，**同一个 `BackupFile` 也是同步载荷**：客户端整份上传，服务器按 revision 保存（默认保留最近 10 个，可用 `ASSETBOARD_HISTORY` 调大）；两边都改过时客户端下载远端快照、与本地做记录级 LWW 合并，再把结果上传。服务器不解析账本，只校验顶层的 `formatVersion` / `schemaVersion` 并原样保存。协议与部署见 [`server/README.md`](../server/README.md)，合并语义见 [`sync-merge-semantics.md`](sync-merge-semantics.md)。

同步的写回也在同一道 `WriteGate` 内：先落下编辑器文字，再导出、拉取、合并，校验失败或事务失败时本地库不动；合并前另存一份 `asset-board-presync.json`（多档案隔离为 `asset-board-<profileId>-presync.json`）副本。客户端在下载前比对云端快照的 `formatVersion` / `schemaVersion`，比本机新时提示升级且绝不覆盖。

## 原子替换

系统文件提供者不保证 `rename` 可用，也不保证写入不中断。`replaceInFolder` 的顺序是：

1. 先写一份独有的 `*.partial-<随机>.json`（完整的新内容）。
2. 旧文件改名为 `*.previous-<随机>.json`。
3. 把 partial 改名为正式文件名。
4. 成功则删除 previous；任一步失败都尽量把旧文件放回原位。

侧文件名带随机后缀，两次备份不会互相覆盖对方留下的文件；备份之间串行执行，同一时刻只有一个在写。最坏情况下，目录里留下的是一份**旧文件或完整的新侧文件**，不会出现被截断或缺失的备份。上一次失败留下的侧文件，会在下一次备份成功后清理。

## 恢复

恢复/导入/重置是**整库覆盖（replace）**，不是逐行挑拣；覆盖意图会编码成合并可见的变更：文件里的行统一重新打戳（压过云端旧版本），文件里已没有的旧行写墓碑（包括文件自带的墓碑，也重新打戳），目标资产同样打戳。随后正常同步即可把这套意图传播到云端和其他设备。流程：

1. 合上写入闸门，拒绝所有新写入（见 [写入闸门与数据纪元](write-gate.md)）。
2. 把编辑器里未保存的日记和笔记文字直接写进库（版本号对得上写进正文，对不上存成草稿）。
3. 读取并校验备份文件：`formatVersion`、`schemaVersion`、外键与各项不变量（不匹配直接拒绝，库不变）。
4. 导出当前数据为恢复前副本。
5. 在一个事务里清空并重建全部表；任何一步失败整体回滚。
6. 事务提交后纪元 +1，重排提醒，刷新小组件（这一步不可取消：界面已经绑定旧纪元）。
7. 打开闸门。

## 升级前后的一致性检查

`scripts/compare-backups.py` 用来回答一个很实际的问题：升级 App 之后，账本数据有没有被悄悄改动？

```bash
# 升级前
# App 内导出备份，并把 asset-board-backup.json 另存为 before.json（下次备份会覆盖它）
# 升级后（adb install -r）
python3 scripts/compare-backups.py before.json asset-board-backup.json
```

脚本比较两次导出里账本相关表的内容：**必须完全一致**。新增的待办或日记不影响结论，账本部分不允许有任何差异。健康表另列一组比对结果，旧备份里没有健康表时不算失败。这个脚本是发布前的最后一道人工检查。
