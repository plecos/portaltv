package com.portal.tv.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.portal.tv.R
import com.portal.tv.extensions.Capability
import com.portal.tv.extensions.Catalog
import com.portal.tv.extensions.CatalogClient
import com.portal.tv.extensions.ExtensionUpdates
import com.portal.tv.extensions.CatalogLabels
import com.portal.tv.extensions.Extension
import com.portal.tv.extensions.ExtensionAccess
import com.portal.tv.extensions.ExtensionIcons
import com.portal.tv.extensions.ExtensionLabels
import com.portal.tv.extensions.ExtensionRegistry
import com.portal.tv.extensions.ExtensionState
import com.portal.tv.extensions.ManifestParser
import com.portal.tv.repo.ParentPin
import com.portal.tv.text.str
import com.portal.tv.text.strCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Extensions page in Settings: the extensions installed on the TV, and where an adult allows each one, one
 * capability at a time. Kept out of the Fragment class on purpose (see HolidaysPage).
 *
 * Reading an extension is free, but changing what it may do asks for the parent PIN when one is set.
 */
class ExtensionsPage(
    private val context: Context,
    private val scope: CoroutineScope,
    private val startActivity: (Intent) -> Unit,
    /** Told how many extensions were found and how many have something allowed, for the category's summary. */
    private val onCounted: (found: Int, allowed: Int, updates: Int) -> Unit,
    /** Opens the full-screen catalog. */
    private val onBrowse: () -> Unit
) {

    private lateinit var list: LinearLayout
    /** The catalog kept from the last time it was fetched, if any; read with the scan, so drawing a page never waits on it. */
    private var catalog: Catalog? = null
    /** Package to the newer version name the catalog offers. */
    private var updates: Map<String, String> = emptyMap()
    private val d get() = context.resources.displayMetrics.density
    private fun px(v: Int) = (v * d).toInt()

    fun bind(list: LinearLayout) {
        this.list = list
    }

    /** Looks again at what is installed. After a change, [focusPackage] is the extension whose row gets the remote back. */
    fun refresh(focusPackage: String? = null) {
        scope.launch {
            val all = withContext(Dispatchers.IO) { ExtensionRegistry.scan(context) }
            catalog = withContext(Dispatchers.IO) { CatalogClient.cached(context)?.catalog }
            updates = catalog?.takeIf { !CatalogLabels.expired(it, System.currentTimeMillis()) }?.let { ExtensionUpdates.offered(it, all) } ?: emptyMap()
            render(all, focusPackage)
            onCounted(all.size, all.count { it.granted.isNotEmpty() }, updates.size)
        }
    }

    /** Opens the page for a freshly installed extension, so an adult can look at what it asks for. */
    fun review(packageName: String) {
        scope.launch {
            val ext = withContext(Dispatchers.IO) { ExtensionRegistry.find(context, packageName) }
            // The catalog is read first, so the page can say whether this one is listed (refresh() does it later).
            catalog = withContext(Dispatchers.IO) { CatalogClient.cachedCatalog(context) }
            refresh(packageName)
            if (ext != null) showDetail(ext)
            else Toast.makeText(context, str(R.string.isnt_extension_portal_can_use), Toast.LENGTH_SHORT).show()
        }
    }

    private fun render(all: List<Extension>, focusPackage: String?) {
        list.removeAllViews()
        renderRows(all, focusPackage)
        renderKidsBackground(all)
        list.addView(TextView(context).apply {
            text = str(R.string.browse_extensions)
            textSize = 18f
            typeface = context.resources.getFont(R.font.inter)
            setTextColor(context.resources.getColor(R.color.text_primary, null))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(24), 0, px(24), 0)
            minHeight = px(48)
            setBackgroundResource(R.drawable.bg_settings_tile)
            isFocusable = true
            contentDescription = str(R.string.browse_extensions_in_catalog_select_open)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = px(16) }
            setOnClickListener { onBrowse() }
        })
    }

    /**
     * One row per kid profile with Off and On for whether they may choose an extension's animated background. It is shown when
     * there are kid profiles and an extension an adult allowed to draw the background. Changing it needs the parent PIN, and a
     * kid's Settings never shows this page.
     */
    private fun renderKidsBackground(all: List<Extension>) {
        if (all.none { Capability.BACKGROUND in it.granted && it.backgroundService != null }) return
        val kids = com.portal.tv.repo.ProfileManager.getAll(context).filter { it.isKids }
        if (kids.isEmpty()) return
        list.addView(TextView(context).apply {
            text = str(R.string.kids_and_animated_backgrounds)
            textSize = 16f
            setTextColor(context.resources.getColor(R.color.text_secondary, null))
            setPadding(0, px(18), 0, px(2))
        })
        list.addView(TextView(context).apply {
            text = str(R.string.kid_can_choose_extensions_animated)
            textSize = 14f
            setTextColor(context.resources.getColor(R.color.text_secondary, null))
            setPadding(0, 0, 0, px(8))
        })
        val tiles = mutableListOf<Triple<com.portal.tv.data.Profile, Boolean, TextView>>()
        fun restyle() = tiles.forEach { (kid, on, tile) ->
            val chosen = com.portal.tv.settings.BackgroundSettings.kidCanPickExtension(context, kid.id) == on
            tile.setBackgroundResource(if (chosen) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tile.setTextColor(context.resources.getColor(if (chosen) R.color.text_primary else R.color.text_secondary, null))
        }
        kids.forEach { kid ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(8) }
            }
            row.addView(TextView(context).apply {
                text = kid.name
                textSize = 18f
                typeface = context.resources.getFont(R.font.inter)
                setTextColor(context.resources.getColor(R.color.text_primary, null))
                layoutParams = LinearLayout.LayoutParams(px(210), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            listOf(str(R.string.off) to false, str(R.string.on) to true).forEach { (label, on) ->
                val tile = TextView(context).apply {
                    text = label
                    textSize = 17f
                    typeface = context.resources.getFont(R.font.inter)
                    gravity = Gravity.CENTER
                    setPadding(px(20), 0, px(20), 0)
                    minHeight = px(44)
                    isFocusable = true
                    contentDescription = str(R.string.animated_background_select_change, kid.name, label)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = px(8) }
                    setOnClickListener {
                        if (com.portal.tv.settings.BackgroundSettings.kidCanPickExtension(context, kid.id) == on) return@setOnClickListener
                        withPin {
                            com.portal.tv.settings.BackgroundSettings.setKidCanPickExtension(context, kid.id, on)
                            restyle()
                        }
                    }
                }
                tiles += Triple(kid, on, tile)
                row.addView(tile)
            }
            list.addView(row)
        }
        restyle()
    }

    private fun renderRows(all: List<Extension>, focusPackage: String?) {
        if (all.isEmpty()) {
            list.addView(TextView(context).apply {
                text = str(R.string.no_extensions_installed)
                textSize = 16f
                setTextColor(context.resources.getColor(R.color.text_secondary, null))
                setPadding(0, 0, 0, px(12))
            })
            return
        }
        var anyNone = false
        var anyPartial = false
        all.forEach { ext ->
            val asked = ext.manifest?.capabilities.orEmpty()
            val level = ExtensionLabels.permissionLevel(ext.state, asked, ext.granted)
            if (level == ExtensionLabels.PermissionLevel.NONE) anyNone = true
            if (level == ExtensionLabels.PermissionLevel.PARTIAL) anyPartial = true
            val permissionNote = when (level) {
                ExtensionLabels.PermissionLevel.NONE -> str(R.string.nothing_asks_for_allowed_yet)
                ExtensionLabels.PermissionLevel.PARTIAL -> str(R.string.only_things_asks_for_allowed, ext.granted.count { it in asked }, asked.size)
                else -> ""
            }
            // Columns that line up from one row to the next: its picture, its name, its version, what is allowed, and what needs attention.
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(24), 0, px(24), 0)
                minimumHeight = px(48)
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                isClickable = true
                contentDescription = str(R.string.select_for_details, ext.name, ExtensionLabels.status(ext.state, ext.granted), permissionNote)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = px(8) }
                setOnClickListener { showDetail(ext) }
            }
            fun cell(value: String, widthDp: Int, color: Int, sp: Float = 18f) = TextView(context).apply {
                text = value
                textSize = sp
                typeface = context.resources.getFont(R.font.inter)
                setTextColor(color)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = if (widthDp > 0) LinearLayout.LayoutParams(px(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
                else LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val primary = context.resources.getColor(R.color.text_primary, null)
            val secondary = context.resources.getColor(R.color.text_secondary, null)
            // Its own picture, so it is known at a glance (the space stays when it has none, so names still line up).
            row.addView(ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                ExtensionIcons.of(context, ext.packageName, ext.manifest?.iconRes ?: 0)?.let { setImageDrawable(it) }
                layoutParams = LinearLayout.LayoutParams(px(32), px(32)).apply { marginEnd = px(14) }
            })
            row.addView(cell(ext.name, 220, primary))
            row.addView(cell(ext.versionName.orEmpty(), 70, secondary))
            // What is allowed, as a small shield (the space stays when there is none, so the columns after it line up).
            row.addView(ImageView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                when (level) {
                    ExtensionLabels.PermissionLevel.NONE -> setImageResource(R.drawable.ic_perm_none)
                    ExtensionLabels.PermissionLevel.PARTIAL -> setImageResource(R.drawable.ic_perm_partial)
                    else -> Unit
                }
                layoutParams = LinearLayout.LayoutParams(px(24), px(24)).apply { marginEnd = px(14) }
            })
            val note = when {
                ext.state == ExtensionState.REVOKED -> str(R.string.withdrawn)
                updates.containsKey(ext.packageName) -> str(R.string.update_available)
                else -> ""
            }
            if (note.isNotEmpty()) row.addView(cell(note, 150, if (ext.state == ExtensionState.REVOKED) Color.rgb(255, 120, 120) else Color.rgb(140, 230, 160), 15f))
            list.addView(row)
            if (ext.packageName == focusPackage) row.post { row.requestFocus() }
        }
        // Said once, in words, so the shields mean something at a glance. One short line each, because the list is only as wide as its rows.
        listOfNotNull(
            if (anyNone) str(R.string.solid_shield_nothing_asks_for_allowed_yet) else null,
            if (anyPartial) str(R.string.half_shield_only_some_what_asks_for) else null
        ).forEach { line ->
            list.addView(TextView(context).apply {
                text = line
                textSize = 14f
                setTextColor(context.resources.getColor(R.color.text_secondary, null))
                setPadding(px(4), px(2), 0, px(2))
            })
        }
    }

    // ---------- One extension ----------

    private fun showDetail(ext: Extension) {
        val manifest = ext.manifest
        val chosen = ext.granted.toMutableSet()
        val soft = Color.rgb(176, 176, 192)
        fun text(value: String, sp: Float, color: Int = Color.WHITE) = TextView(context).apply {
            this.text = value
            textSize = sp
            setTextColor(color)
            typeface = context.resources.getFont(R.font.inter)
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24), px(4), px(24), px(8))
        }
        ext.versionName?.let { box.addView(text(str(R.string.version, it) + (updates[ext.packageName]?.let { n -> str(R.string.available, n) } ?: ""), 15f, soft)) }
        var shown: PortalDialog? = null
        // Its own settings screen is what people come here for most, so the button is first, not down at the bottom.
        if (manifest != null && ext.state != ExtensionState.REVOKED && Capability.SETTINGS in ext.granted && ext.settingsActivity != null) {
            box.addView(TextView(context).apply {
                text = str(R.string.open_settings, ext.name)
                textSize = 18f
                typeface = context.resources.getFont(R.font.inter)
                setTextColor(Color.WHITE)
                setPadding(px(20), px(10), px(20), px(10))
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8); bottomMargin = px(8) }
                setOnClickListener { shown?.dismiss(); openSettings(ext) }
            }, 0)
        }
        updates[ext.packageName]?.let { newer ->
            box.addView(TextView(context).apply {
                text = str(R.string.update_3, newer)
                textSize = 18f
                typeface = context.resources.getFont(R.font.inter)
                setTextColor(Color.WHITE)
                setPadding(px(20), px(10), px(20), px(10))
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(12); bottomMargin = px(8) }
                contentDescription = str(R.string.update_select_open_catalog, ext.name, newer)
                setOnClickListener { shown?.dismiss(); onBrowse() }
            })
        }
        // One line says whether to trust it. Verified: one of ours, or the one the catalog lists (same signer). Otherwise a warning.
        // Only judged once the catalog has been loaded.
        val listing = catalog?.let { CatalogLabels.listing(it, ext.packageName, ext.signer) }
        val verified = ext.madeByPortal || listing == com.portal.tv.extensions.Listing.LISTED
        val unlisted = !ext.madeByPortal && listing != null && listing != com.portal.tv.extensions.Listing.LISTED
        if (ext.state != ExtensionState.REVOKED) {
            if (verified) {
                box.addView(text(str(R.string.verified) + if (ext.madeByPortal) str(R.string.made_by_portal) else "", 15f, Color.rgb(140, 230, 160)))
            } else if (unlisted) {
                box.addView(text(str(R.string.not_verified), 15f, Color.rgb(255, 200, 100)))
                box.addView(text(
                    (if (listing == com.portal.tv.extensions.Listing.LISTED_BUT_SIGNED_BY_OTHER) str(R.string.in_catalog_but_signed_by_someone_else_2) else str(R.string.isnt_in_catalog)) +
                        str(R.string.nobody_has_looked_at_anything_can_do_can),
                    14f, Color.rgb(255, 200, 100)
                ).apply { setPadding(0, px(4), 0, 0) })
            } else {
                box.addView(text(str(R.string.not_checked_yet_open_browse_extensions), 14f, soft))
            }
        }
        box.addView(View(context), LinearLayout.LayoutParams(1, px(8)))
        manifest?.description?.takeIf { it.isNotEmpty() }?.let { box.addView(text(it, 16f, soft)) }
        box.addView(View(context), LinearLayout.LayoutParams(1, px(8)))
        val statusColor = when (ext.state) {
            ExtensionState.ALLOWED -> Color.rgb(140, 230, 160)
            ExtensionState.NOT_ALLOWED -> Color.rgb(255, 200, 100)
            else -> Color.rgb(255, 120, 120)  // withdrawn, signed by someone else, can't be used
        }
        box.addView(text(ExtensionLabels.status(ext.state, ext.granted), 17f, statusColor))
        if (ext.state == ExtensionState.NOT_ALLOWED && ext.parsed is ManifestParser.Result.Ok) {
            box.addView(text(str(R.string.nothing_turned_on_yet_choose_what_can_do), 14f, soft))
        }
        if (ext.state == ExtensionState.REVOKED) {
            box.addView(text(
                "\n" + (ext.revokedReason?.let { str(R.string.reason_given, it) } ?: str(R.string.no_reason_given)) +
                    str(R.string.has_been_switched_off_and_what_you),
                16f, Color.rgb(255, 120, 120)
            ))
        }

        when (val parsed = ext.parsed) {
            is ManifestParser.Result.Invalid -> box.addView(text("\n" + parsed.reason, 16f, soft))
            is ManifestParser.Result.NeedsNewerPortal -> box.addView(text(str(R.string.needs_newer_version_portal_than_one), 16f, soft))
            is ManifestParser.Result.Ok -> if (ext.state == ExtensionState.REVOKED) {
                // Nothing to allow: it is off. Only Uninstall is left.
            } else {
                if (ext.state == ExtensionState.SIGNER_CHANGED) {
                    box.addView(text(str(R.string.app_allowed_before_but_now_signed_by), 15f, Color.rgb(255, 200, 100)))
                }
                val shown = parsed.manifest.items
                if (shown.isNotEmpty()) {
                    box.addView(text(str(R.string.would_put_on_your_home_screen), 16f, soft).apply { setPadding(0, 0, 0, px(4)) })
                    shown.forEach { item ->
                        val kind = if (item.isButton) str(R.string.button) else str(R.string.text)
                        val area = if (item.area == com.portal.tv.extensions.ItemArea.BAR) str(R.string.top_bar) else str(R.string.area_under_time_and_weather)
                        box.addView(text("•  \"${item.text}\" ($kind, $area)", 15f, Color.WHITE).apply { setPadding(px(8), 0, 0, px(2)) })
                    }
                }
                box.addView(text(str(R.string.allow_3), 16f, soft).apply { setPadding(0, 0, 0, px(6)) })
                val all = parsed.manifest.capabilities
                val redraws = mutableListOf<() -> Unit>()
                if (all.size > 1) {
                    // One press turns everything on, or, when everything is on, everything off.
                    val toggle = TextView(context)
                    fun label() { toggle.text = if (chosen.containsAll(all)) str(R.string.deselect_all) else str(R.string.select_all) }
                    toggle.apply {
                        textSize = 17f
                        typeface = context.resources.getFont(R.font.inter)
                        setTextColor(Color.WHITE)
                        setPadding(px(20), px(8), px(20), px(8))
                        setBackgroundResource(R.drawable.bg_settings_tile)
                        isFocusable = true
                        isClickable = true
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                            .apply { bottomMargin = px(8) }
                        setOnClickListener {
                            if (chosen.containsAll(all)) chosen.clear() else chosen.addAll(all)
                            redraws.forEach { it() }
                            label()
                        }
                    }
                    label()
                    redraws += { label() }
                    box.addView(toggle)
                }
                parsed.manifest.capabilities.forEach { capability ->
                    val row = TextView(context)
                    fun show() { row.text = (if (capability in chosen) "✔  " else "☐  ") + Capability.describe(capability) }
                    redraws += { show() }
                    row.apply {
                        textSize = 18f
                        typeface = context.resources.getFont(R.font.inter)
                        setTextColor(Color.WHITE)
                        setPadding(px(20), px(10), px(20), px(10))
                        setBackgroundResource(R.drawable.bg_settings_tile)
                        isFocusable = true
                        isClickable = true
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                            .apply { bottomMargin = px(8) }
                        setOnClickListener { if (!chosen.add(capability)) chosen.remove(capability); redraws.forEach { it() } }
                    }
                    show()
                    box.addView(row)
                }
                if (parsed.manifest.unknownCapabilities.isNotEmpty()) {
                    box.addView(text(str(R.string.also_asks_for_things_portal_doesnt_know) + parsed.manifest.unknownCapabilities.joinToString(", "), 14f, soft))
                }
            }
        }
        ext.problems.forEach { box.addView(text("\n⚠ $it", 14f, Color.rgb(255, 200, 100))) }

        // Taking it off the TV: Android asks to confirm, and Portal forgets what was allowed once it is gone.
        val system = runCatching {
            context.packageManager.getApplicationInfo(ext.packageName, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
        }.getOrDefault(true)
        if (!system) {
            box.addView(TextView(context).apply {
                text = str(R.string.uninstall_extension)
                textSize = 18f
                typeface = context.resources.getFont(R.font.inter)
                setTextColor(Color.rgb(255, 140, 140))
                context.getDrawable(R.drawable.ic_dialog_trash)?.mutate()?.let {
                    it.setTint(Color.rgb(255, 140, 140))
                    it.setBounds(0, 0, px(26), px(26))
                    setCompoundDrawables(it, null, null, null)
                    compoundDrawablePadding = px(14)
                }
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(20), px(10), px(20), px(10))
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = px(14) }
                setOnClickListener {
                    shown?.dismiss()
                    withPin {
                        startActivity(
                            Intent(Intent.ACTION_DELETE, android.net.Uri.fromParts("package", ext.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            })
        }

        val builder = PortalDialog.Builder(context)
            .setTitle(ext.name)
            .setView(box)
            .setBodyMaxHeightFraction(0.62f)
            .setNegativeButton(if (manifest == null || ext.state == ExtensionState.REVOKED) str(R.string.close) else str(R.string.cancel), null)
        if (manifest != null && ext.state != ExtensionState.REVOKED) {
            builder.setPositiveButton(str(R.string.save)) { _, _ ->
                val adding = chosen.any { it !in ext.granted }
                if (unlisted && adding) {
                    // Something new is being turned on for an extension nobody has looked at: ask once more, plainly.
                    PortalDialog.Builder(context)
                        .setTitle(str(R.string.allow_2, ext.name))
                        .setMessage(strCount(R.plurals.isnt_in_catalog_nobody_has_looked_at_you, chosen.size, chosen.size))
                        .setPositiveButton(str(R.string.allow)) { _, _ -> withPin { save(ext, chosen) } }
                        .setNegativeButton(str(R.string.cancel), null)
                        .show()
                } else {
                    withPin { save(ext, chosen) }
                }
            }
        }
        shown = builder.show()
    }

    private fun save(ext: Extension, capabilities: Set<String>) {
        // What is saved is checked against what was on this page: if the app was replaced meanwhile, nothing is saved.
        if (!ExtensionRegistry.allow(context, ext.packageName, capabilities, ext.signer, ext.manifest?.capabilities, checkShown = true)) {
            Toast.makeText(context, str(R.string.extension_changed_or_cant_changed_right), Toast.LENGTH_LONG).show()
        }
        refresh(ext.packageName)
    }

    private fun openSettings(ext: Extension) {
        val activity = ext.settingsActivity ?: return
        // Checked again now, in case it changed since this page was drawn.
        val now = ExtensionRegistry.find(context, ext.packageName)
        if (now == null || Capability.SETTINGS !in now.granted || now.settingsActivity != activity) {
            Toast.makeText(context, str(R.string.its_settings_arent_available_any_more), Toast.LENGTH_SHORT).show()
            refresh()
            return
        }
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).setComponent(ComponentName(ext.packageName, activity)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Toast.makeText(context, str(R.string.couldnt_open_its_settings), Toast.LENGTH_SHORT).show() }
    }

    /** Runs [action] now, or after the parent PIN is entered if one is set. */
    private fun withPin(action: () -> Unit) {
        if (ParentPin.isSet(context)) PinDialogs.verify(context, str(R.string.parent_pin_change_extensions)) { action() }
        // With no PIN, anyone using an adult profile could allow things. Like a kid's settings, a PIN is set first.
        else PinDialogs.create(
            context,
            message = str(R.string.parent_pin_needed_change_what_extensions, ParentPin.MIN_LENGTH),
            onSet = action
        )
    }
}
