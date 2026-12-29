package com.portal.tv.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.portal.tv.R
import com.portal.tv.mymedia.MyMedia
import com.portal.tv.mymedia.PhoneUpload
import com.portal.tv.screensaver.ScreensaverSettings
import com.portal.tv.settings.BackgroundSettings
import com.portal.tv.text.str
import com.portal.tv.text.strCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The household's own photos and videos (see [MyMedia]): a grid of them, a button that shows the code for sending more from a
 * phone, and where to show them. OK on one offers to use it alone as the background, or to delete it.
 */
class MyMediaFragment : Fragment() {

    private var items: List<MyMedia.Item> = emptyList()
    private lateinit var adapter: Adapter
    private lateinit var grid: RecyclerView
    private lateinit var add: View
    /** The code window, while it is open. */
    private var sending: PortalDialog? = null

    /** From Android 17 an app needs leave to be reached over the home network. */
    private val networkPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showCode()
        else Toast.makeText(requireContext(), str(R.string.my_media_needs_network), Toast.LENGTH_LONG).show()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_my_media, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        MyMedia.tidy(context)
        adapter = Adapter()
        grid = view.findViewById<RecyclerView>(R.id.mm_grid).apply {
            layoutManager = GridLayoutManager(context, 4)
            adapter = this@MyMediaFragment.adapter
        }
        add = view.findViewById<View>(R.id.mm_add).apply {
            setOnClickListener { addFromPhone() }
            requestFocus()
        }
        view.findViewById<View>(R.id.mm_use).setOnClickListener { chooseUse() }
        view.findViewById<View>(R.id.mm_pace).setOnClickListener { choosePace() }
        view.findViewById<View>(R.id.mm_delete_all).setOnClickListener { deleteAll() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onStop() {
        // Leaving Portal, or this page, ends the sending.
        sending?.dismiss()
        super.onStop()
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun refresh() {
        val view = view ?: return
        val context = requireContext()
        items = MyMedia.all(context)
        view.findViewById<TextView>(R.id.mm_count).text =
            if (items.isEmpty()) str(R.string.my_media_private)
            else strCount(R.plurals.my_media_items, items.size, items.size) + " · " + str(R.string.my_media_private)
        view.findViewById<TextView>(R.id.mm_pace).text = MyMedia.pace(context).let {
            str(R.string.my_media_pace, if (it < 60) str(R.string.my_media_seconds_short, it) else str(R.string.my_media_minutes_short, it / 60))
        }
        val some = if (items.isEmpty()) View.GONE else View.VISIBLE
        for (id in listOf(R.id.mm_use, R.id.mm_pace, R.id.mm_delete_all, R.id.mm_grid)) view.findViewById<View>(id).visibility = some
        view.findViewById<View>(R.id.mm_empty).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    // ---------- Sending from a phone ----------

    private fun addFromPhone() {
        val context = requireContext()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            networkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else showCode()
    }

    private fun showCode() {
        val view = view ?: return
        val context = requireContext()
        val app = context.applicationContext
        val dp = resources.displayMetrics.density
        var added = 0
        val progress = TextView(context).apply {
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(resources.getColor(R.color.text_primary, null))
            setPadding(0, (12 * dp).toInt(), 0, 0)
            text = str(R.string.my_media_waiting)
        }
        val upload = PhoneUpload(
            receive = { input, length -> MyMedia.receive(app, input, length) },
            onAdded = {
                view.post {
                    added++
                    progress.text = strCount(R.plurals.my_media_arrived, added, added)
                    (activity as? com.portal.tv.PortalActivity)?.noteActivity()
                }
            },
            onClosed = { view.post { sending?.dismiss() } }
        )
        val address = runCatching { upload.start() }.getOrNull()
        if (address == null) {
            Toast.makeText(context, str(R.string.my_media_no_network), Toast.LENGTH_LONG).show()
            return
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // A long video takes a while, and the TV's own screen saver would close this.
            keepScreenOn = true
            addView(TextView(context).apply {
                text = str(R.string.my_media_scan)
                textSize = 16f
                setTextColor(resources.getColor(R.color.text_primary, null))
                setPadding(0, 0, 0, (16 * dp).toInt())
            })
            addView(ImageView(context).apply {
                setImageBitmap(QrCode.bitmap(address, (180 * dp).toInt()))
                contentDescription = str(R.string.my_media_scan)
            })
            addView(progress)
        }
        sending = PortalDialog.Builder(context)
            .setTitle(str(R.string.my_media_add))
            .setView(body)
            .setPositiveButton(str(R.string.done), null)
            .setOnDismissListener {
                upload.stop()
                sending = null
                if (isResumed) {
                    refresh()
                    if (added > 0 && !inUse(context)) chooseUse()
                }
            }
            .setWidthDp(520)
            .setBodyMaxHeightFraction(0.65f)
            .show()
    }

    // ---------- Where they show ----------

    private fun onHome(context: Context) = BackgroundSettings.getMode(context) == MyMedia.MODE
    private fun onSaver(context: Context) = ScreensaverSettings.look(context) == ScreensaverSettings.LOOK_MINE
    private fun inUse(context: Context) = onHome(context) || onSaver(context)

    private fun chooseUse() {
        val context = requireContext()
        val home = { BackgroundSettings.setMyMedia(context, ""); BackgroundSettings.setMode(context, MyMedia.MODE) }
        val saver = { ScreensaverSettings.setLook(context, ScreensaverSettings.LOOK_MINE) }
        val choices = listOf(
            str(R.string.my_media_use_both) to { home(); saver() },
            str(R.string.my_media_use_home) to home,
            str(R.string.my_media_use_saver) to saver
        )
        PortalDialog.Builder(context)
            .setTitle(str(R.string.my_media_use_title))
            .setItems(choices.map { it.first }.toTypedArray()) { _, which ->
                choices[which].second()
                Toast.makeText(context, str(R.string.done), Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton(str(R.string.not_now), null)
            .show()
    }

    private fun paceLabel(seconds: Int): String =
        if (seconds < 60) strCount(R.plurals.my_media_seconds, seconds, seconds) else strCount(R.plurals.my_media_minutes, seconds / 60, seconds / 60)

    private fun choosePace() {
        val context = requireContext()
        PortalDialog.Builder(context)
            .setTitle(str(R.string.my_media_pace_title))
            .setSingleChoiceItems(MyMedia.PACES.map { paceLabel(it) }.toTypedArray(), MyMedia.PACES.indexOf(MyMedia.pace(context))) { dialog, which ->
                MyMedia.setPace(context, MyMedia.PACES[which])
                dialog.dismiss()
                refresh()
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }

    // ---------- One of them ----------

    private fun label(position: Int) = str(if (items[position].isVideo) R.string.my_media_video_n else R.string.my_media_photo_n, position + 1)

    private fun choose(position: Int) {
        val context = requireContext()
        val item = items.getOrNull(position) ?: return
        PortalDialog.Builder(context)
            .setTitle(label(position))
            .setItems(arrayOf(str(R.string.my_media_only_this), str(R.string.delete))) { _, which ->
                if (which == 0) {
                    BackgroundSettings.setMyMedia(context, item.name)
                    BackgroundSettings.setMode(context, MyMedia.MODE)
                    refresh()
                } else confirmDelete(item, position)
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }

    private fun confirmDelete(item: MyMedia.Item, position: Int) {
        PortalDialog.Builder(requireContext())
            .setTitle(str(R.string.my_media_delete_one, label(position)))
            .setMessage(str(R.string.my_media_delete_note))
            .setDestructive()
            .setPositiveButton(str(R.string.delete)) { _, _ ->
                MyMedia.remove(requireContext(), item)
                refresh()
                // The remote carries on from the one that took its place.
                if (items.isEmpty()) add.requestFocus()
                else grid.post { grid.findViewHolderForAdapterPosition(position.coerceAtMost(items.size - 1))?.itemView?.requestFocus() }
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }

    private fun deleteAll() {
        PortalDialog.Builder(requireContext())
            .setTitle(str(R.string.my_media_delete_all_title))
            .setMessage(str(R.string.my_media_delete_note))
            .setDestructive()
            .setPositiveButton(str(R.string.my_media_delete_all)) { _, _ ->
                MyMedia.removeAll(requireContext())
                add.requestFocus()
                refresh()
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }

    // ---------- The grid ----------

    private inner class Adapter : RecyclerView.Adapter<Adapter.Holder>() {
        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val thumb: ImageView = view.findViewById(R.id.thumb)
            val label: TextView = view.findViewById(R.id.label)
            val badge: View = view.findViewById(R.id.badge)
            var bound: MyMedia.Item? = null
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_screensaver_video, parent, false)
            view.findViewById<View>(R.id.dim).visibility = View.GONE
            return Holder(view)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val context = holder.itemView.context
            val item = items[position]
            holder.bound = item
            // A photo speaks for itself; a video looks like one until it is named.
            holder.label.text = str(R.string.video_2)
            holder.label.visibility = if (item.isVideo) View.VISIBLE else View.GONE
            val alone = onHome(context) && BackgroundSettings.getMyMedia(context) == item.name
            holder.badge.visibility = if (alone) View.VISIBLE else View.GONE
            holder.thumb.setImageDrawable(null)
            holder.itemView.contentDescription = if (alone) str(R.string.in_use, label(position)) else label(position)
            holder.itemView.setOnClickListener { choose(holder.bindingAdapterPosition) }
            viewLifecycleOwner.lifecycleScope.launch {
                val picture = withContext(Dispatchers.IO) { MyMedia.thumbnail(context, item) }
                if (holder.bound == item) holder.thumb.setImageBitmap(picture)
            }
        }
    }
}
