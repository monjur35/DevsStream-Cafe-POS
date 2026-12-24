package com.monjur.cafepos.data.sync

import com.monjur.cafepos.data.api.OrderApi
import com.monjur.cafepos.data.api.PostOrderResult
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.domain.sync.SubmitSale
import java.io.IOException

class ApiSubmitSale(private val ledger: RoomOrderLedger, private val api: OrderApi) : SubmitSale {
    override suspend fun submit(id: String): String? {
        val payload = ledger.payload(id)
        return try {
            when (val response = api.postOrder(payload)) {
                is PostOrderResult.Accepted -> response.serverOrderNo
                PostOrderResult.Http500 -> null
            }
        } catch (_: IOException) {
            null
        }
    }
}
