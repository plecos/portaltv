package com.portal.tv.mymedia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyMediaTest {

    private val photo = MyMedia.newName(1_700_000_000_000, 1, "jpg")
    private val video = MyMedia.newName(1_700_000_000_001, -1, "mp4")

    @Test
    fun onlyWholeItemsAreListedOldestFirst() {
        val items = MyMedia.itemsIn(listOf(video, "$photo.thumb", "incoming_0000abcd", "incoming_$photo", "notes.jpg", photo))
        assertEquals(listOf(photo, video), items.map { it.name })
        assertEquals(listOf(false, true), items.map { it.isVideo })
    }

    @Test
    fun aDeletedChoiceShowsThemAll() {
        val all = MyMedia.itemsIn(listOf(photo, video))
        assertEquals(listOf(video), MyMedia.shown(all, video).map { it.name })
        assertEquals(all, MyMedia.shown(all, ""))
        assertEquals(all, MyMedia.shown(all, "gone.jpg"))
        assertTrue(MyMedia.shown(emptyList(), video).isEmpty())
    }

    @Test
    fun aKidGetsOnlyWhatWasAllowed() {
        val all = MyMedia.itemsIn(listOf(photo, video))
        assertTrue(MyMedia.allowed(all, emptySet()).isEmpty())
        assertEquals(listOf(video), MyMedia.allowed(all, setOf(video, "gone.jpg")).map { it.name })
        // A choice that is no longer allowed gives way to the ones that are, never to the rest.
        assertEquals(listOf(video), MyMedia.shown(MyMedia.allowed(all, setOf(video)), photo).map { it.name })
    }

    @Test
    fun aFileIsRefusedWhenItWouldFillTheTv() {
        val room = 8_000_000_000L
        assertNull(MyMedia.refusal(5_000_000, room, 0))
        assertEquals(MyMedia.Received.TOO_BIG, MyMedia.refusal(MyMedia.MAX_BYTES + 1, room, 0))
        assertEquals(MyMedia.Received.NO_ROOM, MyMedia.refusal(5_000_000, 504_000_000, 0))
        assertEquals(MyMedia.Received.FULL, MyMedia.refusal(5_000_000, room, 1_000))
    }
}
