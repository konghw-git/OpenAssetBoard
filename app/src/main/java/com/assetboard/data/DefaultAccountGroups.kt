package com.assetboard.data

import com.assetboard.data.sync.derivedId

internal object DefaultAccountGroups {
    // A fresh installation must lose to any edit or deletion already made on another device.
    // The web client uses these same IDs and initial version.
    val templates = listOf(
        AccountGroup("default-cash", "现金账户", colorIndex = 0, sortOrder = 0, changeId = "seed"),
        AccountGroup("default-savings", "储蓄账户", colorIndex = 1, sortOrder = 1, changeId = "seed"),
        AccountGroup("default-virtual", "虚拟账户", colorIndex = 2, sortOrder = 2, changeId = "seed"),
        AccountGroup("default-debt", "负债账户", isLiability = true, colorIndex = 3, sortOrder = 3, changeId = "seed"),
        AccountGroup("default-investment", "投资账户", colorIndex = 4, sortOrder = 4, changeId = "seed"),
    )

    /** Old clients seeded five random IDs in one operation. Names alone do not identify a seed. */
    fun redundant(groups: List<AccountGroup>, used: Set<String>): List<AccountGroup> {
        if (groups.size <= templates.size) return emptyList()
        val slots = templates.map { template ->
            groups.filter { it.sortOrder == template.sortOrder && it.colorIndex == template.colorIndex &&
                it.name == template.name && it.isLiability == template.isLiability }
        }
        if (slots.none { it.size > 1 }) return emptyList()

        // Pre-stamp backups have a per-row content hash. A full-file restore, conversely,
        // can give both sets the same stamp. In either case require the full template layout.
        fun batch(g: AccountGroup) = if (g.changedAt == 0L && g.changeId.startsWith("legacy:")) {
            ChangeStamp(0, "legacy:")
        } else ChangeStamp(g.changedAt, g.changeId)
        val seedBatches = slots.flatten().groupBy(::batch).filterValues { rows ->
            val counts = rows.groupingBy { it.sortOrder }.eachCount().values
            counts.size == templates.size && counts.distinct().size == 1
        }.keys
        return slots.filter { it.size > 1 }.flatMap { copies ->
            // Never remove a referenced group, including one used only by disabled accounts.
            // Devices must agree on the keeper when all copies of a slot are empty.
            copies.filter { it.id !in used && batch(it) in seedBatches }
                .sortedWith(compareBy<AccountGroup> { it.id == templates[it.sortOrder].id }
                    .thenByDescending { it.changedAt }.thenByDescending { it.changeId }.thenByDescending { it.id })
                .take(copies.size - 1)
        }
    }

    fun tombstone(group: AccountGroup): Tombstone {
        val key = RowKey.of("groups", group.id)
        return Tombstone("groups", key, group.changedAt, derivedId("T:", listOf("default-group", key, group.changedAt.toString(), group.changeId)))
    }
}
