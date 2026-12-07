package com.portal.tv.support

import android.app.Activity
import android.content.Context

/**
 * The GitHub build takes no tips through Google Play (it isn't on Google Play); it has its coffee link instead. This stands in
 * for the Google Play build's tip store so the shared code needn't know which build it is in.
 */
@Suppress("UNUSED_PARAMETER")
class TipStore(context: Context) {
    val available = false
    suspend fun prices(): Map<Tip, String> = emptyMap()
    suspend fun give(activity: Activity, tip: Tip): TipResult = TipResult.Failed("Tips go through Google Play")
    suspend fun finishWaiting(): List<TipResult.Given> = emptyList()
    fun close() {}
}
