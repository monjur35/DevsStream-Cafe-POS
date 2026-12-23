package com.monjur.cafepos.domain.order

import org.junit.Assert.*
import org.junit.Test

class CashTenderTest {
    @Test fun rejectsInvalidCashAndBalances() {
        for (text in listOf("", "-1", "0", "10.001", "1e3", "1,000", "92233720368547758.08")) {
            assertNull(text, CashTender.parse(text, 100))
        }
        assertNull(CashTender.parse("1", 0))
        assertNull(CashTender.parse("1", -1))
    }

    @Test fun fractionalAmountsAreExactAndShortCashIsNeverApplied() {
        val short = CashTender.parse("10.09", 1010)!!
        assertEquals(1L, short.shortfallPoisha)
        assertEquals(0L, short.appliedPoisha)
        assertEquals(1010L, CashTender.parse("10.1", 1010)!!.appliedPoisha)
        val excess = CashTender.parse(" 11 ", 1010)!!
        assertEquals(90L, excess.changePoisha)
        assertEquals(1010L, excess.appliedPoisha)
    }
}
