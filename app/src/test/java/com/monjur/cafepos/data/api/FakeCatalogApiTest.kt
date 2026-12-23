package com.monjur.cafepos.data.api

import com.monjur.cafepos.domain.catalog.CatalogSource
import com.monjur.cafepos.domain.catalog.ModifierGroup
import com.monjur.cafepos.domain.catalog.PricedChoice
import com.monjur.cafepos.domain.catalog.Product
import com.monjur.cafepos.domain.catalog.RuleKind
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeCatalogApiTest {
    private val api = FakeCatalogApi({ 123L }) { CallBehavior(0, false) }
    private val source: CatalogSource = api

    @Test
    fun initialCatalogDescribesProductsAndAllowedGroups() = runTest {
        val catalog = source.getCatalog().catalog
        assertEquals(1, catalog.version)
        assertEquals(
            mapOf(
                "americano" to 18_000L, "latte" to 22_000L, "iced-tea" to 12_000L,
                "chicken-sandwich" to 32_000L, "veg-wrap" to 26_000L,
                "croissant" to 15_000L, "brownie" to 12_000L
            ),
            catalog.products.mapValues { it.value.basePoisha }
        )
        assertEquals(listOf("Syrup"), catalog.groupsFor("iced-tea").map { it.name })
        assertEquals(listOf("Milk", "Shots", "Syrup"), catalog.groupsFor("latte").map { it.name })
        assertTrue(catalog.groupsFor("brownie").isEmpty())
        assertEquals(5_000L, catalog.products.getValue("latte").sizes.getValue("large").extraPoisha)
        assertEquals(2, catalog.groups.getValue("shots").max)
        assertEquals(2, catalog.groups.getValue("syrup").maxDistinct)
        assertEquals(1, catalog.groups.getValue("syrup").maxPerOption)
        assertEquals(RuleKind.REQUIRES_ANY, catalog.rules.single { it.id == "R1" }.kind)
        assertEquals(setOf("caramel"), catalog.rules.single { it.id == "R2" }.relatedOptionIds)
        assertEquals(3, catalog.promotions.cheapestFree.unitsPerFreeItem)
        assertEquals(900, catalog.promotions.happyHour.startMinute)
        assertEquals(1020, catalog.promotions.happyHour.endMinute)
        assertEquals(100_000L, catalog.promotions.threshold.minimumPoisha)
        assertEquals(12_000L, catalog.promotions.coupon.capPoisha)
        assertEquals(5, catalog.vatPercent)
    }

    @Test
    fun newVersionPreservesPreviousSnapshot() = runTest {
        val before = source.getCatalog().catalog
        api.switchToVersionTwo()
        val after = source.getCatalog().catalog
        assertEquals(2, after.version)
        assertEquals(22_000L, before.products.getValue("latte").basePoisha)
        assertEquals(24_000L, after.products.getValue("latte").basePoisha)
        assertEquals(before.products - "latte", after.products - "latte")
    }

    @Test
    fun sameConsumerResolvesReplacementIdsPricesAndLimits() = runTest {
        val replacement = source.getCatalog().catalog.copy(
            version = 8,
            products = mapOf("p42" to Product("Cocoa", "DRINK", 9_500, groupIds = listOf("g9"))),
            groups = mapOf("g9" to ModifierGroup("Extras", mapOf("o7" to PricedChoice("Ice", 125)), max = 4)),
            rules = emptyList()
        )
        api.replaceCatalog(replacement)
        val result = source.getCatalog().catalog
        val id = result.products.keys.single()
        val group = result.groupsFor(id).single()
        assertEquals(9_500L, result.products.getValue(id).basePoisha)
        assertEquals(4, group.max)
        assertEquals(125L, group.options.getValue("o7").extraPoisha)
    }

    @Test
    fun failureAndRecoveryUseVirtualTimeAndResponseTimestamp() = runTest {
        var fail = true
        val fake = FakeCatalogApi({ 10_000L + testScheduler.currentTime }) {
            CallBehavior(if (fail) 300 else 2_000, fail)
        }
        val failure = runCatching { fake.getCatalog() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(300L, testScheduler.currentTime)
        fail = false
        assertEquals(12_300L, fake.getCatalog().serverTimeEpochMillis)
    }

    @Test
    fun simulatedCallsStayWithinBoundsAndIncludeBothOutcomes() {
        val random = Random(42)
        val calls = List(1000) { CallBehavior.simulated(random) }
        assertTrue(calls.all { it.latencyMillis in 300L..2_000L })
        assertTrue(calls.any { it.fail })
        assertTrue(calls.any { !it.fail })
    }
}
