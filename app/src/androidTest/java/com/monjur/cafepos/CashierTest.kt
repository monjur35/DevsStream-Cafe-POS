package com.monjur.cafepos

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import com.monjur.cafepos.data.api.CallBehavior
import com.monjur.cafepos.data.api.FakeCatalogApi
import com.monjur.cafepos.domain.order.*
import com.monjur.cafepos.domain.catalog.CatalogRepository
import com.monjur.cafepos.domain.catalog.RefreshResult
import com.monjur.cafepos.domain.time.BusinessClock
import com.monjur.cafepos.domain.time.BusinessTime
import com.monjur.cafepos.presentation.CatalogViewModel
import com.monjur.cafepos.presentation.ConnectionStatus
import com.monjur.cafepos.presentation.MainScreen
import com.monjur.cafepos.ui.theme.CafePOSTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test

class CashierTest {
    private val carts = object : CartStore {
        var saved: Cart? = null
        override suspend fun load() = saved
        override suspend fun save(cart: Cart?) { saved = cart }
    }
    @get:Rule val ui = createComposeRule()

    private fun click(text: String) = ui.onNodeWithText(text).performClick()
    private fun plus(label: String) = ui.onNodeWithContentDescription("Increase $label").performClick()

    @Test
    fun correctInvalidLatteThenReviewAtHappyHourBoundary() {
        var time = BusinessTime(Instant.parse("2026-11-20T09:30:00Z").toEpochMilli())
        val api = FakeCatalogApi({ time.epochMillis }) { CallBehavior(0, false) }
        val repository = object : CatalogRepository {
            override suspend fun current() = api.getCatalog().catalog
            override suspend fun refresh() = RefreshResult.REQUEST_FAILED
        }
        val store = PaidSaleStore { cart, _, _, payment ->
            Checkout(cart.id, payment.amountPoisha, listOf(payment), "T1-20261120-0001", UploadState.PENDING)
        }
        val clock = BusinessClock { time }
        ui.setContent {
            val model = androidx.compose.runtime.remember { CatalogViewModel(repository, carts, clock, CashCheckout(store, clock)) }
            val state by model.status.collectAsState()
            CafePOSTheme { MainScreen(ConnectionStatus.OFFLINE, state, model) }
        }
        click("Latte")
        ui.onNodeWithText("Large", substring = true).performClick()
        plus("Almond")
        plus("Caramel")
        plus("Hazelnut")
        plus("Vanilla")
        ui.onNodeWithText("2 different options", substring = true).assertExists()
        ui.onNodeWithText("Almond cannot be combined", substring = true).assertExists()
        ui.onNodeWithText("Add to order").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Decrease Caramel").performClick()
        ui.onNodeWithText("Add to order").assertIsEnabled()
        click("Clear extras")
        plus("Oat")
        plus("Extra shot")
        plus("Vanilla")
        click("Add to order")
        click("Latte")
        ui.onNodeWithText("Large", substring = true).performClick()
        plus("Vanilla")
        plus("Oat")
        plus("Extra shot")
        click("Add to order")
        for (product in listOf("Croissant", "Brownie")) {
            ui.onNodeWithText(product).performScrollTo().performClick()
            plus("quantity")
            click("Add to order")
        }
        click("View order (6)")
        ui.onAllNodesWithContentDescription("Increase Latte").assertCountEquals(1)
        ui.onNodeWithText("820.00 BDT").assertExists()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextInput("DEVS10")
        click("Apply")
        ui.onNodeWithText("Payable").performScrollTo()
        ui.onNodeWithText("52.11 BDT").assertExists()
        ui.onAllNodesWithText("1,094.00 BDT").assertCountEquals(2)
        ui.runOnIdle { time = BusinessTime(Instant.parse("2026-11-20T11:00:00Z").toEpochMilli()) }
        click("Review total")
        ui.onNodeWithText("Total changed").assertExists()
        ui.onNodeWithText("Previous total  1,094.00 BDT").assertExists()
        ui.onNode(hasText("1,176.00 BDT") and hasAnyAncestor(isDialog())).assertExists()
        val cash = ui.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        cash.performTextInput("1175.99")
        ui.onNodeWithText("Short by  0.01 BDT").assertExists()
        ui.onNodeWithText("Confirm cash").assertIsNotEnabled()
        cash.performTextReplacement("1200")
        ui.onNodeWithText("Change  24.00 BDT").assertExists()
        click("Confirm cash")
        ui.onNodeWithText("Done").assertExists()
        ui.onNodeWithText("Paid  1,176.00 BDT").assertExists()
        ui.onNodeWithText("Change  24.00 BDT").assertExists()
        click("New order")
        ui.onNodeWithText("Latte").assertExists()
    }
}

class CashierRotationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun cartSurvivesActivityRecreation() {
        ui.waitUntil(15000) { ui.onAllNodesWithText("Latte").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Latte").performClick()
        ui.onNodeWithText("Regular").performClick()
        ui.onNodeWithText("Add to order").performClick()
        val scenario = ui.activityRule.scenario
        scenario.recreate()
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        ui.waitUntil(15000) {
            ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        ui.onNodeWithText("View order (1)").performClick()
        ui.onNodeWithContentDescription("Increase Latte").performClick()
        ui.onNodeWithText("2").assertExists()
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        ui.waitUntil(15000) {
            ui.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        ui.onNodeWithText("Edit").performClick()
        ui.onNodeWithContentDescription("Increase Extra shot").performClick()
        ui.onNodeWithText("Save changes").performClick()
        ui.onNodeWithText("Extra shot ×1", substring = true).assertExists()
        ui.onNodeWithText("Remove").performClick()
        ui.onNodeWithText("Your order is empty", substring = true).assertExists()
    }
}
