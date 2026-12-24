package com.monjur.cafepos.presentation.common.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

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
