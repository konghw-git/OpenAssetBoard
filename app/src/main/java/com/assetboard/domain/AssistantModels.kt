package com.assetboard.domain

import kotlinx.serialization.Serializable

/** A real local record consulted by one assistant run, never a model-invented link. */
@Serializable
data class AssistantSource(
    val kind: String,
    val id: String,
    val title: String,
    val excerpt: String = "",
)

/** A proposed replacement; only the user-facing confirmation may ask the repository to apply it. */
@Serializable
data class DiaryProposal(
    val id: String,
    val date: String,
    val before: String,
    val after: String,
    val entryId: String? = null,
    val expectedRev: Long? = null,
)
