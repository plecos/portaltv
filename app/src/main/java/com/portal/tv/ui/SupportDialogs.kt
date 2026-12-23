package com.portal.tv.ui

import android.content.Context
import android.util.TypedValue
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleCoroutineScope
import com.portal.tv.R
import com.portal.tv.support.SupportReminder
import com.portal.tv.support.Supporters
import com.portal.tv.support.Tip
import com.portal.tv.support.TipResult
import com.portal.tv.support.TipStore
import com.portal.tv.text.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Supporting Portal, from About: the two tips (through Google Play, in the Google Play build), the thank-you, asking someone who
 * left the listed tip for a name for the thank-you page, and showing that page's list.
 */
object SupportDialogs {

    /** Asks Google Play for the prices, then offers the two tips. */
    fun offer(
        activity: FragmentActivity, scope: LifecycleCoroutineScope, store: TipStore, onNamed: () -> Unit = {},
        /** The store has nothing more to do, for a caller that made one just for this. */
        onClosed: () -> Unit = {},
    ) {
        scope.launch {
            val prices = store.prices()
            if (prices.size < Tip.entries.size) {
                PortalDialog.Builder(activity)
                    .setTitle(str(R.string.tips_arent_available))
                    .setMessage(str(R.string.google_play_isnt_offering_tips_on_tv))
                    .setPositiveButton("OK", null)
                    .show()
                onClosed()
                return@launch
            }
            var chosen = false
            PortalDialog.Builder(activity)
                .setTitle(str(R.string.support_portal))
                .setMessage(str(R.string.portal_free_and_stays_free_tip_through))
                .setItems(arrayOf(
                    str(R.string.thank_you_tip, prices[Tip.SMALL]),
                    str(R.string.tip_with_name_you_choose_on_thank_you, prices[Tip.LISTED]),
                )) { _, which ->
                    val tip = if (which == 0) Tip.SMALL else Tip.LISTED
                    chosen = true
                    scope.launch {
                        handle(activity, store.give(activity, tip), onNamed)
                        onClosed()
                    }
                }
                .setNegativeButton(str(R.string.not_now), null)
                .setOnDismissListener { if (!chosen) onClosed() }
                .show()
        }
    }

    /**
     * The Google Play build's occasional reminder (see [SupportReminder]). Going back without choosing is "Not now".
     */
    fun remind(activity: FragmentActivity, scope: LifecycleCoroutineScope): PortalDialog {
        // Counted as shown from the start, so leaving Portal with it open doesn't bring it straight back.
        SupportReminder.later(activity)
        return PortalDialog.Builder(activity)
            .setTitle(str(R.string.enjoying_portal_help_keep_going))
            .setItems(arrayOf(str(R.string.rate_on_google_play), str(R.string.leave_tip), str(R.string.not_now), str(R.string.dont_ask_again))) { _, which ->
                when (which) {
                    0 -> {
                        SupportReminder.stop(activity)
                        PlayStore.open(activity, com.portal.tv.BuildConfig.APPLICATION_ID, "Portal")
                    }
                    1 -> {
                        val store = TipStore(activity)
                        offer(activity, scope, store, onClosed = store::close)
                    }
                    3 -> SupportReminder.stop(activity)
                }
            }
            .show()
    }

    /** Thanks for a tip that has been paid, asking for a name if it was the listed one. */
    fun thank(activity: FragmentActivity, given: TipResult.Given, onNamed: () -> Unit = {}) {
        SupportReminder.stop(activity)
        if (given.tip.listed) {
            Supporters.rememberUnnamed(activity, given.orderId)
            askName(activity, given.orderId, onNamed)
        } else {
            PortalDialog.Builder(activity)
                .setTitle(str(R.string.thank_you))
                .setMessage(str(R.string.your_tip_helps_keep_portal_going))
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun handle(activity: FragmentActivity, result: TipResult, onNamed: () -> Unit) {
        when (result) {
            is TipResult.Given -> thank(activity, result, onNamed)
            TipResult.Pending -> PortalDialog.Builder(activity).also { SupportReminder.stop(activity) }
                .setTitle(str(R.string.thank_you))
                .setMessage(str(R.string.google_play_will_finish_payment_portal))
                .setPositiveButton("OK", null)
                .show()
            TipResult.Cancelled -> Unit
            is TipResult.Failed -> Toast.makeText(activity, result.message, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Asks for the name to list for the tip with order number [orderId]. "Not now" keeps the offer in About; "Don't list me"
     * drops it.
     */
    fun askName(activity: FragmentActivity, orderId: String, onNamed: () -> Unit = {}) {
        if (!Supporters.canSend()) {
            PortalDialog.Builder(activity)
                .setTitle(str(R.string.thank_you))
                .setMessage(str(R.string.your_tip_helps_keep_portal_going_adding))
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val input = EditText(activity).apply {
            hint = str(R.string.your_name_as_should_shown)
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(Supporters.MAX_NAME))
            val pad = dp(activity, 16)
            setPadding(pad, pad, pad, pad)
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), 0)
            addView(input)
        }
        PortalDialog.Builder(activity)
            .setTitle(str(R.string.thank_you_add_your_name))
            .setMessage(
                str(R.string.your_name_can_go_on_thank_you_page_at)
            )
            .setView(box)
            .setPositiveButton(str(R.string.send)) { _, _ ->
                val name = Supporters.clean(input.text.toString())
                if (name == null) {
                    Toast.makeText(activity, str(R.string.no_name_send_you_can_add_one_from_about), Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val app = activity.applicationContext
                kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
                    val sent = withContext(Dispatchers.IO) { Supporters.send(name, orderId, com.portal.tv.BuildConfig.VERSION_NAME) }
                    if (sent) Supporters.forget(app, orderId)
                    Toast.makeText(
                        app,
                        if (sent) str(R.string.thanks_your_name_will_listed_once_has, name)
                        else str(R.string.couldnt_send_your_name_you_can_try_again),
                        Toast.LENGTH_LONG
                    ).show()
                    onNamed()
                }
            }
            .setNeutralButton(str(R.string.dont_list_me)) { _, _ ->
                Supporters.forget(activity, orderId)
                onNamed()
            }
            .setNegativeButton(str(R.string.not_now), null)
            .show()
    }

    /** The people who supported Portal and chose to be listed. */
    fun showSupporters(activity: FragmentActivity, names: List<String>) {
        PortalDialog.Builder(activity)
            .setTitle(str(R.string.thank_you_supporters))
            .setMessage(str(R.string.these_people_left_tip_keep_portal_going) + names.joinToString("\n"))
            .setBodyMaxHeightFraction(0.6f)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun dp(context: Context, d: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, d.toFloat(), context.resources.displayMetrics).toInt()
}
