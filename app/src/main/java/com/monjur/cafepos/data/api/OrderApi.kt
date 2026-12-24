package com.monjur.cafepos.data.api

import java.io.IOException

fun interface OrderApi {
    @Throws(IOException::class)
    suspend fun postOrder(order: OrderPayload): PostOrderResult
}

sealed interface PostOrderResult {
    data class Accepted(
        val serverOrderNo: String,
        val serverTime: Long?,
        val duplicate: Boolean
    ) : PostOrderResult

    data object Http500 : PostOrderResult
}
