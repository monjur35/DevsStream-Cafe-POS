package com.monjur.cafepos.domain.time

import java.time.Instant
import java.time.ZoneId

data class BusinessTime(val epochMillis: Long) {
    val dhakaTime = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val date get() = dhakaTime.toLocalDate()
    val minuteOfDay get() = dhakaTime.hour * 60 + dhakaTime.minute

    companion object {
        val zone: ZoneId = ZoneId.of("Asia/Dhaka")
    }
}

fun interface BusinessClock {
    // No reliable server sample for this boot yet.
    suspend fun now(): BusinessTime?
}
