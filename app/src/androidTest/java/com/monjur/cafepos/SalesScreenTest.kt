package com.monjur.cafepos

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class SalesScreenTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun awaitText(text: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun sampleReportSurvivesRecreationAndReturnsToPos() {
        awaitText("Sales")
        ui.onNodeWithText("Sales").performClick()
        ui.onNodeWithText("View Appendix B sample · 20 Nov 2026").performScrollTo().performClick()
        awaitText("4,914.00 BDT")
        ui.onNodeWithText("2,325.00 BDT").assertExists()
        ui.onNodeWithText("2,589.00 BDT").assertExists()
        ui.onNodeWithText("Croissant · 9 sold").assertExists()
        ui.activityRule.scenario.recreate()
        awaitText("6 paid orders")
        ui.onNodeWithText("20 November 2026").assertExists()
        ui.onNodeWithText("Choose date").performScrollTo().performClick()
        ui.onNodeWithText("View sales").performClick()
        awaitText("Business day · Asia/Dhaka")
        ui.onNodeWithText("Back to POS").performScrollTo().performClick()
        awaitText("Sales")
    }
}
