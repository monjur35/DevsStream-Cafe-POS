package com.monjur.cafepos.domain.order

class CashTender private constructor(val receivedPoisha: Long, val duePoisha: Long) {
    val shortfallPoisha = (duePoisha - receivedPoisha).coerceAtLeast(0)
    val changePoisha = (receivedPoisha - duePoisha).coerceAtLeast(0)
    val appliedPoisha = if (shortfallPoisha == 0L) duePoisha else 0L

    companion object {
        private val amount = Regex("""([0-9]+)(?:[.]([0-9]{1,2}))?""")

        fun parse(input: String, duePoisha: Long): CashTender? {
            if (duePoisha <= 0) return null
            val match = amount.matchEntire(input.trim()) ?: return null
            val (whole, fraction) = match.destructured
            val received = (whole + fraction.padEnd(2, '0')).toLongOrNull() ?: return null
            return if (received > 0) CashTender(received, duePoisha) else null
        }
    }
}
