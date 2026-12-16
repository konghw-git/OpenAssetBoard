package com.assetboard.domain

import kotlinx.serialization.Serializable

/** Controls how much autonomy the in-app Agent has when executing write tools. */
@Serializable
enum class AssistantAutonomyMode(val key: String, val label: String, val shortLabel: String) {
    /** Read-only consultation: zero write tools exposed. */
    READ_ONLY("read_only", "只读咨询", "只读"),
    /** Default: Tier 1 low-risk reversible writes auto-execute with instant Undo; Tier 2/3 confirm first. */
    SMART("smart", "智能执行", "智能"),
    /** Every write operation generates a preview proposal awaiting explicit confirmation. */
    CONFIRM_ALL("confirm_all", "步步确认", "确认");

    companion object {
        fun fromKey(key: String?): AssistantAutonomyMode =
            entries.firstOrNull { it.key == key } ?: SMART
    }
}

/** Controls how AI reasoning/thinking traces are presented in the chat timeline. */
@Serializable
enum class ThinkingDisplayMode(val key: String, val label: String, val shortLabel: String) {
    /** Full thinking trace and tool steps; auto-expands while thinking before answer text begins. */
    FULL("full", "完整显示", "完整"),
    /** Compact 1-line thinking summary bar; stays collapsed unless explicitly tapped. */
    COMPACT("compact", "精简显示", "精简"),
    /** Hides the thinking/reasoning panel completely from the chat UI. */
    OFF("off", "关闭显示", "关闭");

    companion object {
        fun fromKey(key: String?): ThinkingDisplayMode =
            entries.firstOrNull { it.key == key } ?: FULL
    }
}

/** Risk tier governing auto-execution vs confirmation UI for each Agent tool. */
enum class ToolRiskTier(val key: String) {
    /** Pure read/query/calculation. Always auto-allowed. */
    READ("read"),
    /** Low-risk reversible single/small write. Auto-executed in SMART mode with instant Undo receipt. */
    LOW_WRITE("low"),
    /** Medium-risk content edit, batch mutation, or stocktake. Confirmed with diff/checkbox preview in SMART mode. */
    MEDIUM_WRITE("medium"),
    /** Destructive delete, purge, or account cascade. Always confirmed before execution; still undoable after. */
    DESTRUCTIVE("high"),
}

/** Modular domain toolsets loaded on demand or pre-activated heuristically to keep active tool windows tight. */
enum class AssistantToolset(val key: String, val label: String, val scope: String?) {
    CORE("core", "核心", null),
    ASSETS("assets", "资产与账单", "assets"),
    TODOS("todos", "待办与清单", "todos"),
    LIFE("life", "日记与健康", "diary"),
    NOTES("notes", "笔记与主题", "notes"),
    WEB("web", "联网参考", null);

    companion object {
        fun fromKey(key: String): AssistantToolset? = entries.firstOrNull { it.key == key.lowercase().trim() }
    }
}

/** A real local record consulted or created by one assistant run, never a model-invented link. */
@Serializable
data class AssistantSource(
    val kind: String,
    val id: String,
    val title: String,
    val excerpt: String = "",
)

/** A proposed diary replacement; only the user-facing confirmation may ask the repository to apply it. */
@Serializable
data class DiaryProposal(
    val id: String,
    val date: String,
    val before: String,
    val after: String,
    val entryId: String? = null,
    val expectedRev: Long? = null,
)

/**
 * A structured write action proposal (create/update/delete across all modules).
 * Remains inert until the user explicitly confirms it in the UI.
 */
@Serializable
data class AssistantActionProposal(
    val id: String,
    /** Action kind identifier (e.g. "create_todo", "manage_bill", "delete_todo", "stocktake", etc.). */
    val kind: String,
    val title: String,
    val summary: String,
    val fields: Map<String, String> = emptyMap(),
    /** One of "low", "medium", "high". Controls visual risk emphasis in approval cards. */
    val riskTier: String = "low",
    /** Optional diff preview for content edits (note replace/patch, diary edit, etc.). */
    val diffBefore: String? = null,
    val diffAfter: String? = null,
    /** Number of individual items touched by this proposal (for batch impact badges). */
    val itemCount: Int = 1,
)

/**
 * Immutable receipt persisted in chat history whenever an Agent write executes (either auto-executed
 * in Tier 1 SMART mode or after user confirmation in Tier 2/3), bound to a sync-safe rollback checkpoint.
 */
@Serializable
data class AssistantExecutionReceipt(
    val id: String,
    val checkpointId: String,
    val kind: String,
    val title: String,
    val summary: String,
    val riskTier: String = "low",
    val itemCount: Int = 1,
    val sources: List<AssistantSource> = emptyList(),
    val reverted: Boolean = false,
    /** Source proposal ID when created by confirming a [DiaryProposal] or [AssistantActionProposal]. */
    val proposalId: String? = null,
)

/** Allowlisted native Generative UI card metric (e.g., Net Worth, Delta, Habit Completion). */
@Serializable
data class GenerativeCardMetric(
    val label: String,
    val value: String,
    /** Optional semantic tone: "neutral", "gain", "loss", "accent", "warning". */
    val tone: String = "neutral",
)

/** Allowlisted native Generative UI card row item (e.g., an interactive todo or bill strip). */
@Serializable
data class GenerativeCardItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val trailing: String = "",
    val checked: Boolean = false,
    val important: Boolean = false,
    val kind: String = "",
    val tone: String = "neutral",
)

/**
 * Declarative Generative UI payload emitted deterministically from local tool executions
 * (never arbitrary LLM HTML), rendered via OpenAssetBoard's allowlisted native Compose cards.
 */
@Serializable
data class AssistantGenerativeCard(
    val id: String,
    /** One of: "asset_snapshot", "todo_list", "bill_summary", "life_pulse". */
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val metrics: List<GenerativeCardMetric> = emptyList(),
    val items: List<GenerativeCardItem> = emptyList(),
    val source: AssistantSource? = null,
)

/** An image or receipt attached by the user to a prompt for vision-capable models. */
@Serializable
data class AssistantAttachment(
    val id: String,
    val mimeType: String,
    /** Data URL (`data:image/jpeg;base64,...`) kept locally in-memory or compactly trimmed in history. */
    val dataUrl: String,
    val label: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

/** An explicit `@` context pin selected by the user in the composer. */
@Serializable
data class AssistantContextPin(
    val kind: String,
    val id: String,
    val title: String,
)

/** One observable tool step recorded during an assistant turn, rendered in a compact collapsible trace. */
@Serializable
data class AssistantToolStep(
    val id: String,
    val tool: String,
    val label: String,
    val detail: String = "",
    /** "running", "done", or "error". */
    val status: String = "done",
    val durationMs: Long = 0L,
    val resultSummary: String = "",
)
