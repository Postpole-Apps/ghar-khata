package com.postpole.gharkhata.domain

import com.postpole.gharkhata.data.ProviderEntity

/**
 * The quantity a provider delivers on [epochDay] when nothing else is stored: [ProviderEntity.weekendQty]
 * on Saturday and Sunday when set, otherwise [ProviderEntity.defaultQty].
 */
fun Schedule.usualQty(provider: ProviderEntity, epochDay: Long): Double {
    val idx = weekdayIndex(epochDay)
    return if (idx == 5 || idx == 6) provider.weekendQty ?: provider.defaultQty else provider.defaultQty
}
