package com.monjur.cafepos.data.catalog

import com.monjur.cafepos.domain.catalog.Catalog
import com.monjur.cafepos.domain.time.BusinessTime

// Validate the menu itself before replacing the last usable copy.
internal fun Catalog.isUsable(): Boolean {
    if (version <= 0 || products.isEmpty() || vatPercent !in 0..100) return false
    if (products.any { (id, product) ->
            id.isBlank() || product.name.isBlank() || product.categoryId.isBlank() ||
                product.basePoisha < 0 || !groups.keys.containsAll(product.groupIds) ||
                product.sizes.any { (key, size) ->
                    key.isBlank() || size.name.isBlank() || size.extraPoisha < 0
                }
        }) return false

    val optionIds = mutableSetOf<String>()
    for ((id, group) in groups) {
        if (id.isBlank() || group.name.isBlank() || group.options.isEmpty()) return false
        if (listOfNotNull(group.max, group.maxDistinct, group.maxPerOption).any { it < 0 }) return false
        for ((key, option) in group.options) {
            if (key.isBlank() || !optionIds.add(key) || option.name.isBlank() || option.extraPoisha < 0) return false
        }
    }
    if (rules.any {
            it.id.isBlank() || it.optionId !in optionIds || it.relatedOptionIds.isEmpty() ||
                !optionIds.containsAll(it.relatedOptionIds)
        }) return false

    val (free, hour, threshold, coupon) = promotions
    return free.unitsPerFreeItem > 0 && hour.percent in 0..100 &&
        hour.zoneId == BusinessTime.zone.id && hour.startMinute in 0..1439 &&
        hour.endMinute in (hour.startMinute + 1)..1440 &&
        threshold.minimumPoisha >= 0 && threshold.amountPoisha >= 0 &&
        coupon.code.isNotBlank() && coupon.percent in 0..100 && coupon.capPoisha >= 0
}
