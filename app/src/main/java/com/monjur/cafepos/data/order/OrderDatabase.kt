package com.monjur.cafepos.data.order

import androidx.room.Database
import androidx.room.RoomDatabase
import com.monjur.cafepos.data.order.dao.SalesDao
import com.monjur.cafepos.data.order.dao.UploadDao
import com.monjur.cafepos.data.order.dao.CartDao
import com.monjur.cafepos.data.order.dao.OrderDao
import com.monjur.cafepos.data.order.dao.OrderLineDao
import com.monjur.cafepos.data.order.dao.PaymentDao
import com.monjur.cafepos.data.order.dao.ReceiptCounterDao
import com.monjur.cafepos.data.order.entity.CartRow
import com.monjur.cafepos.data.order.entity.LineRow
import com.monjur.cafepos.data.order.entity.OrderRow
import com.monjur.cafepos.data.order.entity.PaymentRow
import com.monjur.cafepos.data.order.entity.ReceiptCounter

@Database(
    entities = [
        CartRow::class,
        OrderRow::class,
        LineRow::class,
        PaymentRow::class,
        ReceiptCounter::class
    ],
    version = 1,
    exportSchema = true
)
abstract class OrderDatabase : RoomDatabase() {
    abstract fun carts(): CartDao
    abstract fun orders(): OrderDao
    abstract fun uploads(): UploadDao
    abstract fun sales(): SalesDao
    abstract fun orderLines(): OrderLineDao
    abstract fun payments(): PaymentDao
    abstract fun receiptCounters(): ReceiptCounterDao
}
