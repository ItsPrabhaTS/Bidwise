package com.prabh.ipotracker.ui.screens.allotment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.PanNumber
import com.prabh.ipotracker.domain.model.RegistrarIssue
import com.prabh.ipotracker.domain.model.SavedPan
import com.prabh.ipotracker.domain.repository.AllotmentRepository
import com.prabh.ipotracker.domain.repository.IpoRepository
import com.prabh.ipotracker.domain.repository.PanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Where the screen is in working out how to check the selected issue. */
sealed interface LookupState {
    data object Idle : LookupState
    data object Resolving : LookupState
    data class Ready(val lookup: AllotmentLookup) : LookupState

    data class Failed(val error: AppError, val fromExchange: Boolean = false) : LookupState
}

/** Progress of one PAN's lookup. */
sealed interface PanCheck {
    data object Queued : PanCheck
    data class Checking(val retrying: Boolean = false) : PanCheck
    data class Done(val result: AllotmentResult) : PanCheck
    data class Failed(val error: AppError) : PanCheck
}

data class AllotmentUiState(
    val ipos: List<Ipo> = emptyList(),
    val selected: Ipo? = null,
    val pans: List<SavedPan> = emptyList(),
    val lookup: LookupState = LookupState.Idle,
    /** Keyed by PAN. */
    val checks: Map<String, PanCheck> = emptyMap(),
) {
    val automaticIssue: RegistrarIssue?
        get() = ((lookup as? LookupState.Ready)?.lookup as? AllotmentLookup.Automatic)?.issue

    /** Read through [pans] so a PAN removed mid-run never counts towards the summary. */
    private val current: List<PanCheck> get() = pans.mapNotNull { checks[it.pan] }

    private val results: List<AllotmentResult>
        get() = current.mapNotNull { (it as? PanCheck.Done)?.result }

    val isChecking: Boolean
        get() = current.any { it is PanCheck.Queued || it is PanCheck.Checking }

    val checkedCount: Int get() = results.size

    val allottedCount: Int
        get() = results.count { it is AllotmentResult.Applied && it.isAllotted }

    val sharesAllotted: Long
        get() = results.sumOf { (it as? AllotmentResult.Applied)?.sharesAllotted ?: 0L }

    val hasFailures: Boolean get() = current.any { it is PanCheck.Failed }
}

