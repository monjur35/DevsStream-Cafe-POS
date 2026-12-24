package com.monjur.cafepos.presentation.catalog.state

import com.monjur.cafepos.data.api.CafeCatalog
import com.monjur.cafepos.domain.catalog.ItemSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemEditorStateTest {
    private val menu = CafeCatalog.initial

    @Test
    fun correctingTc04EnablesAddAndOnlyAcceptsTheCorrectedItem() {
        val item = ItemSelection("latte", "large",
            mapOf("almond" to 1, "caramel" to 1, "hazelnut" to 1, "vanilla" to 1))
        val editor = ItemEditorState(item, menu)
        val accepted = mutableListOf<ItemSelection>()
        assertFalse(editor.canAdd)
        editor.tryAdd(menu) { accepted.add(it) }
        assertTrue(accepted.isEmpty())

        val corrected = item.copy(optionQuantities = item.optionQuantities - "caramel")
        val updated = editor.edit(corrected)
        assertTrue(updated.canAdd)
        updated.tryAdd(menu) { accepted.add(it) }
        assertEquals(listOf(corrected), accepted)
    }

    @Test
    fun addRechecksChangedLimitsAndRemovedProducts() {
        val item = ItemSelection("latte", "regular", mapOf("extra-shot" to 2))
        val editor = ItemEditorState(item, menu)
        assertTrue(editor.canAdd)
        val changed = menu.copy(groups = menu.groups + ("shots" to menu.groups.getValue("shots").copy(max = 1)))
        val blocked = editor.tryAdd(changed) { error("Accepted stale quantity") }
        assertEquals("shots", blocked.violations.single().id)
        val removed = editor.tryAdd(menu.copy(products = menu.products - "latte")) { error("Accepted removed product") }
        assertEquals("product", removed.violations.single().id)
    }
}
