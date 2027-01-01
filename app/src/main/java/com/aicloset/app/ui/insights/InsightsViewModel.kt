package com.aicloset.app.ui.insights

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicloset.app.data.ai.MissingApiKeyException
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.SavedOutfitEntity
import com.aicloset.app.data.local.WearLogEntity
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.PurchaseEvaluationResolved
import com.aicloset.app.domain.model.WardrobeAnalysisResolved
import com.aicloset.app.domain.model.WardrobeGapItemResolved
import com.aicloset.app.domain.usecase.ClosetAnalytics
import com.aicloset.app.domain.usecase.ClosetAnalyticsCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class InsightsMode(val label: String) {
    GAP_ANALYZER("Gap Analyzer"),
    STATS("Stats"),
    CALENDAR("Calendar")
}

data class InsightsUiState(
    val mode: InsightsMode = InsightsMode.GAP_ANALYZER,
    val focus: String = "Balanced everyday capsule",
    val isAnalyzing: Boolean = false,
    val analysisStatus: String? = null,
    val wardrobeAnalysis: WardrobeAnalysisResolved? = null,
    val addedWishlistTitles: Set<String> = emptySet(),
    val analytics: ClosetAnalytics = ClosetAnalyticsCalculator.calculate(emptyList()),
    val allGarmentsById: Map<Long, GarmentEntity> = emptyMap(),
    val activeGarments: List<GarmentEntity> = emptyList(),
    val savedOutfits: List<SavedOutfitEntity> = emptyList(),
    val wearLogs: List<WearLogEntity> = emptyList(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val currencySymbol: String = "MAD",
    val hasApiKey: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    // Purchase Check Sheet state
    val isEvaluatingPurchase: Boolean = false,
    val purchaseResult: PurchaseEvaluationResolved? = null,
    val purchaseError: String? = null,
    val isSavingPurchaseItem: Boolean = false
)

private data class InsightsLocalState(
    val mode: InsightsMode = InsightsMode.GAP_ANALYZER,
    val focus: String = "Balanced everyday capsule",
    val isAnalyzing: Boolean = false,
    val analysisStatus: String? = null,
    val addedWishlistTitles: Set<String> = emptySet(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val isEvaluatingPurchase: Boolean = false,
    val purchaseResult: PurchaseEvaluationResolved? = null,
    val purchaseError: String? = null,
    val isSavingPurchaseItem: Boolean = false
)

class InsightsViewModel(
    private val repository: ClosetRepository
) : ViewModel() {

    private val localState = MutableStateFlow(InsightsLocalState())

    private val dataFlow = combine(
        repository.garmentsFlow,
        repository.wearLogsFlow,
        repository.savedOutfitsFlow,
        repository.cachedWardrobeAnalysisFlow,
        repository.settingsFlow
    ) { garments, wearLogs, savedOutfits, cachedAnalysis, settings ->
        InsightsDataBundle(garments, wearLogs, savedOutfits, cachedAnalysis, settings)
    }

    val uiState: StateFlow<InsightsUiState> = combine(
        localState,
        dataFlow
    ) { state, data ->
        val byId = data.garments.associateBy { it.id }
        val active = data.garments.filter {
            ClosetSection.fromStringOrDefault(it.closetSection) == ClosetSection.ACTIVE
        }
        val resolvedAnalysis = data.cachedAnalysis?.let {
            repository.resolveWardrobeAnalysis(it, byId)
        }
        val analytics = ClosetAnalyticsCalculator.calculate(data.garments)

        InsightsUiState(
            mode = state.mode,
            focus = state.focus,
            isAnalyzing = state.isAnalyzing,
            analysisStatus = state.analysisStatus,
            wardrobeAnalysis = resolvedAnalysis,
            addedWishlistTitles = state.addedWishlistTitles,
            analytics = analytics,
            allGarmentsById = byId,
            activeGarments = active,
            savedOutfits = data.savedOutfits,
            wearLogs = data.wearLogs,
            selectedMonth = state.selectedMonth,
            selectedDate = state.selectedDate,
            currencySymbol = data.settings.currencySymbol,
            hasApiKey = data.settings.geminiApiKey.isNotBlank(),
            errorMessage = state.errorMessage,
            snackbarMessage = state.snackbarMessage,
            isEvaluatingPurchase = state.isEvaluatingPurchase,
            purchaseResult = state.purchaseResult,
            purchaseError = state.purchaseError,
            isSavingPurchaseItem = state.isSavingPurchaseItem
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InsightsUiState()
    )

    private data class InsightsDataBundle(
        val garments: List<GarmentEntity>,
        val wearLogs: List<WearLogEntity>,
        val savedOutfits: List<SavedOutfitEntity>,
        val cachedAnalysis: com.aicloset.app.data.local.CachedWardrobeAnalysis?,
        val settings: com.aicloset.app.domain.model.UserSettings
    )

    fun selectMode(mode: InsightsMode) {
        localState.value = localState.value.copy(mode = mode, errorMessage = null)
    }

    fun onFocusChanged(value: String) {
        localState.value = localState.value.copy(focus = value)
    }

    fun analyzeWardrobeGaps() {
        if (localState.value.isAnalyzing) return
        viewModelScope.launch {
            localState.value = localState.value.copy(
                isAnalyzing = true,
                errorMessage = null,
                analysisStatus = "Auditing your wardrobe against local climate…"
            )
            try {
                repository.analyzeWardrobeGaps(
                    focus = localState.value.focus,
                    onRetry = { attempt, waitMs ->
                        localState.value = localState.value.copy(
                            analysisStatus = "Rate limit (429). Retry #$attempt in ${waitMs / 1000}s…"
                        )
                    }
                )
                localState.value = localState.value.copy(
                    isAnalyzing = false,
                    analysisStatus = null,
                    snackbarMessage = "Wardrobe gap analysis saved locally for offline viewing."
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isAnalyzing = false, analysisStatus = null)
                throw ce
            } catch (missing: MissingApiKeyException) {
                localState.value = localState.value.copy(
                    isAnalyzing = false,
                    analysisStatus = null,
                    errorMessage = missing.message
                )
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isAnalyzing = false,
                    analysisStatus = null,
                    errorMessage = error.message ?: "Unable to analyze wardrobe."
                )
            }
        }
    }

    fun addGapToWishlist(gap: WardrobeGapItemResolved) {
        if (gap.title in localState.value.addedWishlistTitles) return
        viewModelScope.launch {
            repository.addWishlistPlaceholder(gap)
            localState.value = localState.value.copy(
                addedWishlistTitles = localState.value.addedWishlistTitles + gap.title,
                snackbarMessage = "Added \"${gap.title}\" to your Wishlist."
            )
        }
    }

    fun changeMonth(deltaMonths: Long) {
        val next = localState.value.selectedMonth.plusMonths(deltaMonths)
        localState.value = localState.value.copy(selectedMonth = next)
    }

    fun selectDate(date: LocalDate) {
        localState.value = localState.value.copy(selectedDate = date)
    }

    fun logOrPlanOutfit(
        date: LocalDate,
        outfitName: String,
        itemIds: List<Long>,
        isPlanned: Boolean
    ) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            repository.logOrPlanOutfitForDate(
                date = date,
                outfitName = outfitName,
                itemIds = itemIds,
                isPlanned = isPlanned
            )
            localState.value = localState.value.copy(
                snackbarMessage = if (isPlanned) {
                    "Planned \"$outfitName\" for $date."
                } else {
                    "Logged \"$outfitName\" on $date."
                }
            )
        }
    }

    fun markPlannedWorn(log: WearLogEntity) {
        viewModelScope.launch {
            val summary = repository.markPlannedOutfitWorn(log)
            val laundryNote = if (summary.movedToLaundryNames.isNotEmpty()) {
                " Laundry: ${summary.movedToLaundryNames.joinToString(", ")}."
            } else ""
            localState.value = localState.value.copy(
                snackbarMessage = "Marked \"${log.outfitName}\" as worn.$laundryNote"
            )
        }
    }

    fun deleteWearLog(log: WearLogEntity) {
        viewModelScope.launch {
            repository.deleteWearLog(log)
            localState.value = localState.value.copy(
                snackbarMessage = "Removed \"${log.outfitName}\" from calendar."
            )
        }
    }

    fun evaluatePurchaseUri(uri: Uri) {
        if (localState.value.isEvaluatingPurchase) return
        viewModelScope.launch {
            localState.value = localState.value.copy(
                isEvaluatingPurchase = true,
                purchaseResult = null,
                purchaseError = null
            )
            try {
                val result = repository.evaluatePurchaseCandidate(uri)
                localState.value = localState.value.copy(
                    isEvaluatingPurchase = false,
                    purchaseResult = result
                )
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isEvaluatingPurchase = false)
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isEvaluatingPurchase = false,
                    purchaseError = error.message ?: "Could not evaluate this item."
                )
            }
        }
    }

    fun saveEvaluatedItem(
        uri: Uri,
        targetSection: ClosetSection,
        onDone: () -> Unit
    ) {
        val result = localState.value.purchaseResult ?: return
        if (localState.value.isSavingPurchaseItem) return
        viewModelScope.launch {
            localState.value = localState.value.copy(isSavingPurchaseItem = true)
            try {
                val saved = repository.addEvaluatedItemToCloset(
                    uri = uri,
                    detectedItem = result.detectedItem,
                    targetSection = targetSection
                )
                localState.value = localState.value.copy(
                    isSavingPurchaseItem = false,
                    snackbarMessage = "Saved \"${saved.name}\" to ${targetSection.displayName}."
                )
                clearPurchaseState()
                onDone()
            } catch (ce: CancellationException) {
                localState.value = localState.value.copy(isSavingPurchaseItem = false)
                throw ce
            } catch (error: Throwable) {
                localState.value = localState.value.copy(
                    isSavingPurchaseItem = false,
                    purchaseError = error.message ?: "Unable to save garment."
                )
            }
        }
    }

    fun clearPurchaseState() {
        localState.value = localState.value.copy(
            isEvaluatingPurchase = false,
            purchaseResult = null,
            purchaseError = null,
            isSavingPurchaseItem = false
        )
    }

    fun consumeSnackbar() {
        localState.value = localState.value.copy(snackbarMessage = null)
    }

    class Factory(
        private val repository: ClosetRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InsightsViewModel(repository) as T
        }
    }
}
