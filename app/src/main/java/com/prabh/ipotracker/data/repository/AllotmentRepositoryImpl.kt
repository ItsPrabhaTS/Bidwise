package com.prabh.ipotracker.data.repository

import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.mapper.bestMatchFor
import com.prabh.ipotracker.data.mapper.readRegistrarPage
import com.prabh.ipotracker.data.remote.registrar.RegistrarClient
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.RegistrarIssue
import com.prabh.ipotracker.domain.repository.AllotmentRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Resolves an issue to a registrar listing and queries it. */
class AllotmentRepositoryImpl(clients: List<RegistrarClient>) : AllotmentRepository {

    private val clients: Map<Registrar, RegistrarClient> = clients.associateBy { it.registrar }

    private val listMutex = Mutex()
    private val issueLists = mutableMapOf<Registrar, Pair<Long, List<RegistrarIssue>>>()

    override suspend fun resolve(ipo: Ipo, forceRefresh: Boolean): Outcome<AllotmentLookup> {
        val named = Registrar.identify(ipo.registrarName)

        if (named != null) {
            val client = clients[named] ?: return Outcome.success(
                named.inAppPage?.let { AllotmentLookup.InApp(named, it) } ?: AllotmentLookup.PortalOnly(named),
            )
            return issuesFor(client, forceRefresh).map { issues ->
                issues.bestMatchFor(ipo.companyName)
                    ?.let { AllotmentLookup.Automatic(it) }
                    ?: AllotmentLookup.NotYetPublished(named)
            }
        }

        // The exchange has not named the registrar (the issue's detail page has not been read yet,
        // or never published it).
        var lastError: AppError? = null
        for (client in clients.values) {
            when (val listed = issuesFor(client, forceRefresh)) {
                is Outcome.Failure -> lastError = listed.error
                is Outcome.Success -> listed.data.bestMatchFor(ipo.companyName)
                    ?.let { return Outcome.success(AllotmentLookup.Automatic(it)) }
            }
        }
        // A match from any list wins above.
        lastError?.let { return Outcome.failure(it) }
        return Outcome.success(AllotmentLookup.PortalOnly(null))
    }

    override suspend fun check(issue: RegistrarIssue, pan: String): Outcome<AllotmentResult> {
        val client = clients[issue.registrar] ?: return Outcome.failure(
            AppError.ProviderUnavailable(
                providerName = issue.registrar.displayName,
                reason = "${issue.registrar.displayName} can only be checked on its own site.",
            ),
        )
        return client.check(issue.id, pan)
    }

    override fun readPage(snapshotJson: String): AllotmentResult? = readRegistrarPage(snapshotJson)

    private suspend fun issuesFor(
        client: RegistrarClient,
        forceRefresh: Boolean,
    ): Outcome<List<RegistrarIssue>> =
        listMutex.withLock {
            val ttl = AppConfig.Registrar.ISSUE_LIST_TTL.inWholeMilliseconds
            issueLists[client.registrar]
                ?.takeIf { (fetchedAt, _) -> !forceRefresh && System.currentTimeMillis() - fetchedAt < ttl }
                ?.let { (_, issues) -> return@withLock Outcome.success(issues) }

            client.issues().onSuccess { issues ->
                issueLists[client.registrar] = System.currentTimeMillis() to issues
            }
        }
}
