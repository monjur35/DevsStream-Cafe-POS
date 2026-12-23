package com.monjur.cafepos.domain.order

import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.pricing.OrderLine

/** Combine matching configurations in first-added order, before per-line pricing. */
fun List<OrderLine>.mergeCartLines(): List<OrderLine> {
    val positions = mutableMapOf<ItemSelection, Int>()
    val merged = mutableListOf<OrderLine>()
    for (line in this) {
        val selection = line.selection.copy(
            optionQuantities = line.selection.optionQuantities.filterValues { it != 0 }
        )
        val index = positions[selection]
        // Preserve all units if a legacy cart exceeds the capacity of one line.
        if (index == null || merged[index].quantity > Int.MAX_VALUE - line.quantity) {
            positions[selection] = merged.size
            merged.add(OrderLine(selection, line.quantity))
        } else {
            merged[index] = OrderLine(selection, merged[index].quantity + line.quantity)
        }
    }
    return merged
}
