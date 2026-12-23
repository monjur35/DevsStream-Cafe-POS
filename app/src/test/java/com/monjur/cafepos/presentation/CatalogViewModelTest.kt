package com.monjur.cafepos.presentation

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var menu = CafeCatalog.initial
    private var time: BusinessTime? = BusinessTime(Instant.parse("2026-11-20T09:30:00Z").toEpochMilli())
    private val repo = object : CatalogRepository {
        override suspend fun current() = menu
        override suspend fun refresh() = RefreshResult.REQUEST_FAILED
    }

    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    @Test
    fun offlineCartSurvivesMissingTimeAndCanRecover() = runTest(dispatcher) {
        val known = time
        time = null
        val model = CatalogViewModel(repo, BusinessClock { time })
        runCurrent()
        model.open("brownie")
        model.save()
        model.save()
        runCurrent()
        assertEquals(1, model.status.value.lines.size)
        assertNull(model.status.value.quote)
        time = known
        model.refresh()
        runCurrent()
        assertEquals(12_600L, model.status.value.quote?.payablePoisha)
        model.applyCoupon("DEVS10")
        model.remove(0)
        runCurrent()
        assertNull(model.status.value.quote)
        assertEquals("", model.status.value.coupon)
    }

    @Test
    fun staleSelectionBlocksReviewUntilCorrected() = runTest(dispatcher) {
        val model = CatalogViewModel(repo, BusinessClock { time })
        runCurrent()
        model.open("latte")
        model.edit(ItemSelection("latte", "regular", mapOf("extra-shot" to 2)))
        model.save()
        runCurrent()
        val group = menu.groups.getValue("shots").copy(max = 1)
        menu = menu.copy(groups = menu.groups + ("shots" to group))
        model.refresh()
        runCurrent()
        assertNull(model.status.value.quote)
        assertNotNull(model.status.value.error)
        model.open("latte", 0)
        model.edit(ItemSelection("latte", "regular"))
        model.save()
        runCurrent()
        assertEquals(1, model.status.value.lines.size)
        assertNotNull(model.status.value.quote)
    }

    @Test
    fun separateAdditionsRemainSeparateAndReviewRefreshesTime() = runTest(dispatcher) {
        val model = CatalogViewModel(repo, BusinessClock { time })
        runCurrent()
        repeat(2) {
            model.open("latte")
            model.edit(ItemSelection("latte", "regular"))
            model.save()
        }
        runCurrent()
        val before = model.status.value.quote!!
        assertEquals(2, before.lines.size)
        time = BusinessTime(Instant.parse("2026-11-20T11:00:00Z").toEpochMilli())
        model.review()
        runCurrent()
        assertTrue(model.status.value.reviewing)
        assertEquals(before.payablePoisha, model.status.value.previousTotal)
        assertEquals(46_200L, model.status.value.quote?.payablePoisha)
    }
}
