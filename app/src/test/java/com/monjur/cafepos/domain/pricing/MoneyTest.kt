package com.monjur.cafepos.domain.pricing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MoneyTest {
    @Test
    fun roundsBelowAtAndAboveHalfPoisha() {
        assertEquals(0L, percentagePoisha(49, 1))
        assertEquals(1L, percentagePoisha(50, 1))
        assertEquals(1L, percentagePoisha(51, 1))
        assertEquals(4_703L, percentagePoisha(94_050, 5))
    }

    @Test
    fun handlesLargeAmountsWithoutMultiplicationOverflow() {
        assertEquals(0L, percentagePoisha(Long.MAX_VALUE, 0))
        assertEquals(Long.MAX_VALUE, percentagePoisha(Long.MAX_VALUE, 100))
        assertEquals(Long.MAX_VALUE / 2 + 1, percentagePoisha(Long.MAX_VALUE, 50))
    }

    @Test
    fun rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException::class.java) { percentagePoisha(-1, 5) }
        assertThrows(IllegalArgumentException::class.java) { percentagePoisha(1, -1) }
        assertThrows(IllegalArgumentException::class.java) { percentagePoisha(1, 101) }
    }
}
