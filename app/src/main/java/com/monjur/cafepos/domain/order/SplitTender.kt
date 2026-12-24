package com.monjur.cafepos.domain.order

private val decimalBdt = Regex("""([0-9]+)(?:[.]([0-9]{1,2}))?""")

internal fun parsePositivePoisha(input: String): Long? {
    val match = decimalBdt.matchEntire(input.trim()) ?: return null
    val (whole, fraction) = match.destructured
    return (whole + fraction.padEnd(2, '0')).toLongOrNull()?.takeIf { it > 0 }
}

class SplitTender private constructor(val cardPoisha: Long, val cashPoisha: Long) {
    companion object {
        fun parse(input: String, balance: Long): SplitTender? {
            val card = parsePositivePoisha(input) ?: return null
            if (card >= balance) return null
            return SplitTender(card, balance - card)
        }
    }
}
