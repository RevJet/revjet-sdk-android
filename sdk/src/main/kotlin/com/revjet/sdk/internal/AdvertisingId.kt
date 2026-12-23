package com.revjet.sdk.internal

import android.content.Context
import com.google.android.gms.ads.identifier.AdvertisingIdClient
import com.revjet.sdk.logDebug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The device's advertising identifier, from Google Play services. */
internal object AdvertisingId {
    private data class Reading(
        val id: String,
        val isLimitAdTrackingEnabled: Boolean,
    )

    @Volatile
    private var cached: Reading? = null

    /**
     * Reads the identifier on [Dispatchers.IO], because the call blocks, and caches it for the process.
     *
     * Without Google Play services, there is no identifier and tracking is reported as limited. The ad
     * request still goes ahead.
     */
    suspend fun read(context: Context): Pair<String, Boolean> =
        withContext(Dispatchers.IO) {
            cached?.let { return@withContext it.id to it.isLimitAdTrackingEnabled }

            val reading =
                runCatching {
                    val info = AdvertisingIdClient.getAdvertisingIdInfo(context.applicationContext)
                    Reading(info.id.orEmpty(), info.isLimitAdTrackingEnabled)
                }.getOrElse { error ->
                    logDebug { "Advertising ID unavailable: ${error.message}" }
                    Reading(id = "", isLimitAdTrackingEnabled = true)
                }

            cached = reading
            reading.id to reading.isLimitAdTrackingEnabled
        }
}
