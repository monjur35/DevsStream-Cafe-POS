package com.monjur.cafepos.domain.pricing

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.time.BusinessTime

data class PromotedLine(
    val priced: PricedLine,
    val freeUnits: Int,
    val happyHourPoisha: Long
) {
    val cheapestFreePoisha = Math.multiplyExact(priced.unitPricePoisha, freeUnits.toLong())
}

data class PricedOrder internal constructor(
    val catalogVersion: Int,
    val serverTime: BusinessTime,
    val lines: List<PromotedLine>,
    val cheapestFreeId: String,
    val happyHourId: String,
    val grossPoisha: Long,
    val cheapestFreePoisha: Long,
    val happyHourPoisha: Long,
    val subtotalPoisha: Long,
    val discount: OrderDiscount,
    val discountedSubtotalPoisha: Long,
    val vatPoisha: Long,
    val beforeRoundingPoisha: Long,
    val payablePoisha: Long
) {
    val roundingAdjustmentPoisha = payablePoisha - beforeRoundingPoisha
}

fun priceOrder(
    lines: List<OrderLine>,
    catalog: Catalog,
    coupon: String?,
    serverTime: BusinessTime
): PricedOrder {
    val promotions = catalog.promotions
    val priced = lines.map { priceLine(it, catalog) }
    val free = promotions.cheapestFree.allocate(priced)
    val breakdown = priced.mapIndexed { index, line ->
        PromotedLine(line, free[index], promotions.happyHour.discountFor(line, serverTime))
    }

    val gross = breakdown.sumExact { it.priced.lineTotalPoisha }
    val cheapestFree = breakdown.sumExact { it.cheapestFreePoisha }
    val happyHour = breakdown.sumExact { it.happyHourPoisha }
    val subtotal = gross - cheapestFree - happyHour
    require(subtotal >= 0) { "Promotions exceed the order amount." }
    val discount = promotions.chooseDiscount(subtotal, coupon, serverTime)
    val discounted = subtotal - discount.amountPoisha
    val vat = percentagePoisha(discounted, catalog.vatPercent)
    val beforeRounding = Math.addExact(discounted, vat)

    return PricedOrder(
        catalogVersion = catalog.version,
        serverTime = serverTime,
        lines = breakdown,
        cheapestFreeId = promotions.cheapestFree.id,
        happyHourId = promotions.happyHour.id,
        grossPoisha = gross,
        cheapestFreePoisha = cheapestFree,
        happyHourPoisha = happyHour,
        subtotalPoisha = subtotal,
        discount = discount,
        discountedSubtotalPoisha = discounted,
        vatPoisha = vat,
        beforeRoundingPoisha = beforeRounding,
        payablePoisha = roundToWholeBdtPoisha(beforeRounding)
    )
}

private inline fun List<PromotedLine>.sumExact(amount: (PromotedLine) -> Long): Long =
    fold(0L) { total, line -> Math.addExact(total, amount(line)) }
