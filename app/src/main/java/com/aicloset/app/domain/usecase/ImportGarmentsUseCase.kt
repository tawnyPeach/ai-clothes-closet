package com.aicloset.app.domain.usecase

import android.net.Uri
import com.aicloset.app.data.ai.GeminiStylistService
import com.aicloset.app.data.ai.MissingApiKeyException
import com.aicloset.app.data.local.GarmentDao
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.SettingsDataStore
import com.aicloset.app.domain.model.BatchImportProgress
import com.aicloset.app.domain.model.BatchImportResult
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class ImportGarmentsUseCase(
    private val garmentDao: GarmentDao,
    private val settingsDataStore: SettingsDataStore,
    private val imageProcessor: GarmentImageProcessor,
    private val geminiStylistService: GeminiStylistService,
    private val interItemDelayMs: Long = GeminiStylistService.BATCH_IMPORT_DELAY_MS
) {
    suspend operator fun invoke(
        uris: List<Uri>,
        onItemProcessed: ((index: Int, succeeded: Boolean) -> Unit)? = null,
        onProgress: (BatchImportProgress) -> Unit
    ): BatchImportResult {
        if (uris.isEmpty()) {
            return BatchImportResult(importedCount = 0, failedCount = 0)
        }

        val settings = settingsDataStore.getCurrentSettings()
        if (settings.geminiApiKey.isBlank()) {
            throw MissingApiKeyException()
        }

        var completedCount = 0
        var failedCount = 0
        var lastError: String? = null
        val total = uris.size

        for ((index, uri) in uris.withIndex()) {
            val displayIndex = index + 1

            if (index > 0 && interItemDelayMs > 0L) {
                onProgress(
                    BatchImportProgress(
                        currentIndex = displayIndex,
                        totalCount = total,
                        stageMessage = "Pausing ${interItemDelayMs / 1000}s for rate limit before item $displayIndex of $total…",
                        completedCount = completedCount,
                        failedCount = failedCount,
                        isRunning = true
                    )
                )
                delay(interItemDelayMs)
            }

            var processedCutoutPath: String? = null
            var processedOriginalPath: String? = null

            try {
                onProgress(
                    BatchImportProgress(
                        currentIndex = displayIndex,
                        totalCount = total,
                        stageMessage = "Cutting out item $displayIndex of $total on-device…",
                        completedCount = completedCount,
                        failedCount = failedCount,
                        isRunning = true
                    )
                )
                val processed = imageProcessor.processGarmentUri(uri = uri)
                processedCutoutPath = processed.cutoutPath
                processedOriginalPath = processed.originalPath

                onProgress(
                    BatchImportProgress(
                        currentIndex = displayIndex,
                        totalCount = total,
                        stageMessage = "Tagging item $displayIndex of $total with Gemini…",
                        completedCount = completedCount,
                        failedCount = failedCount,
                        isRunning = true
                    )
                )

                val tags = geminiStylistService.analyzeGarmentImage(
                    apiKey = settings.geminiApiKey,
                    model = settings.selectedModel,
                    imageBytes = processed.taggingPayload.cutoutOnGreyJpegBytes,
                    mimeType = "image/jpeg",
                    referenceImageBytes = processed.taggingPayload.originalJpegBytes,
                    referenceMimeType = "image/jpeg",
                    colorTelemetryHint = processed.taggingPayload.colorTelemetry?.formatForPrompt(),
                    onRetry = { attempt, waitMs ->
                        onProgress(
                            BatchImportProgress(
                                currentIndex = displayIndex,
                                totalCount = total,
                                stageMessage = "Rate limit hit (429). Retry #$attempt in ${waitMs / 1000}s…",
                                completedCount = completedCount,
                                failedCount = failedCount,
                                isRunning = true
                            )
                        )
                    }
                )

                val entity = GarmentEntity(
                    imagePath = processed.cutoutPath,
                    originalImagePath = processed.originalPath,
                    name = tags.name,
                    category = tags.category,
                    subcategory = tags.subcategory,
                    primaryColor = tags.primaryColor,
                    secondaryColor = tags.secondaryColor,
                    material = tags.material,
                    formality = tags.formality,
                    seasons = tags.seasons,
                    fit = tags.fit,
                    status = GarmentStatus.CLEAN.name,
                    wearCount = 0,
                    totalWearCount = 0,
                    maxWearsBeforeWash = GarmentCategory.defaultMaxWears(tags.category),
                    lastWornAt = null,
                    createdAt = System.currentTimeMillis()
                )
                garmentDao.insert(entity)
                completedCount++
                onItemProcessed?.invoke(index, true)
            } catch (ce: CancellationException) {
                if (processedCutoutPath != null || processedOriginalPath != null) {
                    imageProcessor.deleteGarmentFiles(
                        processedCutoutPath.orEmpty(),
                        processedOriginalPath.orEmpty()
                    )
                }
                throw ce
            } catch (error: Throwable) {
                if (processedCutoutPath != null || processedOriginalPath != null) {
                    imageProcessor.deleteGarmentFiles(
                        processedCutoutPath.orEmpty(),
                        processedOriginalPath.orEmpty()
                    )
                }
                failedCount++
                lastError = error.message ?: "Failed to import item $displayIndex."
                if (GeminiStylistService.isAuthError(error)) {
                    break
                } else {
                    onItemProcessed?.invoke(index, false)
                }
            }
        }

        onProgress(BatchImportProgress(isRunning = false))
        return BatchImportResult(
            importedCount = completedCount,
            failedCount = failedCount,
            lastErrorMessage = lastError
        )
    }
}
