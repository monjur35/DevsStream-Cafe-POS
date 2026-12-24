package com.monjur.cafepos.data.report

import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.order.Cart
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.time.BusinessTime
import java.time.LocalDate
import java.time.LocalTime

internal object AppendixB {
    val day: LocalDate = LocalDate.of(2026, 11, 20)

    data class Sale(
        val cart: Cart,
        val time: BusinessTime,
        val byCard: Boolean = false,
        val splitCardPoisha: Long? = null
    )

    private fun time(hour: Int, minute: Int) = BusinessTime(
        day.atTime(LocalTime.of(hour, minute)).atZone(BusinessTime.zone).toInstant().toEpochMilli()
    )

    private fun line(
        product: String, quantity: Int, size: String? = null, vararg options: Pair<String, Int>
    ) = OrderLine(ItemSelection(product, size, options.toMap()), quantity)

    val sales = listOf(
        Sale(Cart("O1", listOf(
            line("americano", 1, "regular"), line("croissant", 1)
        ), ""), time(8, 40)),
        Sale(Cart("O2", listOf(
            line("latte", 2, "large", "oat" to 1), line("brownie", 3)
        ), ""), time(15, 10), byCard = true),
        Sale(Cart("O3", listOf(
            line("iced-tea", 3, "large"), line("chicken-sandwich", 2)
        ), "DEVS10"), time(16, 59), splitCardPoisha = 50_000),
        Sale(Cart("O4", listOf(
            line("americano", 1, "large", "oat" to 1, "extra-shot" to 2, "hazelnut" to 1),
            line("veg-wrap", 2), line("brownie", 1), line("croissant", 2)
        ), ""), time(17, 0), byCard = true),
        Sale(Cart("O5", listOf(
            line("latte", 1, "regular", "almond" to 1), line("veg-wrap", 1)
        ), "DEVS10"), time(11, 20)),
        Sale(Cart("O6", listOf(
            line("croissant", 6), line("americano", 2, "regular")
        ), ""), time(15, 45))
    )
}
