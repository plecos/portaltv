package com.portal.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.portal.tv.mymedia.MyMedia
import com.portal.tv.mymedia.MyMedia.Received
import com.portal.tv.mymedia.MyMediaView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Opening, keeping and showing photos and videos needs Android's own decoders, so this runs on an emulator (see ci.yml). */
@RunWith(AndroidJUnit4::class)
class MyMediaDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val before = MyMedia.all(context)
    private val sent = File(context.cacheDir, "sent.bin")

    private fun added() = MyMedia.all(context) - before.toSet()
    private fun receive(bytes: ByteArray, length: Long = bytes.size.toLong()) = MyMedia.receive(context, bytes.inputStream(), length)

    /** Only what the test added: there may be real photos on the device. */
    @After
    fun tidy() {
        added().forEach { MyMedia.remove(context, it) }
        sent.delete()
    }

    /** A photo as a phone writes it: lying on its side, with a note of which way is up, the phone's make and the place. */
    private fun phonePhoto(): ByteArray {
        val side = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        side.eraseColor(Color.BLUE)
        // The left side as stored is the top once it is turned.
        for (x in 0 until 1000 step 10) for (y in 0 until 3000 step 10) side.setPixels(IntArray(100) { Color.RED }, 0, 10, x, y, 10, 10)
        sent.outputStream().use { side.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(sent.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_MAKE, "PhoneMaker")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "47/1,36/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            saveAttributes()
        }
        return sent.readBytes()
    }

    @Test
    fun aPhotoIsKeptUprightWithoutItsPlaceAndOutOfBackups() {
        assertEquals(Received.ADDED, receive(phonePhoto()))
        val item = added().single()
        val file = MyMedia.file(context, item)
        assertTrue(file.path.startsWith(context.noBackupFilesDir.path))
        val kept = BitmapFactory.decodeFile(file.path)
        assertEquals(1920 to 2560, kept.width to kept.height)
        assertTrue("red is at the top", Color.red(kept.getPixel(960, 100)) > 200)
        assertTrue("blue is at the bottom", Color.blue(kept.getPixel(960, 2400)) > 200)
        val exif = ExifInterface(file.path)
        assertFalse(exif.getLatLong(FloatArray(2)))
        assertEquals(null, exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNotNull(MyMedia.thumbnail(context, item))
        val picture = MyMedia.picture(context, item, 1920, 1080)!!
        assertEquals(1920 to 1080, picture.width to picture.height)
    }

    @Test
    fun whatIsNotAPhotoOrVideoLeavesNothingBehind() {
        assertEquals(Received.UNREADABLE, receive(ByteArray(50_000) { (it * 7).toByte() }))
        assertEquals(Received.CUT_SHORT, receive(phonePhoto().copyOf(1_000), 500_000))
        assertTrue(added().isEmpty())
        val folder = File(context.noBackupFilesDir, "my_media")
        assertTrue(folder.list().orEmpty().none { it.startsWith("incoming_") })
    }

    @Test
    fun aPhotoAndAVideoBothShow() {
        assertEquals(Received.ADDED, receive(phonePhoto()))
        val video = context.assets.open("backgrounds/aurora2.mp4").use { it.readBytes() }
        assertEquals(Received.ADDED, receive(video))
        val items = added()
        assertEquals(listOf(false, true), items.map { it.isVideo })
        ActivityScenario.launch(PortalActivity::class.java).use { scenario ->
            for (item in items) {
                val shown = CountDownLatch(1)
                scenario.onActivity { activity ->
                    val view = MyMediaView(activity, drifts = true) { 0f }
                    view.onShown = { shown.countDown() }
                    activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    view.start(activity.lifecycleScope, listOf(item), 10)
                }
                assertTrue("${item.name} wasn't shown", shown.await(30, TimeUnit.SECONDS))
            }
        }
    }
}