/** Checks every saved PAN against one issue. */
class AllotmentViewModel(
    private val ipoRepository: IpoRepository,
    private val panRepository: PanRepository,
    private val allotmentRepository: AllotmentRepository,
) : ViewModel() {

    private val selectedSymbol = MutableStateFlow<String?>(null)
    private val lookup = MutableStateFlow<LookupState>(LookupState.Idle)
    private val checks = MutableStateFlow<Map<String, PanCheck>>(emptyMap())

    /** Parent of every request made for the current selection. */
    private var session: Job = newSessionJob()

    val uiState: StateFlow<AllotmentUiState> = combine(
        ipoRepository.observeAll(),
        panRepository.observeAll(),
        selectedSymbol,
        lookup,
        checks,
    ) { ipos, pans, symbol, lookupState, checkStates ->
        val today = DateUtils.today()
        val candidates = ipos
            .filter { it.isAllotmentCandidate(today) || it.symbol == symbol }
            .sortedByDescending { it.closeDate }

        AllotmentUiState(
            ipos = candidates,
            selected = candidates.firstOrNull { it.symbol == symbol },
            pans = pans,
            lookup = lookupState,
            checks = checkStates,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AllotmentUiState(),
    )

    /** Choosing an issue is the go signal: every saved PAN is checked straight away. */
    fun selectIpo(symbol: String) {
        if (symbol == selectedSymbol.value && lookup.value !is LookupState.Failed) return
        selectedSymbol.value = symbol
        restartSession()
        launchInSession { resolveAndCheckAll(symbol) }
    }

    /** Re-runs every PAN. */
    fun checkAgain() {
        val symbol = selectedSymbol.value ?: return
        val issue = automaticIssue()
        restartSession()
        launchInSession {
            if (issue != null) checkAll(issue) else resolveAndCheckAll(symbol, forceRefresh = true)
        }
    }

    fun retry(pan: String) {
        val issue = automaticIssue() ?: return
        launchInSession { checkOne(issue, pan) }
    }

    /** Saves or renames a PAN. */
    fun savePan(rawPan: String, label: String): Boolean {
        val pan = PanNumber.normalize(rawPan)
        if (!PanNumber.isValid(pan)) return false

        val isNew = uiState.value.pans.none { it.pan == pan }
        viewModelScope.launch {
            panRepository.save(SavedPan(pan = pan, label = label.trim(), addedAt = Instant.now()))
        }
        val issue = automaticIssue()
        if (isNew && issue != null) launchInSession { checkOne(issue, pan) }
        return true
    }

    fun removePan(pan: String) {
        checks.update { it - pan }
        viewModelScope.launch { panRepository.remove(pan) }
    }

    // --- Work ---------------------------------------------------------------

    private suspend fun resolveAndCheckAll(symbol: String, forceRefresh: Boolean = false) {
        lookup.value = LookupState.Resolving

        val cached = ipoRepository.observe(symbol).first()
        if (cached == null) {
            lookup.value = LookupState.Failed(AppError.NoData)
            return
        }

        // The registrar is only published on the per-issue detail.
        var detailError: AppError? = null
        val ipo = if (cached.registrarName.isNullOrBlank()) {
            detailError = ipoRepository.refreshDetail(symbol, force = true).errorOrNull
            ipoRepository.observe(symbol).first() ?: cached
        } else {
            cached
        }

        val resolved = allotmentRepository.resolve(ipo, forceRefresh)
        val found = resolved.getOrNull
        val registrarUnknown = found == null ||
            (found is AllotmentLookup.PortalOnly && found.registrar == null)

        if (registrarUnknown && detailError != null) {
            lookup.value = LookupState.Failed(detailError, fromExchange = true)
            return
        }
        if (found == null) {
            lookup.value = LookupState.Failed(resolved.errorOrNull ?: AppError.NoData)
            return
        }
        lookup.value = LookupState.Ready(found)
        (found as? AllotmentLookup.Automatic)?.let { checkAll(it.issue) }
    }

    private suspend fun checkAll(issue: RegistrarIssue) {
        val pans = panRepository.observeAll().first()
        checks.value = pans.associate { it.pan to PanCheck.Queued }
        pans.forEach { checkOne(issue, it.pan) }
    }

    private suspend fun checkOne(issue: RegistrarIssue, pan: String) {
        setCheck(pan, PanCheck.Checking())
        var outcome = allotmentRepository.check(issue, pan)

        // One retry for failures that can plausibly clear - a timeout, or the registrar asking us
        // to slow down, in which case its own wait is honoured.
        val error = outcome.errorOrNull
        if (error != null && error.isRetryable) {
            setCheck(pan, PanCheck.Checking(retrying = true))
            delay(retryDelayFor(error))
            outcome = allotmentRepository.check(issue, pan)
        }

        setCheck(
            pan,
            when (outcome) {
                is Outcome.Success -> PanCheck.Done(outcome.data)
                is Outcome.Failure -> PanCheck.Failed(outcome.error)
            },
        )
    }

    private fun automaticIssue(): RegistrarIssue? =
        ((lookup.value as? LookupState.Ready)?.lookup as? AllotmentLookup.Automatic)?.issue

    private fun setCheck(pan: String, state: PanCheck) {
        checks.update { it + (pan to state) }
    }

    private fun retryDelayFor(error: AppError): Long {
        val requested = (error as? AppError.RateLimited)?.retryAfterSeconds?.times(1_000)
        return (requested ?: RETRY_DELAY_MS).coerceAtMost(AppConfig.Registrar.MAX_RETRY_WAIT_MS)
    }

    // --- Session ------------------------------------------------------------

    private fun newSessionJob(): Job = SupervisorJob(viewModelScope.coroutineContext[Job])

    private fun restartSession() {
        session.cancel()
        session = newSessionJob()
        checks.value = emptyMap()
    }

    private fun launchInSession(block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launch(session, block = block)
    }

    private companion object {
        const val RETRY_DELAY_MS = 2_000L
    }
}

/** Issues worth checking: closed, and recently enough that the registrar still lists them. */
private fun Ipo.isAllotmentCandidate(today: LocalDate): Boolean {
    val close = closeDate ?: return false
    return close.isBefore(today) &&
        !close.isBefore(today.minusDays(AppConfig.Registrar.LOOKBACK_DAYS))
}
