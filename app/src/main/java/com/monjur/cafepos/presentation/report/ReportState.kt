package com.monjur.cafepos.presentation.report

import com.monjur.cafepos.domain.report.DailySales
import java.time.LocalDate

data class ReportState(
    val day: LocalDate? = null,
    val sample: Boolean = false,
    val sales: DailySales? = null,
    val error: String? = null
)
