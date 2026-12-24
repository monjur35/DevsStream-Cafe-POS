package com.monjur.cafepos.di

import android.content.Context
import androidx.room.Room
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.report.RoomSalesReports
import com.monjur.cafepos.domain.report.SalesReports
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ReportModule {
    @Provides @Singleton
    fun reports(@ApplicationContext context: Context, live: OrderDatabase): SalesReports =
        RoomSalesReports(live) {
            Room.inMemoryDatabaseBuilder(context, OrderDatabase::class.java).build()
        }
}
