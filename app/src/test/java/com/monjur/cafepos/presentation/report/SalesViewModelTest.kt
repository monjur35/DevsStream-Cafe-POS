package com.monjur.cafepos.presentation.report

import androidx.lifecycle.SavedStateHandle
import com.monjur.cafepos.domain.report.DailySales
import com.monjur.cafepos.domain.report.SalesReports
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModelTest {
    @Test fun todayReadsCorrectedTimeImmediatelyEvenWhenAlreadySelected() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val reports = object : SalesReports {
                override val sampleDay = LocalDate.of(2026, 11, 20)
                override fun observe(day: LocalDate) = flowOf(DailySales(0, 0, 0, 0, null, 0, 0))
                override fun sample() = observe(sampleDay)
            }
            var now = Instant.parse("2026-12-22T19:10:39Z")
            val model = SalesViewModel(reports, BusinessClock { BusinessTime(now.toEpochMilli()) }, SavedStateHandle())
            val subscription = model.state.launchIn(backgroundScope)
            runCurrent()
            assertEquals(LocalDate.of(2026, 12, 23), model.state.value.day)
            now = Instant.parse("2026-12-25T05:19:52Z")
            model.today()
            runCurrent()
            assertEquals(LocalDate.of(2026, 12, 25), model.state.value.day)
            subscription.cancel()
            runCurrent()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
