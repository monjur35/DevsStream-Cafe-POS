package com.monjur.cafepos.domain.pricing

const val POISHA_PER_BDT = 100L

/** Round a non-negative percentage amount half-up to the nearest poisha. */
fun percentagePoisha(amountPoisha: Long, percent: Int): Long {
    require(amountPoisha >= 0) { "Amount cannot be negative." }
    require(percent in 0..100) { "Percentage must be between 0 and 100." }

    // Split before multiplying so even 100% of Long.MAX_VALUE fits.
    val whole = (amountPoisha / 100) * percent
    val remainder = (amountPoisha % 100) * percent
    return whole + (remainder + 50) / 100
}

/** Round once at checkout, keeping the result in poisha like every other amount. */
fun roundToWholeBdtPoisha(amountPoisha: Long): Long {
    require(amountPoisha >= 0) { "Amount cannot be negative." }
    val fraction = amountPoisha % POISHA_PER_BDT
    val floor = amountPoisha - fraction
    return if (fraction >= POISHA_PER_BDT / 2) Math.addExact(floor, POISHA_PER_BDT) else floor
}
