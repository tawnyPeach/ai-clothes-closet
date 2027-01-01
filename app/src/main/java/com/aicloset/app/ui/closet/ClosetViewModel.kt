package com.aicloset.app.ui.closet

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.effectiveTotalWearCount
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.data.worker.BatchImportWorker
import com.aicloset.app.domain.model.BatchImportProgress
import com.aicloset.app.domain.model.BrushStroke
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.ClosetSortOption
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.usecase.ClosetAnalyticsCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class ClosetUiState(
    val allGarments: List<GarmentEntity> = emptyList(),
    val filteredGarments: List<GarmentEntity> = emptyList(),
    val selectedSection: ClosetSection = ClosetSection.ACTIVE,
    val activeCount: Int = 0,
    val seasonalCount: Int = 0,
    val wishlistCount: Int = 0,
    val searchQuery: String = "",
    val sortOption: ClosetSortOption = ClosetSortOption.NEWEST,
    val selectedCategory: GarmentCategory? = null,
    val selectedSeason: GarmentSeason? = null,
    val selectedStatus: GarmentStatus? = null,
    val laundryCount: Int = 0,
    val currencySymbol: String = "MAD",
    val rediscoveryCandidate: GarmentEntity? = null,
    val hasApiKey: Boolean = false,
    val isRetagging: Boolean = false,
    val isSavingBrush: Boolean = false,
    val isSavingManual: Boolean = false,
    val isReplacingPhoto: Boolean = false,
    val bulkRetagStatus: String? = null,
    val selectedGarmentIds: Set<Long> = emptySet(),
    val importProgress: BatchImportProgress = BatchImportProgress(),
    val snackbarMessage: String? = null
) {
    val hasActiveFilters: Boolean
        get() = selectedCategory != null ||
            selectedSeason != null ||
            selectedStatus != null ||
            searchQuery.isNotBlank()

    val isSelectionMode: Boolean
        get() = selectedGarmentIds.isNotEmpty()
}

private data class ClosetFilterState(
    val section: ClosetSection = ClosetSection.ACTIVE,
    val searchQuery: String = "",
    val sortOption: ClosetSortOption = ClosetSortOption.NEWEST,
    val category: GarmentCategory? = null,
    val season: GarmentSeason? = null,
    val status: GarmentStatus? = null
)

internal data class ImportWorkSnapshot(
    val id: UUID,
    val state: WorkInfo.State
)

internal object ImportWorkStateResolver {
    fun selectActiveWork(infos: List<ImportWorkSnapshot>): ImportWorkSnapshot? =
        infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
            ?: infos.firstOrNull { it.state == WorkInfo.State.ENQUEUED }
            ?: infos.firstOrNull { it.state == WorkInfo.State.BLOCKED }

    fun selectLatestFinishedWork(
        infos: List<ImportWorkSnapshot>,
        expectedWorkId: UUID?,
        lastHandledId: UUID?
    ): ImportWorkSnapshot? {
        val candidate = if (expectedWorkId != null) {
            infos.firstOrNull { it.id == expectedWorkId && it.state.isFinished }
        } else {
            infos.lastOrNull { it.state.isFinished }
        }
        return candidate?.takeIf { it.id != lastHandledId }
    }
}

private data class ClosetBusyState(
    val isRetagging: Boolean = false,
    val isSavingBrush: Boolean = false,
    val isSavingManual: Boolean = false,
    val isReplacingPhoto: Boolean = false,
    val isStagingImport: Boolean = false,
    val bulkRetagStatus: String? = null,
    val selectedGarmentIds: Set<Long> = emptySet(),
    val importProgress: BatchImportProgress = BatchImportProgress(),
    val snackbarMessage: String? = null
)

