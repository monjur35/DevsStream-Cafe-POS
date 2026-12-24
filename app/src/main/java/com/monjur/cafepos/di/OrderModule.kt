package com.monjur.cafepos.di

import android.content.Context
import androidx.room.Room
import com.monjur.cafepos.data.api.FakeOrderApi
import com.monjur.cafepos.data.api.FakeServerClock
import com.monjur.cafepos.data.api.OrderApi
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.domain.order.CartStore
import com.monjur.cafepos.domain.order.OrderLedger
import com.monjur.cafepos.domain.order.CashCheckout
import com.monjur.cafepos.domain.time.BusinessClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object OrderModule {
    @Provides @Singleton
    fun fakeOrderApi(clock: FakeServerClock) = FakeOrderApi(clock::now)

    @Provides fun orderApi(api: FakeOrderApi): OrderApi = api

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): OrderDatabase =
        Room.databaseBuilder(context, OrderDatabase::class.java, "orders.db").build()

    @Provides @Singleton
    fun ledger(db: OrderDatabase) = RoomOrderLedger(db)

    @Provides fun cartStore(ledger: RoomOrderLedger): CartStore = ledger
    @Provides fun cashCheckout(ledger: OrderLedger, clock: BusinessClock) = CashCheckout(ledger, clock)
    @Provides fun orders(ledger: RoomOrderLedger): OrderLedger = ledger
}
