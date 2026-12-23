package com.monjur.cafepos.domain.catalog

data class Violation(val id: String, val message: String)

fun validate(selection: ItemSelection, product: Product, catalog: Catalog): List<Violation> {
    if (catalog.products[selection.productId] != product) {
        return listOf(Violation("product", "Select a product from the current menu."))
    }

    return buildList {
        when {
            product.sizes.isNotEmpty() && selection.sizeId == null ->
                add(Violation("size", "Choose a size for ${product.name}."))
            selection.sizeId != null && selection.sizeId !in product.sizes ->
                add(Violation("size", "That size is unavailable for ${product.name}."))
        }

        val selected = mutableMapOf<String, Int>()
        val names = mutableMapOf<String, String>()
        val unknown = selection.optionQuantities.keys.toMutableSet()

        for ((groupId, group) in catalog.groups) {
            val allowed = groupId in product.groupIds
            val quantities = mutableMapOf<String, Int>()
            for ((id, option) in group.options) {
                names[id] = option.name
                unknown.remove(id)
                val count = selection.optionQuantities[id] ?: continue
                when {
                    count < 0 -> add(Violation(groupId, "${option.name} quantity cannot be negative."))
                    count == 0 -> continue
                    !allowed -> add(Violation(groupId, "${option.name} is unavailable for ${product.name}."))
                    else -> quantities[id] = count
                }
            }
            if (allowed) {
                addAll(group.checkLimits(groupId, quantities))
                selected.putAll(quantities)
            }
        }
        for (id in unknown) {
            if (selection.optionQuantities.getValue(id) != 0) {
                add(Violation(id, "Option '$id' is no longer on the menu."))
            }
        }
        for (id in product.groupIds) {
            if (id !in catalog.groups) add(Violation(id, "Missing modifier group '$id'."))
        }
        for (rule in catalog.rules) {
            rule.checkSelection(selected.keys, names)?.let { add(it) }
        }
    }
}

private fun ModifierGroup.checkLimits(
    id: String,
    quantities: Map<String, Int>
): List<Violation> = buildList {
    if (max != null && quantities.values.sumOf { it.toLong() } > max) {
        add(Violation(id, "$name allows at most $max in total."))
    }
    if (maxDistinct != null && quantities.size > maxDistinct) {
        add(Violation(id, "$name allows at most $maxDistinct different options."))
    }
    if (maxPerOption != null) {
        for ((optionId, count) in quantities) {
            if (count > maxPerOption) {
                add(Violation(id, "${options.getValue(optionId).name} allows at most $maxPerOption."))
            }
        }
    }
}

private fun OptionRule.checkSelection(
    selected: Set<String>,
    names: Map<String, String>
): Violation? {
    if (optionId !in selected) return null
    val trigger = names.getValue(optionId)
    val matches = relatedOptionIds.filter { it in selected }
    return when (kind) {
        RuleKind.REQUIRES_ANY -> if (matches.isEmpty()) {
            val choices = relatedOptionIds.joinToString(" or ") { names[it] ?: it }
            Violation(id, "$trigger requires $choices.")
        } else null

        RuleKind.EXCLUDES -> if (matches.isNotEmpty()) {
            val conflicts = matches.joinToString { names.getValue(it) }
            Violation(id, "$trigger cannot be combined with $conflicts.")
        } else null
    }
}
