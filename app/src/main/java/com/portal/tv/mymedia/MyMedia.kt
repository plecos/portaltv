package com.portal.tv.mymedia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.util.Log
import com.portal.tv.repo.ProfileManager
import com.portal.tv.settings.BackgroundSettings
import com.portal.tv.video.DownloadedVideos
import com.portal.tv.video.Mp4Fixer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.SecureRandom

/**
 * The household's own photos and videos, sent from a phone (see [PhoneUpload]) and shown as the home screen's background or
 * the screen saver.
 *
 * They are kept in Android's no-backup folder, so they never go into the TV's Google backup or a transfer to another device.
 * Nothing about them is kept anywhere else: the names they had on the phone are dropped, and photos are saved afresh, which
 * leaves behind the place and time a phone writes into them.
 */
object MyMedia {

    private const val TAG = "Portal"

    /** Saved as the home screen's background mode to mean these photos and videos. */
    const val MODE = "mine"

    /** A photo as phones make them is well under this; a video of a few minutes too. */
    const val MAX_BYTES = 1_000_000_000L
    /** Room always left on the TV for everything else. */
    private const val KEEP_FREE = 500_000_000L
    private const val MAX_ITEMS = 1_000
    /** The longer side a photo is kept at: enough to fill a TV after cropping, and about 1 MB. */
    private const val PHOTO_SIDE = 2560

    /** One photo or video, known only by the file name Portal gave it. */
    data class Item(val name: String) {
        val isVideo get() = name.endsWith(".mp4")
    }

    /** What became of a file a phone sent. */
    enum class Received { ADDED, TOO_BIG, NO_ROOM, FULL, UNREADABLE, CUT_SHORT }

    private val namePattern = Regex("\\d{13}_[0-9a-f]{8}\\.(jpg|mp4)")

    /** The items in a folder listing, oldest first. Anything else in the folder (thumbnails, half-sent files) is left out. */
    internal fun itemsIn(names: List<String>): List<Item> = names.filter { namePattern.matches(it) }.sorted().map { Item(it) }

    internal fun newName(now: Long, random: Int, extension: String) = "%013d_%08x.%s".format(java.util.Locale.ROOT, now, random, extension)

    /** What the home screen shows: the one item chosen, or all of them in turn if none is (or it has been deleted). */
    internal fun shown(all: List<Item>, chosen: String): List<Item> = all.filter { it.name == chosen }.ifEmpty { all }

    /** Why a file of [length] bytes can't be taken, or null if it can. */
    internal fun refusal(length: Long, free: Long, count: Int): Received? = when {
        length > MAX_BYTES -> Received.TOO_BIG
        count >= MAX_ITEMS -> Received.FULL
        free - length < KEEP_FREE -> Received.NO_ROOM
        else -> null
    }

    private fun dir(context: Context) = File(context.noBackupFilesDir, "my_media").also { it.mkdirs() }

    fun file(context: Context, item: Item) = File(dir(context), item.name)

    private fun thumbFile(context: Context, item: Item) = File(dir(context), item.name + ".thumb")

    fun all(context: Context): List<Item> = itemsIn(dir(context).list().orEmpty().toList())

    /** The items the active profile may use: all of them, or for a kid the ones a parent allowed. */
    fun available(context: Context): List<Item> {
        val profile = ProfileManager.getActive(context)
        val all = all(context)
        return if (profile?.isKids == true) allowed(all, BackgroundSettings.kidMyMedia(context, profile.id)) else all
    }

    internal fun allowed(all: List<Item>, names: Set<String>): List<Item> = all.filter { it.name in names }

    /** What this profile's home screen shows when its background is [MODE]. */
    fun forBackground(context: Context): List<Item> = shown(available(context), BackgroundSettings.getMyMedia(context))

    fun remove(context: Context, item: Item) {
        file(context, item).delete()
        thumbFile(context, item).delete()
    }

    fun removeAll(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }

    /** Clears what a transfer that was cut off (the TV lost power, say) left behind. Call it when none is running. */
    fun tidy(context: Context) {
        dir(context).listFiles()?.filter { it.name.startsWith(PART) }?.forEach { it.delete() }
    }

    // ---------- Seconds per photo, one setting for the TV ----------

    val PACES = listOf(10, 30, 60, 300)
    private const val DEFAULT_PACE = 30

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("my_media", Context.MODE_PRIVATE)

    fun pace(context: Context): Int = prefs(context).getInt("pace", DEFAULT_PACE).takeIf { it in PACES } ?: DEFAULT_PACE

    fun setPace(context: Context, seconds: Int) {
        prefs(context).edit().putInt("pace", seconds).apply()
    }

    // ---------- Taking what a phone sends ----------

    private const val PART = "incoming_"
    private val random = SecureRandom()
    /** Photos are opened one at a time, so several arriving together can't use up the TV's memory. */
    private val opening = Any()

