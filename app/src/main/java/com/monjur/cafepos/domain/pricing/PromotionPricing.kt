package com.monjur.cafepos.domain.pricing

import com.monjur.cafepos.domain.catalog.CheapestFree
import com.monjur.cafepos.domain.catalog.HappyHour
import com.monjur.cafepos.domain.catalog.Promotions
import com.monjur.cafepos.domain.time.BusinessTime

// Sort line indices so free units can be assigned without expanding quantities or reordering the cart.
internal fun CheapestFree.allocate(lines: List<PricedLine>): IntArray {
    require(unitsPerFreeItem > 0)
    val eligible = lines.indices.filter { lines[it].categoryId == categoryId }
    var remaining = eligible.sumOf { lines[it].line.quantity.toLong() } / unitsPerFreeItem
    val free = IntArray(lines.size)
    for (index in eligible.sortedBy { lines[it].unitPricePoisha }) {
        if (remaining == 0L) break
        val units = minOf(remaining, lines[index].line.quantity.toLong()).toInt()
        free[index] = units
        remaining -= units
    }
    return free
}

internal fun HappyHour.discountFor(line: PricedLine, time: BusinessTime): Long {
    require(zoneId == BusinessTime.zone.id) { "Happy hour must use the business timezone." }
    if (line.categoryId != categoryId || time.minuteOfDay !in startMinute until endMinute) return 0L
    return percentagePoisha(line.lineTotalPoisha, percent)
}

enum class CouponStatus { NOT_ENTERED, INVALID_CODE, EXPIRED, OUTRANKED, APPLIED }

data class OrderDiscount(
    val thresholdPoisha: Long,
    val uncappedCouponPoisha: Long,
    val couponPoisha: Long,
    val couponStatus: CouponStatus,
    val appliedId: String?
) {
    val amountPoisha = maxOf(thresholdPoisha, couponPoisha)
}

internal fun Promotions.chooseDiscount(
    subtotal: Long,
    code: String?,
    time: BusinessTime
): OrderDiscount {
    val qualifies = subtotal >= threshold.minimumPoisha
    val fixed = if (qualifies) threshold.amountPoisha else 0L
    val rejection = when {
        code.isNullOrBlank() -> CouponStatus.NOT_ENTERED
        code != coupon.code -> CouponStatus.INVALID_CODE
        time.epochMillis >= coupon.expiresAtEpochMillis -> CouponStatus.EXPIRED
        else -> null
    }
    val raw = if (rejection == null) percentagePoisha(subtotal, coupon.percent) else 0L
    val capped = minOf(raw, coupon.capPoisha)
    val useCoupon = rejection == null && (!qualifies || capped > fixed)
    return OrderDiscount(
        thresholdPoisha = fixed,
        uncappedCouponPoisha = raw,
        couponPoisha = capped,
        couponStatus = rejection ?: if (useCoupon) CouponStatus.APPLIED else CouponStatus.OUTRANKED,
        appliedId = when {
            useCoupon -> coupon.id
            qualifies -> threshold.id
            else -> null
        }
    )
}
