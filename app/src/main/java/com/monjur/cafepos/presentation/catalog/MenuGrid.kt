package com.monjur.cafepos.presentation.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.presentation.common.formatter.formatBdt

@Composable
internal fun MenuGrid(menu: Catalog, open: (String) -> Unit) {
    var filter by rememberSaveable(menu.version) { mutableStateOf<String?>(null) }
    val categories = menu.products.values.map { it.categoryId }.distinct()
    val active = filter?.takeIf { it in categories }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (category in listOf(null) + categories) {
            FilterChip(selected = category == active, onClick = { filter = category },
                label = { Text(category?.lowercase()?.replaceFirstChar { it.titlecase() } ?: "All") })
        }
    }
    val products = menu.products.entries.filter { active == null || it.value.categoryId == active }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(152.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(products, key = { it.key }) { (id, product) ->
            OutlinedCard(onClick = { open(id) }, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(min = 124.dp).padding(14.dp)) {
                    Text(product.categoryId, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text(product.name, style = MaterialTheme.typography.titleMedium, minLines = 2,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatBdt(product.basePoisha), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        Text("+", Modifier.background(MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
    }
}
