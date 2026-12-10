package com.prabh.ipotracker.ui.screens.allotment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.InAppPage
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.PanNumber
import com.prabh.ipotracker.domain.model.Registrar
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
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

    /** The registrar's page needs the user for this PAN (a CAPTCHA, or an answer the app can't read). */
    data class NeedsYou(val reason: String) : PanCheck
}

/** Where the registrar's in-app page is, for the PAN being checked. */
sealed interface PagePhase {
    data object Loading : PagePhase

    /** Filled in; waiting for the user to type the CAPTCHA and submit. */
    data object WaitingForCaptcha : PagePhase

    /** Submitted by the app; waiting for the result. */
    data object Checking : PagePhase

    data class Recorded(val result: AllotmentResult) : PagePhase

    /** The page answered in a way the app can't read; the user reads it on screen. */
    data object Unreadable : PagePhase
}

/** A run through saved PANs on a registrar's page opened in the app. */
data class PageSession(
    val registrar: Registrar,
    val page: InAppPage,
    val companyName: String,
    val queue: List<SavedPan>,
    /** Shown full screen for the user, or loaded out of sight while the rows show progress. */
    val visible: Boolean,
    val index: Int = 0,
    val phase: PagePhase = PagePhase.Loading,
    /** The issue as the registrar's page names it, once picked. */
    val listedAs: String? = null,
    /** The registrar's own message, such as a wrong CAPTCHA. */
    val notice: String? = null,
) {
    val current: SavedPan get() = queue[index]
    val hasNext: Boolean get() = index + 1 < queue.size
}

