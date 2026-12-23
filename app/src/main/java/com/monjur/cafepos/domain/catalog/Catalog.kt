package com.monjur.cafepos.domain.catalog

import kotlinx.serialization.Serializable

@Serializable
data class Catalog(
    val version: Int,
    val products: Map<String, Product>,
    val groups: Map<String, ModifierGroup>,
    val rules: List<OptionRule>,
    val promotions: Promotions,
    val vatPercent: Int
) {
    fun groupsFor(productId: String): List<ModifierGroup> =
        products.getValue(productId).groupIds.map(groups::getValue)
}

@Serializable
data class Product(
    val name: String,
    val categoryId: String,
    val basePoisha: Long,
    val sizes: Map<String, PricedChoice> = emptyMap(),
    val groupIds: List<String> = emptyList()
)

@Serializable
data class PricedChoice(val name: String, val extraPoisha: Long)

@Serializable
data class ModifierGroup(
    val name: String,
    val options: Map<String, PricedChoice>,
    val max: Int? = null,
    val maxDistinct: Int? = null,
    val maxPerOption: Int? = null
)

enum class RuleKind { REQUIRES_ANY, EXCLUDES }

@Serializable
data class OptionRule(
    val id: String,
    val kind: RuleKind,
    val optionId: String,
    val relatedOptionIds: Set<String>
)

// Size IDs are local to a product. Option IDs are unique across groups.
@Serializable
data class ItemSelection(
    val productId: String,
    val sizeId: String? = null,
    val optionQuantities: Map<String, Int> = emptyMap()
)
