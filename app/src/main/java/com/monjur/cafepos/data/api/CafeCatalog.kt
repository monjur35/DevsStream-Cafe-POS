package com.monjur.cafepos.data.api

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.CheapestFree
import com.monjur.cafepos.domain.catalog.CouponDiscount
import com.monjur.cafepos.domain.catalog.HappyHour
import com.monjur.cafepos.domain.catalog.ModifierGroup
import com.monjur.cafepos.domain.catalog.OptionRule
import com.monjur.cafepos.domain.catalog.PricedChoice
import com.monjur.cafepos.domain.catalog.Product
import com.monjur.cafepos.domain.catalog.Promotions
import com.monjur.cafepos.domain.catalog.RuleKind
import com.monjur.cafepos.domain.catalog.ThresholdDiscount

internal object CafeCatalog {
    private fun sizes(largePoisha: Long) = mapOf(
        "regular" to PricedChoice("Regular", 0),
        "large" to PricedChoice("Large", largePoisha)
    )

    private val coffeeGroups = listOf("milk", "shots", "syrup")

    val initial = Catalog(
        version = 1,
        products = mapOf(
            "americano" to Product("Americano", "BEVERAGE", 18_000, sizes(4_000), coffeeGroups),
            "latte" to Product("Latte", "BEVERAGE", 22_000, sizes(5_000), coffeeGroups),
            "iced-tea" to Product("Iced Tea", "BEVERAGE", 12_000, sizes(3_000), listOf("syrup")),
            "chicken-sandwich" to Product("Chicken Sandwich", "FOOD", 32_000),
            "veg-wrap" to Product("Veg Wrap", "FOOD", 26_000),
            "croissant" to Product("Croissant", "BAKERY", 15_000),
            "brownie" to Product("Brownie", "BAKERY", 12_000)
        ),
        groups = mapOf(
            "milk" to ModifierGroup(
                "Milk",
                mapOf("oat" to PricedChoice("Oat", 6_000), "almond" to PricedChoice("Almond", 7_000)),
                max = 1
            ),
            "shots" to ModifierGroup(
                "Shots", mapOf("extra-shot" to PricedChoice("Extra shot", 5_000)), max = 2
            ),
            "syrup" to ModifierGroup(
                "Syrup",
                mapOf(
                    "vanilla" to PricedChoice("Vanilla", 3_000),
                    "caramel" to PricedChoice("Caramel", 3_000),
                    "hazelnut" to PricedChoice("Hazelnut", 3_500)
                ),
                maxDistinct = 2,
                maxPerOption = 1
            )
        ),
        rules = listOf(
            OptionRule("R1", RuleKind.REQUIRES_ANY, "hazelnut", setOf("oat", "almond")),
            OptionRule("R2", RuleKind.EXCLUDES, "almond", setOf("caramel"))
        ),
        promotions = Promotions(
            cheapestFree = CheapestFree("P1", "BAKERY", 3),
            happyHour = HappyHour("P2", "BEVERAGE", 10, 15 * 60, 17 * 60, "Asia/Dhaka"),
            threshold = ThresholdDiscount("T1", 100_000, 8_000),
            // 1 December 2026 at midnight in Dhaka.
            coupon = CouponDiscount("C1", "DEVS10", 10, 12_000, 1_796_061_600_000L)
        ),
        vatPercent = 5
    )

    fun versionTwo(): Catalog {
        val latte = initial.products.getValue("latte").copy(basePoisha = 24_000)
        return initial.copy(version = 2, products = initial.products + ("latte" to latte))
    }
}
