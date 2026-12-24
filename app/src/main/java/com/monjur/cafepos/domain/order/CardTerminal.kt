package com.monjur.cafepos.domain.order

sealed interface CardResult {
    data class Approved(val authorization: String?) : CardResult
    data class Declined(val reason: String?) : CardResult
    data object Unknown : CardResult
}

interface CardTerminal {
    suspend fun charge(amountPoisha: Long, reference: String): CardResult
    suspend fun queryStatus(reference: String): CardResult
}
