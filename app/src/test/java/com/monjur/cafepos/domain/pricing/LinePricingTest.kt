package com.monjur.cafepos.domain.pricing

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinePricingTest {
    private val menu = CafeCatalog.initial
    private val x = ItemSelection(
        "latte", "large", mapOf("oat" to 1, "extra-shot" to 1, "vanilla" to 1)
    )
    private val y = ItemSelection(
        "americano", "regular", mapOf("extra-shot" to 2, "caramel" to 1)
    )
    private val z = ItemSelection("iced-tea", "large", mapOf("vanilla" to 1))

    @Test
    fun tc05ConfiguredUnitPrices() {
        assertEquals(41_000L, priceLine(OrderLine(x, 1), menu).unitPricePoisha)
        assertEquals(31_000L, priceLine(OrderLine(y, 1), menu).unitPricePoisha)
        assertEquals(18_000L, priceLine(OrderLine(z, 1), menu).unitPricePoisha)
    }

    @Test
    fun twoDrinksWithTwoShotsEach() {
        val result = priceLine(OrderLine(y, 2), menu)
        assertEquals(18_000L, result.basePoisha)
        assertEquals(0L, result.sizePoisha)
        val shots = result.options.single { it.optionId == "extra-shot" }
        assertEquals(2, shots.quantityPerUnit)
        assertEquals(5_000L, shots.priceEachPoisha)
        assertEquals(10_000L, shots.chargePerUnitPoisha)
        assertEquals(31_000L, result.unitPricePoisha)
        assertEquals(62_000L, result.lineTotalPoisha)
    }

    @Test
    fun zeroExtrasAndUnsizedProducts() {
        val plain = ItemSelection("latte", "large", mapOf("vanilla" to 0))
        val result = priceLine(OrderLine(plain, 1), menu)
        assertTrue(result.options.isEmpty())
        assertEquals(5_000L, result.sizePoisha)
        assertEquals(27_000L, result.unitPricePoisha)
        val bakery = priceLine(OrderLine(ItemSelection("brownie"), 3), menu)
        assertEquals("BAKERY", bakery.categoryId)
        assertEquals(36_000L, bakery.lineTotalPoisha)
    }

    @Test
    fun usesSuppliedCatalogAndPreservesExistingPrice() {
        val line = OrderLine(x, 2)
        val original = priceLine(line, menu)
        assertEquals(86_000L, priceLine(line, CafeCatalog.versionTwo()).lineTotalPoisha)
        assertEquals(82_000L, original.lineTotalPoisha)
    }

    @Test
    fun invalidSelectionsAndQuantitiesCannotBePriced() {
        for (item in listOf(ItemSelection("removed"), ItemSelection("latte"),
            y.copy(optionQuantities = mapOf("extra-shot" to 3)))) {
            assertThrows(IllegalArgumentException::class.java) { priceLine(OrderLine(item, 1), menu) }
        }
        for (quantity in listOf(0, -1)) {
            assertThrows(IllegalArgumentException::class.java) { OrderLine(x, quantity) }
        }
    }

    @Test
    fun fractionalBdtIsPreservedAndOverflowIsRejected() {
        val line = OrderLine(ItemSelection("new"), 2)
        fun price(amount: Long) = priceLine(
            line, menu.copy(products = mapOf("new" to Product("New", "food", amount)))
        )
        assertEquals(206L, price(103).lineTotalPoisha)
        assertThrows(ArithmeticException::class.java) { price(Long.MAX_VALUE) }
        assertThrows(ArithmeticException::class.java) { OptionCharge("extra", 2, Long.MAX_VALUE) }
        val latte = menu.products.getValue("latte").copy(basePoisha = Long.MAX_VALUE)
        assertThrows(ArithmeticException::class.java) {
            priceLine(OrderLine(x, 1), menu.copy(products = mapOf("latte" to latte)))
        }
    }
}