data class AllotmentUiState(
    val ipos: List<Ipo> = emptyList(),
    val selected: Ipo? = null,
    val pans: List<SavedPan> = emptyList(),
    val lookup: LookupState = LookupState.Idle,
    /** Keyed by PAN. */
    val checks: Map<String, PanCheck> = emptyMap(),
    val pageSession: PageSession? = null,
    /** The issue as the registrar's page names it, once a page check has picked it. */
    val listedAs: String? = null,
) {
    val automaticIssue: RegistrarIssue?
        get() = ((lookup as? LookupState.Ready)?.lookup as? AllotmentLookup.Automatic)?.issue

    val inAppLookup: AllotmentLookup.InApp?
        get() = (lookup as? LookupState.Ready)?.lookup as? AllotmentLookup.InApp

    /** Rows show a result per PAN: checked automatically, or on the in-app page. */
    val tracksPans: Boolean get() = automaticIssue != null || inAppLookup != null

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
    private val pageSession = MutableStateFlow<PageSession?>(null)
    private val listedAs = MutableStateFlow<String?>(null)

    /** Parent of every request made for the current selection. */
    private var session: Job = newSessionJob()

    /** Gives up on a PAN whose page never answers, so one stuck page can't stall the rest. */
    private var pageWatchdog: Job? = null

    private data class Progress(
        val lookup: LookupState,
        val checks: Map<String, PanCheck>,
        val page: PageSession?,
        val listedAs: String?,
    )

    val uiState: StateFlow<AllotmentUiState> = combine(
        ipoRepository.observeAll(),
        panRepository.observeAll(),
        selectedSymbol,
        combine(lookup, checks, pageSession, listedAs, ::Progress),
    ) { ipos, pans, symbol, progress ->
        val today = DateUtils.today()
        val candidates = ipos
            .filter { it.isAllotmentCandidate(today) || it.symbol == symbol }
            .sortedByDescending { it.closeDate }

        AllotmentUiState(
            ipos = candidates,
            selected = candidates.firstOrNull { it.symbol == symbol },
            pans = pans,
            lookup = progress.lookup,
            checks = progress.checks,
            pageSession = progress.page,
            listedAs = progress.listedAs,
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
        val issue = automaticIssue()
        if (issue != null) launchInSession { checkOne(issue, pan) } else checkOnPage(pan)
    }

    // --- Registrar page in the app ---------------------------------------------
    //
    // Registrars without a CAPTCHA are checked on their page out of sight, PAN by PAN, with
    // progress on each row like a direct check. The page is shown full screen only when the user
    // is needed: Cameo's CAPTCHA, or a PAN whose page asked for something.

    /** For a CAPTCHA registrar: opens its page for each PAN without a result (or all of them). */
    fun startPageChecks() {
        val state = uiState.value
        val pending = state.pans.filter { checks.value[it.pan] !is PanCheck.Done }.ifEmpty { state.pans }
        openPage(pending, visible = true)
    }

    /** Opens the registrar's page full screen for one PAN, for the user to complete. */
    fun checkOnPage(pan: String) {
        if (pageSession.value?.visible == false) return // the background run finishes first
        openPage(uiState.value.pans.filter { it.pan == pan }, visible = true)
    }

    /** An event from the page script running for [pan]. */
    fun onPageEvent(pan: String, type: String, payload: String) {
        val page = pageSession.value ?: return
        // A page still loading for the previous PAN must not write to this one.
        if (page.current.pan != pan || page.phase is PagePhase.Recorded) return
        when (type) {
            "ready" -> {
                val name = field(payload, "listedAs")?.takeIf { it.isNotBlank() }
                if (name != null) listedAs.value = name
                pageSession.value = page.copy(
                    phase = if (page.page.needsCaptcha) PagePhase.WaitingForCaptcha else PagePhase.Checking,
                    listedAs = name ?: page.listedAs,
                )
            }
            "notListed" -> {
                endPage()
                checks.update { all -> all.filterValues { it !is PanCheck.Queued && it !is PanCheck.Checking } }
                lookup.value = LookupState.Ready(AllotmentLookup.NotYetPublished(page.registrar))
            }
            "result" -> conclude(page, allotmentRepository.readPage(payload), "Couldn't read the registrar's answer.")
            "message" -> {
                val text = field(payload, "text").orEmpty().trim()
                val result = allotmentRepository.readPage(buildJsonObject { put("message", text) }.toString())
                when {
                    result != null -> conclude(page, result, null)
                    page.visible -> pageSession.value = page.copy(notice = text.takeIf { it.isNotEmpty() })
                    else -> needsYou(page, "${page.registrar.displayName} says: $text")
                }
            }
            "timeout" -> if (page.visible) {
                pageSession.value = page.copy(
                    phase = PagePhase.WaitingForCaptcha,
                    notice = "The page didn't load as expected. Fill it in yourself, or skip this PAN.",
                )
            } else {
                needsYou(page, "${page.registrar.displayName}'s page didn't load as expected.")
            }
            // Submitted, but no answer: the page probably wants something typed after all.
            "needsInput" -> if (page.visible) {
                pageSession.value = page.copy(phase = PagePhase.WaitingForCaptcha)
            } else {
                needsYou(page, "${page.registrar.displayName}'s page needs you, likely a CAPTCHA.")
            }
        }
    }

    /** Moves to the next PAN, or ends the run after the last one. */
    fun nextPan() {
        val page = pageSession.value ?: return
        pageWatchdog?.cancel()
        if (!page.hasNext) {
            pageSession.value = null
            return
        }
        val next = page.copy(index = page.index + 1, phase = PagePhase.Loading, notice = null)
        pageSession.value = next
        if (!next.visible) beginBackgroundPan(next)
    }

    fun closePage() {
        endPage()
    }

    /** Checks [pans] on [inApp]'s page out of sight, adding to a background run already going. */
    private fun checkInBackground(inApp: AllotmentLookup.InApp, companyName: String, pans: List<SavedPan>) {
        if (pans.isEmpty()) return
        val running = pageSession.value
        if (running != null && !running.visible) {
            val added = pans.filter { pan -> running.queue.none { it.pan == pan.pan } }
            added.forEach { setCheck(it.pan, PanCheck.Queued) }
            pageSession.value = running.copy(queue = running.queue + added)
            return
        }
        pans.forEach { setCheck(it.pan, PanCheck.Queued) }
        val page = PageSession(inApp.registrar, inApp.page, companyName, pans, visible = false)
        pageSession.value = page
        beginBackgroundPan(page)
    }

    private fun beginBackgroundPan(page: PageSession) {
        setCheck(page.current.pan, PanCheck.Checking())
        pageWatchdog?.cancel()
        pageWatchdog = viewModelScope.launch {
            delay(BACKGROUND_PAGE_TIMEOUT_MS)
            val now = pageSession.value
            if (now != null && !now.visible && now.index == page.index) {
                needsYou(now, "${now.registrar.displayName} didn't answer in time.")
            }
        }
    }

    private fun openPage(pans: List<SavedPan>, visible: Boolean) {
        val inApp = uiState.value.inAppLookup ?: return
        val ipo = uiState.value.selected ?: return
        if (pans.isEmpty()) return
        pageWatchdog?.cancel()
        pageSession.value = PageSession(inApp.registrar, inApp.page, ipo.companyName, pans, visible)
    }

    private fun endPage() {
        pageWatchdog?.cancel()
        pageSession.value = null
    }

    /** Records the page's answer for the current PAN, or hands the PAN to the user. */
    private fun conclude(page: PageSession, result: AllotmentResult?, unreadable: String?) {
        if (result == null) {
            if (page.visible) pageSession.value = page.copy(phase = PagePhase.Unreadable)
            else needsYou(page, unreadable ?: "Couldn't read the registrar's answer.")
            return
        }
        setCheck(page.current.pan, PanCheck.Done(result))
        if (!page.visible) {
            nextPan()
            return
        }
        pageSession.value = page.copy(phase = PagePhase.Recorded(result), notice = null)
        // A moment to see the result before the next PAN's page loads.
        viewModelScope.launch {
            delay(RESULT_PAUSE_MS)
            val now = pageSession.value
            if (now != null && now.index == page.index && now.phase is PagePhase.Recorded) nextPan()
        }
    }

    private fun needsYou(page: PageSession, reason: String) {
        setCheck(page.current.pan, PanCheck.NeedsYou(reason))
        nextPan()
    }

    private fun field(payload: String, name: String): String? =
        runCatching { Json.parseToJsonElement(payload).jsonObject[name]?.jsonPrimitive?.content }.getOrNull()

    /** Saves or renames a PAN. */
    fun savePan(rawPan: String, label: String): Boolean {
        val pan = PanNumber.normalize(rawPan)
        if (!PanNumber.isValid(pan)) return false

        val isNew = uiState.value.pans.none { it.pan == pan }
        viewModelScope.launch {
            panRepository.save(SavedPan(pan = pan, label = label.trim(), addedAt = Instant.now()))
        }
        if (isNew) {
            val issue = automaticIssue()
            val inApp = (lookup.value as? LookupState.Ready)?.lookup as? AllotmentLookup.InApp
            val companyName = uiState.value.selected?.companyName
            when {
                issue != null -> launchInSession { checkOne(issue, pan) }
                inApp != null && !inApp.page.needsCaptcha && companyName != null -> checkInBackground(
                    inApp,
                    companyName,
                    listOf(SavedPan(pan = pan, label = label.trim(), addedAt = Instant.now())),
                )
            }
        }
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
        when (found) {
            is AllotmentLookup.Automatic -> checkAll(found.issue)
            // No CAPTCHA: checked on the registrar's page out of sight, just like a direct check.
            is AllotmentLookup.InApp -> if (!found.page.needsCaptcha) {
                checkInBackground(found, ipo.companyName, panRepository.observeAll().first())
            }
            else -> Unit
        }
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
        endPage()
        listedAs.value = null
    }

    private fun launchInSession(block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launch(session, block = block)
    }

    private companion object {
        const val RETRY_DELAY_MS = 2_000L
        const val RESULT_PAUSE_MS = 1_800L
        const val BACKGROUND_PAGE_TIMEOUT_MS = 45_000L
    }
}

/** Issues worth checking: closed, and recently enough that the registrar still lists them. */
private fun Ipo.isAllotmentCandidate(today: LocalDate): Boolean {
    val close = closeDate ?: return false
    return close.isBefore(today) &&
        !close.isBefore(today.minusDays(AppConfig.Registrar.LOOKBACK_DAYS))
}
