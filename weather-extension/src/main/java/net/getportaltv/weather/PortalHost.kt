package net.getportaltv.weather

import android.content.Context
import android.content.pm.PackageManager
import com.portal.tv.text.str

/**
 * Whether the app on the other end is the real Portal. The weather extension is signed with Portal's own key, so the real Portal
 * is the one signed with the same key as this app: the release key for both builds on GitHub and Google Play (Play's app signing
 * keeps Portal's key), and the same debug key for a debug pair.
 *
 * It matters because anyone can rebuild Portal from its source with their own key. Such a copy could take Portal's provider
 * name (`net.getportaltv.host`) and bind to this service; it would then be handed the weather and be able to stand in as the
 * weather page's host. Checking the signer turns it away.
 */
internal object PortalHost {

    /** Where Portal answers extensions' calls. */
    const val AUTHORITY = "net.getportaltv.host"

    /** What is shown and returned when the other end isn't Portal. */
    val NOT_PORTAL: String get() = str(R.string.isnt_portal_tv_weather_wont_work_with)

    /** The decision itself: one of the packages of the other end is signed like this app. Pure, so it can be tested. */
    internal fun trusted(packages: Collection<String>, signedLikeThisApp: (String) -> Boolean): Boolean =
        packages.any(signedLikeThisApp)

    /** Whether the app that holds Portal's provider name is the real Portal. False when there is none. */
    fun hostIsPortal(context: Context): Boolean {
        val owner = context.packageManager.resolveContentProvider(AUTHORITY, PackageManager.ComponentInfoFlags.of(0))?.packageName
            ?: return false
        return trusted(listOf(owner)) { sameSigner(context, it) }
    }

    /** Whether the app with this uid (the one that sent a message to the weather service) is the real Portal. */
    fun callerIsPortal(context: Context, uid: Int): Boolean {
        val packages = context.packageManager.getPackagesForUid(uid)?.toList() ?: return false
        return trusted(packages) { sameSigner(context, it) }
    }

    private fun sameSigner(context: Context, packageName: String): Boolean =
        context.packageManager.checkSignatures(context.packageName, packageName) == PackageManager.SIGNATURE_MATCH
}
