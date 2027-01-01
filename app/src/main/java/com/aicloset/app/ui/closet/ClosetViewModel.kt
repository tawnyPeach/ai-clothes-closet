package com.aicloset.app.ui.closet

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.ai.MissingApiKeyException
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.BatchImportProgress
import com.aicloset.app.domain.model.BrushStroke
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.ClosetSortOption
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.domain.usecase.ClosetAnalyticsCalculator
import com.aicloset.app.domain.usecase.ImportGarmentsUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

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
    val importProgress: BatchImportProgress = BatchImportProgress(),
    val snackbarMessage: String? = null
) {
    val hasActiveFilters: Boolean
        get() = selectedCategory != null ||
            selectedSeason != null ||
            selectedStatus != null ||
            searchQuery.isNotBlank()
}

private data class ClosetFilterState(
    val section: ClosetSection = ClosetSection.ACTIVE,
    val searchQuery: String = "",
    val sortOption: ClosetSortOption = ClosetSortOption.NEWEST,
    val category: GarmentCategory? = null,
    val season: GarmentSeason? = null,
    val status: GarmentStatus? = null
)

private data class ClosetBusyState(
    val isRetagging: Boolean = false,
    val isSavingBrush: Boolean = false,
    val importProgress: BatchImportProgress = BatchImportProgress(),
    val snackbarMessage: String? = null
)

class ClosetViewModel(
    private val repository: ClosetRepository,
    private val importGarmentsUseCase: ImportGarmentsUseCase,
    private val imageProcessor: GarmentImageProcessor
) : ViewModel() {

    private val filters = MutableStateFlow(ClosetFilterState())
    private val busyState = MutableStateFlow(ClosetBusyState())
    private var importJob: Job? = null
    private var pendingCameraUri: Uri? = null
    private var pendingCameraFile: File? = null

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
            ClosetSortOption.MOST_WORN -> filteredUnsorted.sortedByDescending { it.wearCount }
            ClosetSortOption.LEAST_WORN -> filteredUnsorted.sortedBy { it.wearCount }
            ClosetSortOption.NAME_AZ -> filteredUnsorted.sortedBy { it.name.lowercase() }
        }

        val analytics = ClosetAnalyticsCalculator.calculate(garments)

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
            laundryCount = garments.count { it.status == GarmentStatus.IN_LAUNDRY.name },
            currencySymbol = settings.currencySymbol,
            rediscoveryCandidate = analytics.rediscoveryItems.firstOrNull(),
            hasApiKey = settings.geminiApiKey.isNotBlank(),
            isRetagging = busy.isRetagging,
            isSavingBrush = busy.isSavingBrush,
            importProgress = busy.importProgress,
            snackbarMessage = busy.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ClosetUiState()
    )

    fun prepareCameraCapture(): Uri {
        pendingCameraFile?.delete()
        val (uri, file) = imageProcessor.createTempCameraCaptureUri()
        pendingCameraUri = uri
        pendingCameraFile = file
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

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (importJob?.isActive == true) {
            busyState.value = busyState.value.copy(snackbarMessage = "An import is already in progress.")
            return
        }

        importJob = viewModelScope.launch {
            try {
                busyState.value = busyState.value.copy(
                    importProgress = BatchImportProgress(
                        currentIndex = 1,
                        totalCount = uris.size,
                        stageMessage = "Preparing ${uris.size} item${if (uris.size == 1) "" else "s"}…",
                        isRunning = true
                    )
                )
                val result = importGarmentsUseCase(uris) { progress ->
                    busyState.value = busyState.value.copy(importProgress = progress)
                }
                val msg = when {
                    result.importedCount > 0 && result.failedCount == 0 ->
                        "Added ${result.importedCount} garment${if (result.importedCount == 1) "" else "s"} to your closet."
                    result.importedCount > 0 && result.failedCount > 0 ->
                        "Added ${result.importedCount}, failed ${result.failedCount}: ${result.lastErrorMessage.orEmpty()}"
                    result.failedCount > 0 ->
                        "Import failed: ${result.lastErrorMessage ?: "Unknown error"}"
                    else -> null
                }
                busyState.value = busyState.value.copy(snackbarMessage = msg)
            } catch (ce: CancellationException) {
                busyState.value = busyState.value.copy(importProgress = BatchImportProgress(isRunning = false))
                throw ce
            } catch (missing: MissingApiKeyException) {
                busyState.value = busyState.value.copy(
                    importProgress = BatchImportProgress(isRunning = false),
                    snackbarMessage = missing.message
                )
            } catch (error: Throwable) {
                busyState.value = busyState.value.copy(
                    importProgress = BatchImportProgress(isRunning = false),
                    snackbarMessage = error.message ?: "Unable to import images."
                )
            }
        }
    }

    fun didLaundry() {
        viewModelScope.launch {
            val resetCount = repository.didLaundry()
            busyState.value = busyState.value.copy(
                snackbarMessage = if (resetCount > 0) {
                    "Marked $resetCount laundry item${if (resetCount == 1) "" else "s"} as clean and reset wear counts."
                } else {
                    "Nothing in laundry right now."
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
                    "Logged wear — \"${garment.name}\" moved to laundry."
                } else {
                    "Logged wear for \"${garment.name}\"."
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
        private val repository: ClosetRepository,
        private val importGarmentsUseCase: ImportGarmentsUseCase,
        private val imageProcessor: GarmentImageProcessor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClosetViewModel(repository, importGarmentsUseCase, imageProcessor) as T
        }
    }
}
