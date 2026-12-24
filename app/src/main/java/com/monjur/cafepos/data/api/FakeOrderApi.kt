package com.monjur.cafepos.data.api

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

class FakeOrderApi(
    private val serverTimeMillis: () -> Long?,
    private val behavior: () -> PostBehavior = { PostBehavior.simulated() }
) : OrderApi {
    private data class StoredOrder(val number: String, val json: String)

    private val orders = mutableMapOf<String, StoredOrder>()

    override suspend fun postOrder(order: OrderPayload): PostOrderResult {
        val id = order.clientOrderId
        require(id.isNotBlank()) { "Missing client order ID." }
        val request = Json.encodeToString(order)
        val call = behavior()
        delay(call.latencyMillis)
        if (call.outcome == PostOutcome.IO_FAILURE) throw IOException("Order request failed")

        // Commit the first payload and allocate its number in one critical section.
        val (number, duplicate) = synchronized(orders) {
            val existing = orders[id]
            if (existing != null) {
                existing.number to true
            } else {
                val number = "S-${orders.size + 1}"
                orders[id] = StoredOrder(number, request)
                number to false
            }
        }
        if (call.outcome == PostOutcome.HTTP_500_AFTER_SAVE) return PostOrderResult.Http500
        return PostOrderResult.Accepted(number, serverTimeMillis(), duplicate)
    }

    fun orderCount(): Int = synchronized(orders) { orders.size }

    fun savedOrder(clientOrderId: String): OrderPayload? {
        val json = synchronized(orders) { orders[clientOrderId]?.json } ?: return null
        return Json.decodeFromString<OrderPayload>(json)
    }
}
