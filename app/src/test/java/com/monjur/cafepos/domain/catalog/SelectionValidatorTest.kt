package com.monjur.cafepos.domain.catalog

import com.monjur.cafepos.data.api.CafeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionValidatorTest {
    private val menu = CafeCatalog.initial

    private fun errors(item: ItemSelection, catalog: Catalog = menu) =
        validate(item, catalog.products.getValue(item.productId), catalog)

    @Test
    fun tc01LatteRequiresSize() {
        val error = errors(ItemSelection("latte")).single()
        assertEquals("size", error.id)
        assertTrue(error.message.contains("size"))
    }

    @Test
    fun tc02AmericanoRejectsThreeShotsAndAcceptsTwo() {
        val item = ItemSelection("americano", "regular", mapOf("extra-shot" to 3))
        val error = errors(item).single()
        assertEquals("shots", error.id)
        assertTrue(error.message.contains("2"))
        assertTrue(errors(item.copy(optionQuantities = mapOf("extra-shot" to 2))).isEmpty())
    }

    @Test
    fun tc03HazelnutNeedsEitherMilk() {
        val item = ItemSelection("latte", "regular", mapOf("hazelnut" to 1, "oat" to 0))
        val error = errors(item).single()
        assertEquals("R1", error.id)
        assertTrue(error.message.contains("Oat or Almond"))
        for (milk in listOf("oat", "almond")) {
            assertTrue(errors(item.copy(optionQuantities = item.optionQuantities + (milk to 1))).isEmpty())
        }
    }

    @Test
    fun tc04ReportsBothSyrupLimitAndExclusion() {
        val item = ItemSelection("latte", "large",
            mapOf("almond" to 1, "caramel" to 1, "hazelnut" to 1, "vanilla" to 1))
        val violations = errors(item)
        assertEquals(listOf("syrup", "R2"), violations.map { it.id })
        assertTrue(violations.first().message.contains("different"))
        assertTrue(violations.last().message.contains("Caramel"))
    }

    @Test
    fun repeatedSyrupExceedsPerOptionLimitOnly() {
        val item = ItemSelection("latte", "large", mapOf("vanilla" to 2, "caramel" to 1))
        val error = errors(item).single()
        assertEquals("syrup", error.id)
        assertTrue(error.message.contains("Vanilla"))
    }

    @Test
    fun milkOnTeaCannotSatisfyHazelnutRule() {
        val item = ItemSelection("iced-tea", "regular", mapOf("oat" to 1, "hazelnut" to 1))
        assertEquals(listOf("milk", "R1"), errors(item).map { it.id })
    }

    @Test
    fun rejectsUnexpectedOrUnknownSizes() {
        assertTrue(errors(ItemSelection("brownie")).isEmpty())
        assertEquals("size", errors(ItemSelection("brownie", "large")).single().id)
        assertEquals("size", errors(ItemSelection("latte", "small")).single().id)
    }

    @Test
    fun invalidQuantitiesAndStaleOptionsDoNotCancelOtherErrors() {
        val item = ItemSelection("latte", optionQuantities =
            mapOf("extra-shot" to -1, "vanilla" to 0, "removed" to 1))
        assertEquals(listOf("size", "shots", "removed"), errors(item).map { it.id })
    }

    @Test
    fun replacementMenuEnforcesAllThreeLimitsIndependentlyWithoutOverflow() {
        val product = Product("Tea", "drink", 100, groupIds = listOf("extras"))
        val group = ModifierGroup("Extras", mapOf(
            "a" to PricedChoice("Ice", 0), "b" to PricedChoice("Sugar", 0)
        ), max = 4, maxDistinct = 1, maxPerOption = 3)
        val replacement = menu.copy(products = mapOf("tea" to product),
            groups = mapOf("extras" to group), rules = emptyList())
        val item = ItemSelection("tea", optionQuantities = mapOf("a" to Int.MAX_VALUE, "b" to 1))
        assertEquals(3, errors(item, replacement).size)
        assertTrue(errors(item.copy(optionQuantities = mapOf("a" to 3)), replacement).isEmpty())
    }
}
