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
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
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
    val selectedCategory: GarmentCategory? = null,
    val selectedSeason: GarmentSeason? = null,
    val selectedStatus: GarmentStatus? = null,
    val laundryCount: Int = 0,
    val hasApiKey: Boolean = false,
    val importProgress: BatchImportProgress = BatchImportProgress(),
    val snackbarMessage: String? = null
) {
    val hasActiveFilters: Boolean
        get() = selectedCategory != null || selectedSeason != null || selectedStatus != null
}

private data class ClosetFilterState(
    val category: GarmentCategory? = null,
    val season: GarmentSeason? = null,
    val status: GarmentStatus? = null
)

class ClosetViewModel(
    private val repository: ClosetRepository,
    private val importGarmentsUseCase: ImportGarmentsUseCase,
    private val imageProcessor: GarmentImageProcessor
) : ViewModel() {

    private val filters = MutableStateFlow(ClosetFilterState())
    private val importProgress = MutableStateFlow(BatchImportProgress())
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private var importJob: Job? = null
    private var pendingCameraUri: Uri? = null
    private var pendingCameraFile: File? = null

    val uiState: StateFlow<ClosetUiState> = combine(
        repository.garmentsFlow,
        repository.settingsFlow,
        filters,
        importProgress,
        snackbarMessage
    ) { garments, settings, filterState, progress, message ->
        val filtered = garments.filter { item ->
            val matchesCategory = filterState.category == null ||
                item.category.equals(filterState.category.name, ignoreCase = true)
            val matchesSeason = filterState.season == null ||
                item.seasons.any { it.equals(filterState.season.name, ignoreCase = true) }
            val matchesStatus = filterState.status == null ||
                item.status.equals(filterState.status.name, ignoreCase = true)
            matchesCategory && matchesSeason && matchesStatus
        }

        ClosetUiState(
            allGarments = garments,
            filteredGarments = filtered,
            selectedCategory = filterState.category,
            selectedSeason = filterState.season,
            selectedStatus = filterState.status,
            laundryCount = garments.count { it.status == GarmentStatus.IN_LAUNDRY.name },
            hasApiKey = settings.geminiApiKey.isNotBlank(),
            importProgress = progress,
            snackbarMessage = message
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
        filters.value = ClosetFilterState()
    }

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (importJob?.isActive == true) {
            snackbarMessage.value = "An import is already in progress."
            return
        }

        importJob = viewModelScope.launch {
            try {
                importProgress.value = BatchImportProgress(
                    currentIndex = 1,
                    totalCount = uris.size,
                    stageMessage = "Preparing ${uris.size} item${if (uris.size == 1) "" else "s"}…",
                    isRunning = true
                )
                val result = importGarmentsUseCase(uris) { progress ->
                    importProgress.value = progress
                }
                snackbarMessage.value = when {
                    result.importedCount > 0 && result.failedCount == 0 ->
                        "Added ${result.importedCount} garment${if (result.importedCount == 1) "" else "s"} to your closet."
                    result.importedCount > 0 && result.failedCount > 0 ->
                        "Added ${result.importedCount}, failed ${result.failedCount}: ${result.lastErrorMessage.orEmpty()}"
                    result.failedCount > 0 ->
                        "Import failed: ${result.lastErrorMessage ?: "Unknown error"}"
                    else -> null
                }
            } catch (ce: CancellationException) {
                importProgress.value = BatchImportProgress(isRunning = false)
                throw ce
            } catch (missing: MissingApiKeyException) {
                importProgress.value = BatchImportProgress(isRunning = false)
                snackbarMessage.value = missing.message
            } catch (error: Throwable) {
                importProgress.value = BatchImportProgress(isRunning = false)
                snackbarMessage.value = error.message ?: "Unable to import images."
            }
        }
    }

    fun didLaundry() {
        viewModelScope.launch {
            val resetCount = repository.didLaundry()
            snackbarMessage.value = if (resetCount > 0) {
                "Marked $resetCount laundry item${if (resetCount == 1) "" else "s"} as clean and reset wear counts."
            } else {
                "Nothing in laundry right now."
            }
        }
    }

    fun updateGarment(garment: GarmentEntity) {
        viewModelScope.launch {
            repository.updateGarment(garment)
            snackbarMessage.value = "Updated \"${garment.name}\"."
        }
    }

    fun logSingleWear(garment: GarmentEntity) {
        viewModelScope.launch {
            val summary = repository.logWearForGarment(garment.id)
            snackbarMessage.value = if (summary.movedToLaundryNames.isNotEmpty()) {
                "Logged wear — \"${garment.name}\" moved to laundry."
            } else {
                "Logged wear for \"${garment.name}\"."
            }
        }
    }

    fun deleteGarment(garment: GarmentEntity) {
        viewModelScope.launch {
            repository.deleteGarment(garment)
            snackbarMessage.value = "Deleted \"${garment.name}\"."
        }
    }

    fun consumeSnackbar() {
        snackbarMessage.value = null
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