    /** Reads [length] bytes from [input] and keeps them if they are a photo or video this TV can show. Call off the main thread. */
    fun receive(context: Context, input: InputStream, length: Long): Received {
        val folder = dir(context)
        refusal(length, folder.usableSpace, all(context).size)?.let { return it }
        val part = File(folder, PART + "%08x".format(random.nextInt()))
        try {
            try {
                part.outputStream().use { out -> if (input.copyTo(out, 64 * 1024) != length) return Received.CUT_SHORT }
            } catch (e: IOException) {
                Log.w(TAG, "A file from a phone stopped arriving: ${e.message}")
                return Received.CUT_SHORT
            }
            return synchronized(opening) { if (keepPhoto(context, part) || keepVideo(context, part)) Received.ADDED else Received.UNREADABLE }
        } finally {
            part.delete()
            File(part.path + ".fixed").delete()
        }
    }

    private fun name(extension: String) = newName(System.currentTimeMillis(), random.nextInt(), extension)

    /** Saves [part] as a JPEG the right way up and no bigger than a TV needs. False if it isn't a photo. */
    private fun keepPhoto(context: Context, part: File): Boolean {
        val photo = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(part)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                val (w, h) = PhotoFrame.within(info.size.width, info.size.height, PHOTO_SIDE)
                decoder.setTargetSize(w, h)
            }
        } catch (e: IOException) {
            Log.d(TAG, "Not opened as a photo: ${e.message}")   // as every video is
            return false
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "A photo was too large to open")
            return false
        }
        val item = Item(name("jpg"))
        return save(context, item, photo) { writeJpeg(photo, it, 90) }
    }

    private fun keepVideo(context: Context, part: File): Boolean {
        if (!DownloadedVideos.playable(part)) return false
        var video = part
        // A fragmented MP4 can't loop, so make it an ordinary one before it is kept.
        if (Mp4Fixer.needsFixing(part)) {
            video = File(part.path + ".fixed")
            if (!Mp4Fixer.fix(part, video)) return false
        }
        val item = Item(name("mp4"))
        return save(context, item, frameOf(video)) { if (!video.renameTo(it)) throw IOException("couldn't rename") }
    }

    /** Writes the thumbnail and then the item itself, so an item in the list is always a whole one. */
    private fun save(context: Context, item: Item, picture: Bitmap?, write: (File) -> Unit): Boolean = try {
        picture?.let { writeJpeg(composed(it, THUMB_WIDTH, THUMB_HEIGHT), thumbFile(context, item), 85) }
        val out = File(dir(context), PART + item.name)
        write(out)
        if (!out.renameTo(file(context, item))) throw IOException("couldn't rename")
        true
    } catch (e: IOException) {
        Log.w(TAG, "Couldn't keep a file from a phone: ${e.message}")
        File(dir(context), PART + item.name).delete()
        remove(context, item)
        false
    }

    private fun writeJpeg(bitmap: Bitmap, file: File, quality: Int) {
        file.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) throw IOException("couldn't save") }
    }

    private fun frameOf(video: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(video.path)
            val at = Mp4Fixer.durationMs(video) * 1000 / 10
            retriever.getFrameAtTime(at) ?: retriever.getFrameAtTime(0)
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    // ---------- Showing them ----------

    private const val THUMB_WIDTH = 320
    private const val THUMB_HEIGHT = 180

    /** The small picture for lists, or null if there is none. Call off the main thread. */
    fun thumbnail(context: Context, item: Item): Bitmap? = BitmapFactory.decodeFile(thumbFile(context, item).path)

    /** The photo made ready for a screen of this size, or null if it can't be read. Call off the main thread. */
    fun picture(context: Context, item: Item, width: Int, height: Int): Bitmap? = try {
        BitmapFactory.decodeFile(file(context, item).path)?.let { composed(it, width, height) }
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Not enough memory to show a photo")
        null
    }

    /** [photo] on a screen of this size: filling it, or whole over a dark, blurred copy of itself (see [PhotoFrame]). */
    internal fun composed(photo: Bitmap, width: Int, height: Int): Bitmap {
        val screen = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(screen)
        canvas.drawColor(Color.BLACK)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        val at = PhotoFrame.place(photo.width, photo.height, width, height)
        if (!at.fills) {
            // Shrunk to a few pixels and stretched back over the screen, which blurs it.
            val scale = maxOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
            val w = photo.width * scale
            val h = photo.height * scale
            var tiny = photo
            while (tiny.width > 48 && tiny.height > 48) tiny = Bitmap.createScaledBitmap(tiny, tiny.width / 2, tiny.height / 2, true)
            canvas.drawBitmap(tiny, null, RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2), smooth)
            canvas.drawColor(Color.argb(140, 0, 0, 0))
        }
        // Halved until it is close to its final size: shrinking a large photo in one step leaves it jagged.
        var sharp = photo
        while (sharp.width > at.width * 2) sharp = Bitmap.createScaledBitmap(sharp, sharp.width / 2, sharp.height / 2, true)
        canvas.drawBitmap(sharp, null, RectF(at.left, at.top, at.left + at.width, at.top + at.height), smooth)
        return screen
    }
}
