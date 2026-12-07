package com.portal.tv.ui

import android.content.Context
import android.util.TypedValue
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleCoroutineScope
import com.portal.tv.support.Supporters
import com.portal.tv.support.Tip
import com.portal.tv.support.TipResult
import com.portal.tv.support.TipStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Supporting Portal, from About: the two tips (through Google Play, in the Google Play build), the thank-you, asking someone who
 * left the listed tip for a name for the thank-you page, and showing that page's list.
 */
object SupportDialogs {

    /** Asks Google Play for the prices, then offers the two tips. */
    fun offer(activity: FragmentActivity, scope: LifecycleCoroutineScope, store: TipStore, onNamed: () -> Unit = {}) {
        scope.launch {
            val prices = store.prices()
            if (prices.size < Tip.entries.size) {
                PortalDialog.Builder(activity)
                    .setTitle("Tips aren't available")
                    .setMessage("Google Play isn't offering tips on this TV right now. Thank you for thinking of it.")
                    .setPositiveButton("OK", null)
                    .show()
                return@launch
            }
            PortalDialog.Builder(activity)
                .setTitle("Support Portal")
                .setMessage("Portal is free and stays free. A tip through Google Play helps keep it going, and unlocks nothing.")
                .setItems(arrayOf(
                    "${prices[Tip.SMALL]}  ·  A thank-you tip",
                    "${prices[Tip.LISTED]}  ·  A tip, with a name you choose on the thank-you page",
                )) { _, which ->
                    val tip = if (which == 0) Tip.SMALL else Tip.LISTED
                    scope.launch { handle(activity, store.give(activity, tip), onNamed) }
                }
                .setNegativeButton("Not now", null)
                .show()
        }
    }

    /** Thanks for a tip that has been paid, asking for a name if it was the listed one. */
    fun thank(activity: FragmentActivity, given: TipResult.Given, onNamed: () -> Unit = {}) {
        if (given.tip.listed) {
            Supporters.rememberUnnamed(activity, given.orderId)
            askName(activity, given.orderId, onNamed)
        } else {
            PortalDialog.Builder(activity)
                .setTitle("Thank you!")
                .setMessage("Your tip helps keep Portal going.")
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun handle(activity: FragmentActivity, result: TipResult, onNamed: () -> Unit) {
        when (result) {
            is TipResult.Given -> thank(activity, result, onNamed)
            TipResult.Pending -> PortalDialog.Builder(activity)
                .setTitle("Thank you!")
                .setMessage("Google Play will finish the payment. Portal will say thank you properly when it has gone through.")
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
                .setTitle("Thank you!")
                .setMessage("Your tip helps keep Portal going. Adding names to the thank-you page isn't open yet; you can add yours from About later.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val input = EditText(activity).apply {
            hint = "Your name, as it should be shown"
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
            .setTitle("Thank you! Add your name?")
            .setMessage(
                "Your name can go on the thank-you page at getportaltv.net/thanks and in Portal's About. Use any name you like, " +
                    "such as a first name or a nickname: it will be public. Portal's developer reads each one before it is listed."
            )
            .setView(box)
            .setPositiveButton("Send") { _, _ ->
                val name = Supporters.clean(input.text.toString())
                if (name == null) {
                    Toast.makeText(activity, "No name to send. You can add one from About later.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val app = activity.applicationContext
                kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
                    val sent = withContext(Dispatchers.IO) { Supporters.send(name, orderId, com.portal.tv.BuildConfig.VERSION_NAME) }
                    if (sent) Supporters.forget(app, orderId)
                    Toast.makeText(
                        app,
                        if (sent) "Thanks, $name! Your name will be listed once it has been checked."
                        else "Couldn't send your name. You can try again from About.",
                        Toast.LENGTH_LONG
                    ).show()
                    onNamed()
                }
            }
            .setNeutralButton("Don't list me") { _, _ ->
                Supporters.forget(activity, orderId)
                onNamed()
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    /** The people who supported Portal and chose to be listed. */
    fun showSupporters(activity: FragmentActivity, names: List<String>) {
        PortalDialog.Builder(activity)
            .setTitle("Thank you, supporters")
            .setMessage("These people left a tip to keep Portal going:\n\n" + names.joinToString("\n"))
            .setBodyMaxHeightFraction(0.6f)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun dp(context: Context, d: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, d.toFloat(), context.resources.displayMetrics).toInt()
}
