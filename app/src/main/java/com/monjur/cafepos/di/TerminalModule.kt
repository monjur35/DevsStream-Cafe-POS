package com.monjur.cafepos.di

import com.devsstream.terminal.LegacyCardTerminal
import com.monjur.cafepos.domain.order.CardPayment
import com.monjur.cafepos.domain.order.CardTerminal
import com.monjur.cafepos.domain.order.OrderLedger
import com.monjur.cafepos.platform.LegacyTerminalAdapter
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.order.CheckoutPayments
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TerminalModule {
    @Provides @Singleton
    fun terminal(): CardTerminal = LegacyTerminalAdapter(LegacyCardTerminal())

    @Provides
    fun payments(ledger: OrderLedger, card: CardPayment, clock: BusinessClock) =
        CheckoutPayments(ledger, card, clock)

    @Provides
    fun cardPayment(ledger: OrderLedger, terminal: CardTerminal, clock: BusinessClock) =
        CardPayment(ledger, terminal, clock)
}
