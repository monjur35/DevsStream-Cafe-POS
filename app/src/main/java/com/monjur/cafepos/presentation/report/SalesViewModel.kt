package com.monjur.cafepos.presentation.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monjur.cafepos.domain.report.SalesReports
import com.monjur.cafepos.domain.time.BusinessClock
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModel @Inject constructor(
    private val reports: SalesReports,
    private val clock: BusinessClock,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val selection = saved.getStateFlow("reportDay", TODAY)
    private val refresh = MutableStateFlow(0)

    val state = combine(selection, refresh) { key, _ -> key }
        .flatMapLatest { key ->
            val sample = key == SAMPLE
            val dates = when (key) {
                SAMPLE -> flowOf(reports.sampleDay)
                TODAY -> businessDates()
                else -> flowOf(LocalDate.parse(key))
            }
            dates.distinctUntilChanged().flatMapLatest { day ->
                val initial = ReportState(day, sample)
                if (day == null) {
                    flowOf(initial.copy(error = "Server time unavailable. Choose a date to view saved sales."))
                } else {
                    val results = if (sample) reports.sample() else reports.observe(day)
                    results.map { initial.copy(sales = it) }.onStart { emit(initial) }
                }
            }.catch { emit(ReportState(sample = sample, error = "Could not load sales. Please retry.")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), ReportState())

    private fun businessDates() = flow {
        while (true) {
            val time = clock.now()
            emit(time?.date)
            val nextDay = time?.let {
                it.date.plusDays(1).atStartOfDay(it.dhakaTime.zone).toInstant().toEpochMilli() - it.epochMillis
            }
            delay((nextDay ?: 60_000L).coerceIn(1L, 60_000L))
        }
    }

    fun today() {
        if (selection.value == TODAY) retry() else saved["reportDay"] = TODAY
    }
    fun choose(day: LocalDate) { saved["reportDay"] = day.toString() }
    fun sample() { saved["reportDay"] = SAMPLE }
    fun retry() { refresh.value++ }

    companion object {
        private const val TODAY = "today"
        private const val SAMPLE = "sample"
    }
}
