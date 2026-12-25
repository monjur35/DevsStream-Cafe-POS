package com.monjur.cafepos.data.report

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.pricing.priceOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class AppendixBTest {
    @Test fun o3Rounding() {
        val (cart, time) = AppendixB.sales.single { it.cart.id == "O3" }
        val order = priceOrder(cart.lines, CafeCatalog.initial, cart.coupon, time)
        println("Q4 poisha: gross=${order.grossPoisha}, happyHour=${order.happyHourPoisha}, " +
            "subtotal=${order.subtotalPoisha}, discount=${order.discount.amountPoisha}, " +
            "net=${order.discountedSubtotalPoisha}, VAT=${order.vatPoisha}, " +
            "beforeRounding=${order.beforeRoundingPoisha}, payable=${order.payablePoisha}")
        assertEquals(94_050L, order.discountedSubtotalPoisha)
        assertEquals(4_703L, order.vatPoisha)
        assertEquals(98_753L, order.beforeRoundingPoisha)
        assertEquals(98_800L, order.payablePoisha)
    }

    @Test fun tc18EngineAnswersQ1ThroughQ3() {
        val payable = AppendixB.sales.associate { sale ->
            val cart = sale.cart
            cart.id to priceOrder(cart.lines, CafeCatalog.initial, cart.coupon, sale.time).payablePoisha
        }
        val total = payable.values.sum()
        val card = AppendixB.sales.sumOf {
            if (it.byCard) payable.getValue(it.cart.id) else it.splitCardPoisha ?: 0L
        }
        val units = AppendixB.sales.flatMap { it.cart.lines }
            .groupBy { it.selection.productId }
            .mapValues { (_, lines) -> lines.sumOf { it.quantity } }
        val leader = units.maxBy { it.value }
        println("Q1 BDT ${payable.mapValues { it.value / 100 }} total ${total / 100}")
        println("Q2 BDT cash ${(total - card) / 100} card ${card / 100}")
        println("Q3 ${CafeCatalog.initial.products.getValue(leader.key).name} ${leader.value}")
        assertEquals(mapOf(
            "O1" to 34700L, "O2" to 87600L, "O3" to 98800L,
            "O4" to 121300L, "O5" to 52000L, "O6" to 97000L
        ), payable)
        assertEquals(491400L, total)
        assertEquals(232500L, total - card)
        assertEquals(258900L, card)
        assertEquals("croissant", leader.key)
        assertEquals(9, leader.value)
    }
}
