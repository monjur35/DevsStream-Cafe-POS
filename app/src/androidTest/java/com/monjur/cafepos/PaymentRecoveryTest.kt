package com.monjur.cafepos

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.devsstream.terminal.LegacyCardTerminal
import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.data.order.OrderDatabase
import com.monjur.cafepos.data.order.RoomOrderLedger
import com.monjur.cafepos.domain.catalog.*
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.pricing.OrderLine
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import com.monjur.cafepos.platform.LegacyTerminalAdapter
import com.monjur.cafepos.presentation.catalog.CatalogViewModel
import com.monjur.cafepos.presentation.main.ConnectionStatus
import com.monjur.cafepos.presentation.main.MainScreen
import com.monjur.cafepos.ui.theme.CafePOSTheme
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PaymentRecoveryTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val name = "tc17-${args.getString("recoveryRun") ?: UUID.randomUUID()}.db"
    private val db = Room.databaseBuilder(context, OrderDatabase::class.java, name).build()
    private val ledger = RoomOrderLedger(db)
    private val sdk = LegacyCardTerminal()
    private val clock = BusinessClock { BusinessTime(1800000000000L) }
    private val catalog = object : CatalogRepository {
        override suspend fun current() = CafeCatalog.initial
        override suspend fun refresh() = RefreshResult.REQUEST_FAILED
    }
    private val factory = viewModelFactory {
        initializer {
            val card = CardPayment(ledger, LegacyTerminalAdapter(sdk), clock)
            CatalogViewModel(catalog, ledger, clock, CashCheckout(ledger, clock), CheckoutPayments(ledger, card, clock))
        }
    }

    private fun attach() {
        ui.activityRule.scenario.onActivity { activity ->
            val model = ViewModelProvider(activity, factory)[CatalogViewModel::class.java]
            activity.setContent {
                CafePOSTheme { MainScreen(ConnectionStatus.OFFLINE, model.status.collectAsState().value, model) }
            }
        }
    }

    private fun await(text: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    // Run with the same recoveryRun and successive phases "start" and "resume" to cross processes.
    @Test fun tc17RetainReference() {
        val phase = args.getString("recoveryPhase")
        try {
            if (phase == "resume") {
                val before = runBlocking { ledger.unfinished().single() }
                attach()
                await("Check status")
                ui.onNodeWithText("Check status").performClick()
                await("Check status")
                ui.onNodeWithText("Charge card").assertDoesNotExist()
                ui.onNodeWithText("Confirm cash").assertDoesNotExist()
                assertEquals(0, sdk.attempts(before.unresolved!!.id))
                assertEquals(before, runBlocking { ledger.unfinished().single() })
                return
            }
            val cart = Cart("tc17", listOf(OrderLine(ItemSelection("brownie"), 1)), "")
            runBlocking { ledger.save(cart) }
            attach()
            await("View order (1)")
            ui.onNodeWithText("View order (1)").performClick()
            ui.onNodeWithText("Review total").performClick()
            ui.onNodeWithText("Split").performClick()
            ui.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("77")
            ui.onNodeWithText("Charge card").performClick()
            ui.waitUntil(5000) {
                runBlocking { ledger.find(cart.id)?.unresolved?.let { sdk.attempts(it.id) } == 1 }
            }
            val ref = runBlocking { ledger.find(cart.id)!!.unresolved!!.id }
            val landscape = ui.activity.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
            ui.activityRule.scenario.onActivity {
                it.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            ui.waitUntil(6000) {
                (ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape
            }
            attach()
            await("Processing…")
            assertEquals(1, sdk.attempts(ref))
            assertEquals(ref, runBlocking { ledger.find(cart.id)!!.unresolved!!.id })
        } finally {
            ui.activityRule.scenario.close()
            db.close()
            if (phase != "start") context.deleteDatabase(name)
        }
    }
}
