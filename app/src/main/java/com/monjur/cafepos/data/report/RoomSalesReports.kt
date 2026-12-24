package com.monjur.cafepos.data.report

import androidx.room.withTransaction
import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.domain.order.AttemptState
import com.monjur.cafepos.domain.report.DailySales
import com.monjur.cafepos.domain.report.SalesReports
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.*

class RoomSalesReports(
    private val live: OrderDatabase,
    createSampleDatabase: () -> OrderDatabase
) : SalesReports {
    private val samples by lazy(createSampleDatabase)
    override val sampleDay get() = AppendixB.day

    override fun observe(day: LocalDate) = live.report(day)

    override fun sample(): Flow<DailySales> = flow {
        val db = samples
        check(db !== live)
        db.withTransaction {
            val ledger = RoomOrderLedger(db)
            for (sale in AppendixB.sales.sortedBy { it.time.epochMillis }) {
                val id = sale.cart.id
                if (ledger.find(id) != null) continue
                var order = ledger.begin(sale.cart, CafeCatalog.initial, sale.time)
                val card = if (sale.byCard) order.payablePoisha else sale.splitCardPoisha
                if (card != null) {
                    val ref = "sample-card-$id"
                    ledger.reserveCard(id, card, ref)
                    order = ledger.resolveCard(id, ref, AttemptState.APPROVED, sale.time)
                }
                if (order.remainingPoisha > 0) {
                    ledger.recordCash(id, "sample-cash-$id", order.remainingPoisha, sale.time)
                }
            }
        }
        emitAll(db.report(sampleDay))
    }

    private fun OrderDatabase.report(day: LocalDate) =
        sales().observe(day.format(DateTimeFormatter.BASIC_ISO_DATE)).distinctUntilChanged()
}
