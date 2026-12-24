package com.monjur.cafepos.domain.report

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class DailySales(
    val payablePoisha: Long,
    val orderCount: Long,
    val cashPoisha: Long,
    val cardPoisha: Long,
    val topItem: String?,
    val topUnits: Long,
    val unsynced: Long
)

interface SalesReports {
    fun observe(day: LocalDate): Flow<DailySales>
    val sampleDay: LocalDate
    fun sample(): Flow<DailySales>
}
