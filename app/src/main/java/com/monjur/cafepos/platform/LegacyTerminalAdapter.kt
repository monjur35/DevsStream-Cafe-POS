package com.monjur.cafepos.platform

import com.devsstream.terminal.LegacyCardTerminal
import com.monjur.cafepos.domain.order.CardResult
import com.monjur.cafepos.domain.order.CardTerminal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

class LegacyTerminalAdapter internal constructor(
    private val submit: (Long, String, LegacyCardTerminal.Callback) -> Unit,
    private val lookup: (String) -> String
) : CardTerminal {
    constructor(sdk: LegacyCardTerminal) : this(sdk::charge, sdk::queryStatus)

    override suspend fun charge(amountPoisha: Long, reference: String): CardResult {
        require(amountPoisha > 0 && reference.isNotBlank())
        val answer = CompletableDeferred<CardResult>()
        val callback = object : LegacyCardTerminal.Callback {
            override fun onApproved(authCode: String) {
                answer.complete(CardResult.Approved(authCode))
            }

            override fun onDeclined(reason: String) {
                answer.complete(CardResult.Declined(reason))
            }
        }
        val result = try {
            currentCoroutineContext().ensureActive()
            submit(amountPoisha, reference, callback)
            withTimeoutOrNull(15_000L) { answer.await() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The SDK may already have debited the customer before throwing.
            null
        } finally {
            answer.cancel()
        }
        return result ?: queryStatus(reference)
    }

    override suspend fun queryStatus(reference: String): CardResult {
        require(reference.isNotBlank())
        currentCoroutineContext().ensureActive()
        return try {
            when (lookup(reference)) {
                "APPROVED" -> CardResult.Approved(null)
                "DECLINED" -> CardResult.Declined(null)
                else -> CardResult.Unknown
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CardResult.Unknown
        }
    }
}
