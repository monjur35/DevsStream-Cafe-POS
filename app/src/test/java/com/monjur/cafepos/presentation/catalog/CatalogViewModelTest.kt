package com.monjur.cafepos.presentation.catalog

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.pricing.OrderLine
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
    private val carts = object : CartStore {
        var saved: Cart? = null
        override suspend fun load() = saved
        var fail = false
        override suspend fun save(cart: Cart?) {
            if (fail) throw java.io.IOException("Disk full")
            saved = cart
        }
    }
    private val dispatcher = StandardTestDispatcher()
    private var menu = CafeCatalog.initial
    private var time: BusinessTime? = BusinessTime(Instant.parse("2026-11-20T09:30:00Z").toEpochMilli())
    private val repo = object : CatalogRepository {
        override suspend fun current() = menu
        override suspend fun refresh() = RefreshResult.REQUEST_FAILED
    }

    private var writes = 0
    private var failSale = false
    private fun model(): CatalogViewModel {
        val clock = BusinessClock { time }
        val store = PaidSaleStore { cart, _, _, payment ->
            writes++
            if (failSale) throw java.io.IOException("Disk full")
            carts.save(null)
            Checkout(cart.id, payment.amountPoisha, listOf(payment), "receipt", UploadState.PENDING)
        }
        val payments = io.mockk.mockk<CheckoutPayments>()
        io.mockk.coEvery { payments.pending() } returns null
        return CatalogViewModel(repo, carts, clock, CashCheckout(store, clock), payments)
    }

    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    @Test
    fun offlineCartSurvivesMissingTimeAndCanRecover() = runTest(dispatcher) {
        val known = time
        time = null
        val model = model()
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
        val model = model()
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
    fun matchingAdditionsMergeAndReviewRefreshesTime() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        repeat(2) {
            model.open("latte")
            model.edit(ItemSelection("latte", "regular"))
            model.save()
        }
        runCurrent()
        val before = model.status.value.quote!!
        assertEquals(2, before.lines.single().priced.line.quantity)
        assertEquals(2, carts.load()!!.lines.single().quantity)
        time = BusinessTime(Instant.parse("2026-11-20T11:00:00Z").toEpochMilli())
        model.review()
        runCurrent()
        assertTrue(model.status.value.reviewing)
        assertEquals(before.payablePoisha, model.status.value.previousTotal)
        assertEquals(46_200L, model.status.value.quote?.payablePoisha)
    }

    @Test
    fun restartRestoresLastEditCouponAndStableClientId() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        model.open("latte")
        model.edit(ItemSelection("latte", "regular", mapOf("oat" to 1)))
        model.save()
        val firstId = model.status.value.cartId
        assertNotNull(firstId)
        model.changeQuantity(0, 2)
        model.applyCoupon("DEVS10")
        runCurrent()
        val restored = model()
        runCurrent()
        val state = restored.status.value
        assertEquals(firstId, state.cartId)
        assertEquals(2, state.lines.single().quantity)
        assertEquals("DEVS10", state.coupon)
        assertEquals(model.status.value.quote, state.quote)
        restored.remove(0)
        runCurrent()
        assertNull(carts.load())
    }

    @Test
    fun blockedReviewAndRetryOnStorageFailure() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        carts.fail = true
        model.open("brownie")
        model.save()
        runCurrent()
        model.review()
        runCurrent()
        assertNotNull(model.status.value.storageError)
        assertFalse(model.status.value.reviewing)
        carts.fail = false
        model.refresh()
        runCurrent()
        assertNull(model.status.value.storageError)
        assertEquals(model.status.value.cartId, carts.load()?.id)
    }

    @Test
    fun differentConfigurationsStaySeparateUntilEditedToMatch() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        val regular = ItemSelection("latte", "regular", mapOf("extra-shot" to 1))
        val large = regular.copy(sizeId = "large")
        val double = regular.copy(optionQuantities = mapOf("extra-shot" to 2))
        for (item in listOf(regular, large, double)) {
            model.open("latte")
            model.edit(item)
            model.save()
        }
        assertEquals(3, model.status.value.lines.size)
        model.open("latte", 2)
        model.edit(regular)
        model.draftQuantity(3)
        model.save()
        runCurrent()
        val lines = model.status.value.lines
        assertEquals(listOf(regular, large), lines.map { it.selection })
        assertEquals(listOf(4, 1), lines.map { it.quantity })
        assertEquals(lines, carts.load()!!.lines)
    }

    @Test
    fun restoresLegacyDuplicatesIgnoringOptionOrderAndZeroQuantities() = runTest(dispatcher) {
        val first = ItemSelection("latte", "large", mapOf("oat" to 1, "vanilla" to 1))
        val second = first.copy(optionQuantities = mapOf("vanilla" to 1, "oat" to 1, "almond" to 0))
        carts.saved = Cart("legacy", listOf(OrderLine(first, 2), OrderLine(second, 3)), "")
        val model = model()
        runCurrent()
        assertEquals(OrderLine(first, 5), model.status.value.lines.single())
        assertEquals(5, model.status.value.quote!!.lines.single().priced.line.quantity)
    }

    @Test
    fun cashRetryPreservesCartAndIgnoresRepeatedTaps() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        model.open("brownie")
        model.save()
        runCurrent()
        model.review()
        runCurrent()
        model.enterAmount("125.99")
        model.checkout.confirm()
        runCurrent()
        assertEquals(0, writes)
        model.enterAmount("126")
        failSale = true
        model.checkout.confirm()
        model.checkout.confirm()
        model.dismissReview()
        assertTrue(model.status.value.submitting)
        assertNull(model.status.value.paid)
        runCurrent()
        assertEquals(1, writes)
        assertNotNull(carts.saved)
        assertNotNull(model.status.value.paymentError)
        assertEquals("126", model.status.value.amountInput)
        failSale = false
        model.checkout.confirm()
        model.checkout.confirm()
        runCurrent()
        assertEquals(2, writes)
        assertEquals(0L, model.status.value.paid!!.tender!!.changePoisha)
        assertTrue(model.status.value.lines.isEmpty())
        assertNull(model.status.value.cartId)
    }

    @Test
    fun changedPriceOrLostTimeStopsPayment() = runTest(dispatcher) {
        val model = model()
        runCurrent()
        model.open("latte")
        model.edit(ItemSelection("latte", "regular"))
        model.save()
        runCurrent()
        model.review()
        runCurrent()
        val before = model.status.value.quote!!
        model.enterAmount("250")
        time = BusinessTime(Instant.parse("2026-11-20T11:00:00Z").toEpochMilli())
        model.checkout.confirm()
        runCurrent()
        assertEquals(before.payablePoisha, model.status.value.previousTotal)
        assertEquals(23_100L, model.status.value.quote!!.payablePoisha)
        assertEquals("", model.status.value.amountInput)
        model.enterAmount("250")
        time = null
        model.checkout.confirm()
        runCurrent()
        assertNull(model.status.value.quote)
        assertFalse(model.status.value.reviewing)
        assertNotNull(carts.saved)
        assertEquals(0, writes)
    }
}
