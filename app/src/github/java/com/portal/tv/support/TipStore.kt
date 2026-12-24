package com.portal.tv.support

import android.app.Activity
import android.content.Context
import com.portal.tv.R
import com.portal.tv.text.str

/**
 * The GitHub build takes no tips through Google Play (it isn't on Google Play); it has its coffee link instead. This stands in
 * for the Google Play build's tip store so the shared code needn't know which build it is in.
 */
@Suppress("UNUSED_PARAMETER")
class TipStore(context: Context) {
    val available = false
    suspend fun prices(): Map<Tip, String> = emptyMap()
    suspend fun give(activity: Activity, tip: Tip): TipResult = TipResult.Failed(str(R.string.tips_go_through_google_play))
    suspend fun finishWaiting(): List<TipResult.Given> = emptyList()
    fun close() {}
}
