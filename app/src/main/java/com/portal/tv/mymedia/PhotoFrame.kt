package com.portal.tv.mymedia

/** Where a picture goes on a screen of another shape. Free of Android types so it can be unit tested. */
object PhotoFrame {

    /** The picture's rectangle on the screen; it reaches past the edges when it [fills] the screen. */
    data class Placement(val left: Float, val top: Float, val width: Float, val height: Float, val fills: Boolean)

    /** Filling the screen may cut off up to a quarter of the picture (a 4:3 photo loses that much on a 16:9 TV). */
    private const val MIN_VISIBLE = 0.74f

    /**
     * Fills the screen when that cuts off little enough, which a landscape photo or video allows; otherwise (a portrait
     * one, a panorama) shows the whole picture with room beside or above it.
     */
    fun place(width: Int, height: Int, screenWidth: Int, screenHeight: Int): Placement {
        val across = screenWidth.toFloat() / width
        val down = screenHeight.toFloat() / height
        val fills = minOf(across, down) / maxOf(across, down) >= MIN_VISIBLE
        val scale = if (fills) maxOf(across, down) else minOf(across, down)
        val w = width * scale
        val h = height * scale
        return Placement((screenWidth - w) / 2, (screenHeight - h) / 2, w, h, fills)
    }

    /** The size to keep a picture at so its longer side is at most [max]; never larger than it was. */
    fun within(width: Int, height: Int, max: Int): Pair<Int, Int> {
        val longer = maxOf(width, height)
        if (longer <= max) return width to height
        val scale = max.toDouble() / longer
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }
}
