package com.monjur.cafepos.domain.order

class CashTender private constructor(val receivedPoisha: Long, val duePoisha: Long) {
    val shortfallPoisha = (duePoisha - receivedPoisha).coerceAtLeast(0)
    val changePoisha = (receivedPoisha - duePoisha).coerceAtLeast(0)
    val appliedPoisha = if (shortfallPoisha == 0L) duePoisha else 0L

    companion object {
        fun parse(input: String, duePoisha: Long): CashTender? {
            if (duePoisha <= 0) return null
            return CashTender(parsePositivePoisha(input) ?: return null, duePoisha)
        }
    }
}
