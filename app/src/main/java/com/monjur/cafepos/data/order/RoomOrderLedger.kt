package com.monjur.cafepos.data.order

import androidx.room.withTransaction
import com.monjur.cafepos.data.api.LinePayload
import com.monjur.cafepos.data.api.OrderPayload
import com.monjur.cafepos.data.api.PaymentPayload
import com.monjur.cafepos.data.api.Tender
import com.monjur.cafepos.data.order.entity.CartRow
import com.monjur.cafepos.data.order.entity.LineRow
import com.monjur.cafepos.data.order.entity.OrderRow
import com.monjur.cafepos.data.order.entity.PaymentRow
import com.monjur.cafepos.data.order.entity.ReceiptCounter
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.order.Attempt
import com.monjur.cafepos.domain.order.AttemptState
import com.monjur.cafepos.domain.order.Cart
import com.monjur.cafepos.domain.order.CartStore
import com.monjur.cafepos.domain.order.Checkout
import com.monjur.cafepos.domain.order.OrderLedger
import com.monjur.cafepos.domain.order.PaymentKind
import com.monjur.cafepos.domain.order.UploadState
import com.monjur.cafepos.domain.pricing.CouponStatus
import com.monjur.cafepos.domain.pricing.priceOrder
import com.monjur.cafepos.domain.time.BusinessTime
import kotlinx.serialization.json.Json
import java.time.format.DateTimeFormatter

class RoomOrderLedger(private val db: OrderDatabase) : OrderLedger, CartStore {
    private val cartDao = db.carts()
    private val orderDao = db.orders()
    private val orderLineDao = db.orderLines()
    private val paymentDao = db.payments()
    private val receiptCounterDao = db.receiptCounters()

    override suspend fun load(): Cart? = cartDao.cart()?.let {
        Cart(it.clientId, Json.decodeFromString(it.linesJson), it.coupon)
    }

    override suspend fun save(cart: Cart?) = db.withTransaction {
        if (cart == null) cartDao.clearCart() else {
            check(orderDao.order(cart.id) == null) { "Checkout already started." }
            cartDao.saveCart(
                CartRow(
                    clientId = cart.id,
                    linesJson = Json.encodeToString(cart.lines),
                    coupon = cart.coupon
                )
            )
        }
    }

    override suspend fun begin(cart: Cart, menu: Catalog, quoteTime: BusinessTime): Checkout {
        val quote = priceOrder(cart.lines, menu, cart.coupon, quoteTime)
        val discounts = buildMap {
            put(quote.cheapestFreeId, quote.cheapestFreePoisha)
            put(quote.happyHourId, quote.happyHourPoisha)
            quote.discount.appliedId?.let {
                put(it, quote.discount.amountPoisha)
            }
        }
        val order = OrderRow(
            clientId = cart.id, catalogVersion = menu.version, quotedAt = quoteTime.epochMillis,
            couponCode = cart.coupon.takeIf { quote.discount.couponStatus == CouponStatus.APPLIED },
            discountsJson = Json.encodeToString(discounts), subtotalPoisha = quote.subtotalPoisha,
            vatPoisha = quote.vatPoisha, payablePoisha = quote.payablePoisha
        )
        val options =
            menu.groups.values.flatMap { it.options.entries }.associate { it.key to it.value.name }
        val lines = quote.lines.mapIndexed { index, line ->
            val selection = line.priced.line.selection
            val product = menu.products.getValue(selection.productId)
            val quantities = selection.optionQuantities.filterValues { it > 0 }
            LineRow(
                cart.id,
                index,
                selection.productId,
                product.name,
                selection.sizeId,
                selection.sizeId?.let { product.sizes.getValue(it).name },
                Json.encodeToString(quantities),
                Json.encodeToString(quantities.keys.associateWith(options::getValue)),
                line.priced.line.quantity,
                line.priced.unitPricePoisha,
                line.freeUnits,
                line.happyHourPoisha
            )
        }
        return db.withTransaction {
            orderDao.insertOrder(order)
            orderLineDao.insertLines(lines)
            cartDao.releaseCart(cart.id)
            order.checkout()
        }
    }

    override suspend fun beginCard(
        cart: Cart, menu: Catalog, time: BusinessTime, amount: Long
    ): Checkout = db.withTransaction {
        begin(cart, menu, time)
        reserveCard(cart.id, amount)
    }

