package com.monjur.cafepos.presentation.common.formatter

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {
    @Test
    fun formatsExactPoishaWithTwoDecimalPlaces() {
        assertEquals("0.00 BDT", formatBdt(0))
        assertEquals("0.05 BDT", formatBdt(5))
        assertEquals("620.00 BDT", formatBdt(62_000))
        assertEquals("1,094.31 BDT", formatBdt(109_431))
        assertEquals("92,233,720,368,547,758.07 BDT", formatBdt(Long.MAX_VALUE))
    }
}
