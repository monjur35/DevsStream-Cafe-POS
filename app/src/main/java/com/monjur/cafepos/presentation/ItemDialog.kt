package com.monjur.cafepos.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.catalog.Catalog

@Composable
internal fun Stepper(label: String, count: Int, minimum: Int, change: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { change(count - 1) }, enabled = count > minimum,
            modifier = Modifier.semantics { contentDescription = "Decrease $label" }) { Text("−") }
        Text(count.toString())
        IconButton(onClick = { change(count + 1) }, enabled = count < Int.MAX_VALUE,
            modifier = Modifier.semantics { contentDescription = "Increase $label" }) { Text("+") }
    }
}

@Composable
internal fun ItemDialog(menu: Catalog, draft: Draft, model: CatalogViewModel) {
    val editor = draft.editor
    val item = editor.selection
    val product = menu.products[item.productId]
    AlertDialog(
        onDismissRequest = model::closeEditor,
        title = { Text(product?.name ?: "Unavailable item") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (product != null) {
                    Text("Base  ${formatBdt(product.basePoisha)}")
                    if (product.sizes.isNotEmpty()) Text("Size", style = MaterialTheme.typography.titleSmall)
                    for ((id, size) in product.sizes) {
                        FilterChip(selected = item.sizeId == id, onClick = { model.edit(item.copy(sizeId = id)) },
                            label = { Text(size.name + if (size.extraPoisha > 0) "  +${formatBdt(size.extraPoisha)}" else "") })
                    }
                    for (group in menu.groupsFor(item.productId)) {
                        HorizontalDivider()
                        Text(group.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        for ((id, option) in group.options) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.name)
                                    Text("+${formatBdt(option.extraPoisha)}", style = MaterialTheme.typography.bodySmall)
                                }
                                Stepper(option.name, item.optionQuantities[id] ?: 0, 0) { count ->
                                    val options = if (count == 0) item.optionQuantities - id
                                        else item.optionQuantities + (id to count)
                                    model.edit(item.copy(optionQuantities = options))
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Quantity", Modifier.weight(1f))
                        Stepper("quantity", draft.quantity, 1, model::draftQuantity)
                    }
                    if (item.optionQuantities.isNotEmpty()) {
                        TextButton(onClick = { model.edit(item.copy(optionQuantities = emptyMap())) }) { Text("Clear extras") }
                    }
                }
                editor.violations.forEach { Notice(it.message) }
            }
        },
        confirmButton = {
            Button(onClick = model::save, enabled = editor.canAdd) {
                Text(if (draft.index == null) "Add to order" else "Save changes")
            }
        },
        dismissButton = { TextButton(onClick = model::closeEditor) { Text("Cancel") } }
    )
}
