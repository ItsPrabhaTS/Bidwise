package com.prabh.ipotracker.data.repository

import com.prabh.ipotracker.data.local.database.SearchHistoryDao
import com.prabh.ipotracker.data.local.database.SearchHistoryEntity
import com.prabh.ipotracker.data.local.database.WatchlistDao
import com.prabh.ipotracker.data.mapper.toDomain
import com.prabh.ipotracker.data.mapper.toEntity
import com.prabh.ipotracker.domain.model.WatchlistEntry
import com.prabh.ipotracker.domain.repository.SearchHistoryRepository
import com.prabh.ipotracker.domain.repository.WatchlistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class WatchlistRepositoryImpl(private val dao: WatchlistDao) : WatchlistRepository {

    override fun observeAll(): Flow<List<WatchlistEntry>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeSymbols(): Flow<Set<String>> =
        dao.observeSymbols().map { it.toSet() }

    override fun isWatched(symbol: String): Flow<Boolean> = dao.observeIsWatched(symbol)

    override suspend fun add(symbol: String) {
        if (dao.isWatched(symbol)) return
        dao.upsert(WatchlistEntry(symbol = symbol, addedAt = Instant.now()).toEntity())
    }

    override suspend fun remove(symbol: String) = dao.delete(symbol)

    override suspend fun toggle(symbol: String): Boolean {
        return if (dao.isWatched(symbol)) {
            dao.delete(symbol)
            false
        } else {
            dao.upsert(WatchlistEntry(symbol = symbol, addedAt = Instant.now()).toEntity())
            true
        }
    }

    override suspend fun updateReminders(entry: WatchlistEntry) = dao.upsert(entry.toEntity())
}

class SearchHistoryRepositoryImpl(
    private val dao: SearchHistoryDao,
) : SearchHistoryRepository {

    override fun observeRecent(limit: Int): Flow<List<String>> = dao.observeRecent(limit)

    override suspend fun record(query: String) {
        val trimmed = query.trim()
        // Single characters are almost always mid-typing noise, not a search worth keeping.
        if (trimmed.length < 2) return
        dao.upsert(
            SearchHistoryEntity(
                query = trimmed,
                searchedAt = Instant.now().toEpochMilli(),
            ),
        )
    }

    override suspend fun remove(query: String) = dao.delete(query)

    override suspend fun clear() = dao.clear()
}
