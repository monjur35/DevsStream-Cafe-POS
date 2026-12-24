package com.monjur.cafepos.presentation.main

import com.monjur.cafepos.domain.NetworkMonitor
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val events = MutableSharedFlow<Boolean>()
    private val monitor = mockk<NetworkMonitor> {
        every { isOnline } returns events
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun statusFollowsConnectivityChanges() = runTest(dispatcher) {
        val status = MainViewModel(monitor).connectionStatus
        status.launchIn(backgroundScope)
        runCurrent()
        assertEquals(ConnectionStatus.CHECKING, status.value)

        events.emit(false)
        runCurrent()
        assertEquals(ConnectionStatus.OFFLINE, status.value)

        events.emit(true)
        runCurrent()
        assertEquals(ConnectionStatus.ONLINE, status.value)

        events.emit(false)
        runCurrent()
        assertEquals(ConnectionStatus.OFFLINE, status.value)
    }

    @Test
    fun observersShareOneSubscriptionAndReleaseItAfterGracePeriod() = runTest(dispatcher) {
        val status = MainViewModel(monitor).connectionStatus
        val first = status.launchIn(backgroundScope)
        val second = status.launchIn(backgroundScope)
        runCurrent()
        assertEquals(1, events.subscriptionCount.value)
        events.emit(true)
        runCurrent()

        first.cancel()
        second.cancel()
        advanceTimeBy(4_999)
        assertEquals(1, events.subscriptionCount.value)
        assertEquals(ConnectionStatus.ONLINE, status.value)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(0, events.subscriptionCount.value)
        assertEquals(ConnectionStatus.CHECKING, status.value)
    }
}
