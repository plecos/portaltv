package com.portal.tv.mymedia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoFrameTest {

    @Test
    fun landscapePhotosFillTheScreenEvenly() {
        for ((w, h) in listOf(1920 to 1080, 4032 to 3024, 6000 to 4000)) {
            val at = PhotoFrame.place(w, h, 1920, 1080)
            assertTrue("$w x $h", at.fills)
            assertTrue(at.width >= 1919.5f && at.height >= 1079.5f)
            // What is cut off is the same on both sides, and the picture isn't stretched.
            assertEquals(1920f, at.left * 2 + at.width, 0.5f)
            assertEquals(1080f, at.top * 2 + at.height, 0.5f)
            assertEquals(w.toFloat() / h, at.width / at.height, 0.01f)
        }
    }

    @Test
    fun portraitPhotosAndPanoramasAreShownWhole() {
        val portrait = PhotoFrame.place(3024, 4032, 1920, 1080)
        assertFalse(portrait.fills)
        assertEquals(1080f, portrait.height, 0.5f)
        assertEquals(810f, portrait.width, 0.5f)
        assertEquals(555f, portrait.left, 0.5f)
        val panorama = PhotoFrame.place(9000, 2000, 1920, 1080)
        assertFalse(panorama.fills)
        assertEquals(1920f, panorama.width, 0.5f)
        assertEquals(0f, panorama.left, 0.5f)
    }

    @Test
    fun picturesAreShrunkButNeverEnlarged() {
        assertEquals(2560 to 1920, PhotoFrame.within(4032, 3024, 2560))
        assertEquals(1920 to 2560, PhotoFrame.within(3024, 4032, 2560))
        assertEquals(800 to 600, PhotoFrame.within(800, 600, 2560))
        assertEquals(2560 to 1, PhotoFrame.within(100_000, 10, 2560))
    }
}
