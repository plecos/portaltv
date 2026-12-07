package com.portal.tv.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Opening an app's Google Play page: what the Google Play build does where the GitHub build would install. */
object PlayStore {

    /** The app's Google Play page on the web. Made from the package name only, so nothing else can be pointed at. */
    fun webUrl(packageName: String) = "https://play.google.com/store/apps/details?id=$packageName"

    /**
     * Opens [packageName]'s page in the TV's Google Play app. On a TV without Play, shows the page's address as a QR code to
     * open on a phone instead. [name] is what the app is called, for the dialog's title.
     */
    fun open(context: Context, packageName: String, name: String) {
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (store.resolveActivity(context.packageManager) != null && runCatching { context.startActivity(store) }.isSuccess) return
        val d = context.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val url = webUrl(packageName)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(px(24), px(8), px(24), px(8))
            addView(ImageView(context).apply {
                setImageBitmap(QrCode.bitmap(url, px(220)))
                layoutParams = LinearLayout.LayoutParams(px(220), px(220))
            })
            addView(TextView(context).apply {
                text = url
                textSize = 13f
                setTextColor(Color.rgb(176, 176, 192))
                gravity = Gravity.CENTER
                setPadding(0, px(8), 0, 0)
            })
        }
        PortalDialog.Builder(context)
            .setTitle("Get $name on Google Play")
            .setMessage("This TV can't open Google Play. Open this address on a phone or computer and install it on this TV from there.")
            .setView(box)
            .setNegativeButton("Close", null)
            .show()
    }
}
