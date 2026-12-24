package com.monjur.cafepos.presentation.common.formatter

import com.monjur.cafepos.domain.pricing.POISHA_PER_BDT
import java.util.Locale

fun formatBdt(amountPoisha: Long): String {
    require(amountPoisha >= 0) { "Amount cannot be negative." }
    return String.format(
        Locale.US, "%,d.%02d BDT",
        amountPoisha / POISHA_PER_BDT,
        amountPoisha % POISHA_PER_BDT
    )
}