class ClosetViewModel(
    private val appContext: Context,
    private val repository: ClosetRepository,
    private val imageProcessor: GarmentImageProcessor
) : ViewModel() {

    private val filters = MutableStateFlow(ClosetFilterState())
    private val busyState = MutableStateFlow(ClosetBusyState())
    private var pendingCameraUri: Uri? = null
    private var pendingCameraFile: File? = null
    private var expectedImportWorkId: UUID? = null
    private var lastHandledFinishedWorkId: UUID? = null

    init {
        observeBackgroundImports()
    }

    val uiState: StateFlow<ClosetUiState> = combine(
        repository.garmentsFlow,
        repository.settingsFlow,
        filters,
        busyState
    ) { garments, settings, filterState, busy ->
        val sectionCounts = ClosetSection.entries.associateWith { sec ->
            garments.count { ClosetSection.fromStringOrDefault(it.closetSection) == sec }
        }
        val query = filterState.searchQuery.trim().lowercase()

        val filteredUnsorted = garments.filter { item ->
            val matchesSection = ClosetSection.fromStringOrDefault(item.closetSection) == filterState.section
            val matchesCategory = filterState.category == null ||
                item.category.equals(filterState.category.name, ignoreCase = true)
            val matchesSeason = filterState.season == null ||
                item.seasons.any { it.equals(filterState.season.name, ignoreCase = true) }
            val matchesStatus = filterState.status == null ||
                item.status.equals(filterState.status.name, ignoreCase = true)
            val matchesQuery = query.isEmpty() ||
                item.name.lowercase().contains(query) ||
                item.primaryColor.lowercase().contains(query) ||
                item.secondaryColor.orEmpty().lowercase().contains(query) ||
                item.subcategory.lowercase().contains(query) ||
                item.material.lowercase().contains(query) ||
                item.brand.orEmpty().lowercase().contains(query) ||
                item.capsuleTag.orEmpty().lowercase().contains(query)

            matchesSection && matchesCategory && matchesSeason && matchesStatus && matchesQuery
        }

        val sorted = when (filterState.sortOption) {
            ClosetSortOption.NEWEST -> filteredUnsorted.sortedByDescending { it.createdAt }
            ClosetSortOption.MOST_WORN -> filteredUnsorted.sortedByDescending { it.effectiveTotalWearCount() }
            ClosetSortOption.LEAST_WORN -> filteredUnsorted.sortedBy { it.effectiveTotalWearCount() }
            ClosetSortOption.NAME_AZ -> filteredUnsorted.sortedBy { it.name.lowercase() }
        }

        val analytics = ClosetAnalyticsCalculator.calculate(garments)
        val validSelection = busy.selectedGarmentIds.filter { id ->
            garments.any { it.id == id }
        }.toSet()

        ClosetUiState(
            allGarments = garments,
            filteredGarments = sorted,
            selectedSection = filterState.section,
            activeCount = sectionCounts[ClosetSection.ACTIVE] ?: 0,
            seasonalCount = sectionCounts[ClosetSection.SEASONAL_STORAGE] ?: 0,
            wishlistCount = sectionCounts[ClosetSection.WISHLIST] ?: 0,
            searchQuery = filterState.searchQuery,
            sortOption = filterState.sortOption,
            selectedCategory = filterState.category,
            selectedSeason = filterState.season,
            selectedStatus = filterState.status,
            laundryCount = garments.count {
                ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.ACTIVE &&
                    it.status == GarmentStatus.IN_LAUNDRY.name
            },
            currencySymbol = settings.currencySymbol,
            rediscoveryCandidate = analytics.rediscoveryItems.firstOrNull(),
            hasApiKey = settings.geminiApiKey.isNotBlank(),
            isRetagging = busy.isRetagging,
            isSavingBrush = busy.isSavingBrush,
            isSavingManual = busy.isSavingManual,
            isReplacingPhoto = busy.isReplacingPhoto,
            bulkRetagStatus = busy.bulkRetagStatus,
            selectedGarmentIds = validSelection,
            importProgress = busy.importProgress,
            snackbarMessage = busy.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ClosetUiState()
    )

    private fun observeBackgroundImports() {
        viewModelScope.launch {
            WorkManager.getInstance(appContext)
                .getWorkInfosForUniqueWorkFlow(BatchImportWorker.UNIQUE_WORK_NAME)
                .collect { infos ->
                    val snapshots = infos.map { ImportWorkSnapshot(it.id, it.state) }
                    val activeSnapshot = ImportWorkStateResolver.selectActiveWork(snapshots)
                    val active = activeSnapshot?.let { snap -> infos.firstOrNull { it.id == snap.id } }

                    if (active != null) {
                        val p = active.progress
                        val current = p.getInt(BatchImportWorker.KEY_CURRENT_INDEX, 1)
                        val total = p.getInt(BatchImportWorker.KEY_TOTAL_COUNT, 0)
                        val stage = p.getString(BatchImportWorker.KEY_STAGE_MESSAGE)
                            ?: when (active.state) {
                                WorkInfo.State.ENQUEUED -> "Queued background import…"
                                WorkInfo.State.BLOCKED -> "Queued behind current import…"
                                else -> "Processing items in background…"
                            }
                        val done = p.getInt(BatchImportWorker.KEY_COMPLETED, 0)
                        val failed = p.getInt(BatchImportWorker.KEY_FAILED, 0)
                        busyState.value = busyState.value.copy(
                            importProgress = BatchImportProgress(
                                currentIndex = current,
                                totalCount = total,
                                stageMessage = stage,
                                completedCount = done,
                                failedCount = failed,
                                isRunning = true
                            )
                        )
                    } else if (busyState.value.isStagingImport) {
                        // Keep staging progress banner visible until the newly staged WorkRequest is enqueued.
                        return@collect
                    } else {
                        val finishedSnapshot = ImportWorkStateResolver.selectLatestFinishedWork(
                            infos = snapshots,
                            expectedWorkId = expectedImportWorkId,
                            lastHandledId = lastHandledFinishedWorkId
                        )
                        val finished = finishedSnapshot?.let { snap -> infos.firstOrNull { it.id == snap.id } }
                        val prevRunning = busyState.value.importProgress.isRunning
                        var message = busyState.value.snackbarMessage
                        if (finished != null && (prevRunning || finished.id == expectedImportWorkId)) {
                            lastHandledFinishedWorkId = finished.id
                            if (finished.id == expectedImportWorkId) {
                                expectedImportWorkId = null
                            }
                            message = when (finished.state) {
                                WorkInfo.State.SUCCEEDED -> {
                                    val imported = finished.outputData.getInt(BatchImportWorker.KEY_IMPORTED, 0)
                                    val failed = finished.outputData.getInt(BatchImportWorker.KEY_FAILED, 0)
                                    val err = finished.outputData.getString(BatchImportWorker.KEY_LAST_ERROR).orEmpty()
                                    when {
                                        imported > 0 && failed == 0 ->
                                            "Added $imported garment${if (imported == 1) "" else "s"} to your closet."
                                        imported > 0 && failed > 0 ->
                                            "Added $imported, failed $failed: $err"
                                        failed > 0 ->
                                            "Import failed: $err"
                                        else -> "Import complete."
                                    }
                                }
                                WorkInfo.State.CANCELLED -> "Background import cancelled."
                                WorkInfo.State.FAILED ->
                                    finished.outputData.getString(BatchImportWorker.KEY_LAST_ERROR)
                                        ?: "Background import failed."
                                else -> message
                            }
                        }
                        busyState.value = busyState.value.copy(
                            importProgress = BatchImportProgress(isRunning = false),
                            snackbarMessage = message
                        )
                    }
                }
        }
    }

    fun prepareCameraCapture(): Uri {
        pendingCameraFile?.delete()
        val (uri, file) = imageProcessor.createTempCameraCaptureUri()
        pendingCameraUri = uri
        pendingCameraFile = file
        return uri
    }

    fun prepareEphemeralCameraUri(): Uri {
        val (uri, _) = imageProcessor.createTempCameraCaptureUri()
        return uri
    }

    fun onCameraCaptureResult(success: Boolean) {
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && capturedUri != null) {
            importImages(listOf(capturedUri))
        } else {
            capturedFile?.delete()
        }
    }

    fun selectSection(section: ClosetSection) {
        filters.value = filters.value.copy(section = section)
        busyState.value = busyState.value.copy(selectedGarmentIds = emptySet())
    }

    fun onSearchQueryChanged(query: String) {
        filters.value = filters.value.copy(searchQuery = query)
    }

    fun selectSortOption(option: ClosetSortOption) {
        filters.value = filters.value.copy(sortOption = option)
    }

    fun toggleCategoryFilter(category: GarmentCategory) {
        filters.value = filters.value.copy(
            category = if (filters.value.category == category) null else category
        )
    }

    fun toggleSeasonFilter(season: GarmentSeason) {
        filters.value = filters.value.copy(
            season = if (filters.value.season == season) null else season
        )
    }

    fun toggleStatusFilter(status: GarmentStatus) {
        filters.value = filters.value.copy(
            status = if (filters.value.status == status) null else status
        )
    }

    fun clearFilters() {
        filters.value = filters.value.copy(
            searchQuery = "",
            category = null,
            season = null,
            status = null
        )
    }

    // Multi-select bulk actions
    fun toggleSelection(garmentId: Long) {
        val current = busyState.value.selectedGarmentIds
        val updated = if (garmentId in current) current - garmentId else current + garmentId
        busyState.value = busyState.value.copy(selectedGarmentIds = updated)
    }

    fun selectAllVisible() {
        val visibleIds = uiState.value.filteredGarments.map { it.id }.toSet()
        busyState.value = busyState.value.copy(selectedGarmentIds = visibleIds)
    }

    fun clearSelection() {
        busyState.value = busyState.value.copy(selectedGarmentIds = emptySet())
    }

    fun bulkMoveToSection(section: ClosetSection) {
        val ids = busyState.value.selectedGarmentIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = repository.bulkMoveSection(ids, section)
            busyState.value = busyState.value.copy(
                selectedGarmentIds = emptySet(),
                snackbarMessage = "Moved $count item${if (count == 1) "" else "s"} to ${section.displayName}."
            )
        }
    }

    fun bulkSetStatus(status: GarmentStatus) {
        val ids = busyState.value.selectedGarmentIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val count = repository.bulkUpdateStatus(ids, status)
            busyState.value = busyState.value.copy(
                selectedGarmentIds = emptySet(),
                snackbarMessage = "Marked $count item${if (count == 1) "" else "s"} as ${status.displayName}."
            )
        }
    }

    fun bulkDeleteSelected() {
        val ids = busyState.value.selectedGarmentIds
        if (ids.isEmpty()) return
        val targets = uiState.value.allGarments.filter { it.id in ids }
        viewModelScope.launch {
            val count = repository.bulkDeleteGarments(targets)
            busyState.value = busyState.value.copy(
                selectedGarmentIds = emptySet(),
                snackbarMessage = "Deleted $count garment${if (count == 1) "" else "s"}."
            )
        }
    }

    fun bulkRetagSelected() {
        val ids = busyState.value.selectedGarmentIds
        if (ids.isEmpty() || busyState.value.bulkRetagStatus != null) return
        val targets = uiState.value.allGarments.filter { it.id in ids }
        viewModelScope.launch {
            try {
                val settings = repository.getCurrentSettings()
                if (settings.geminiApiKey.isBlank()) {
                    busyState.value = busyState.value.copy(
                        snackbarMessage = "Add your Gemini API key in Settings to bulk re-tag colors."
                    )
                    return@launch
                }
                busyState.value = busyState.value.copy(
                    selectedGarmentIds = emptySet(),
                    bulkRetagStatus = "Preparing true-color re-tag for ${targets.size} item${if (targets.size == 1) "" else "s"}…"
                )
                val (succeeded, lastError) = repository.bulkRetagGarments(targets) { _, _, stageMessage ->
                    busyState.value = busyState.value.copy(bulkRetagStatus = stageMessage)
                }
                val summary = when {
                    succeeded > 0 && lastError == null ->
                        "Re-tagged $succeeded item${if (succeeded == 1) "" else "s"} with true colors."
                    succeeded > 0 ->
                        "Re-tagged $succeeded item${if (succeeded == 1) "" else "s"}. Error: $lastError"
                    else -> lastError ?: "Could not re-tag selected items."
                }
                busyState.value = busyState.value.copy(
                    bulkRetagStatus = null,
                    snackbarMessage = summary
                )
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(bulkRetagStatus = null)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    bulkRetagStatus = null,
                    snackbarMessage = error.message ?: "Bulk re-tag failed."
                )
            }
        }
    }

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                val settings = repository.getCurrentSettings()
                if (settings.geminiApiKey.isBlank()) {
                    busyState.value = busyState.value.copy(
                        snackbarMessage = "Add your Gemini API key in Settings, or use \"Add Manually (Offline)\"."
                    )
                    return@launch
                }
                busyState.value = busyState.value.copy(
                    isStagingImport = true,
                    importProgress = BatchImportProgress(
                        currentIndex = 1,
                        totalCount = uris.size,
                        stageMessage = "Staging ${uris.size} photo${if (uris.size == 1) "" else "s"} for background import…",
                        isRunning = true
                    )
                )
                val (stagedCount, workId) = repository.enqueueBackgroundBatchImport(uris)
                expectedImportWorkId = workId
                busyState.value = busyState.value.copy(
                    isStagingImport = false,
                    snackbarMessage = "Started background import for $stagedCount photo${if (stagedCount == 1) "" else "s"}."
                )
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isStagingImport = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isStagingImport = false,
                    importProgress = BatchImportProgress(isRunning = false),
                    snackbarMessage = error.message ?: "Unable to stage images for import."
                )
            }
        }
    }

    fun cancelBackgroundImport() {
        repository.cancelBackgroundBatchImport()
    }

    fun saveManualGarment(garment: GarmentEntity, photoUri: Uri?, onDone: () -> Unit) {
        if (busyState.value.isSavingManual) return
        viewModelScope.launch {
            busyState.value = busyState.value.copy(isSavingManual = true)
            try {
                val saved = repository.saveManualGarment(garment, photoUri)
                busyState.value = busyState.value.copy(
                    isSavingManual = false,
                    snackbarMessage = "Saved \"${saved.name}\" offline."
                )
                onDone()
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isSavingManual = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isSavingManual = false,
                    snackbarMessage = error.message ?: "Could not save garment offline."
                )
            }
        }
    }

    fun replaceGarmentPhoto(
        garment: GarmentEntity,
        photoUri: Uri,
        onUpdated: (GarmentEntity) -> Unit
    ) {
        if (busyState.value.isReplacingPhoto) return
        viewModelScope.launch {
            busyState.value = busyState.value.copy(isReplacingPhoto = true)
            try {
                val updated = repository.replaceGarmentPhoto(garment, photoUri)
                busyState.value = busyState.value.copy(
                    isReplacingPhoto = false,
                    snackbarMessage = "Updated studio cutout for \"${updated.name}\"."
                )
                onUpdated(updated)
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isReplacingPhoto = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isReplacingPhoto = false,
                    snackbarMessage = error.message ?: "Unable to update photo."
                )
            }
        }
    }

    fun resetCutoutFromOriginal(
        garment: GarmentEntity,
        onUpdated: (GarmentEntity) -> Unit
    ) {
        if (busyState.value.isSavingBrush) return
        viewModelScope.launch {
            busyState.value = busyState.value.copy(isSavingBrush = true)
            try {
                val updated = repository.resetCutoutFromOriginal(garment)
                busyState.value = busyState.value.copy(
                    isSavingBrush = false,
                    snackbarMessage = "Re-aligned cutout to match original photo."
                )
                onUpdated(updated)
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isSavingBrush = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isSavingBrush = false,
                    snackbarMessage = error.message ?: "Unable to re-align cutout."
                )
            }
        }
    }

    fun showMessage(message: String) {
        busyState.value = busyState.value.copy(snackbarMessage = message)
    }

    fun didLaundry() {
        viewModelScope.launch {
            val resetCount = repository.didLaundry()
            busyState.value = busyState.value.copy(
                snackbarMessage = if (resetCount > 0) {
                    "Marked $resetCount laundry item${if (resetCount == 1) "" else "s"} as clean. Lifetime stats preserved!"
                } else {
                    "Nothing in active laundry right now."
                }
            )
        }
    }

    fun updateGarment(garment: GarmentEntity) {
        viewModelScope.launch {
            repository.updateGarment(garment)
            busyState.value = busyState.value.copy(snackbarMessage = "Updated \"${garment.name}\".")
        }
    }

    fun retagGarment(garment: GarmentEntity, onUpdated: (GarmentEntity) -> Unit) {
        if (busyState.value.isRetagging) return
        viewModelScope.launch {
            busyState.value = busyState.value.copy(isRetagging = true)
            try {
                val updated = repository.retagGarment(garment)
                busyState.value = busyState.value.copy(
                    isRetagging = false,
                    snackbarMessage = "Re-tagged \"${updated.name}\" with Gemini."
                )
                onUpdated(updated)
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isRetagging = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isRetagging = false,
                    snackbarMessage = error.message ?: "Failed to re-tag garment."
                )
            }
        }
    }

    fun saveCutoutTouchUp(
        garment: GarmentEntity,
        strokes: List<BrushStroke>,
        onUpdated: (GarmentEntity) -> Unit
    ) {
        if (strokes.isEmpty() || busyState.value.isSavingBrush) return
        viewModelScope.launch {
            busyState.value = busyState.value.copy(isSavingBrush = true)
            try {
                val updated = repository.saveCutoutTouchUp(garment, strokes)
                busyState.value = busyState.value.copy(
                    isSavingBrush = false,
                    snackbarMessage = "Saved cutout touch-up for \"${updated.name}\"."
                )
                onUpdated(updated)
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(isSavingBrush = false)
                throw ce
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    isSavingBrush = false,
                    snackbarMessage = error.message ?: "Unable to save cutout edits."
                )
            }
        }
    }

    fun logSingleWear(garment: GarmentEntity) {
        viewModelScope.launch {
            val summary = repository.logWearForGarment(garment.id)
            busyState.value = busyState.value.copy(
                snackbarMessage = if (summary.movedToLaundryNames.isNotEmpty()) {
                    "Logged wear on calendar — \"${garment.name}\" moved to laundry."
                } else {
                    "Logged wear on calendar for \"${garment.name}\"."
                }
            )
        }
    }

    fun deleteGarment(garment: GarmentEntity) {
        viewModelScope.launch {
            repository.deleteGarment(garment)
            busyState.value = busyState.value.copy(snackbarMessage = "Deleted \"${garment.name}\".")
        }
    }

    fun consumeSnackbar() {
        busyState.value = busyState.value.copy(snackbarMessage = null)
    }

    class Factory(
        private val appContext: Context,
        private val repository: ClosetRepository,
        private val imageProcessor: GarmentImageProcessor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClosetViewModel(appContext, repository, imageProcessor) as T
        }
    }
}
