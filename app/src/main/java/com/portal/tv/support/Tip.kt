package com.portal.tv.support

/**
 * The tips someone can leave through Google Play, in the Google Play build. They unlock nothing: Portal is free either way.
 * Each is a consumable product in the Play Console, so it can be given again.
 */
enum class Tip(val productId: String, val listed: Boolean) {
    /** A small anonymous thank-you ($1). */
    SMALL("tip_small", listed = false),
    /** A bigger one ($5), whose giver may have a name of their choosing listed on the thank-you page. */
    LISTED("tip_listed", listed = true);

    companion object {
        fun forProduct(id: String): Tip? = entries.firstOrNull { it.productId == id }
    }
}

/** How a tip went. */
sealed class TipResult {
    /** Paid and finished. [orderId] is Google Play's order number, which Portal's developer can look up in the Play Console. */
    data class Given(val tip: Tip, val orderId: String) : TipResult()
    /** Paid with something slow (cash at a shop, say): Google Play finishes it later, and Portal says thank you then. */
    object Pending : TipResult()
    object Cancelled : TipResult()
    data class Failed(val message: String) : TipResult()
}
