package com.prabh.ipotracker.domain.repository

import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.RegistrarIssue

/** Allotment status, read straight from the registrar that ran the issue. */
interface AllotmentRepository {

    /** Works out which registrar handles [ipo] and whether its status can be queried. */
    suspend fun resolve(ipo: Ipo, forceRefresh: Boolean = false): Outcome<AllotmentLookup>

    /** Looks up one PAN. */
    suspend fun check(issue: RegistrarIssue, pan: String): Outcome<AllotmentResult>

    /**
     * Reads the result off a registrar page opened in-app, from the snapshot its page script sends.
     * Null when the page can't be read with confidence; the user then reads it on screen.
     */
    fun readPage(snapshotJson: String): AllotmentResult?
}
