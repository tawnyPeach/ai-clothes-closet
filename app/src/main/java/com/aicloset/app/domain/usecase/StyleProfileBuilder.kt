package com.aicloset.app.domain.usecase

import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.StyleFeedbackEntity

object StyleProfileBuilder {

    fun buildStyleProfileSummary(
        styleNotes: String,
        feedback: List<StyleFeedbackEntity>,
        garmentsById: Map<Long, GarmentEntity>
    ): String {
        val cleanNotes = styleNotes.trim()
        val recentLikes = feedback.filter { it.isPositive }.take(8)
        val recentDislikes = feedback.filter { !it.isPositive }.take(8)

        if (cleanNotes.isBlank() && recentLikes.isEmpty() && recentDislikes.isEmpty()) {
            return ""
        }

        return buildString {
            if (cleanNotes.isNotBlank()) {
                appendLine("User style notes: $cleanNotes")
            }
            if (recentLikes.isNotEmpty()) {
                appendLine("Recently liked outfits:")
                recentLikes.forEach { entry ->
                    val itemsText = entry.itemIds
                        .mapNotNull { garmentsById[it]?.name }
                        .joinToString(", ")
                    if (itemsText.isNotBlank()) {
                        appendLine("- \"${entry.outfitName}\" ($itemsText)")
                    } else {
                        appendLine("- \"${entry.outfitName}\"")
                    }
                }
            }
            if (recentDislikes.isNotEmpty()) {
                appendLine("Recently disliked outfits (avoid repeating these pairings/issues):")
                recentDislikes.forEach { entry ->
                    val itemsText = entry.itemIds
                        .mapNotNull { garmentsById[it]?.name }
                        .joinToString(", ")
                    val reasonPart = entry.reason?.takeIf { it.isNotBlank() }?.let { " — Reason: $it" }.orEmpty()
                    if (itemsText.isNotBlank()) {
                        appendLine("- \"${entry.outfitName}\" ($itemsText)$reasonPart")
                    } else {
                        appendLine("- \"${entry.outfitName}\"$reasonPart")
                    }
                }
            }
        }.trim()
    }
}