    override suspend fun savePaidSale(
        cart: Cart, menu: Catalog, time: BusinessTime, payment: Attempt
    ): Checkout = db.withTransaction {
        require(payment.kind == PaymentKind.CASH && payment.state == AttemptState.APPROVED)
        orderDao.order(cart.id)?.let { row ->
            val existing = row.checkout()
            check(existing.receipt != null && existing.attempts == listOf(payment)) {
                "Order already has a different checkout."
            }
            return@withTransaction existing
        }
        val checkout = begin(cart, menu, time)
        require(payment.amountPoisha == checkout.payablePoisha) { "Sale is not fully covered." }
        recordCash(cart.id, payment.id, payment.amountPoisha, time)
    }

    private suspend fun OrderRow.checkout() = Checkout(
        clientId, payablePoisha, paymentDao.payments(clientId).map {
            Attempt(it.id, it.kind, it.amountPoisha, it.state, it.authorization)
        }, receipt, upload
    )

    private suspend fun requireOrder(id: String) =
        checkNotNull(orderDao.order(id)) { "Unknown order." }

    override suspend fun find(id: String) = db.withTransaction { orderDao.order(id)?.checkout() }

    override suspend fun unfinished() =
        db.withTransaction { orderDao.unfinished().map { it.checkout() } }

    override suspend fun reserveCard(id: String, amountPoisha: Long, reference: String) =
        db.withTransaction {
            val order = requireOrder(id)
            order.checkout().requirePayable(amountPoisha)
            require(reference.isNotBlank())
            paymentDao.insertPayment(
                PaymentRow(
                    reference,
                    id,
                    PaymentKind.CARD,
                    amountPoisha,
                    AttemptState.UNRESOLVED
                )
            )
            order.checkout()
        }

    override suspend fun resolveCard(
        id: String,
        reference: String,
        result: AttemptState,
        time: BusinessTime,
        authorization: String?
    ) = db.withTransaction {
        val order = requireOrder(id)
        val payment =
            paymentDao.payments(id).single { it.id == reference && it.kind == PaymentKind.CARD }
        if (payment.state == result) return@withTransaction order.checkout()
        check(payment.state == AttemptState.UNRESOLVED) { "Terminal result already recorded." }
        paymentDao.updatePayment(payment.copy(state = result, authorization = authorization))
        settle(order, time)
    }

    override suspend fun recordCash(
        id: String, paymentId: String, appliedPoisha: Long, time: BusinessTime
    ) = db.withTransaction {
        val order = requireOrder(id)
        val checkout = order.checkout()
        checkout.attempts.find { it.id == paymentId }?.let {
            check(it.kind == PaymentKind.CASH && it.amountPoisha == appliedPoisha)
            return@withTransaction checkout
        }
        checkout.requirePayable(appliedPoisha)
        require(paymentId.isNotBlank())
        paymentDao.insertPayment(
            PaymentRow(
                paymentId,
                id,
                PaymentKind.CASH,
                appliedPoisha,
                AttemptState.APPROVED
            )
        )
        settle(order, time)
    }

    // Always runs inside the transaction that records the last tender.
    private suspend fun settle(order: OrderRow, time: BusinessTime): Checkout {
        val checkout = order.checkout()
        if (checkout.remainingPoisha > 0) return checkout
        check(checkout.remainingPoisha == 0L && checkout.unresolved == null && order.receipt == null)
        val day = time.date.format(DateTimeFormatter.BASIC_ISO_DATE)
        val number = Math.incrementExact(receiptCounterDao.last(day) ?: 0L)
        receiptCounterDao.saveCounter(ReceiptCounter(day, number))
        val paid = order.copy(
            soldAt = time.epochMillis, businessDay = day,
            receipt = "T1-$day-${number.toString().padStart(4, '0')}", upload = UploadState.PENDING
        )
        orderDao.updateOrder(paid)
        return paid.checkout()
    }

    suspend fun payload(id: String): OrderPayload = db.withTransaction {
        val row = requireOrder(id)
        OrderPayload(
            id,
            checkNotNull(row.receipt),
            row.catalogVersion,
            checkNotNull(row.soldAt),
            orderLineDao.lines(id).map {
                LinePayload(
                    it.productId,
                    it.sizeId,
                    Json.decodeFromString(it.optionsJson),
                    it.quantity,
                    it.unitPricePoisha
                )
            },
            Json.decodeFromString(row.discountsJson),
            row.couponCode,
            row.subtotalPoisha,
            row.vatPoisha,
            row.payablePoisha,
            paymentDao.payments(id).filter { it.state == AttemptState.APPROVED }.map {
                val card = it.kind == PaymentKind.CARD
                PaymentPayload(
                    if (card) Tender.CARD else Tender.CASH,
                    it.amountPoisha,
                    if (card) it.id else null
                )
            }
        )
    }
}
