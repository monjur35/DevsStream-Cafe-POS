package com.monjur.cafepos.data.api

import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeOrderApiTest {
    private var now = 1_800_000_000_000L
    private var call = PostBehavior(0, PostOutcome.SUCCESS)
    private val server = FakeOrderApi({ now }) { call }
    private val api: OrderApi = server
    private val order = OrderPayload(
        clientOrderId = "first", receiptNumber = "T1-20261120-0001", catalogVersion = 1,
        soldAtEpochMillis = now - 1000, lines = listOf(LinePayload("latte", "regular", emptyMap(), 1, 22000)),
        promotionDiscountsPoisha = emptyMap(), couponCode = null,
        subtotalPoisha = 22000, vatPoisha = 1100, payablePoisha = 23100,
        payments = listOf(PaymentPayload(Tender.CARD, 10000, "ref"), PaymentPayload(Tender.CASH, 13100))
    )

    private suspend fun submit(payload: OrderPayload = order) =
        api.postOrder(payload) as PostOrderResult.Accepted

    @Test fun firstPayloadWinsAndAnotherClientIdGetsAnotherNumber() = runTest {
        val first = submit()
        assertFalse(first.duplicate)
        assertEquals(now, first.serverTime)
        now += 5000
        val repeat = submit(order.copy(catalogVersion = 2))
        assertEquals(first.copy(duplicate = true, serverTime = now), repeat)
        assertEquals(order, server.savedOrder("first"))
        val second = submit(order.copy(clientOrderId = "second"))
        assertFalse(second.duplicate)
        assertNotEquals(first.serverOrderNo, second.serverOrderNo)
        assertEquals(2, server.orderCount())
    }

    @Test fun connectionFailureLeavesNothingToDeduplicate() = runTest {
        call = PostBehavior(300, PostOutcome.IO_FAILURE)
        assertTrue(runCatching { api.postOrder(order) }.exceptionOrNull() is IOException)
        assertEquals(300L, testScheduler.currentTime)
        assertEquals(0, server.orderCount())
        call = PostBehavior(2000, PostOutcome.SUCCESS)
        assertFalse(submit().duplicate)
        assertEquals(2300L, testScheduler.currentTime)
    }

    @Test fun failedResponseStillCommitsAndRepeatedFailuresNeverAddSales() = runTest {
        call = PostBehavior(0, PostOutcome.HTTP_500_AFTER_SAVE)
        repeat(3) { assertEquals(PostOrderResult.Http500, api.postOrder(order)) }
        assertEquals(order, server.savedOrder("first"))
        call = PostBehavior(0, PostOutcome.SUCCESS)
        val acknowledged = submit()
        assertTrue(acknowledged.duplicate)
        assertEquals(acknowledged, submit())
        assertEquals(1, server.orderCount())
    }

    @Test fun simultaneousSubmissionsCommitOnlyOnce() = runTest {
        val responses = List(40) { async(Dispatchers.Default) { submit() } }.awaitAll()
        assertEquals(1, responses.count { !it.duplicate })
        assertEquals(1, responses.map { it.serverOrderNo }.distinct().size)
        assertEquals(1, server.orderCount())
    }

    @Test fun aNewFakeHasNoHistory() = runTest {
        submit()
        val fresh = FakeOrderApi({ now }) { call }
        assertEquals(0, fresh.orderCount())
        assertFalse((fresh.postOrder(order) as PostOrderResult.Accepted).duplicate)
    }

    @Test fun allOneHundredOutcomeBucketsAreDisjoint() {
        var bucket = 0
        val random = object : Random() {
            override fun nextBits(bitCount: Int) = 0
            override fun nextInt(until: Int): Int {
                assertEquals(100, until)
                return bucket++
            }
            override fun nextLong(from: Long, until: Long): Long {
                assertEquals(300L, from)
                assertEquals(2001L, until)
                return from
            }
        }
        val counts = List(100) { PostBehavior.simulated(random) }.groupingBy { it.outcome }.eachCount()
        assertEquals(20, counts[PostOutcome.IO_FAILURE])
        assertEquals(10, counts[PostOutcome.HTTP_500_AFTER_SAVE])
        assertEquals(70, counts[PostOutcome.SUCCESS])
    }
}
