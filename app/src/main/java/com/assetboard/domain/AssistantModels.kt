package com.assetboard.domain

import kotlinx.serialization.Serializable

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
 * A structured write action proposal (create/complete todo, record bill, create/append note).
 * Remains inert until the user explicitly confirms it in the UI.
 */
@Serializable
data class AssistantActionProposal(
    val id: String,
    /** One of: "create_todo", "complete_todo", "record_bill", "create_note", "append_note". */
    val kind: String,
    val title: String,
    val summary: String,
    val fields: Map<String, String> = emptyMap(),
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
)
