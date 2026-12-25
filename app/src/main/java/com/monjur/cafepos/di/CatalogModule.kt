package com.monjur.cafepos.di

import android.os.Build
import android.os.SystemClock
import com.monjur.cafepos.data.api.FakeCatalogApi
import com.monjur.cafepos.data.api.FakeServerClock
import com.monjur.cafepos.data.catalog.OfflineCatalogRepository
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.CatalogSource
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.platform.AndroidBootClock
import com.monjur.cafepos.platform.AndroidCatalogStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.DateTimeException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CatalogModule {
    @Provides
    @Singleton
    fun provideServerClock(clock: AndroidBootClock) = FakeServerClock(clock) {
        try {
            if (Build.VERSION.SDK_INT >= 33) SystemClock.currentNetworkTimeClock().millis() else null
        } catch (_: DateTimeException) {
            null
        }
    }

    @Provides
    @Singleton
    fun provideFakeCatalogApi(clock: FakeServerClock) = FakeCatalogApi(clock::now)

    @Provides
    fun provideCatalogSource(api: FakeCatalogApi): CatalogSource = api

    @Provides
    @Singleton
    fun provideRepository(
        source: CatalogSource,
        store: AndroidCatalogStore,
        clock: AndroidBootClock,
        server: FakeServerClock
    ) = OfflineCatalogRepository(source, store, clock, serverTimeMillis = server::now)

    @Provides
    fun provideCatalog(repository: OfflineCatalogRepository): CatalogRepository = repository

    @Provides
    fun provideBusinessClock(repository: OfflineCatalogRepository): BusinessClock = repository
}
