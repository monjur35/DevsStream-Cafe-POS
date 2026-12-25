package com.monjur.cafepos.data.catalog

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.data.api.CallBehavior
import com.monjur.cafepos.data.api.FakeCatalogApi
import com.monjur.cafepos.data.api.FakeServerClock
import com.monjur.cafepos.domain.catalog.RefreshResult
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineCatalogRepositoryTest {
    private val midnight = Instant.parse("2026-11-19T18:00:00Z").toEpochMilli()
    private val clock = object : BootClock {
        override var bootCount: Int? = 1
        var elapsed = 800L
        override fun elapsedMillis() = elapsed
    }
    private val disk = object : CatalogStore {
        var json: String? = null
        var full = false
        override fun read() = json
        override fun write(value: String) {
            if (full) throw IOException("Full")
            json = value
        }
    }
    private var networkTime: Long? = midnight - 151_000
    private val server = FakeServerClock(clock) { networkTime }
    private var fail = false
    private val api = FakeCatalogApi(server::now) { CallBehavior(0, fail) }

    private fun TestScope.open() =
        OfflineCatalogRepository(api, disk, clock, StandardTestDispatcher(testScheduler))

    @Test
    fun correctedNetworkTimeReplacesStaleDecemberAnchorWithoutMenuRefresh() = runTest {
        networkTime = Instant.parse("2026-12-22T19:08:09Z").toEpochMilli()
        val repo = OfflineCatalogRepository(
            api, disk, clock, StandardTestDispatcher(testScheduler), server::now
        )
        api.switchToVersionTwo()
        repo.refresh()
        assertEquals(LocalDate.of(2026, 12, 23), repo.now()?.date)

        fail = true
        val corrected = Instant.parse("2026-12-25T05:17:22Z").toEpochMilli()
        networkTime = corrected
        assertEquals(LocalDate.of(2026, 12, 25), repo.now()?.date)
        assertEquals(corrected + 150_000, repo.now()?.epochMillis)

        networkTime = null
        clock.elapsed += 5000
        val restarted = open()
        assertEquals(corrected + 155_000, restarted.now()?.epochMillis)
        assertEquals(2, restarted.current().version)
    }

    @Test
    fun firstOfflineLaunchHasMenuButNoInventedTime() = runTest {
        networkTime = null
        fail = true
        val repo = open()
        assertEquals(7, repo.current().products.size)
        assertEquals(RefreshResult.REQUEST_FAILED, repo.refresh())
        assertNull(repo.now())
    }

    @Test
    fun menuCanRefreshWithoutClockAndNeverRevivesPreviousBootTime() = runTest {
        val repo = open()
        repo.refresh()
        networkTime = null
        api.switchToVersionTwo()
        assertEquals(RefreshResult.UPDATED, repo.refresh())
        assertEquals(2, open().current().version)
        assertEquals(midnight - 1_000, open().now()?.epochMillis)
        clock.bootCount = 2
        val restarted = open()
        restarted.refresh()
        assertNull(restarted.now())
        assertNull(open().now())
    }

    @Test
    fun offsetAppliedOnceAndDhakaMidnightSurvivesProcessRestart() = runTest {
        val repo = open()
        api.switchToVersionTwo()
        assertEquals(RefreshResult.UPDATED, repo.refresh())
        assertEquals(midnight - 1_000, repo.now()?.epochMillis)
        assertEquals(LocalDate.of(2026, 11, 19), repo.now()?.date)
        assertEquals(1439, repo.now()?.minuteOfDay)
        networkTime = null
        clock.elapsed += 1_000
        val restarted = open()
        assertEquals(2, restarted.current().version)
        assertEquals(LocalDate.of(2026, 11, 20), restarted.now()?.date)
        assertEquals(0, restarted.now()?.minuteOfDay)
        assertEquals(midnight, restarted.now()?.epochMillis)
    }

    @Test
    fun controlledServerCorrectionOnlyAffectsClientAfterSuccessfulRefresh() = runTest {
        val repo = open()
        repo.refresh()
        server.setServerTime(midnight + 5_000)
        fail = true
        assertEquals(RefreshResult.REQUEST_FAILED, repo.refresh())
        assertEquals(midnight - 1_000, repo.now()?.epochMillis)
        fail = false
        clock.elapsed += 10
        repo.refresh()
        assertEquals(midnight + 5_010, open().now()?.epochMillis)
    }

    @Test
    fun rebootEvenWithLongerUptimeRequiresAnotherSampleButPreservesMenu() = runTest {
        api.switchToVersionTwo()
        open().refresh()
        clock.bootCount = 2
        clock.elapsed += 9_000
        val repo = open()
        assertNull(repo.now())
        assertEquals(2, repo.current().version)
        api.replaceCatalog(CafeCatalog.initial)
        server.setServerTime(midnight)
        repo.refresh()
        assertEquals(2, repo.current().version)
        assertEquals(midnight, repo.now()?.epochMillis)
    }

    @Test
    fun missingBootIdAndReversedElapsedTimeFailClosed() = runTest {
        clock.bootCount = null
        val repo = open()
        repo.refresh()
        assertEquals(midnight - 1_000, repo.now()?.epochMillis)
        assertNull(open().now())
        clock.elapsed = 1
        assertNull(repo.now())
    }

    @Test
    fun rejectedRefreshAndDiskFailureKeepPreviousSnapshot() = runTest {
        val repo = open()
        repo.refresh()
        val original = disk.json
        val menu = CafeCatalog.initial
        server.setServerTime(midnight)
        for (invalid in listOf(menu.copy(products = emptyMap()), menu.copy(groups = emptyMap()))) {
            api.replaceCatalog(invalid)
            assertEquals(RefreshResult.INVALID_RESPONSE, repo.refresh())
        }
        api.switchToVersionTwo()
        disk.full = true
        assertEquals(RefreshResult.STORAGE_FAILED, repo.refresh())
        assertEquals(original, disk.json)
        assertEquals(1, repo.current().version)
        assertEquals(midnight - 1_000, open().now()?.epochMillis)
    }

    @Test
    fun corruptFileFallsBackToBundledMenuAndRecovers() = runTest {
        disk.json = "{"
        val repo = open()
        assertEquals(CafeCatalog.initial, repo.current())
        assertNull(repo.now())
        api.switchToVersionTwo()
        repo.refresh()
        assertEquals(CafeCatalog.versionTwo(), open().current())
    }
}
