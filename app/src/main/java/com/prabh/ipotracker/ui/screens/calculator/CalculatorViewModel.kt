package com.prabh.ipotracker.ui.screens.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.domain.repository.GmpRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.usecase.CalculateIpoReturnsUseCase
import com.prabh.ipotracker.domain.usecase.IpoCalculation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class CalculatorUiState(
    val availableIpos: List<Ipo> = emptyList(),
    val selected: Ipo? = null,
    val lots: Int = 1,
    val calculation: IpoCalculation? = null,
    val maxRetailLots: Int? = null,
    val gmpSource: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModel(
    private val ipoRepository: IpoRepository,
    private val gmpRepository: GmpRepository,
    private val calculateReturns: CalculateIpoReturnsUseCase,
) : ViewModel() {

    private val selectedSymbol = MutableStateFlow<String?>(null)
    private val lots = MutableStateFlow(1)

    /** Follows the selected symbol so the premium always matches the issue on screen. */
    private val selectedGmp = selectedSymbol.flatMapLatest { symbol ->
        if (symbol == null) flowOf(null) else gmpRepository.observeLatest(symbol)
    }

    val uiState: StateFlow<CalculatorUiState> = combine(
        ipoRepository.observeAll(),
        selectedSymbol,
        lots,
        selectedGmp,
    ) { ipos, symbol, lotCount, gmp ->
        // Only issues that can still be applied for, plus anything already chosen.
        val candidates = ipos
            .filter { it.lotSize != null }
            .filter {
                it.status == IpoStatus.OPEN ||
                    it.status == IpoStatus.CLOSING_TODAY ||
                    it.status == IpoStatus.UPCOMING ||
                    it.symbol == symbol
            }
            .sortedBy { it.companyName }

        val selected = candidates.firstOrNull { it.symbol == symbol }
            ?: candidates.firstOrNull()

        CalculatorUiState(
            availableIpos = candidates,
            selected = selected,
            lots = lotCount,
            calculation = selected?.let {
                calculateReturns(ipo = it, lots = lotCount, gmpPerShare = gmp?.gmp)
            },
            maxRetailLots = selected?.let { calculateReturns.maxRetailLots(it) },
            gmpSource = gmp?.source,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalculatorUiState(),
    )

    fun selectIpo(symbol: String) {
        selectedSymbol.value = symbol
        // Reset the size when switching issues: carrying 12 lots from a ₹50 SME issue over to a
        // ₹2,000 mainboard one would silently produce an absurd figure.
        lots.value = 1
    }

    fun setLots(value: Int) {
        lots.value = value.coerceIn(1, 10_000)
    }
}
