package com.monjur.cafepos.domain.order

import org.junit.Assert.*
import org.junit.Test

class SplitTenderTest {
    @Test fun bothPortionsMustBePositive() {
        for (amount in listOf("", "-1", "0", "1.001", "1094", "1094.01", "1e2")) {
            assertNull(amount, SplitTender.parse(amount, 109400))
        }
    }

    @Test fun fractionalSplitPreservesEveryPoisha() {
        val split = SplitTender.parse("600.01", 109400)!!
        assertEquals(60001L, split.cardPoisha)
        assertEquals(49399L, split.cashPoisha)
        val tender = CashTender.parse("500", split.cashPoisha)!!
        assertEquals(601L, tender.changePoisha)
        assertEquals(109400L, tender.appliedPoisha + split.cardPoisha)
    }
}
