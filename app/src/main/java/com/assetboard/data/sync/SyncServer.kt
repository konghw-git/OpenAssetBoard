package com.assetboard.data.sync

import com.assetboard.BuildConfig

internal fun currentSyncServerUrl(url: String): String = when (url.trimEnd('/')) {
    "https://khw-asset.216-158-79-137.sslip.io", "https://tyo.magnusk.top:9443" -> BuildConfig.SYNC_BASE_URL
    else -> url
}
