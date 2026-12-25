package com.monjur.cafepos.domain.pricing

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.data.catalog.BootClock
import com.monjur.cafepos.data.catalog.ServerAnchor
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.Product
import com.monjur.cafepos.domain.time.BusinessTime
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OrderPricingTest {
    private val menu = CafeCatalog.initial
    private val latte = ItemSelection(
        "latte", "large", mapOf("oat" to 1, "extra-shot" to 1, "vanilla" to 1)
    )
    private val cart = listOf(
        OrderLine(latte, 2),
        OrderLine(ItemSelection("croissant"), 2),
        OrderLine(ItemSelection("brownie"), 2)
    )

    private fun time(local: String) = BusinessTime(
        LocalDateTime.parse(local).atZone(BusinessTime.zone).toInstant().toEpochMilli()
    )

    private val afternoon = time("2026-11-20T15:30")
    private fun quote(local: String) = priceOrder(cart, menu, "DEVS10", time(local))

    private fun checkCart(order: PricedOrder, happyHour: Long) {
        assertEquals(listOf(82_000L, 30_000L, 24_000L), order.lines.map { it.priced.lineTotalPoisha })
        assertEquals(listOf(0, 0, 1), order.lines.map { it.freeUnits })
        assertEquals(listOf(happyHour, 0L, 0L), order.lines.map { it.happyHourPoisha })
        assertEquals(136_000L, order.grossPoisha)
        assertEquals(12_000L, order.cheapestFreePoisha)
        assertEquals(happyHour, order.happyHourPoisha)
        assertEquals(124_000L - happyHour, order.subtotalPoisha)
        assertEquals(8_000L, order.discount.thresholdPoisha)
    }

    private fun checkAfternoon(order: PricedOrder) {
        checkCart(order, 8_200L)
        assertEquals(OrderDiscount(8_000, 11_580, 11_580, CouponStatus.APPLIED, "C1"), order.discount)
        assertEquals(104_220L, order.discountedSubtotalPoisha)
        assertEquals(5_211L, order.vatPoisha)
        assertEquals(109_431L, order.beforeRoundingPoisha)
        assertEquals(-31L, order.roundingAdjustmentPoisha)
        assertEquals(109_400L, order.payablePoisha)
    }

    @Test
    fun tc06CouponWinsDuringHappyHour() {
        checkAfternoon(priceOrder(cart, menu, "DEVS10", afternoon))
    }

    @Test
    fun extraBrownieOnTc06() {
        val updated = cart.map { line ->
            if (line.selection.productId == "brownie") line.copy(quantity = line.quantity + 1) else line
        }
        val order = priceOrder(updated, menu, "DEVS10", afternoon)
        println("Q6 poisha: gross=${order.grossPoisha}, P1=${order.cheapestFreePoisha}, " +
            "P2=${order.happyHourPoisha}, subtotal=${order.subtotalPoisha}, " +
            "coupon=${order.discount.amountPoisha}, VAT=${order.vatPoisha}, payable=${order.payablePoisha}")
        assertEquals(1, order.lines.sumOf { it.freeUnits })
        assertEquals(12_000L, order.cheapestFreePoisha)
        assertEquals(12_000L, order.discount.amountPoisha)
        assertEquals(121_600L, order.payablePoisha)
    }

    @Test
    fun tc07HappyHourEndsAndCouponHitsCap() {
        val order = quote("2026-11-20T17:00:00")
        checkCart(order, 0L)
        assertEquals(OrderDiscount(8_000, 12_400, 12_000, CouponStatus.APPLIED, "C1"), order.discount)
        assertEquals(112_000L, order.discountedSubtotalPoisha)
        assertEquals(5_600L, order.vatPoisha)
        assertEquals(117_600L, order.beforeRoundingPoisha)
        assertEquals(117_600L, order.payablePoisha)
    }

    @Test
    fun tc08ExpiredCouponLeavesThresholdDiscount() {
        val order = quote("2026-12-01T15:30")
        checkCart(order, 8_200L)
        assertEquals(OrderDiscount(8_000, 0, 0, CouponStatus.EXPIRED, "T1"), order.discount)
        assertEquals(107_800L, order.discountedSubtotalPoisha)
        assertEquals(5_390L, order.vatPoisha)
        assertEquals(113_190L, order.beforeRoundingPoisha)
        assertEquals(10L, order.roundingAdjustmentPoisha)
        assertEquals(113_200L, order.payablePoisha)
    }

    @Test
    fun tc09RestoredTimeDeterminesBusinessDayAndPrice() {
        val phone = object : BootClock {
            val wallTime = time("2026-11-19T09:00")
            override val bootCount = 42
            override fun elapsedMillis() = 70_000L
        }
        val anchor = ServerAnchor(afternoon.epochMillis - 60_000, 10_000, 42)
        val restored = BusinessTime(checkNotNull(anchor.estimate(phone, restored = true)))
        val order = priceOrder(cart, menu, "DEVS10", restored)
        assertEquals(LocalDate.of(2026, 11, 19), phone.wallTime.date)
        assertEquals(LocalDate.of(2026, 11, 20), order.serverTime.date)
        checkAfternoon(order)
    }

    @Test
    fun happyHourBoundaries() {
        assertEquals(0L, quote("2026-11-20T14:59:59").happyHourPoisha)
        checkAfternoon(quote("2026-11-20T15:00:00"))
        checkAfternoon(quote("2026-11-20T16:59:59"))
        assertEquals(0L, quote("2026-11-20T17:00:00").happyHourPoisha)
    }

    @Test
    fun couponExpiresExactlyAtMidnightInDhaka() {
        assertEquals(CouponStatus.APPLIED, quote("2026-11-30T23:59:59.999").discount.couponStatus)
        assertEquals(CouponStatus.EXPIRED, quote("2026-12-01T00:00:00").discount.couponStatus)
        assertEquals(CouponStatus.INVALID_CODE, priceOrder(cart, menu, "UNKNOWN", afternoon).discount.couponStatus)
    }

    @Test
    fun globallyCheapestUnitsAcrossMixedLines() {
        for ((count, expected) in mapOf(2 to 0L, 3 to 12_000L, 5 to 12_000L, 6 to 27_000L)) {
            val lines = listOf(
                OrderLine(ItemSelection("croissant"), count - 1),
                OrderLine(ItemSelection("brownie"), 1)
            )
            val result = priceOrder(lines, menu, null, afternoon)
            assertEquals(expected, result.cheapestFreePoisha)
            assertEquals(count, result.lines.sumOf { it.priced.line.quantity })
        }
        val six = priceOrder(listOf(cart[1], cart[2].copy(quantity = 4)), menu, null, afternoon)
        assertEquals(listOf(0, 2), six.lines.map { it.freeUnits })
    }

    private val custom = OrderLine(ItemSelection("custom"), 1)
    private fun customMenu(price: Long, category: String = "FOOD") =
        menu.copy(products = mapOf("custom" to Product("Sample", category, price)))

    @Test
    fun thresholdUsesSubtotalAfterPromotionsAndIncludesExactMinimum() {
        val below = priceOrder(listOf(custom), customMenu(99_999), null, afternoon)
        assertNull(below.discount.appliedId)
        assertEquals(CouponStatus.NOT_ENTERED, below.discount.couponStatus)
        val exact = priceOrder(listOf(custom), customMenu(100_000), null, afternoon)
        assertEquals("T1", exact.discount.appliedId)
        val reduced = priceOrder(listOf(custom), customMenu(100_000, "BEVERAGE"), null, afternoon)
        assertNull(reduced.discount.appliedId)
    }

    @Test
    fun configuredThresholdWinsEqualOrSmallerCouponAndIdsAreDataDriven() {
        val promotions = menu.promotions.copy(
            threshold = menu.promotions.threshold.copy(id = "fixed", minimumPoisha = 70_000)
        )
        for (price in listOf(70_000L, 80_000L)) {
            val result = priceOrder(listOf(custom), customMenu(price).copy(promotions = promotions), "DEVS10", afternoon)
            assertEquals("fixed", result.discount.appliedId)
            assertEquals(CouponStatus.OUTRANKED, result.discount.couponStatus)
            assertEquals(8_000L, result.discount.amountPoisha)
        }
    }

    @Test
    fun percentageRoundingHappensOnEachBeverageLine() {
        val tiny = customMenu(105, "BEVERAGE")
        val split = priceOrder(listOf(custom, custom), tiny, null, afternoon)
        val combined = priceOrder(listOf(custom.copy(quantity = 2)), tiny, null, afternoon)
        assertEquals(22L, split.happyHourPoisha)
        assertEquals(21L, combined.happyHourPoisha)
    }

    @Test
    fun roundsVatBeforePayableAndWholeBdtHalfUp() {
        val order = priceOrder(listOf(custom), customMenu(94_050), null, afternoon)
        assertEquals(4_703L, order.vatPoisha)
        assertEquals(98_753L, order.beforeRoundingPoisha)
        assertEquals(98_800L, order.payablePoisha)
        assertEquals(100L, roundToWholeBdtPoisha(149))
        assertEquals(200L, roundToWholeBdtPoisha(150))
        assertEquals(200L, roundToWholeBdtPoisha(151))
    }

    @Test
    fun overflowNeverWrapsTheOrderTotal() {
        assertThrows(ArithmeticException::class.java) {
            priceOrder(listOf(custom, custom), customMenu(Long.MAX_VALUE), null, afternoon)
        }
        assertThrows(ArithmeticException::class.java) {
            priceOrder(listOf(custom), customMenu(Long.MAX_VALUE), null, afternoon)
        }
    }
}
