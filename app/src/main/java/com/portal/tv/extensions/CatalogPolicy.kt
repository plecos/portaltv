package com.portal.tv.extensions

import com.portal.tv.R
import com.portal.tv.text.str

/**
 * The rules a signed catalog must meet on top of its signature. A signature says who published a file, not that it is
 * current, so the catalog also says how new it is (`serial`) and how long it may be relied on (`expires`).
 */
object CatalogPolicy {

    /**
     * No catalog with a lower serial is read. Raised with each Portal release to the serial current at the time, so a
     * freshly installed Portal (which has seen no catalog yet) can't be shown a catalog older than its own release.
     */
    const val MIN_SERIAL = 10L

    /**
     * Signing keys of Portal's own extensions besides Portal's release key (which Portal knows from itself): an app signed
     * with one of these may use a package name reserved for Portal's own apps. Keep in step with docs/catalog/first-party-signers.txt
     * (a test checks they match). Scenic Travel is signed by Google Play's app signing key, so Portal's key isn't its signer.
     */
    val FIRST_PARTY_SIGNERS = setOf(
        "0c4cdca0506e8a74ea81637c67e5e87a3560b5b671deb33a2b263ff89fa2a74a", // Scenic Travel (Play app signing key)
    )

    /** Portal's own extensions that are also on Google Play. The Google Play build offers these from there. */
    val ON_GOOGLE_PLAY = setOf("net.getportaltv.weather")

    /**
     * The catalog as the Google Play build uses it. Play doesn't let an app install other apps, so it lists only what comes
     * from Google Play: the entries that already do, and Portal's own extensions that are on Play too ([ON_GOOGLE_PLAY]), whose
     * downloads are dropped. Withdrawals are kept whole.
     */
    fun forGooglePlay(catalog: Catalog): Catalog = catalog.copy(
        extensions = catalog.extensions.mapNotNull { entry ->
            when {
                entry.isPlay -> entry
                entry.packageName in ON_GOOGLE_PLAY -> entry.copy(distribution = Distribution.PLAY, versions = emptyList())
                else -> null
            }
        }
    )

    /** The most a catalog may say it is good for, counted from now. The signing tool's default is half of this. */
    const val MAX_VALIDITY_DAYS = 365L

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * What time it is for the purpose of expiry: the later of the TV's clock and the latest publication day (`updated`) of a
     * signed catalog Portal has used. A TV whose clock was reset to long ago (or never set) can't make an old catalog look
     * current, and nothing unsigned can move it. A clock that runs fast can cause an early pause, which a corrected clock ends.
     */
    fun effectiveNow(deviceNowMs: Long, latestServerDateMs: Long): Long = maxOf(deviceNowMs, latestServerDateMs)

    /** Why a signed catalog can't be used, in words for the person, or null if it meets the rules. */
    fun check(catalog: Catalog, nowMs: Long): String? = when {
        catalog.serial < MIN_SERIAL -> str(R.string.catalog_has_no_serial_number_or_old_one)
        catalog.expiresAtMs <= 0 -> str(R.string.catalog_has_no_expiry_date_not_used)
        catalog.expiresAtMs - nowMs > MAX_VALIDITY_DAYS * DAY_MS -> str(R.string.catalogs_expiry_date_more_than_year_away)
        else -> null
    }
}
