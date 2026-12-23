package com.monjur.cafepos.domain.pricing

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.catalog.ItemSelection
import com.monjur.cafepos.domain.catalog.validate

@kotlinx.serialization.Serializable
data class OrderLine(val selection: ItemSelection, val quantity: Int) {
    init {
        require(quantity > 0) { "Line quantity must be positive." }
    }
}

data class OptionCharge(
    val optionId: String,
    val quantityPerUnit: Int,
    val priceEachPoisha: Long
) {
    val chargePerUnitPoisha = Math.multiplyExact(priceEachPoisha, quantityPerUnit.toLong())
}

data class PricedLine(
    val line: OrderLine,
    val categoryId: String,
    val basePoisha: Long,
    val sizePoisha: Long,
    val options: List<OptionCharge>
) {
    val unitPricePoisha = options.fold(Math.addExact(basePoisha, sizePoisha)) { total, option ->
        Math.addExact(total, option.chargePerUnitPoisha)
    }
    val lineTotalPoisha = Math.multiplyExact(unitPricePoisha, line.quantity.toLong())
}

/** Prices one configured line before discounts and VAT. All prices come from the same catalog. */
fun priceLine(line: OrderLine, catalog: Catalog): PricedLine {
    val selection = line.selection.copy(optionQuantities = line.selection.optionQuantities.toMap())
    val product = requireNotNull(catalog.products[selection.productId]) {
        "This product is no longer on the menu."
    }
    val violations = validate(selection, product, catalog)
    require(violations.isEmpty()) { violations.joinToString { it.message } }

    val sizePoisha = selection.sizeId?.let { product.sizes.getValue(it).extraPoisha } ?: 0L
    val options = buildList {
        for (groupId in product.groupIds.distinct()) {
            val group = catalog.groups.getValue(groupId)
            for ((id, option) in group.options) {
                val count = selection.optionQuantities[id] ?: continue
                if (count > 0) add(OptionCharge(id, count, option.extraPoisha))
            }
        }
    }
    return PricedLine(
        line = line.copy(selection = selection),
        categoryId = product.categoryId,
        basePoisha = product.basePoisha,
        sizePoisha = sizePoisha,
        options = options
    )
}
