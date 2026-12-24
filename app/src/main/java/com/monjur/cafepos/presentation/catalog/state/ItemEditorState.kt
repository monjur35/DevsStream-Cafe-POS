package com.monjur.cafepos.presentation.catalog.state

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.Violation
import com.monjur.cafepos.domain.catalog.validate

class ItemEditorState(selection: ItemSelection, private val catalog: Catalog) {
    val selection = selection.copy(optionQuantities = selection.optionQuantities.toMap())
    val violations = catalog.products[selection.productId]?.let {
        validate(this.selection, it, catalog)
    } ?: listOf(Violation("product", "This product is no longer on the menu."))

    val canAdd: Boolean get() = violations.isEmpty()

    fun edit(updated: ItemSelection) = ItemEditorState(updated, catalog)

    // The menu may have changed since the cashier opened the editor.
    fun tryAdd(currentCatalog: Catalog, onAccepted: (ItemSelection) -> Unit): ItemEditorState {
        val checked = ItemEditorState(selection, currentCatalog)
        if (checked.canAdd) onAccepted(checked.selection)
        return checked
    }
}
