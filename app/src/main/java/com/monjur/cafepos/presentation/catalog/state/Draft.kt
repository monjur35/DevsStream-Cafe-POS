package com.monjur.cafepos.presentation.catalog.state

data class Draft(
    val editor: ItemEditorState,
    val quantity: Int,
    val index: Int?
)
