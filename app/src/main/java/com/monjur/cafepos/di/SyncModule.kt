package com.monjur.cafepos.di

import com.monjur.cafepos.data.api.OrderApi
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.data.sync.ApiSubmitSale
import com.monjur.cafepos.domain.sync.SubmitSale
import com.monjur.cafepos.domain.sync.SyncOrders
import com.monjur.cafepos.domain.sync.UploadQueue
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides fun queue(db: OrderDatabase): UploadQueue = db.uploads()

    @Provides fun submit(ledger: RoomOrderLedger, api: OrderApi): SubmitSale = ApiSubmitSale(ledger, api)

    @Provides @Singleton
    fun sync(queue: UploadQueue, submit: SubmitSale) = SyncOrders(queue, submit)
}
