package com.monjur.cafepos.platform

import com.devsstream.terminal.LegacyCardTerminal
import com.monjur.cafepos.domain.order.CardResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LegacyTerminalAdapterTest {
    private lateinit var callback: LegacyCardTerminal.Callback
    private var charges = 0
    private var queries = 0
    private var status = "NOT_FOUND"
    private val adapter = LegacyTerminalAdapter(
        submit = { _, ref, cb ->
            assertEquals("ref", ref)
            charges++
            callback = cb
        },
        lookup = {
            assertEquals("ref", it)
            queries++
            status
        }
    )

    @Test fun timeoutQueriesOnceAtExactlyFifteenSeconds() = runTest {
        status = "APPROVED"
        val result = async { adapter.charge(107700, "ref") }
        advanceTimeBy(15_000)
        assertEquals(0, queries)
        runCurrent()
        assertEquals(CardResult.Approved(null), result.await())
        println("Q5 at ${testScheduler.currentTime} ms: status=$status, charges=$charges, lookups=$queries")
        callback.onDeclined("late")
        assertEquals(CardResult.Approved(null), result.await())
        assertEquals(1, queries)
        assertEquals(1, charges)
    }

    @Test fun firstCallbackWinsEvenBeforeWaiterResumes() = runTest {
        val result = async { adapter.charge(105500, "ref") }
        runCurrent()
        callback.onApproved("first")
        callback.onApproved("second")
        assertEquals(CardResult.Approved("first"), result.await())
        assertEquals(0, queries)
        assertEquals(1, charges)
    }

    @Test fun cancelledWaitIgnoresLateCallbackAndAllowsLookup() = runTest {
        val result = async { adapter.charge(105500, "ref") }
        runCurrent()
        result.cancelAndJoin()
        callback.onApproved("late")
        assertTrue(result.isCancelled)
        assertEquals(0, queries)
        status = "APPROVED"
        assertEquals(CardResult.Approved(null), adapter.queryStatus("ref"))
        assertEquals(1, charges)
    }

    @Test fun missingStatusStaysUnknownUntilDefinitiveLookup() = runTest {
        assertEquals(CardResult.Unknown, adapter.charge(107700, "ref"))
        status = "DECLINED"
        assertEquals(CardResult.Declined(null), adapter.queryStatus("ref"))
        assertEquals(1, charges)
        assertEquals(2, queries)
    }

    @Test fun failedSubmissionAndLookupNeverRetryCharge() = runTest {
        val failing = LegacyTerminalAdapter(
            submit = { _, _, _ -> charges++; error("Disconnected") },
            lookup = { queries++; error("Unavailable") }
        )
        assertEquals(CardResult.Unknown, failing.charge(107700, "ref"))
        assertEquals(1, charges)
        assertEquals(1, queries)
    }
}
