package com.portal.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.portal.tv.R
import com.portal.tv.mymedia.MyMedia
import com.portal.tv.repo.ParentPin
import com.portal.tv.repo.WeatherRepository
import com.portal.tv.data.Profile
import com.portal.tv.search.AiProvider
import com.portal.tv.search.Endpoint
import com.portal.tv.search.LlmClient
import com.portal.tv.search.SearchLevel
import com.portal.tv.search.SearchSettings
import com.portal.tv.search.WebProvider
import com.portal.tv.search.WebSearch
import com.portal.tv.screensaver.ScreensaverSettings
import com.portal.tv.background.BackgroundRepository
import com.portal.tv.background.HolidayStore
import com.portal.tv.background.Holidays
import com.portal.tv.background.VideoThumbnails
import com.portal.tv.settings.AppSettings
import com.portal.tv.settings.HomeLayout
import com.portal.tv.settings.BirthdayStore
import com.portal.tv.settings.BackgroundSettings
import android.util.Log
import com.portal.tv.text.str
import com.portal.tv.text.strCount

internal const val SUPPORT_URL = "https://buymeacoffee.com/portal.tv"
/** Portal's privacy policy. The Google Play build shows it in About in place of the coffee link, which Play's payment rules make doubtful. */
private const val PRIVACY_URL = "https://getportaltv.net/privacy.html"

/** About's offer to add a name to the thank-you page, shown while a listed tip is still without one. */
private fun showAddName(card: View) {
    card.findViewById<View>(R.id.about_add_name).visibility =
        if (com.portal.tv.support.Supporters.unnamed(card.context).isNotEmpty()) View.VISIBLE else View.GONE
}

/**
 * Simple settings screen for weather units and background mode.
 * Background mode changes take effect when returning to the home screen.
 */
class SettingsFragment : Fragment() {

    companion object {
        private const val ARG_UPDATES = "updates"
        private const val ARG_EXTENSIONS = "extensions"

        /** Settings opened straight at System, Updates, with the update's button selected. */
        fun forUpdates() = SettingsFragment().apply { arguments = Bundle().apply { putBoolean(ARG_UPDATES, true) } }

        /** Settings opened straight at Extensions (an extension has an update). */
        fun forExtensions() = SettingsFragment().apply { arguments = Bundle().apply { putBoolean(ARG_EXTENSIONS, true) } }
    }

    private var onBackgroundChanged: (() -> Unit)? = null

    /** Shows or hides the shader color picker to match the background mode. */
    private var refreshShaderColors: (() -> Unit)? = null
    /** Looks again at which extensions may draw the background and updates the choices on the Background page. */
    private var refreshBackgroundChoices: (() -> Unit)? = null
    /** Looks the weather sources up again; called when an extension is allowed or changed. */
    private var refreshWeatherSources: (() -> Unit)? = null
    /** Looks up the extensions that can draw the screen saver again (one was just allowed, changed or removed). */
    private var refreshSaverLooks: (() -> Unit)? = null


    fun setBackgroundChangedListener(listener: () -> Unit) {
        onBackgroundChanged = listener
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUnits(view)
        setupWeatherLocation(view)
        setupWeatherSource(view)
        setupShaderColors(view)
        setupSpeed(view)
        setupBrightness(view)
        setupSound(view)
        setupVideoChoices(view)
        setupKidsVideoAccess(view)
        setupBackground(view)
        setupAppDisplay(view)
        setupHomeOptions(view)
        setupScreensaver(view)
        setupBirthdays(view)
        setupReminders(view)
        setupExtensions(view)
        setupPin(view)
        setupSystemSettings(view)
        setupAbout(view)
        // Google Play updates the Play build itself, so it only says whether Google Play has a newer version, and only when
        // Google Play is what installed it.
        if (com.portal.tv.BuildConfig.PLAY) {
            if (com.portal.tv.update.PlayUpdateSource.installedFromPlay(requireContext())) setupPlayUpdates(view) else {
                view.findViewById<View>(R.id.update_group).visibility = View.GONE
                // Without the updates above it, System starts with this button, so it needs no gap of its own.
                (view.findViewById<View>(R.id.opt_system_settings).layoutParams as ViewGroup.MarginLayoutParams).topMargin = 0
            }
        } else setupUpdates(view)
        setupProfileHints(view)
        setupAppManagement(view)
        setupKidsSchedule(view)
        setupSearchLevels(view)
        setupSearch(view)
        setupOverlayPermission(view)
        setupPanes(view)
    }

    /** Restoring apps hidden from the home screen, and putting the order back to alphabetical. */
    private fun setupAppManagement(view: View) {
        val context = requireContext()
        val hiddenTile = view.findViewById<TextView>(R.id.opt_hidden_apps)
        val resetTile = view.findViewById<TextView>(R.id.opt_reset_order)

        fun refresh() {
            val count = AppSettings.hiddenApps(context).size
            hiddenTile.text = if (count == 0) str(R.string.hidden_apps_2) else str(R.string.hidden_apps, count)
            resetTile.isEnabled = AppSettings.appOrder(context).isNotEmpty()
            resetTile.alpha = if (resetTile.isEnabled) 1f else 0.5f
        }

        hiddenTile.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val hidden = AppSettings.hiddenApps(context)
                // Installed apps first, then any hidden package that has since been uninstalled.
                val labels = com.portal.tv.repo.AppRepository(context).getLaunchableApps()
                    .filter { it.packageName in hidden }
                    .associate { it.packageName to it.label }
                val gone = hidden.filter { it !in labels }
                gone.forEach { AppSettings.unhideApp(context, it) } // nothing to show for these
                if (labels.isEmpty()) {
                    Toast.makeText(context, str(R.string.no_hidden_apps), Toast.LENGTH_SHORT).show()
                    refresh()
                    return@launch
                }
                val packages = labels.keys.toList()
                PortalDialog.Builder(context)
                    .setTitle(str(R.string.select_app_show_again))
                    .setItems(packages.map { labels.getValue(it) }.toTypedArray()) { _, which ->
                        AppSettings.unhideApp(context, packages[which])
                        refresh()
                    }
                    .setNegativeButton(str(R.string.close), null)
                    .show()
            }
        }
        resetTile.setOnClickListener {
            if (!resetTile.isEnabled) return@setOnClickListener
            AppSettings.resetAppOrder(context)
            refresh()
            Toast.makeText(context, str(R.string.app_order_reset_alphabetical), Toast.LENGTH_SHORT).show()
        }
        refresh()
    }

    /** The background belongs to the active profile, so say whose it is; the screen saver belongs to the TV. */
    private fun setupProfileHints(view: View) {
        view.findViewById<TextView>(R.id.hint_screensaver).text = str(R.string.for_whole_tv_whichever_profile_in_use)
        val name = com.portal.tv.repo.ProfileManager.getActive(requireContext())?.name ?: return
        val text = str(R.string.saved_for_profile, name)
        view.findViewById<TextView>(R.id.hint_background).text = text
        view.findViewById<TextView>(R.id.hint_videos).text = text
    }

    /**
     * The AI: a hosted service (OpenAI, Anthropic, Gemini, OpenRouter) or the person's own server, then its model and
     * key, one setup for the whole TV. A key can be sent from a phone instead of typed with the remote, and Test
     * connection checks them together.
     */
    private fun setupSearch(view: View) {
        val context = requireContext()
        val providerTile = view.findViewById<TextView>(R.id.opt_ai_provider)
        val urlLabel = view.findViewById<TextView>(R.id.label_ai_url)
        val keyLabel = view.findViewById<TextView>(R.id.label_ai_key)
        val url = view.findViewById<TextView>(R.id.opt_ai_url)
        val model = view.findViewById<TextView>(R.id.opt_ai_model)
        val key = view.findViewById<TextView>(R.id.opt_ai_key)
        val contextTile = view.findViewById<TextView>(R.id.opt_ai_context)
        val webProvider = view.findViewById<TextView>(R.id.opt_web_provider)
        val webSearxng = view.findViewById<TextView>(R.id.opt_web_searxng)
        val webBrave = view.findViewById<TextView>(R.id.opt_web_brave)
        val appNames = view.findViewById<TextView>(R.id.opt_ai_app_names)
        val test = view.findViewById<TextView>(R.id.opt_ai_test)
        val testStatus = view.findViewById<TextView>(R.id.ai_test_status)
        view.findViewById<TextView>(R.id.hint_search).text = str(R.string.shared_by_every_profile)

        // Spoken replies: each profile chooses when the AI's answers are read aloud.
        val spokenRow = view.findViewById<android.widget.LinearLayout>(R.id.row_spoken)
        val spokenLabel = view.findViewById<TextView>(R.id.label_spoken)
        val spokenProfile = com.portal.tv.repo.ProfileManager.getActive(context)
        if (spokenProfile == null || !com.portal.tv.search.Speaker.isAvailable(context)) {
            spokenLabel.visibility = View.GONE
            spokenRow.visibility = View.GONE
        } else {
            spokenLabel.text = str(R.string.speak_ais_replies_profile, spokenProfile.name)
            val tiles = SearchSettings.SpokenReplies.entries.map { mode ->
                val tile = TextView(context).apply {
                    text = mode.label
                    textSize = 18f
                    typeface = resources.getFont(R.font.inter)
                    gravity = android.view.Gravity.CENTER
                    val pad = (24 * resources.displayMetrics.density).toInt()
                    setPadding(pad, 0, pad, 0)
                    minHeight = (48 * resources.displayMetrics.density).toInt()
                    isFocusable = true
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = (12 * resources.displayMetrics.density).toInt() }
                }
                spokenRow.addView(tile)
                mode to tile
            }
            fun styleSpoken() {
                val chosen = SearchSettings.spoken(context, spokenProfile.id)
                tiles.forEach { (mode, tile) ->
                    val on = mode == chosen
                    tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                    tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
                }
            }
            tiles.forEach { (mode, tile) ->
                tile.setOnClickListener {
                    SearchSettings.setSpoken(context, spokenProfile.id, mode)
                    styleSpoken()
                    if (mode != SearchSettings.SpokenReplies.OFF) {
                        com.portal.tv.search.Speaker.speak(context, str(R.string.how_replies_will_sound))
                    } else {
                        com.portal.tv.search.Speaker.stop()
                    }
                }
            }
            styleSpoken()

            // The voice: whatever the TV has for this language, with a sample as each is chosen.
            val voiceLabel = view.findViewById<TextView>(R.id.label_voice)
            val voiceScroll = view.findViewById<View>(R.id.scroll_voice)
            val voiceRow = view.findViewById<android.widget.LinearLayout>(R.id.row_voice)
            voiceLabel.visibility = View.GONE
            voiceScroll.visibility = View.GONE
            com.portal.tv.search.Speaker.voices(context) { voices ->
                if (!isAdded || voices.isEmpty()) return@voices
                voiceLabel.text = str(R.string.voice_on_tv, voices.size)
                voiceLabel.visibility = View.VISIBLE
                voiceScroll.visibility = View.VISIBLE
                val choices = listOf<android.speech.tts.Voice?>(null) + voices
                val voiceTiles = choices.mapIndexed { index, voice ->
                    val tile = TextView(context).apply {
                        text = if (voice == null) str(R.string.default_text) else com.portal.tv.search.Speaker.label(voice, index)
                        textSize = 18f
                        typeface = resources.getFont(R.font.inter)
                        gravity = android.view.Gravity.CENTER
                        val pad = (22 * resources.displayMetrics.density).toInt()
                        setPadding(pad, 0, pad, 0)
                        minHeight = (48 * resources.displayMetrics.density).toInt()
                        isFocusable = true
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = (10 * resources.displayMetrics.density).toInt() }
                    }
                    voiceRow.addView(tile)
                    voice to tile
                }
                fun styleVoices() {
                    val saved = SearchSettings.voice(context, spokenProfile.id)
                    voiceTiles.forEach { (voice, tile) ->
                        val on = (voice?.name) == saved
                        tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                        tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
                    }
                }
                voiceTiles.forEach { (voice, tile) ->
                    tile.setOnClickListener {
                        SearchSettings.setVoice(context, spokenProfile.id, voice?.name)
                        com.portal.tv.search.Speaker.stop()
                        com.portal.tv.search.Speaker.voiceName = voice?.name
                        com.portal.tv.search.Speaker.speak(context, str(R.string.hello_how_i_sound))
                        styleVoices()
                    }
                }
                styleVoices()
            }
        }

        fun refresh() {
            val ai = SearchSettings.provider(context)
            providerTile.text = ai.label
            // Only the person's own server has an address to type in.
            val custom = ai == AiProvider.CUSTOM
            urlLabel.visibility = if (custom) View.VISIBLE else View.GONE
            url.visibility = if (custom) View.VISIBLE else View.GONE
            url.text = SearchSettings.customUrl(context).ifEmpty { str(R.string.not_set_example_http_192_168_1_5_11434_v1) }
            model.text = SearchSettings.model(context).ifEmpty {
                if (custom) str(R.string.not_needed_for_most_local_servers) else str(R.string.not_set_pick_one_from_list)
            }
            keyLabel.text = if (ai.needsKey) str(R.string.api_key) else str(R.string.api_key_optional)
            contextTile.text = str(R.string.tokens).format(SearchSettings.contextTokens(context))
            val provider = SearchSettings.webProvider(context)
            webProvider.text = provider.label + when {
                provider == WebProvider.OFF || WebSearch.isReady(provider, SearchSettings.searxngUrl(context), SearchSettings.braveKey(context)) -> ""
                provider == WebProvider.SEARXNG -> str(R.string.add_address)
                else -> str(R.string.add_key)
            }
            webSearxng.text = SearchSettings.searxngUrl(context).ifEmpty { str(R.string.not_set_example_http_192_168_1_20_8080) }
            webBrave.text = if (SearchSettings.hasBraveKey(context)) str(R.string.saved_securely) else str(R.string.not_set)
            appNames.text = if (SearchSettings.shareAppNames(context))
                str(R.string.on_ai_can_ask_for_names_your_apps_not)
            else str(R.string.off_ai_can_still_open_app_you_name)
            // Only the service in use needs its own setting.
            webSearxng.alpha = if (provider == WebProvider.SEARXNG) 1f else 0.5f
            webBrave.alpha = if (provider == WebProvider.BRAVE) 1f else 0.5f
            key.text = when {
                SearchSettings.hasApiKey(context) -> str(R.string.saved_securely)
                ai.needsKey -> str(R.string.not_set_needed_for, ai.speaker)
                else -> str(R.string.not_set_optional)
            }
            refreshCategories?.invoke()
        }

        fun edit(title: String, current: String, hint: String, secret: Boolean, onSave: (String) -> Unit, onRemove: (() -> Unit)? = null) {
            val input = android.widget.EditText(context).apply {
                setText(current)
                this.hint = hint
                setSingleLine(true)
                inputType = if (secret) android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                else android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
                val pad = (16 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad, pad, pad)
            }
            val builder = PortalDialog.Builder(context)
                .setTitle(title)
                .setView(input)
                .setPositiveButton(str(R.string.save)) { _, _ -> onSave(input.text.toString().trim()); refresh() }
                .setNegativeButton(str(R.string.cancel), null)
            if (onRemove != null) builder.setNeutralButton(str(R.string.remove)) { _, _ -> onRemove(); refresh() }
            builder.show()
        }

        /**
         * Shows a QR code for a phone to send a secret to the TV (see [com.portal.tv.search.PhoneEntry]), and, when
         * there's a page to make one, a second code for that.
         */
        fun phoneEntry(title: String, keyPage: String?, onSave: (String) -> Unit) {
            val dp = resources.displayMetrics.density
            lateinit var dialog: PortalDialog
            val entry = com.portal.tv.search.PhoneEntry(title) { value ->
                view.post {
                    if (!isAdded) return@post
                    onSave(value)
                    refresh()
                    Toast.makeText(context, str(R.string.saved_from_your_phone), Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
            val address = try { entry.start() } catch (e: Exception) { null }
            if (address == null) {
                Toast.makeText(context, str(R.string.tv_isnt_on_home_network_type_here_instead), Toast.LENGTH_LONG).show()
                return
            }
            fun code(content: String, caption: String) = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                val pad = (12 * dp).toInt()
                setPadding(pad, 0, pad, 0)
                addView(TextView(context).apply {
                    text = caption
                    textSize = 17f
                    gravity = android.view.Gravity.CENTER
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    maxWidth = (220 * dp).toInt()
                    setPadding(0, 0, 0, (8 * dp).toInt())
                })
                addView(android.widget.ImageView(context).apply {
                    setImageBitmap(QrCode.bitmap(content, (160 * dp).toInt()))
                })
            }
            val body = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                addView(TextView(context).apply {
                    text = (if (keyPage != null) str(R.string.no_key_yet_scan_first_code_make_one) else "") +
                        (if (keyPage != null) str(R.string.then_scan_second_code_with_your_phone_on)
                        else str(R.string.scan_code_with_your_phone_on_same_wi_fi)) +
                        str(R.string.paste_key_and_press_save_works_once_and)
                    textSize = 16f
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    setPadding(0, 0, 0, (16 * dp).toInt())
                })
                addView(android.widget.LinearLayout(context).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    if (keyPage != null) addView(code(keyPage, str(R.string.n1_make_key)))
                    addView(code(address, if (keyPage != null) str(R.string.n2_send_tv) else str(R.string.send_key_tv)))
                })
            }
            dialog = PortalDialog.Builder(context)
                .setTitle(title)
                .setView(body)
                .setNegativeButton(str(R.string.close), null)
                .setOnDismissListener { entry.stop() }
                .setWidthDp(if (keyPage != null) 640 else 480)
                .show()
        }

        /** A key's options: send it from a phone, type it with the remote, or remove the saved one. */
        fun editKey(title: String, keyPage: String?, saved: Boolean, onSave: (String) -> Unit, onRemove: () -> Unit) {
            val choices = mutableListOf(str(R.string.enter_on_your_phone), str(R.string.type_here))
            if (saved) choices += str(R.string.remove_saved_key)
            PortalDialog.Builder(context)
                .setTitle(title)
                .setItems(choices.toTypedArray()) { dialog, which ->
                    dialog.dismiss()
                    when (which) {
                        0 -> phoneEntry(title, keyPage, onSave)
                        1 -> edit(title, "", str(R.string.paste_or_type_key), true, onSave = { if (it.isNotEmpty()) onSave(it) })
                        else -> { onRemove(); refresh() }
                    }
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }

        /**
         * Right after the AI is first set up, offers to turn it on for the active grown-up profile: every profile starts
         * on Apps only, and the level is further down the page, where it is easy to miss. Kids are left to a parent.
         */
        fun offerAi(wasConfigured: Boolean) {
            if (wasConfigured || !SearchSettings.isAiConfigured(context)) return
            val profile = com.portal.tv.repo.ProfileManager.getActive(context) ?: return
            if (profile.isKids || SearchSettings.level(context, profile).usesAi) return
            // After any dialog that is closing has gone.
            view.post {
                if (!isAdded) return@post
                PortalDialog.Builder(context)
                    .setTitle(str(R.string.turn_on_ai_for, profile.name))
                    .setMessage(str(R.string.search_finds_apps_only_turn_on_apps_ai, profile.name))
                    .setPositiveButton(str(R.string.turn_on)) { _, _ ->
                        SearchSettings.setLevel(context, profile.id, SearchLevel.APPS_AI)
                        restyleSearchLevels?.invoke()
                        Toast.makeText(context, str(R.string.ai_on_for, profile.name), Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton(str(R.string.not_now), null)
                    .show()
            }
        }

        fun editAiKey() {
            val provider = SearchSettings.provider(context)
            editKey(
                if (provider.needsKey) str(R.string.your_api_key, provider.speaker) else str(R.string.api_key_optional),
                provider.keyPage, SearchSettings.hasApiKey(context),
                onSave = {
                    val was = SearchSettings.isAiConfigured(context)
                    SearchSettings.setApiKey(context, it)
                    offerAi(was)
                },
                onRemove = { SearchSettings.setApiKey(context, null) }
            )
        }

        providerTile.setOnClickListener {
            val choices = AiProvider.entries
            PortalDialog.Builder(context)
                .setTitle(str(R.string.ai_service))
                .setSingleChoiceItems(
                    choices.map { it.label }.toTypedArray(), choices.indexOf(SearchSettings.provider(context))
                ) { dialog, which ->
                    dialog.dismiss()
                    val chosen = choices[which]
                    if (chosen == SearchSettings.provider(context)) return@setSingleChoiceItems
                    val was = SearchSettings.isAiConfigured(context)
                    SearchSettings.setProvider(context, chosen)
                    offerAi(was)
                    testStatus.text = ""
                    refresh()
                    // A hosted service can't do anything without its key, so ask for it straight away.
                    if (chosen.needsKey && !SearchSettings.hasApiKey(context)) editAiKey()
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }

        url.setOnClickListener {
            edit(str(R.string.ai_server_address), SearchSettings.customUrl(context), "http://192.168.1.5:11434/v1", false, { value ->
                val problem = if (value.isEmpty()) null else Endpoint.problem(value)
                if (problem != null) Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
                else {
                    val was = SearchSettings.isAiConfigured(context)
                    SearchSettings.setBaseUrl(context, value)
                    offerAi(was)
                }
            })
        }
        // Ask the server which models it has and offer them as a list; typing a name stays available.
        val typeModel = {
            edit(str(R.string.model_optional), SearchSettings.model(context), "gpt-4o-mini", false, { SearchSettings.setModel(context, it) })
        }
        model.setOnClickListener {
            SearchSettings.setupProblem(context)?.let {
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val base = SearchSettings.baseUrl(context)
            val apiKey = SearchSettings.apiKey(context)
            val asking = SearchSettings.provider(context).let { if (it == AiProvider.CUSTOM) str(R.string.server_2) else it.speaker }
            Toast.makeText(context, str(R.string.asking, asking), Toast.LENGTH_SHORT).show()
            viewLifecycleOwner.lifecycleScope.launch {
                val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { LlmClient.listModels(base, apiKey) }
                if (found == null || found.isEmpty()) {
                    Toast.makeText(context, str(R.string.server_didnt_list_its_models_type_name), Toast.LENGTH_LONG).show()
                    typeModel()
                    return@launch
                }
                val current = SearchSettings.model(context)
                // Hosted services have no default model, so only a person's own server offers "no name".
                val custom = SearchSettings.provider(context) == AiProvider.CUSTOM
                val labels = (if (custom) listOf(str(R.string.server_default_no_name)) else emptyList()) + found + str(R.string.type_name)
                val offset = if (custom) 1 else 0
                val checked = if (current.isEmpty()) (if (custom) 0 else -1) else found.indexOf(current).let { if (it >= 0) it + offset else -1 }
                PortalDialog.Builder(context)
                    .setTitle(str(R.string.model))
                    .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                        dialog.dismiss()
                        when {
                            which == labels.lastIndex -> typeModel()
                            custom && which == 0 -> { SearchSettings.setModel(context, ""); refresh() }
                            else -> { SearchSettings.setModel(context, found[which - offset]); refresh() }
                        }
                    }
                    .setNegativeButton(str(R.string.cancel), null)
                    .show()
            }
        }
        key.setOnClickListener { editAiKey() }
        // The names go to the AI service, so the person decides. Turning it on says where they go.
        appNames.setOnClickListener {
            if (SearchSettings.shareAppNames(context)) {
                SearchSettings.setShareAppNames(context, false)
                refresh()
                return@setOnClickListener
            }
            val service = SearchSettings.provider(context).let { if (it == AiProvider.CUSTOM) str(R.string.your_ai_server) else it.label }
            PortalDialog.Builder(context)
                .setTitle(str(R.string.let_ai_see_your_app_names))
                .setMessage(str(R.string.when_question_needs_names_apps_on_tv_sent, service))
                .setPositiveButton(str(R.string.turn_on)) { _, _ -> SearchSettings.setShareAppNames(context, true); refresh() }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
        webProvider.setOnClickListener {
            val choices = WebProvider.entries
            PortalDialog.Builder(context)
                .setTitle(str(R.string.web_search_service))
                .setSingleChoiceItems(
                    choices.map { it.label }.toTypedArray(), choices.indexOf(SearchSettings.webProvider(context))
                ) { dialog, which ->
                    SearchSettings.setWebProvider(context, choices[which])
                    dialog.dismiss()
                    refresh()
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
        webSearxng.setOnClickListener {
            edit(str(R.string.searxng_address), SearchSettings.searxngUrl(context), "http://192.168.1.20:8080", false, { value ->
                val problem = if (value.isEmpty()) null else Endpoint.problem(value)
                if (problem != null) Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
                else SearchSettings.setSearxngUrl(context, value)
            })
        }
        webBrave.setOnClickListener {
            editKey(str(R.string.brave_search_key), null, SearchSettings.hasBraveKey(context),
                onSave = { SearchSettings.setBraveKey(context, it) },
                onRemove = { SearchSettings.setBraveKey(context, null) })
        }
        contextTile.setOnClickListener {
            val choices = SearchSettings.CONTEXT_CHOICES
            PortalDialog.Builder(context)
                .setTitle(str(R.string.context_size))
                .setSingleChoiceItems(
                    choices.map { str(R.string.tokens).format(it) }.toTypedArray(),
                    choices.indexOf(SearchSettings.contextTokens(context))
                ) { dialog, which ->
                    SearchSettings.setContextTokens(context, choices[which])
                    dialog.dismiss()
                    refresh()
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
        test.setOnClickListener {
            // Testing is also how to try tools again after fixing the server.
            SearchSettings.resetToolsSupport(context)
            SearchSettings.setupProblem(context)?.let {
                testStatus.setTextColor(resources.getColor(R.color.text_secondary, null))
                testStatus.text = it
                return@setOnClickListener
            }
            testStatus.setTextColor(resources.getColor(R.color.text_secondary, null))
            testStatus.text = str(R.string.testing)
            val base = SearchSettings.baseUrl(context)
            val name = SearchSettings.model(context)
            val apiKey = SearchSettings.apiKey(context)
            viewLifecycleOwner.lifecycleScope.launch {
                val problem = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    LlmClient.test(base, name, apiKey)
                }
                testStatus.setTextColor(if (problem == null) 0xFF7FE0BD.toInt() else 0xFFFF8A80.toInt())
                testStatus.text = problem ?: str(R.string.connected)
            }
        }
        refresh()
    }

    /**
     * Search level for every profile. Changing a kid's level needs the parent PIN, so only a parent
     * can give a kid search or the AI.
     */
    private fun setupSearchLevels(view: View) {
        val context = requireContext()
        val list = view.findViewById<android.widget.LinearLayout>(R.id.search_levels_list)
        val dp = resources.displayMetrics.density
        // Rows are built once and only restyled after a change: rebuilding them would destroy the
        // button that has focus, and Android would send focus to the first item on the page.
        val tiles = mutableListOf<Triple<Profile, SearchLevel, TextView>>()

        fun restyle() {
            tiles.forEach { (profile, level, tile) ->
                val on = level == SearchSettings.level(context, profile)
                tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
            }
            refreshCategories?.invoke()
        }
        restyleSearchLevels = ::restyle

        com.portal.tv.repo.ProfileManager.getAll(context).forEach { profile ->
            val row = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
            }
            row.addView(TextView(context).apply {
                text = profile.name + if (profile.isKids) str(R.string.kid) else ""
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                setTextColor(resources.getColor(R.color.text_primary, null))
                layoutParams = android.widget.LinearLayout.LayoutParams((210 * dp).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            SearchLevel.entries.forEach { level ->
                val tile = TextView(context).apply {
                    text = level.label
                    textSize = 17f
                    typeface = resources.getFont(R.font.inter)
                    gravity = android.view.Gravity.CENTER
                    setPadding((20 * dp).toInt(), 0, (20 * dp).toInt(), 0)
                    minHeight = (44 * dp).toInt()
                    isFocusable = true
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = (8 * dp).toInt() }
                    setOnClickListener {
                        if (level == SearchSettings.level(context, profile)) return@setOnClickListener
                        val apply = {
                            SearchSettings.setLevel(context, profile.id, level)
                            if (level.usesAi && !SearchSettings.isAiConfigured(context)) {
                                Toast.makeText(context, str(R.string.set_up_ai_service_on_search_page_use), Toast.LENGTH_LONG).show()
                            }
                            restyle()
                        }
                        when {
                            !profile.isKids -> apply()
                            ParentPin.isSet(context) -> PinDialogs.verify(context, str(R.string.parent_pin_change_search, profile.name)) { apply() }
                            else -> PinDialogs.create(
                                context,
                                message = str(R.string.parent_pin_needed_change_kids_search, ParentPin.MIN_LENGTH),
                                onSet = { apply() }
                            )
                        }
                    }
                }
                tiles += Triple(profile, level, tile)
                row.addView(tile)
            }
            list.addView(row)
        }
        restyle()
    }

    private var refreshCategories: (() -> Unit)? = null
    /** Restyles the search level tiles after a level is changed from elsewhere on the page. */
    private var restyleSearchLevels: (() -> Unit)? = null

    private var refreshOverlayPermission: (() -> Unit)? = null
    private var refreshReminderOverlay: (() -> Unit)? = null
    private var refreshExtensions: (() -> Unit)? = null
    private var extensionsPage: ExtensionsPage? = null
    /** The category to show when this screen is drawn again, after something opened from it was closed. */
    private var returnToCategory = 0
    private var extensionsSummary = ""

    override fun onResume() {
        super.onResume()
        refreshOverlayPermission?.invoke() // back from the system's permission screen
        refreshReminderOverlay?.invoke()
        refreshExtensions?.invoke() // an extension may have been installed or removed
    }

    /**
     * The "Display over other apps" permission lets the countdown show on top of an app a kid has
     * open. Without it a kid still can't use more time than allowed, but they won't see the clock.
     */
    private fun setupOverlayPermission(view: View) {
        val context = requireContext()
        val tile = view.findViewById<TextView>(R.id.opt_overlay_permission)
        val hint = view.findViewById<TextView>(R.id.overlay_permission_hint)
        val adb = "adb shell appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"

        fun refresh() {
            val granted = android.provider.Settings.canDrawOverlays(context)
            tile.text = if (granted) str(R.string.timer_over_apps_on) else str(R.string.timer_over_apps_off_select_allow)
            hint.text = if (granted) str(R.string.time_left_shows_on_top_whatever_app_kid)
            else str(R.string.lets_portal_show_time_left_on_top_app_and)
        }
        tile.setOnClickListener {
            if (android.provider.Settings.canDrawOverlays(context)) return@setOnClickListener
            val intent = Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            )
            if (intent.resolveActivity(context.packageManager) != null) startActivity(intent)
            else PortalDialog.Builder(context)
                .setTitle(str(R.string.allow_display_over_other_apps))
                .setMessage(str(R.string.tv_has_no_screen_for_permission_from, adb))
                .setPositiveButton("OK", null)
                .show()
        }
        refreshOverlayPermission = ::refresh
        refresh()
    }

    /**
     * One row per kid profile with Off and On for whether they may pick their own everyday video. Searching
     * for videos stays with parents either way. Changing it needs the parent PIN, as with a kid's search.
     */
    private fun setupKidsVideoAccess(view: View) {
        val context = requireContext()
        val section = view.findViewById<View>(R.id.kids_video_section)
        val list = view.findViewById<android.widget.LinearLayout>(R.id.kids_video_list)
        val dp = resources.displayMetrics.density
        if (com.portal.tv.repo.ProfileManager.isActiveKids(context)) {
            section.visibility = View.GONE
            return
        }
        val kids = com.portal.tv.repo.ProfileManager.getAll(context).filter { it.isKids }
        if (kids.isEmpty()) {
            section.visibility = View.GONE
            return
        }
        val tiles = mutableListOf<Triple<com.portal.tv.data.Profile, Boolean, TextView>>()
        fun restyle() = tiles.forEach { (kid, on, tile) ->
            val chosen = BackgroundSettings.kidCanPickVideo(context, kid.id) == on
            tile.setBackgroundResource(if (chosen) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tile.setTextColor(resources.getColor(if (chosen) R.color.text_primary else R.color.text_secondary, null))
        }
        kids.forEach { kid ->
            val row = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
            }
            row.addView(TextView(context).apply {
                text = kid.name
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                setTextColor(resources.getColor(R.color.text_primary, null))
                layoutParams = android.widget.LinearLayout.LayoutParams((210 * dp).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            listOf(str(R.string.off) to false, str(R.string.on) to true).forEach { (label, on) ->
                val tile = TextView(context).apply {
                    text = label
                    textSize = 17f
                    typeface = resources.getFont(R.font.inter)
                    gravity = android.view.Gravity.CENTER
                    setPadding((20 * dp).toInt(), 0, (20 * dp).toInt(), 0)
                    minHeight = (44 * dp).toInt()
                    isFocusable = true
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = (8 * dp).toInt() }
                    setOnClickListener {
                        if (BackgroundSettings.kidCanPickVideo(context, kid.id) == on) return@setOnClickListener
                        val apply = { BackgroundSettings.setKidCanPickVideo(context, kid.id, on); restyle() }
                        if (ParentPin.isSet(context)) PinDialogs.verify(context, str(R.string.parent_pin_change_videos, kid.name)) { apply() }
                        else PinDialogs.create(
                            context,
                            message = str(R.string.parent_pin_needed_change_what_kid_can_do, ParentPin.MIN_LENGTH),
                            onSet = { apply() }
                        )
                    }
                }
                tiles += Triple(kid, on, tile)
                row.addView(tile)
            }
            list.addView(row)
        }
        restyle()
    }

    /**
     * One row per kid profile showing its schedule. Editing needs the parent PIN, and a PIN is
     * required first so a kid can't be locked out with no way for a parent to unlock.
     */
    private fun setupKidsSchedule(view: View) {
        val context = requireContext()
        val list = view.findViewById<android.widget.LinearLayout>(R.id.kids_schedule_list)
        val dp = resources.displayMetrics.density

        fun refresh() {
            list.removeAllViews()
            val kids = com.portal.tv.repo.ProfileManager.getAll(context).filter { it.isKids }
            if (kids.isEmpty()) {
                list.addView(TextView(context).apply {
                    text = str(R.string.no_kid_profiles_yet)
                    textSize = 16f
                    setTextColor(resources.getColor(R.color.text_secondary, null))
                })
                return
            }
            kids.forEach { kid ->
                list.addView(TextView(context).apply {
                    text = "${kid.name}  ·  " +
                        com.portal.tv.repo.KidsSchedule.summary(com.portal.tv.repo.KidsSchedule.config(context, kid.id))
                    textSize = 18f
                    typeface = resources.getFont(R.font.inter)
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
                    minHeight = (48 * dp).toInt()
                    setBackgroundResource(R.drawable.bg_settings_tile)
                    isFocusable = true
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * dp).toInt() }
                    setOnClickListener {
                        val edit = { KidsScheduleDialogs.edit(context, kid) { refresh() } }
                        if (ParentPin.isSet(context)) PinDialogs.verify(context, onVerified = edit)
                        else PinDialogs.create(
                            context,
                            message = str(R.string.parent_pin_needed_change_kids_schedule, ParentPin.MIN_LENGTH),
                            onSet = edit
                        )
                    }
                })
            }
        }
        refresh()
    }

    /**
     * The two-pane layout: moving down the category list on the left shows that category's
     * settings on the right; right moves into them, left or Back returns to the list. Each
     * category shows a one-line summary of its current values.
     */
    private fun setupPanes(view: View) {
        val context = requireContext()

        class Category(val itemId: Int, val pageId: Int, val summary: () -> String)

        val categories = listOf(
            Category(R.id.cat_background, R.id.page_background) {
                when (BackgroundSettings.getMode(context)) {
                    "off" -> str(R.string.off)
                    MyMedia.MODE -> str(R.string.my_media_short)
                    com.portal.tv.extensions.BackgroundChoice.MODE ->
                        str(R.string.extension_2) + (BackgroundSettings.getExtension(context)?.let { pkg ->
                            com.portal.tv.extensions.ExtensionRegistry.find(context, pkg)?.name?.let { " · $it" }
                        } ?: "")
                    "shader" -> str(R.string.shader) + ShaderStyles.find(BackgroundSettings.getShaderStyle(context)).label +
                        " · " + ShaderPalettes.find(BackgroundSettings.getShaderColor(context)).label
                    else -> {
                        val video = BackgroundRepository.availableVideos(context)
                            .firstOrNull { it.asset == BackgroundRepository.selectedVideo(context) }
                        if (BackgroundRepository.isRandom(context)) str(R.string.video_random) + (video?.let { str(R.string.today_3, it.label) } ?: "")
                        else str(R.string.video_2) + (video?.let { " · ${it.label}" } ?: "")
                    }
                }
            },
            Category(R.id.cat_videos, R.id.page_videos) {
                val everyday = if (BackgroundRepository.isRandom(context)) str(R.string.random)
                else BackgroundRepository.availableVideos(context)
                    .firstOrNull { it.asset == BackgroundRepository.selectedVideo(context) }?.label ?: str(R.string.default_text)
                everyday + when {
                    com.portal.tv.repo.ProfileManager.isActiveKids(context) -> ""
                    !BackgroundSettings.getHolidayVideos(context) -> str(R.string.holidays_off)
                    else -> {
                        val count = HolidayStore.load(context).size
                        strCount(R.plurals.holiday, count, count)
                    }
                }
            },
            Category(R.id.cat_apps, R.id.page_apps) {
                val layout = when (AppSettings.getAppLayout(context)) {
                    AppSettings.LAYOUT_ICONS -> str(R.string.icons)
                    AppSettings.LAYOUT_LIST -> str(R.string.list)
                    else -> str(R.string.icon_title)
                }
                val hidden = AppSettings.hiddenApps(context).size
                layout + (if (AppSettings.isGrouped(context)) str(R.string.grouped) else "") +
                    (if (hidden > 0) str(R.string.hidden, hidden) else "")
            },
            Category(R.id.cat_search, R.id.page_search) {
                val profile = com.portal.tv.repo.ProfileManager.getActive(context)
                val level = profile?.let { SearchSettings.level(context, it) } ?: SearchLevel.APPS
                level.label + if (level.usesAi && !SearchSettings.isAiConfigured(context)) str(R.string.ai_not_set_up) else ""
            },
            Category(R.id.cat_weather, R.id.page_weather) {
                (if (AppSettings.isMetric(context)) "°C" else "°F") +
                    " · " + (WeatherRepository.manualCity(context) ?: str(R.string.automatic))
            },
            Category(R.id.cat_screensaver, R.id.page_screensaver) {
                val minutes = ScreensaverSettings.idleMinutes(context)
                if (minutes == 0) str(R.string.off) else str(R.string.after_min, minutes)
            },
            Category(R.id.cat_reminders, R.id.page_reminders) {
                val profile = com.portal.tv.repo.ProfileManager.getActive(context)
                val count = profile?.let { com.portal.tv.reminders.ReminderStore.forProfile(context, it.id).size } ?: 0
                if (count == 0) str(R.string.none_yet) else strCount(R.plurals.reminder_3, count, count)
            },
            Category(R.id.cat_extensions, R.id.page_extensions) { extensionsSummary },
            Category(R.id.cat_family, R.id.page_family) {
                val count = BirthdayStore.all(context).size
                val birthdays = strCount(R.plurals.birthday_2, count, count)
                birthdays + if (ParentPin.isSet(context)) str(R.string.pin_set) else str(R.string.pin_not_set)
            },
            Category(R.id.cat_system, R.id.page_system) {
                if (portalUpdateAvailable(context)) str(R.string.update_available) else ""
            }
        )
        // A kid gets only what is theirs to choose: the background, how the apps are laid out, and
        // the weather units. Search, the screen saver, family and system settings stay with parents,
        // as do hiding apps and the weather location, which is the whole TV's.
        val kid = com.portal.tv.repo.ProfileManager.isActiveKids(context)
        val kidId = com.portal.tv.repo.ProfileManager.getActiveId(context)
        // Videos are the parents', unless they have let this kid pick their own everyday video.
        val kidPicksVideo = kid && kidId != null && BackgroundSettings.kidCanPickVideo(context, kidId)
        val allowed = if (kid) {
            setOfNotNull(R.id.cat_background, R.id.cat_apps, R.id.cat_weather, R.id.cat_videos.takeIf { kidPicksVideo })
        } else null
        categories.filter { allowed != null && it.itemId !in allowed }.forEach {
            view.findViewById<View>(it.itemId).visibility = View.GONE
            view.findViewById<View>(it.pageId).visibility = View.GONE
        }
        if (kid) {
            listOf(R.id.label_manage_apps, R.id.row_manage_apps, R.id.label_location, R.id.row_location)
                .forEach { view.findViewById<View>(it).visibility = View.GONE }
        }
        val shown = if (allowed == null) categories else categories.filter { it.itemId in allowed }
        val items = shown.map { view.findViewById<View>(it.itemId) }
        val pages = shown.map { view.findViewById<View>(it.pageId) }
        var active = 0

        // Focus moves fire this constantly, and each one used to reset the text and tint of every row, which forces a
        // layout pass: about 45 ms a press on the TV. Only what actually changed is touched now.
        val applied = arrayOfNulls<Boolean>(shown.size)

        fun updateSummary(i: Int) {
            val summary = items[i].findViewWithTag<TextView>("summary")
            val text = shown[i].summary()
            if (summary.text.toString() != text) summary.text = text
            val visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            if (summary.visibility != visibility) summary.visibility = visibility
        }

        /** Highlights the active category and shows its page, touching only rows whose state changed. */
        fun restyle() {
            shown.forEachIndexed { i, _ ->
                val on = i == active
                if (applied[i] == on) return@forEachIndexed
                applied[i] = on
                val item = items[i]
                item.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                val tone = context.resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null)
                item.findViewWithTag<TextView>("summary").setTextColor(tone)
                item.findViewWithTag<android.widget.ImageView>("icon")?.imageTintList =
                    android.content.res.ColorStateList.valueOf(tone)
                pages[i].visibility = if (on) View.VISIBLE else View.GONE
            }
        }

        fun refresh() {
            shown.indices.forEach { updateSummary(it) }
            restyle()
        }

        /** Focus moved between controls inside a page: only that category's summary can have changed. */
        fun refreshActive() = updateSummary(active)

        fun inPage(v: View?): Boolean {
            var p = v?.parent
            while (p != null) {
                if (pages.any { it === p }) return true
                p = p.parent
            }
            return false
        }

        // Back from a setting goes to the category list first, then out of Settings. The focus listener below pushes focus
        // back onto a page when it leaves for a category that isn't level with it (so Up and Down stay on the page), which
        // would undo Back from any control further down a long page; this flag lets Back's own move through.
        var goingBack = false
        val back = object : androidx.activity.OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                goingBack = true
                try { items[active].requestFocus() } finally { goingBack = false }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)

        val listener = android.view.ViewTreeObserver.OnGlobalFocusChangeListener { old, new ->
            // The window's focus changes keep arriving after this screen is gone.
            if (!isAdded || view == null) return@OnGlobalFocusChangeListener
            val index = items.indexOfFirst { it === new }
            if (index >= 0 && old != null && inPage(old) && !goingBack) {
                // Focus is leaving a page for the category list. Left should go to the category
                // that owns the page (not whichever one is level with the control); Up and Down
                // at the edge of a page should stay on the page.
                val from = android.graphics.Rect().also { old.getGlobalVisibleRect(it) }
                val to = android.graphics.Rect().also { new!!.getGlobalVisibleRect(it) }
                val level = to.top < from.bottom && to.bottom > from.top
                if (level) { if (index != active) items[active].requestFocus() }
                else old.requestFocus()
                if (level && index == active) { /* fall through to update */ } else return@OnGlobalFocusChangeListener
            }
            if (index >= 0) active = index
            back.isEnabled = inPage(new)
            when {
                // Moving from one category to the next changes no summary, so only the highlight and the page move.
                index >= 0 && old != null && items.any { it === old } -> restyle()
                index >= 0 -> refresh()
                else -> refreshActive()
            }
        }
        view.viewTreeObserver.addOnGlobalFocusChangeListener(listener)
        // Remove it when the view leaves the window. By onDestroyView the view is already detached,
        // and a detached view's observer isn't the one holding the listener.
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnGlobalFocusChangeListener(listener)
            }
        })

        // Selecting a category moves into its settings.
        items.forEachIndexed { i, item ->
            item.setOnClickListener {
                active = i
                refresh()
                pages[i].requestFocus()
            }
        }
        refreshCategories = ::refresh
        refresh()
        val updatesAt = if (arguments?.getBoolean(ARG_UPDATES) == true) shown.indexOfFirst { it.itemId == R.id.cat_system } else -1
        if (updatesAt >= 0) {
            // Straight to the update: its Download button if there is one to download, otherwise the check.
            active = updatesAt
            refresh()
            val install = view.findViewById<View>(R.id.opt_update_install)
            val target = if (install.visibility == View.VISIBLE) install else view.findViewById(R.id.opt_update_check)
            target.post { target.requestFocus() }
        } else if (arguments?.getBoolean(ARG_EXTENSIONS) == true && shown.any { it.itemId == R.id.cat_extensions }) {
            val at = shown.indexOfFirst { it.itemId == R.id.cat_extensions }
            active = at
            refresh()
            items[at].post { items[at].requestFocus() }
        } else {
            val back = shown.indexOfFirst { it.itemId == returnToCategory }.takeIf { returnToCategory != 0 && it >= 0 } ?: 0
            active = back
            refresh()
            items[back].post { items[back].requestFocus() }
        }
    }

    /**
     * Screen saver options: idle time, what it does at night, which videos it plays, and a
     * preview button, and whether it also runs over other apps. That system screen saver reads the same
     * night and video options.
     */
    private fun setupScreensaver(view: View) {
        val context = requireContext()
        val dp = resources.displayMetrics.density

        fun tile(label: String) = TextView(context).apply {
            text = label
            textSize = 18f
            typeface = resources.getFont(R.font.inter)
            gravity = android.view.Gravity.CENTER
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            minHeight = (48 * dp).toInt()
            isFocusable = true
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (12 * dp).toInt() }
        }

        fun style(tile: TextView, on: Boolean) {
            tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
        }

        /** A row of tiles where exactly one is selected. */
        fun <T> choices(rowId: Int, options: List<Pair<String, T>>, current: () -> T, onPick: (T) -> Unit) {
            val row = view.findViewById<android.widget.LinearLayout>(rowId)
            val tiles = options.map { (label, _) -> tile(label).also { row.addView(it) } }
            fun refresh() = tiles.forEachIndexed { i, t -> style(t, options[i].second == current()) }
            tiles.forEachIndexed { i, t ->
                t.setOnClickListener { onPick(options[i].second); refresh() }
            }
            refresh()
        }

        // Over other apps the TV starts the screen saver by its own clock, so "Start after" sets that too. Set below,
        // once the "Also over other apps" tile exists, so it can refresh.
        var startTimeChanged: () -> Unit = {}
        choices(
            R.id.screensaver_idle_row,
            listOf(str(R.string.off) to 0, str(R.string.n5_min) to 5, str(R.string.n10_min) to 10, str(R.string.n30_min) to 30),
            { ScreensaverSettings.idleMinutes(context) },
            { minutes ->
                ScreensaverSettings.setIdleMinutes(context, minutes)
                val app = context.applicationContext
                viewLifecycleOwner.lifecycleScope.launch {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.portal.tv.adb.SelfSetup.syncStartAfter(app, minutes)
                    }
                    startTimeChanged()
                    if (result is com.portal.tv.adb.SelfSetup.Result.Failed) {
                        Toast.makeText(
                            context,
                            str(R.string.couldnt_change_tvs_start_time_turn_on, result.why),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
        choices(
            R.id.screensaver_night_row,
            listOf(
                str(R.string.normal) to ScreensaverSettings.NIGHT_NORMAL,
                str(R.string.dim) to ScreensaverSettings.NIGHT_DIM,
                str(R.string.black) to ScreensaverSettings.NIGHT_BLACK
            ),
            { ScreensaverSettings.night(context) },
            { ScreensaverSettings.setNight(context, it) }
        )

        // The time and weather over the screen saver: moving round the screen, in a corner (a new one each minute), or not at all;
        // the weather under the time can be left off, and the time can show seconds.
        fun refreshWeatherRow() {
            val visibility = if (ScreensaverSettings.clockMode(context) == ScreensaverSettings.CLOCK_OFF) View.GONE else View.VISIBLE
            view.findViewById<View>(R.id.screensaver_weather_row).visibility = visibility
            view.findViewById<View>(R.id.screensaver_clock_size_row).visibility = visibility
            view.findViewById<View>(R.id.screensaver_seconds_row).visibility = visibility
        }
        choices(
            R.id.screensaver_clock_row,
            listOf(
                str(R.string.moving) to ScreensaverSettings.CLOCK_BOUNCE,
                str(R.string.corners) to ScreensaverSettings.CLOCK_CORNERS,
                str(R.string.off) to ScreensaverSettings.CLOCK_OFF
            ),
            { ScreensaverSettings.clockMode(context) },
            { ScreensaverSettings.setClockMode(context, it); refreshWeatherRow() }
        )
        choices(
            R.id.screensaver_weather_row,
            listOf(str(R.string.show_weather) to true, str(R.string.no_weather) to false),
            { ScreensaverSettings.showWeather(context) },
            { ScreensaverSettings.setShowWeather(context, it) }
        )
        choices(
            R.id.screensaver_clock_size_row,
            ScreensaverSettings.ClockSize.values().map { str(R.string.clock, it.label) to it },
            { ScreensaverSettings.clockSize(context) },
            { ScreensaverSettings.setClockSize(context, it) }
        )
        choices(
            R.id.screensaver_seconds_row,
            listOf(str(R.string.show_seconds) to true, str(R.string.no_seconds) to false),
            { ScreensaverSettings.showSeconds(context) },
            { ScreensaverSettings.setShowSeconds(context, it) }
        )
        refreshWeatherRow()
        choices(
            R.id.screensaver_sound_row,
            com.portal.tv.settings.VideoSound.levels,
            { ScreensaverSettings.sound(context) },
            { ScreensaverSettings.setSound(context, it) }
        )

        // The videos are chosen in a browser of their own, with a preview; this button says how many are on.
        val videosTile = view.findViewById<TextView>(R.id.opt_screensaver_videos)
        val total = BackgroundRepository.availableVideos(context).size
        val on = ScreensaverSettings.enabledVideos(context).size
        videosTile.setOnClickListener {
            if (ScreensaverSettings.look(context) == ScreensaverSettings.LOOK_MINE) { openMyMedia(); return@setOnClickListener }
            parentFragmentManager.beginTransaction()
                .replace(R.id.container, ScreensaverVideosFragment())
                .addToBackStack("saver_videos")
                .commit()
        }

        // The screen saver has its own look, whatever the profile's background is: videos, or a shader of colors with
        // its own style and color. The video list and sound only apply to videos.
        val refreshSaverShader = bindShaderPickers(
            view,
            ShaderPickers(
                R.id.saver_shader_group, R.id.saver_shader_choose, R.id.saver_shader_summary, str(R.string.screen_saver_shader),
                visible = { ScreensaverSettings.look(context) == ScreensaverSettings.LOOK_SHADER },
                color = { ScreensaverSettings.shaderColor(context) },
                setColor = { ScreensaverSettings.setShaderColor(context, it) },
                style = { ScreensaverSettings.shaderStyle(context) },
                setStyle = { ScreensaverSettings.setShaderStyle(context, it) },
                cycle = { ScreensaverSettings.shaderCycle(context) },
                setCycle = { ScreensaverSettings.setShaderCycle(context, it) },
                changed = {}
            )
        )
        fun refreshSaverMode() {
            // The household's own photos and videos take the place of the video list, and have sound too.
            val mine = ScreensaverSettings.look(context) == ScreensaverSettings.LOOK_MINE
            val videos = mine || ScreensaverSettings.look(context) == ScreensaverSettings.LOOK_VIDEO
            videosTile.text = if (mine) str(R.string.my_media_open) else str(R.string.choose_videos_included, on, total)
            view.findViewById<View>(R.id.screensaver_videos_title).visibility = if (videos) View.VISIBLE else View.GONE
            view.findViewById<View>(R.id.opt_screensaver_videos).visibility = if (videos) View.VISIBLE else View.GONE
            for (id in listOf(R.id.screensaver_sound_title, R.id.screensaver_sound_row, R.id.screensaver_sound_note)) {
                view.findViewById<View>(id).visibility = if (videos) View.VISIBLE else View.GONE
            }
            refreshSaverShader()
        }
        // Videos, Shaders, and one choice for each extension an adult allowed to draw the background (the same ones the home
        // screen's background can use): it draws the screen saver the same way, in its own process.
        val lookRow = view.findViewById<android.widget.LinearLayout>(R.id.screensaver_look_row)
        val lookTiles = mutableListOf<Pair<String, TextView>>()
        fun currentLook() = ScreensaverSettings.choiceOf(ScreensaverSettings.look(context), ScreensaverSettings.extension(context))
        fun refreshLook() = lookTiles.forEach { (choice, t) -> style(t, choice == currentLook()) }
        fun addLook(label: String, choice: String) {
            val t = tile(label)
            t.setOnClickListener {
                val (look, extension) = ScreensaverSettings.parseChoice(choice)
                ScreensaverSettings.setLook(context, look)
                if (extension != null) ScreensaverSettings.setExtension(context, extension)
                refreshLook()
                refreshSaverMode()
                // Nothing to show yet: go straight to adding some.
                if (look == ScreensaverSettings.LOOK_MINE && MyMedia.all(context).isEmpty()) openMyMedia()
            }
            lookRow.addView(t)
            lookTiles += choice to t
        }
        addLook(str(R.string.videos), ScreensaverSettings.LOOK_VIDEO)
        addLook(str(R.string.shaders), ScreensaverSettings.LOOK_SHADER)
        addLook(str(R.string.my_media_short), ScreensaverSettings.LOOK_MINE)
        // Looked up again whenever an extension is allowed, changed or removed (from the Extensions page), so the choice is
        // there as soon as it is allowed, without leaving Settings.
        fun loadLooks() = viewLifecycleOwner.lifecycleScope.launch {
            val drawers = withContext(Dispatchers.IO) {
                com.portal.tv.extensions.ExtensionRegistry.scan(context).filter {
                    com.portal.tv.extensions.Capability.BACKGROUND in it.granted && it.backgroundService != null
                }
            }
            lookTiles.filter { it.first.startsWith("${ScreensaverSettings.LOOK_EXTENSION}:") }.forEach { lookRow.removeView(it.second) }
            lookTiles.removeAll { it.first.startsWith("${ScreensaverSettings.LOOK_EXTENSION}:") }
            drawers.forEach { addLook(it.name, "${ScreensaverSettings.LOOK_EXTENSION}:${it.packageName}") }
            // An extension that was chosen but is no longer allowed no longer draws it: the screen saver falls back to the shader.
            refreshLook()
        }
        refreshSaverLooks = { loadLooks() }
        loadLooks()
        refreshLook()
        refreshSaverMode()

        view.findViewById<TextView>(R.id.opt_screensaver_preview).setOnClickListener {
            (activity as? com.portal.tv.PortalActivity)?.startScreensaver(preview = true)
        }

        // Over other apps the system starts Portal's screen saver once the TV has been idle for its own screen saver
        // time. Turning that on or off goes through Portal's connection to the TV's debug service.
        val systemTile = view.findViewById<TextView>(R.id.opt_screensaver_system)
        val systemNote = view.findViewById<TextView>(R.id.screensaver_system_note)
        fun refreshSystem() {
            val on = com.portal.tv.adb.SelfSetup.isSystemScreensaver(context)
            systemTile.text = if (on) str(R.string.also_over_other_apps_on) else str(R.string.also_over_other_apps_off)
            style(systemTile, on)
            systemNote.text = when {
                on -> str(R.string.portals_screen_saver_also_starts_when)
                ScreensaverSettings.idleMinutes(context) == 0 ->
                    str(R.string.start_after_off_screen_saver_wont_start)
                else -> str(R.string.without_screen_saver_starts_only_from)
            }
        }
        refreshSystem()
        startTimeChanged = { refreshSystem() }
        systemTile.setOnClickListener {
            val turnOn = !com.portal.tv.adb.SelfSetup.isSystemScreensaver(context)
            if (turnOn && ScreensaverSettings.idleMinutes(context) == 0) {
                Toast.makeText(context, str(R.string.pick_start_after_time_first), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val app = context.applicationContext
            Toast.makeText(context, str(R.string.working), Toast.LENGTH_SHORT).show()
            viewLifecycleOwner.lifecycleScope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    when (val c = com.portal.tv.adb.SelfSetup.connect(app)) {
                        is com.portal.tv.adb.SelfSetup.Result.Failed -> c
                        else -> if (turnOn) com.portal.tv.adb.SelfSetup.enableSystemScreensaver(app)
                        else com.portal.tv.adb.SelfSetup.disableSystemScreensaver(app)
                    }
                }
                refreshSystem()
                if (result is com.portal.tv.adb.SelfSetup.Result.Failed) {
                    Toast.makeText(context, str(R.string.couldnt_change, result.why), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /**
     * Weather location: automatic (from the connection's IP) or a city searched by name or zip.
     */
    private fun setupWeatherLocation(view: View) {
        val context = requireContext()
        val auto = view.findViewById<TextView>(R.id.opt_loc_auto)
        val city = view.findViewById<TextView>(R.id.opt_loc_city)

        fun highlight() {
            val manual = WeatherRepository.manualCity(context)
            city.text = manual?.let { str(R.string.city, it) } ?: str(R.string.choose_city_2)
            for ((tile, on) in listOf(auto to (manual == null), city to (manual != null))) {
                tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
            }
        }

        auto.setOnClickListener {
            WeatherRepository.useAutomaticLocation(context)
            highlight()
        }
        city.setOnClickListener { LocationPicker.show(this) { highlight() } }
        highlight()
    }

    /** One row of choices on the Weather page: Portal's own (if there is one), then each extension that may do the job right now. */
    private class ChoiceRow(
        val rowId: Int, val labelId: Int, val hintId: Int,
        /** What each tile is for, for the screen reader: "Weather from X". */
        val describe: String,
        val offers: (com.portal.tv.extensions.Extension) -> Boolean,
        /** The package chosen now, or null for Portal's own. */
        val selected: (android.content.Context) -> String?,
        val select: (android.content.Context, String?) -> Unit,
        /** The words on Portal's own choice, or null if the row has none. */
        val builtInLabel: String? = str(R.string.built_in),
        /** What to say under the row, given the choice and whether it can be used now. */
        val hint: (chosen: String?, usable: Boolean) -> String,
        /** A button after the choices (such as one to install what is missing), given the packages that can be chosen now. */
        val extraTile: (available: Set<String>) -> Pair<String, () -> Unit>? = { null },
        val after: () -> Unit = {},
        /**
         * Told each time the row is filled: whether it is shown, and if it is hidden because there is nothing to choose
         * between, the name of the one extension that does the job. The row hides itself then.
         */
        val onShown: (shown: Boolean, only: String?) -> Unit = { _, _ -> }
    )

    /** Fills a [ChoiceRow] and returns what looks the extensions up again (an extension may have been allowed or changed). */
    private fun setupChoiceRow(view: View, spec: ChoiceRow): () -> Unit {
        val context = requireContext()
        val row = view.findViewById<android.widget.LinearLayout>(spec.rowId)
        val hint = view.findViewById<TextView>(spec.hintId)
        // Which extension to trust is an adult's choice.
        if (com.portal.tv.repo.ProfileManager.isActiveKids(context)) {
            listOf(spec.labelId, spec.hintId).forEach { view.findViewById<View>(it).visibility = View.GONE }
            (row.parent as View).visibility = View.GONE
            return {}
        }
        val dp = resources.displayMetrics.density
        val tiles = mutableListOf<Pair<String?, TextView>>()
        var extra: TextView? = null
        var available = emptySet<String>()

        fun style(tv: TextView, selected: Boolean) {
            tv.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tv.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
        }

        fun highlight() {
            val chosen = spec.selected(context)
            val usable = chosen == null || chosen in available
            tiles.forEach { (pkg, tv) -> style(tv, usable && pkg == chosen) }
            hint.text = spec.hint(chosen, usable)
        }

        fun tile(label: String, description: String, first: Boolean, onClick: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 18f
            typeface = resources.getFont(R.font.inter)
            gravity = android.view.Gravity.CENTER
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            maxWidth = (240 * dp).toInt()
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            isFocusable = true
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, (48 * dp).toInt()
            ).apply { if (!first) marginStart = (12 * dp).toInt() }
            contentDescription = description
            setOnClickListener { onClick() }
        }

        val load = { viewLifecycleOwner.lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { com.portal.tv.extensions.ExtensionRegistry.scan(context).filter(spec.offers) }
            available = found.map { it.packageName }.toSet()
            tiles.forEach { row.removeView(it.second) }
            extra?.let { row.removeView(it) }
            tiles.clear()
            fun choose(pkg: String?, label: String) {
                spec.select(context, pkg)
                Log.d("Portal", "settings: ${spec.describe} ${pkg ?: "built in"}")
                highlight()
                spec.after()
            }
            spec.builtInLabel?.let { label -> tiles += null to tile(label, "${spec.describe} $label", true) { choose(null, label) } }
            found.forEachIndexed { i, ext ->
                tiles += ext.packageName to tile(ext.name, "${spec.describe} ${ext.name}", spec.builtInLabel == null && i == 0) { choose(ext.packageName, ext.name) }
            }
            tiles.forEach { row.addView(it.second) }
            extra = spec.extraTile(available)?.let { (label, action) ->
                tile(label, label, tiles.isEmpty(), action).also { style(it, false); row.addView(it) }
            }
            highlight()
            // A row with one choice, already chosen and working, has nothing to choose: it is hidden until there is a second.
            val chosen = spec.selected(context)
            val noChoice = spec.builtInLabel == null && found.size == 1 && extra == null && (chosen == null || chosen in available)
            listOf(spec.labelId, spec.hintId).forEach { view.findViewById<View>(it).visibility = if (noChoice) View.GONE else View.VISIBLE }
            (row.parent as View).visibility = if (noChoice) View.GONE else View.VISIBLE
            spec.onShown(!noChoice, if (noChoice) found[0].name else null)
        } }
        load()
        return { load() }
    }

    /**
     * Where the weather comes from, and which page shows it. Each is an extension an adult has allowed (the page can also be
     * Portal's own), one at a time. The source is the weather extension that ships with Portal unless another is chosen; if the
     * source can't answer, nothing stands in: Portal keeps the last weather it had, marked as old. A chosen page that can't be
     * opened is replaced by Portal's own, so the panel always opens something.
     */
    private fun setupWeatherSource(view: View) {
        val context = requireContext()
        val bundled = com.portal.tv.extensions.BundledExtension.WEATHER_PACKAGE
        // Installing the weather extension that ships with Portal: Android shows its own confirmation, so the answer here is only what to do next.
        val installAction: () -> Unit = {
            // The Google Play build gets it from Google Play; the page updates when it arrives (BundledExtension.onInstalled).
            if (com.portal.tv.BuildConfig.PLAY) com.portal.tv.ui.PlayStore.open(context, bundled, "Portal TV Weather")
            else
                    viewLifecycleOwner.lifecycleScope.launch {
                        val result = withContext(Dispatchers.IO) { com.portal.tv.extensions.BundledExtension.installIfNeeded(context, force = true) }
                        val say = when (result) {
                            com.portal.tv.extensions.BundledExtension.Result.STARTED -> str(R.string.confirm_install_on_screen_android_shows_2)
                            com.portal.tv.extensions.BundledExtension.Result.UP_TO_DATE -> str(R.string.installed_allow_under_extensions)
                            com.portal.tv.extensions.BundledExtension.Result.NOT_ALLOWED -> {
                                // Android's own page for letting an app install apps; the person turns it on there.
                                runCatching {
                                    startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        android.net.Uri.parse("package:${context.packageName}")))
                                }
                                str(R.string.allow_portal_install_apps_then_choose)
                            }
                            com.portal.tv.extensions.BundledExtension.Result.FOREIGN -> str(R.string.another_app_uses_weather_extensions_name)
                            else -> str(R.string.portal_doesnt_have_weather_extension)
                        }
                        Toast.makeText(context, say, Toast.LENGTH_LONG).show()
                    }
        }
        val info = view.findViewById<TextView>(R.id.weather_provider_info)
        var onlySource: String? = null
        var onlyPage: String? = null
        fun showInfo() {
            val a = onlySource
            val b = onlyPage
            info.text = when {
                a == null && b == null -> ""
                a != null && b != null && a == b ->
                    str(R.string.provides_weather_and_weather_page_install, a)
                else -> listOfNotNull(
                    a?.let { str(R.string.weather_comes_from, it) }, b?.let { str(R.string.weather_page, it) },
                    str(R.string.install_another_weather_source_or_page)
                ).joinToString(" ")
            }
            info.visibility = if (a == null && b == null) View.GONE else View.VISIBLE
        }
        val source = setupChoiceRow(view, ChoiceRow(
            R.id.row_weather_source, R.id.label_weather_source, R.id.weather_source_hint,
            describe = str(R.string.weather_from),
            offers = { com.portal.tv.extensions.Capability.WEATHER_SOURCE in it.granted && it.weatherService != null },
            selected = { com.portal.tv.weather.WeatherSource.selected(it) },
            select = { c, pkg -> com.portal.tv.weather.WeatherSource.select(c, pkg ?: bundled) },
            builtInLabel = null,
            hint = { chosen, usable ->
                when {
                    chosen == bundled && usable -> str(R.string.comes_with_portal_forecast_from_open)
                    chosen == bundled -> str(R.string.portals_weather_isnt_installed_here_or_2)
                    !usable -> str(R.string.source_you_chose_isnt_available_removed)
                    else -> str(R.string.extension_you_chose_told_where_tv_roughly)
                }
            },
            extraTile = { available -> if (bundled in available) null else (if (com.portal.tv.BuildConfig.PLAY) str(R.string.get_weather_2) else str(R.string.install_weather)) to installAction },
            // The old source's weather was forgotten; ask the new one now rather than at the next refresh.
            after = {
                viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                    WeatherRepository.load(context)
                    com.portal.tv.repo.WeatherAlerts.load(context, force = true)
                }
            },
            onShown = { _, only -> onlySource = only; showInfo() }
        ))
        val page = setupChoiceRow(view, ChoiceRow(
            R.id.row_weather_page, R.id.label_weather_page, R.id.weather_page_hint,
            describe = str(R.string.weather_page_by),
            offers = { com.portal.tv.extensions.Capability.WEATHER_PAGE in it.granted && it.weatherPage != null },
            selected = { com.portal.tv.weather.WeatherPage.selected(it) },
            select = { c, pkg -> com.portal.tv.weather.WeatherPage.select(c, pkg ?: bundled) },
            builtInLabel = null,
            hint = { chosen, usable ->
                when {
                    chosen == bundled && usable -> str(R.string.comes_with_portal_weather_page_alerts_and)
                    chosen == bundled -> str(R.string.portals_weather_isnt_installed_here_or)
                    !usable -> str(R.string.page_you_chose_isnt_available_removed)
                    else -> str(R.string.extension_you_chose_opens_when_you_press)
                }
            },
            extraTile = { available -> if (bundled in available) null else (if (com.portal.tv.BuildConfig.PLAY) str(R.string.get_weather_2) else str(R.string.install_weather)) to installAction },
            onShown = { _, only -> onlyPage = only; showInfo() }
        ))
        val availability = setupWeatherAvailability(view, installAction)
        refreshWeatherSources = { source(); page(); availability() }
        availability()
        // Installing the weather extension from here finishes later, with Android's own screen in between: show it when it lands.
        com.portal.tv.extensions.BundledExtension.onInstalled = {
            // The Extensions page lists it too, and its own refresh (which also redoes these rows) came before the install finished.
            view.post { refreshExtensions?.invoke() ?: run { refreshWeatherSources?.invoke() } }
        }
        viewLifecycleOwner.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                com.portal.tv.extensions.BundledExtension.onInstalled = null
            }
        })
    }

    /**
     * With no weather provider installed none of the weather settings mean anything, so the page says what to do instead: install
     * Portal TV Weather (the default provider) if Portal carries a usable copy, or find one under Extensions. A kid is only told to
     * ask a parent. Returns what looks again, for when an extension is installed or removed.
     */
    private fun setupWeatherAvailability(view: View, installAction: () -> Unit): () -> Unit {
        val context = requireContext()
        val kid = com.portal.tv.repo.ProfileManager.isActiveKids(context)
        val settings = view.findViewById<View>(R.id.weather_settings)
        val missing = view.findViewById<View>(R.id.weather_missing)
        val text = view.findViewById<TextView>(R.id.weather_missing_text)
        val install = view.findViewById<View>(R.id.weather_missing_install)
        val extensions = view.findViewById<View>(R.id.weather_missing_extensions)
        install.setOnClickListener { installAction() }
        extensions.setOnClickListener {
            view.findViewById<View>(R.id.cat_extensions)?.let { it.performClick(); it.requestFocus() }
        }
        return {
            viewLifecycleOwner.lifecycleScope.launch {
                val (provided, copy) = withContext(Dispatchers.IO) {
                    val provider = com.portal.tv.extensions.ExtensionRegistry.scan(context).any { it.weatherService != null }
                    // Whether Portal carries a copy of the default provider it could install (nothing is installed by asking).
                    val usable = !provider && com.portal.tv.extensions.BundledExtension.canOffer(context)
                    provider to usable
                }
                if (!isAdded) return@launch
                settings.visibility = if (provided) View.VISIBLE else View.GONE
                missing.visibility = if (provided) View.GONE else View.VISIBLE
                when {
                    provided -> Unit
                    kid -> {
                        text.text = str(R.string.weather_isnt_set_up_on_tv_yet_parent_can)
                        install.visibility = View.GONE
                        extensions.visibility = View.GONE
                    }
                    copy && com.portal.tv.BuildConfig.PLAY -> {
                        text.text = str(R.string.portal_needs_weather_provider_show_3)
                        (install as? TextView)?.text = str(R.string.get_on_google_play)
                        install.visibility = View.VISIBLE
                        extensions.visibility = View.VISIBLE
                    }
                    copy -> {
                        text.text = str(R.string.portal_needs_weather_provider_show_2)
                        install.visibility = View.VISIBLE
                        extensions.visibility = View.VISIBLE
                    }
                    else -> {
                        text.text = str(R.string.portal_needs_weather_provider_show)
                        install.visibility = View.GONE
                        extensions.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    private fun setupUnits(view: View) {
        val metric = view.findViewById<TextView>(R.id.opt_metric)
        val imperial = view.findViewById<TextView>(R.id.opt_imperial)

        fun highlight() {
            val isMetric = AppSettings.isMetric(requireContext())
            metric.setBackgroundResource(
                if (isMetric) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile
            )
            metric.setTextColor(
                resources.getColor(
                    if (isMetric) R.color.text_primary else R.color.text_secondary,
                    null
                )
            )
            imperial.setBackgroundResource(
                if (!isMetric) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile
            )
            imperial.setTextColor(
                resources.getColor(
                    if (!isMetric) R.color.text_primary else R.color.text_secondary,
                    null
                )
            )
        }

        metric.setOnClickListener {
            AppSettings.setWeatherUnits(requireContext(), "metric")
            Log.d("Portal", "settings: units=metric")
            highlight()
        }
        imperial.setOnClickListener {
            AppSettings.setWeatherUnits(requireContext(), "imperial")
            Log.d("Portal", "settings: units=imperial")
            highlight()
        }

        highlight()

        // Weather alerts: show or hide the National Weather Service alerts.
        val alertsOn = view.findViewById<TextView>(R.id.opt_alerts_on)
        val alertsOff = view.findViewById<TextView>(R.id.opt_alerts_off)
        fun styleAlerts() {
            val on = AppSettings.showWeatherAlerts(requireContext())
            for ((tile, selected) in listOf(alertsOn to on, alertsOff to !on)) {
                tile.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                tile.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
            }
        }
        alertsOn.setOnClickListener { AppSettings.setShowWeatherAlerts(requireContext(), true); styleAlerts() }
        alertsOff.setOnClickListener { AppSettings.setShowWeatherAlerts(requireContext(), false); styleAlerts() }
        styleAlerts()

        // Severe alerts over apps: a red banner on top of whatever is open, for the whole TV.
        val severeOn = view.findViewById<TextView>(R.id.opt_severe_on)
        val severeOff = view.findViewById<TextView>(R.id.opt_severe_off)
        val severeHint = view.findViewById<TextView>(R.id.severe_hint)
        fun styleSevere() {
            val context = requireContext()
            val on = com.portal.tv.repo.WeatherAlerts.overApps(context)
            for ((tile, selected) in listOf(severeOn to on, severeOff to !on)) {
                tile.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                tile.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
            }
            val allowed = android.provider.Settings.canDrawOverlays(context)
            severeHint.text = when {
                !on -> str(R.string.off_severe_alerts_show_only_on_home)
                !allowed -> str(R.string.needs_permission_display_over_other_apps)
                else -> str(R.string.red_banner_and_tone_for_about_30_seconds)
            }
        }
        severeOn.setOnClickListener {
            com.portal.tv.repo.WeatherAlerts.setOverApps(requireContext(), true)
            com.portal.tv.alerts.SevereAlertService.ensureRunning(requireContext())
            styleSevere()
        }
        severeOff.setOnClickListener {
            com.portal.tv.repo.WeatherAlerts.setOverApps(requireContext(), false)
            com.portal.tv.alerts.SevereAlertService.stop(requireContext())
            styleSevere()
        }
        styleSevere()
    }

    private fun setupBackground(view: View) {
        val off = view.findViewById<TextView>(R.id.opt_bg_off)
        val shader = view.findViewById<TextView>(R.id.opt_bg_shader)
        val video = view.findViewById<TextView>(R.id.opt_bg_video)
        val typeRow = view.findViewById<android.widget.LinearLayout>(R.id.bg_type_row)
        // The extensions that may draw the background right now; one the person chose that no longer can is shown as Shader, which is what the home screen falls back to.
        var drawable = emptySet<String>()
        val dp = resources.displayMetrics.density
        // A kid is offered the family's photos only once a parent has allowed them some.
        val mine = if (com.portal.tv.repo.ProfileManager.isActiveKids(requireContext()) && MyMedia.available(requireContext()).isEmpty()) null else TextView(requireContext()).apply {
            text = str(R.string.my_media_short)
            textSize = 18f
            typeface = resources.getFont(R.font.inter)
            gravity = android.view.Gravity.CENTER
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            isFocusable = true
            typeRow.addView(this, android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, (48 * dp).toInt()
            ).apply { marginStart = (12 * dp).toInt() })
        }
        // One choice for each extension that may draw the background, named for it. Filled in below, once they are found.
        val extensionTiles = mutableListOf<Pair<String, TextView>>()

        fun style(tv: TextView, selected: Boolean) {
            tv.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tv.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
        }

        fun highlight() {
            val chosen = BackgroundSettings.getExtension(requireContext())
            var mode = BackgroundSettings.getMode(requireContext())
            if (mode == com.portal.tv.extensions.BackgroundChoice.MODE && (chosen == null || chosen !in drawable)) mode = "shader"
            if (mode == MyMedia.MODE && mine == null) mode = "shader"
            listOf(off to "off", shader to "shader", video to "video").forEach { (tv, m) -> style(tv, mode == m) }
            mine?.let { style(it, mode == MyMedia.MODE) }
            view.findViewById<View>(R.id.background_my_media).visibility = if (mine != null && mode == MyMedia.MODE) View.VISIBLE else View.GONE
            // An extension's choice is lit when it is the one in use.
            extensionTiles.forEach { (pkg, tv) -> style(tv, mode == com.portal.tv.extensions.BackgroundChoice.MODE && pkg == chosen) }
            view.findViewById<View>(R.id.background_video_pointer).visibility =
                if (mode == "video") View.VISIBLE else View.GONE
            refreshShaderColors?.invoke()
        }

        off.setOnClickListener {
            BackgroundSettings.setMode(requireContext(), "off")
            Log.d("Portal", "settings: background=off")
            highlight()
            onBackgroundChanged?.invoke()
        }
        shader.setOnClickListener {
            BackgroundSettings.setMode(requireContext(), "shader")
            Log.d("Portal", "settings: background=shader")
            highlight()
            onBackgroundChanged?.invoke()
        }
        video.setOnClickListener {
            BackgroundSettings.setMode(requireContext(), "video")
            Log.d("Portal", "settings: background=video")
            highlight()
            onBackgroundChanged?.invoke()
        }

        mine?.setOnClickListener {
            BackgroundSettings.setMode(requireContext(), MyMedia.MODE)
            Log.d("Portal", "settings: background=mine")
            highlight()
            onBackgroundChanged?.invoke()
            // Nothing to show yet: go straight to adding some.
            if (MyMedia.all(requireContext()).isEmpty()) openMyMedia()
        }
        view.findViewById<View>(R.id.background_my_media).setOnClickListener { openMyMedia() }

        // Each extension an adult allowed to draw the background is offered by name. A kid is offered them
        // only if a parent turned it on for them (Settings, Extensions).
        val context = requireContext()
        val kid = com.portal.tv.repo.ProfileManager.isActiveKids(context)
        val kidId = com.portal.tv.repo.ProfileManager.getActiveId(context)
        val kidMay = kid && kidId != null && BackgroundSettings.kidCanPickExtension(context, kidId)
        // Looked up again whenever an extension is allowed or changed (from the Extensions page), so the choices are never out of date.
        val load = { viewLifecycleOwner.lifecycleScope.launch {
            val drawers = if (kid && !kidMay) emptyList() else withContext(Dispatchers.IO) {
                com.portal.tv.extensions.ExtensionRegistry.scan(context).filter {
                    com.portal.tv.extensions.Capability.BACKGROUND in it.granted && it.backgroundService != null
                }
            }
            drawable = drawers.map { it.packageName }.toSet()

            fun choose(pkg: String) {
                BackgroundSettings.setExtension(context, pkg)
                BackgroundSettings.setMode(context, com.portal.tv.extensions.BackgroundChoice.MODE)
                Log.d("Portal", "settings: background=extension $pkg")
                highlight()
                onBackgroundChanged?.invoke()
            }
            fun tile(label: String, onClick: () -> Unit) = TextView(context).apply {
                text = label
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                gravity = android.view.Gravity.CENTER
                setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
                maxWidth = (200 * dp).toInt()
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, (48 * dp).toInt()
                ).apply { marginStart = (12 * dp).toInt() }
                contentDescription = str(R.string.background_drawn_by, label)
                setOnClickListener { onClick() }
            }
            extensionTiles.forEach { typeRow.removeView(it.second) }
            extensionTiles.clear()
            // All of them, by name, in the same row; the row scrolls with the remote if there are more than fit.
            drawers.forEach { ext -> extensionTiles += ext.packageName to tile(ext.name) { choose(ext.packageName) } }
            extensionTiles.forEach { typeRow.addView(it.second) }
            highlight()
        } }
        refreshBackgroundChoices = { load() }
        load()

        highlight()
    }

    private fun openMyMedia() {
        parentFragmentManager.beginTransaction()
            .replace(R.id.container, MyMediaFragment())
            .addToBackStack("my_media")
            .commit()
    }

    /** "Set PIN" until a parent PIN exists, then "Change PIN" (asks for the current one first). */
    private fun setupPin(view: View) {
        val option = view.findViewById<TextView>(R.id.opt_pin)
        val remove = view.findViewById<TextView>(R.id.opt_remove_pin)
        fun refresh() {
            val set = ParentPin.isSet(requireContext())
            option.text = if (set) str(R.string.change_pin) else str(R.string.set_pin)
            // Dimmed rather than hidden: a button that vanishes while focused sends focus to the first item.
            remove.alpha = if (set) 1f else 0.4f
        }
        option.setOnClickListener {
            val context = requireContext()
            if (ParentPin.isSet(context)) {
                PinDialogs.change(context) { refresh() }
            } else {
                PinDialogs.create(context, onSet = { refresh() })
            }
        }
        remove.setOnClickListener {
            val context = requireContext()
            if (ParentPin.isSet(context)) PinDialogs.remove(context) { refresh() }
        }
        refresh()
        setupPinRemember(view)
    }

    /**
     * Whether the PIN is asked for again right after it was entered, and for how long it is remembered. A setting of the profile
     * in use (this page is for adult profiles), so each adult chooses their own.
     */
    private fun setupPinRemember(view: View) {
        val context = requireContext()
        val dp = resources.displayMetrics.density
        val onOffRow = view.findViewById<android.widget.LinearLayout>(R.id.row_pin_remember)
        val minutesRow = view.findViewById<android.widget.LinearLayout>(R.id.row_pin_minutes)
        val hint = view.findViewById<TextView>(R.id.pin_remember_hint)

        fun tile(label: String, description: String, row: android.widget.LinearLayout, onClick: () -> Unit) = TextView(context).apply {
            text = label
            textSize = 18f
            typeface = resources.getFont(R.font.inter)
            gravity = android.view.Gravity.CENTER
            setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
            minHeight = (48 * dp).toInt()
            isFocusable = true
            contentDescription = description
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (12 * dp).toInt() }
            setOnClickListener { onClick() }
            row.addView(this)
        }

        fun style(tile: TextView, selected: Boolean) {
            tile.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tile.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
        }

        val name = com.portal.tv.repo.ProfileManager.getActive(context)?.name ?: str(R.string.profile_2)
        lateinit var restyle: () -> Unit
        val onOff = listOf(str(R.string.on) to true, str(R.string.off) to false).map { (label, value) ->
            tile(label, str(R.string.remember_pin, label), onOffRow) {
                com.portal.tv.repo.ParentUnlock.setEnabled(context, value)
                restyle()
            } to value
        }
        val minutes = com.portal.tv.repo.ParentUnlock.CHOICES_MINUTES.map { m ->
            val label = if (m == 60) str(R.string.n1_hour) else "$m min"
            tile(label, str(R.string.remember_pin_for, label), minutesRow) {
                com.portal.tv.repo.ParentUnlock.setMinutes(context, m)
                restyle()
            } to m
        }
        restyle = {
            val on = com.portal.tv.repo.ParentUnlock.enabled(context)
            val chosen = com.portal.tv.repo.ParentUnlock.minutes(context)
            onOff.forEach { (tile, value) -> style(tile, value == on) }
            minutes.forEach { (tile, m) -> style(tile, on && m == chosen) }
            // How long means nothing while it is off.
            view.findViewById<View>(R.id.label_pin_minutes).alpha = if (on) 1f else 0.4f
            view.findViewById<View>(R.id.scroll_pin_minutes).alpha = if (on) 1f else 0.4f
            hint.text = if (on) {
                val time = if (chosen == 60) str(R.string.n1_hour) else strCount(R.plurals.minute, chosen, chosen)
                str(R.string.after_pin_entered_on_profile_isnt_asked, name, time)
            } else {
                str(R.string.pin_asked_for_every_time_on_profile_saved, name)
            }
        }
        restyle()
    }

    /** Whether the last check found a newer Portal: on GitHub's releases, or (in the Google Play build) on Google Play. */
    private fun portalUpdateAvailable(context: android.content.Context): Boolean =
        if (com.portal.tv.BuildConfig.PLAY) {
            com.portal.tv.update.PlayUpdates.updateAvailable(context, com.portal.tv.BuildConfig.VERSION_CODE)
        } else com.portal.tv.update.Updates.updateAvailable(context, com.portal.tv.BuildConfig.VERSION_NAME)

    /**
     * Updates in the Google Play build: ask Google Play whether it has a newer Portal, by itself when Settings opens (at most
     * every few hours, plus the daily one on the home screen) and when the person asks. Installing is Google Play's: the
     * button opens Portal's page there.
     */
    private fun setupPlayUpdates(view: View) {
        val context = requireContext()
        val app = context.applicationContext
        val installedCode = com.portal.tv.BuildConfig.VERSION_CODE
        val status = view.findViewById<TextView>(R.id.update_status)
        val check = view.findViewById<TextView>(R.id.opt_update_check)
        val install = view.findViewById<TextView>(R.id.opt_update_install)
        view.findViewById<View>(R.id.opt_update_notes).visibility = View.GONE
        view.findViewById<TextView>(R.id.update_auto_hint).text =
            str(R.string.once_day_portal_asks_google_play_whether)
        setupAutoCheckTiles(view)
        install.text = str(R.string.update_on_google_play)
        var busy = false

        fun refresh(message: String? = null) {
            val available = com.portal.tv.update.PlayUpdates.updateAvailable(app, installedCode)
            install.visibility = if (available) View.VISIBLE else View.GONE
            val installed = com.portal.tv.BuildConfig.VERSION_NAME
            val checked = com.portal.tv.update.PlayUpdates.lastCheckedAt(app)
            status.text = message ?: when {
                available -> str(R.string.newer_version_on_google_play_you_have, installed)
                checked == 0L -> str(R.string.you_have_version, installed)
                else -> android.text.format.DateUtils.getRelativeTimeSpanString(
                        checked, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
                    ).toString().lowercase().let { ago -> str(R.string.version_up_date_checked, installed, ago) }
            }
        }
        refresh()

        fun check(manual: Boolean) {
            if (busy) return
            busy = true
            if (manual) refresh(str(R.string.checking_google_play))
            viewLifecycleOwner.lifecycleScope.launch {
                val result = runCatching { com.portal.tv.update.PlayUpdates.check(app) }
                busy = false
                // A failed check leaves the last answer alone.
                result.onSuccess { refresh() }
                    .onFailure { refresh(if (manual) str(R.string.couldnt_ask_google_play_try_again_or_open) else null) }
                if (manual && result.isFailure) install.visibility = View.VISIBLE
            }
        }
        check.setOnClickListener { check(manual = true) }
        install.setOnClickListener { PlayStore.open(context, context.packageName, "Portal") }
        if (com.portal.tv.update.UpdateChecks.enabled(app) &&
            System.currentTimeMillis() - com.portal.tv.update.PlayUpdates.lastCheckedAt(app) > 6 * 60 * 60 * 1000L
        ) check(manual = false)
    }

    /** The "Check automatically" On / Off choice, which both kinds of update share. */
    private fun setupAutoCheckTiles(view: View) {
        val context = requireContext()
        val app = context.applicationContext
        // Check automatically: On or Off.
        val dp = resources.displayMetrics.density
        val autoRow = view.findViewById<android.widget.LinearLayout>(R.id.update_auto_row)
        val autoTiles = listOf(str(R.string.on) to true, str(R.string.off) to false).map { (label, value) ->
            TextView(context).apply {
                text = label
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                gravity = android.view.Gravity.CENTER
                setPadding((24 * dp).toInt(), 0, (24 * dp).toInt(), 0)
                minHeight = (48 * dp).toInt()
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (12 * dp).toInt() }
                autoRow.addView(this)
            } to value
        }
        fun styleAuto() = autoTiles.forEach { (tile, value) ->
            val on = value == com.portal.tv.update.UpdateChecks.enabled(app)
            tile.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tile.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
        }
        autoTiles.forEach { (tile, value) ->
            tile.setOnClickListener { com.portal.tv.update.UpdateChecks.setEnabled(app, value); styleAuto() }
        }
        styleAuto()
    }

    /**
     * Updates: ask GitHub for the newest release, say what's new, and download and install it. The check runs by itself
     * when Settings opens, at most every few hours; the download and install only when the person asks.
     */
    private fun setupUpdates(view: View) {
        val context = requireContext()
        val app = context.applicationContext
        val installed = com.portal.tv.BuildConfig.VERSION_NAME
        val status = view.findViewById<TextView>(R.id.update_status)
        val check = view.findViewById<TextView>(R.id.opt_update_check)
        val notes = view.findViewById<TextView>(R.id.opt_update_notes)
        val install = view.findViewById<TextView>(R.id.opt_update_install)
        var busy = false

        setupAutoCheckTiles(view)

        fun refresh(message: String? = null) {
            val release = com.portal.tv.update.Updates.lastRelease(app)
            val available = release != null && com.portal.tv.update.Updates.isNewer(release.version, installed)
            notes.visibility = if (available) View.VISIBLE else View.GONE
            install.visibility = if (available) View.VISIBLE else View.GONE
            if (release != null && available) {
                val mb = if (release.apkBytes > 0) " (${release.apkBytes / (1024 * 1024)} MB)" else ""
                install.text = str(R.string.download_and_install, release.version, mb)
            }
            val checked = com.portal.tv.update.Updates.lastCheckedAt(app)
            status.text = message ?: when {
                available -> str(R.string.version_available_you_have, release!!.version, installed)
                checked == 0L -> str(R.string.you_have_version, installed)
                else -> android.text.format.DateUtils.getRelativeTimeSpanString(
                        checked, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
                    ).toString().lowercase().let { ago -> str(R.string.version_up_date_checked, installed, ago) }
            }
        }
        refresh()

        fun check(manual: Boolean) {
            if (busy) return
            busy = true
            if (manual) refresh(str(R.string.checking_for_updates))
            viewLifecycleOwner.lifecycleScope.launch {
                val result = runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.portal.tv.update.UpdateClient.latest(app) }
                }
                busy = false
                result.onSuccess {
                    com.portal.tv.update.Updates.saveCheck(app, it)
                    refresh()
                }.onFailure { refresh(if (manual) str(R.string.couldnt_check_for_updates, it.message) else null) }
            }
        }
        check.setOnClickListener { check(manual = true) }
        // If Android's install is cancelled or fails after it has the file, say so here.
        com.portal.tv.update.UpdateInstaller.onFailed = { message ->
            busy = false
            refresh(message)
        }
        viewLifecycleOwner.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                com.portal.tv.update.UpdateInstaller.onFailed = null
            }
        })
        if (com.portal.tv.update.UpdateChecks.enabled(app) &&
            System.currentTimeMillis() - com.portal.tv.update.Updates.lastCheckedAt(app) > 6 * 60 * 60 * 1000L
        ) check(manual = false)

        notes.setOnClickListener {
            val release = com.portal.tv.update.Updates.lastRelease(app) ?: return@setOnClickListener
            PortalDialog.Builder(context)
                .setTitle(str(R.string.whats_new_in, release.version))
                .setMessage(com.portal.tv.update.Updates.tidyNotes(release.notes))
                .setPositiveButton(str(R.string.close), null)
                .show()
        }

        install.setOnClickListener {
            val release = com.portal.tv.update.Updates.lastRelease(app) ?: return@setOnClickListener
            if (busy) return@setOnClickListener
            busy = true
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    status.text = str(R.string.downloading_3, release.version)
                    val file = com.portal.tv.update.UpdateClient.download(app, release) { done, total ->
                        val percent = if (total > 0) " ${(done * 100 / total).toInt()}%" else ""
                        status.post { status.text = str(R.string.downloading_2, release.version, percent) }
                    }
                    if (!com.portal.tv.update.UpdateInstaller.canInstall(app)) {
                        // Setup normally allows this. If it didn't, do it now over the debug connection.
                        status.text = str(R.string.allowing_portal_install_updates)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            if (com.portal.tv.adb.SelfSetup.connect(app) is com.portal.tv.adb.SelfSetup.Result.Ok) {
                                com.portal.tv.adb.SelfSetup.allowInstalls(app)
                            }
                        }
                    }
                    if (!com.portal.tv.update.UpdateInstaller.canInstall(app)) {
                        refresh(
                            str(R.string.portal_isnt_allowed_install_apps_yet_turn)
                        )
                        return@launch
                    }
                    status.text = str(R.string.installing_portal_will_restart, release.version)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.portal.tv.update.UpdateInstaller.install(app, file)
                    }
                } catch (e: java.io.IOException) {
                    refresh(str(R.string.couldnt_update, e.message))
                } finally {
                    busy = false
                }
            }
        }
    }

    /** The About card: which version is installed (handy when updating the TV), and a way to say thanks. */
    private fun setupAbout(view: View) {
        view.findViewById<TextView>(R.id.opt_restore_launcher).setOnClickListener {
            val context = requireContext()
            PortalDialog.Builder(context)
                .setTitle(str(R.string.restore_tvs_own_home_screen))
                .setMessage(
                    str(R.string.turns_tvs_own_launcher_and_screen_saver)
                )
                .setPositiveButton(str(R.string.restore)) { _, _ ->
                    val app = context.applicationContext
                    Toast.makeText(context, str(R.string.restoring), Toast.LENGTH_SHORT).show()
                    viewLifecycleOwner.lifecycleScope.launch {
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            when (val c = com.portal.tv.adb.SelfSetup.connect(app)) {
                                is com.portal.tv.adb.SelfSetup.Result.Failed -> c
                                else -> com.portal.tv.adb.SelfSetup.restore(app)
                            }
                        }
                        Toast.makeText(
                            context,
                            if (result is com.portal.tv.adb.SelfSetup.Result.Failed)
                                str(R.string.couldnt_restore, result.why)
                            else str(R.string.done_home_button_opens_tvs_own_home),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
        view.findViewById<TextView>(R.id.opt_setup).setOnClickListener {
            requireActivity().supportFragmentManager.beginTransaction()
                .replace(R.id.container, OnboardingFragment.forRerun())
                .addToBackStack(null)
                .commit()
        }
        view.findViewById<TextView>(R.id.opt_about).setOnClickListener {
            val context = requireContext()
            val card = LayoutInflater.from(context).inflate(R.layout.dialog_about, null)
            val build = if (com.portal.tv.BuildConfig.DEBUG) str(R.string.debug) else ""
            card.findViewById<TextView>(R.id.about_version).text =
                str(R.string.version_2, com.portal.tv.BuildConfig.VERSION_NAME, build)
            val qr = card.findViewById<android.widget.ImageView>(R.id.about_qr)
            qr.setImageBitmap(QrCode.bitmap(if (com.portal.tv.BuildConfig.PLAY) PRIVACY_URL else SUPPORT_URL, 240))
            // Google Play: tips through Google Play in place of the coffee link (Play's payment rules), for grown-ups only.
            // A kid's profile gets the privacy policy instead.
            val kid = com.portal.tv.repo.ProfileManager.getActive(context)?.isKids == true
            val tips = if (com.portal.tv.BuildConfig.PLAY && !kid) com.portal.tv.support.TipStore(context) else null
            if (tips != null) {
                qr.visibility = View.GONE
                card.findViewById<TextView>(R.id.about_qr_caption).text =
                    str(R.string.leave_tip_through_google_play_portal)
                card.findViewById<TextView>(R.id.about_support).apply {
                    visibility = View.VISIBLE
                    setOnClickListener {
                        SupportDialogs.offer(requireActivity(), viewLifecycleOwner.lifecycleScope, tips) { showAddName(card) }
                    }
                }
                card.findViewById<TextView>(R.id.about_add_name).setOnClickListener {
                    com.portal.tv.support.Supporters.unnamed(context).firstOrNull()?.let { order ->
                        SupportDialogs.askName(requireActivity(), order) { showAddName(card) }
                    }
                }
                showAddName(card)
                // A tip paid slowly (or just before Portal closed) is finished and thanked now.
                viewLifecycleOwner.lifecycleScope.launch {
                    tips.finishWaiting().forEach { SupportDialogs.thank(requireActivity(), it) { showAddName(card) } }
                    showAddName(card)
                }
            } else if (com.portal.tv.BuildConfig.PLAY) {
                card.findViewById<TextView>(R.id.about_qr_title).text = str(R.string.your_privacy)
                card.findViewById<TextView>(R.id.about_qr_caption).text = str(R.string.scan_read_portals_privacy_policy)
            }
            card.findViewById<TextView>(R.id.about_footer).text =
                "\u00A9 ${java.time.Year.now()} Portal TV  \u00B7  getportaltv.net/privacy"
            // The thank-you list, once it has been read and has someone on it.
            viewLifecycleOwner.lifecycleScope.launch {
                val names = withContext(Dispatchers.IO) { com.portal.tv.support.Supporters.fetch() }
                if (names.isNotEmpty()) card.findViewById<TextView>(R.id.about_supporters).apply {
                    visibility = View.VISIBLE
                    setOnClickListener { SupportDialogs.showSupporters(requireActivity(), names) }
                }
            }
            // Stars drift out from behind the logo, fainter than on setup's pages so the card stays easy to read.
            val stars = card.findViewById<StarWarpView>(R.id.about_stars).apply {
                fieldWidth = 1100f
                calmTextColumn = false
                brightness = 0.7f
            }
            val logo = card.findViewById<View>(R.id.about_logo)
            card.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val at = IntArray(2).also { logo.getLocationInWindow(it) }
                val base = IntArray(2).also { stars.getLocationInWindow(it) }
                stars.setOrigin(at[0] - base[0] + logo.width / 2f, at[1] - base[1] + logo.height / 2f)
            }
            val dialog = android.app.Dialog(context, R.style.Theme_Portal_About)
            dialog.setOnDismissListener { tips?.close() }
            dialog.setContentView(card)
            card.findViewById<TextView>(R.id.about_ok).apply {
                setOnClickListener { dialog.dismiss() }
                requestFocus()
            }
            dialog.show()
            // The theme's dialog window is narrower than the card; let the card set its own width.
            dialog.window?.setLayout(
                (520 * context.resources.displayMetrics.density).toInt(),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    /** Opens the TV's own settings app, which is no longer in the app grid. */
    private fun setupSystemSettings(view: View) {
        view.findViewById<TextView>(R.id.opt_system_settings).setOnClickListener {
            val context = requireContext()
            val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
            } catch (e: Exception) {
                Log.w("Portal", "Cannot open system settings: ${e.message}")
                Toast.makeText(context, str(R.string.cant_open_system_settings), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * How big the app icons are, whether the clock and weather show, whether the clock has seconds, which corner they and the profile buttons sit in, and
     * whether those buttons fold down to one avatar. All per profile; the home screen picks them up when it comes back.
     */
    private fun setupHomeOptions(view: View) {
        val context = requireContext()
        val box = view.findViewById<android.widget.LinearLayout>(R.id.home_screen_options)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val refreshers = mutableListOf<() -> Unit>()

        fun mark(tv: TextView, selected: Boolean) {
            tv.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
            tv.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
        }

        fun <T> section(title: String, choices: List<Pair<String, T>>, current: () -> T, pick: (T) -> Unit) {
            box.addView(TextView(context).apply {
                text = title
                textSize = 16f
                typeface = resources.getFont(R.font.inter)
                setTextColor(resources.getColor(R.color.text_secondary, null))
            }, android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(32); bottomMargin = dp(8) })
            val row = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            val tiles = choices.mapIndexed { index, (label, value) ->
                val tile = TextView(context).apply {
                    text = label
                    textSize = 18f
                    gravity = android.view.Gravity.CENTER
                    typeface = resources.getFont(R.font.inter)
                    setPadding(dp(18), 0, dp(18), 0)
                    isFocusable = true
                    setOnClickListener { pick(value); refreshers.forEach { it() } }
                }
                row.addView(tile, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48))
                    .apply { if (index > 0) marginStart = dp(10) })
                tile to value
            }
            refreshers += { tiles.forEach { (tile, value) -> mark(tile, current() == value) } }
            box.addView(row)
        }

        section(str(R.string.icon_size), HomeLayout.IconSize.values().map { it.label to it },
            { AppSettings.getIconSize(context) }, { AppSettings.setIconSize(context, it) })
        section(str(R.string.clock_and_weather), listOf(str(R.string.on) to true, str(R.string.off) to false),
            { AppSettings.showClockAndWeather(context) }, { AppSettings.setShowClockAndWeather(context, it) })
        section(str(R.string.seconds_on_the_clock), listOf(str(R.string.on) to true, str(R.string.off) to false),
            { AppSettings.showSeconds(context) }, { AppSettings.setShowSeconds(context, it) })
        section(str(R.string.clock_and_weather_position), HomeLayout.Corner.values().map { it.label to it },
            { AppSettings.getClockCorner(context) }, { AppSettings.setClockCorner(context, it) })
        section(str(R.string.profile_search_and_settings_position), HomeLayout.Corner.values().map { it.label to it },
            { AppSettings.getActionsCorner(context) }, { AppSettings.setActionsCorner(context, it) })
        section(str(R.string.profile_search_and_settings_buttons), listOf(str(R.string.full_size) to false, str(R.string.one_avatar) to true),
            { AppSettings.isActionsCollapsed(context) }, { AppSettings.setActionsCollapsed(context, it) })
        refreshers.forEach { it() }
    }

    /** Layout (icon + title, icon only, list) and whether apps are grouped; both are per profile. */
    private fun setupAppDisplay(view: View) {
        val context = requireContext()
        val layouts = listOf(
            view.findViewById<TextView>(R.id.opt_layout_tiles) to AppSettings.LAYOUT_TILES,
            view.findViewById<TextView>(R.id.opt_layout_icons) to AppSettings.LAYOUT_ICONS,
            view.findViewById<TextView>(R.id.opt_layout_list) to AppSettings.LAYOUT_LIST
        )
        val groups = listOf(
            view.findViewById<TextView>(R.id.opt_group_on) to true,
            view.findViewById<TextView>(R.id.opt_group_off) to false
        )
        val labels = listOf(
            view.findViewById<TextView>(R.id.opt_labels_show) to true,
            view.findViewById<TextView>(R.id.opt_labels_hide) to false
        )

        fun mark(tv: TextView, selected: Boolean) {
            tv.setBackgroundResource(
                if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile
            )
            tv.setTextColor(
                resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null)
            )
        }

        fun highlight() {
            val layout = AppSettings.getAppLayout(context)
            val grouped = AppSettings.isGrouped(context)
            layouts.forEach { (tv, value) -> mark(tv, layout == value) }
            groups.forEach { (tv, value) -> mark(tv, grouped == value) }
            val showLabels = AppSettings.showGroupLabels(context)
            labels.forEach { (tv, value) ->
                mark(tv, showLabels == value)
                tv.alpha = if (grouped) 1f else 0.4f  // titles only apply to grouped lists
            }
        }

        layouts.forEach { (tv, value) ->
            tv.setOnClickListener { AppSettings.setAppLayout(context, value); highlight() }
        }
        groups.forEach { (tv, value) ->
            tv.setOnClickListener { AppSettings.setGrouped(context, value); highlight() }
        }
        labels.forEach { (tv, value) ->
            tv.setOnClickListener { AppSettings.setShowGroupLabels(context, value); highlight() }
        }
        highlight()
    }

    /** What one set of shader settings (style, color, cycling) shows and changes: the background's, or the screen saver's. */
    private class ShaderPickers(
        val groupId: Int,
        /** The button that opens the chooser, and the line under it that says what is chosen. */
        val chooseId: Int,
        val summaryId: Int,
        /** The chooser's title. */
        val title: String,
        val visible: () -> Boolean,
        val color: () -> String,
        val setColor: (String) -> Unit,
        val style: () -> String,
        val setStyle: (String) -> Unit,
        val cycle: () -> Boolean,
        val setCycle: (Boolean) -> Unit,
        /** Runs after the person changes something, for whatever else needs to follow it. */
        val changed: () -> Unit
    )

    /** The shader background's pickers, which follow the active profile. */
    private fun setupShaderColors(view: View) {
        val context = requireContext()
        refreshShaderColors = bindShaderPickers(
            view,
            ShaderPickers(
                R.id.shader_color_group, R.id.shader_choose, R.id.shader_summary, str(R.string.background_shader),
                visible = { BackgroundSettings.getMode(context) == "shader" },
                color = { BackgroundSettings.getShaderColor(context) },
                setColor = { BackgroundSettings.setShaderColor(context, it) },
                style = { BackgroundSettings.getShaderStyle(context) },
                setStyle = { BackgroundSettings.setShaderStyle(context, it) },
                cycle = { BackgroundSettings.getShaderCycle(context) },
                setCycle = { BackgroundSettings.setShaderCycle(context, it) },
                changed = { refreshShaderColors?.invoke(); onBackgroundChanged?.invoke() }
            )
        )
    }

    /**
     * The shader settings as a button that opens the chooser and a line saying what is chosen, for whichever settings
     * [pickers] reads and writes. Returns what refreshes them.
     */
    private fun bindShaderPickers(view: View, pickers: ShaderPickers): () -> Unit {
        val context = requireContext()
        val group = view.findViewById<View>(pickers.groupId)
        val choose = view.findViewById<View>(pickers.chooseId)
        val summary = view.findViewById<TextView>(pickers.summaryId)

        fun refresh() {
            group.visibility = if (pickers.visible()) View.VISIBLE else View.GONE
            val style = ShaderStyles.find(pickers.style()).label
            val color = ShaderPalettes.find(pickers.color()).label
            summary.text = "$style · $color" + if (pickers.cycle()) str(R.string.colors_cycling) else ""
        }
        choose.setOnClickListener {
            ShaderPickerDialog.show(
                context, pickers.title, ShaderPickerDialog.Choice(pickers.style(), pickers.color(), pickers.cycle())
            ) { picked ->
                pickers.setStyle(picked.style)
                pickers.setColor(picked.color)
                pickers.setCycle(picked.cycle)
                refresh()
                pickers.changed()
            }
        }
        refresh()
        return ::refresh
    }

    /** How loud the home screen's video is; shown only for a video background, since a shader has no sound. */
    private fun setupSound(view: View) {
        val context = requireContext()
        val group = view.findViewById<View>(R.id.sound_group)
        val row = view.findViewById<android.widget.LinearLayout>(R.id.sound_row)
        val px = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val chips = com.portal.tv.settings.VideoSound.levels.map { (label, level) ->
            val chip = TextView(context).apply {
                text = label
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                gravity = android.view.Gravity.CENTER
                setPadding(px(24), 0, px(24), 0)
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, px(48)
                ).apply { marginEnd = px(8) }
            }
            row.addView(chip)
            level to chip
        }
        fun refresh() {
            group.visibility = if (BackgroundSettings.getMode(context) in listOf("video", MyMedia.MODE)) View.VISIBLE else View.GONE
            val current = BackgroundSettings.getSound(context)
            chips.forEach { (level, chip) ->
                val on = level == current
                chip.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                chip.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
            }
        }
        chips.forEach { (level, chip) ->
            chip.setOnClickListener {
                BackgroundSettings.setSound(context, level)
                refresh()
                onBackgroundChanged?.invoke()
            }
        }
        val previous = refreshShaderColors
        refreshShaderColors = { previous?.invoke(); refresh() }
        refresh()
    }

    /**
     * How bright the picture is behind the home screen, for the video and an extension's background: the higher, the less
     * it is dimmed (and the harder the text on top is to read). The shader is left out: it is already dark.
     */
    private fun setupBrightness(view: View) {
        val context = requireContext()
        val group = view.findViewById<View>(R.id.brightness_group)
        val row = view.findViewById<android.widget.LinearLayout>(R.id.brightness_row)
        val px = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val chips = listOf(0.25f to "25%", 0.5f to "50%", 0.75f to "75%", 1f to "100%").map { (value, label) ->
            val chip = TextView(context).apply {
                text = label
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                gravity = android.view.Gravity.CENTER
                setPadding(px(24), 0, px(24), 0)
                isFocusable = true
                contentDescription = str(R.string.brightness, label)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, px(48)
                ).apply { marginEnd = px(8) }
            }
            row.addView(chip)
            value to chip
        }
        fun refresh() {
            val mode = BackgroundSettings.getMode(context)
            group.visibility = if (mode in listOf("video", MyMedia.MODE, com.portal.tv.extensions.BackgroundChoice.MODE)) View.VISIBLE else View.GONE
            val brightness = BackgroundSettings.getBrightness(context)
            // The one nearest the saved value is lit (older saves may sit between steps).
            val nearest = chips.minByOrNull { kotlin.math.abs(it.first - brightness) }?.first
            chips.forEach { (value, chip) ->
                val on = value == nearest
                chip.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                chip.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
            }
        }
        chips.forEach { (value, chip) ->
            chip.setOnClickListener {
                BackgroundSettings.setBrightness(context, value)
                refresh()
                onBackgroundChanged?.invoke()
            }
        }
        val previous = refreshShaderColors
        refreshShaderColors = { previous?.invoke(); refresh() }
        refresh()
    }

    /** How fast the video plays and the shader moves; shown for those two backgrounds. */
    private fun setupSpeed(view: View) {
        val context = requireContext()
        val group = view.findViewById<View>(R.id.speed_group)
        val row = view.findViewById<android.widget.LinearLayout>(R.id.speed_row)
        val px = { v: Int -> (v * resources.displayMetrics.density).toInt() }
        val chips = listOf(0.5f to "0.5×", 0.75f to "0.75×", 1f to str(R.string.normal), 1.5f to "1.5×", 2f to "2×").map { (value, label) ->
            val chip = TextView(context).apply {
                text = label
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                gravity = android.view.Gravity.CENTER
                setPadding(px(24), 0, px(24), 0)
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, px(48)
                ).apply { marginEnd = px(8) }
            }
            row.addView(chip)
            value to chip
        }
        fun refresh() {
            val mode = BackgroundSettings.getMode(context)
            group.visibility = if (mode == "video" || mode == "shader") View.VISIBLE else View.GONE
            val speed = BackgroundSettings.getSpeed(context)
            chips.forEach { (value, chip) ->
                val on = value == speed
                chip.setBackgroundResource(if (on) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                chip.setTextColor(resources.getColor(if (on) R.color.text_primary else R.color.text_secondary, null))
            }
        }
        chips.forEach { (value, chip) ->
            chip.setOnClickListener {
                BackgroundSettings.setSpeed(context, value)
                refresh()
                onBackgroundChanged?.invoke()
            }
        }
        val previous = refreshShaderColors
        refreshShaderColors = { previous?.invoke(); refresh() }
        refresh()
    }

    /**
     * Birthdays for the whole household. Each one is a row; select it to remove it.
     * On the day, the home screen plays the birthday video.
     */
    private fun setupBirthdays(view: View) {
        val context = requireContext()
        val list = view.findViewById<android.widget.LinearLayout>(R.id.birthday_list)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        fun refresh() {
            list.removeAllViews()
            val birthdays = BirthdayStore.all(context)
            if (birthdays.isEmpty()) {
                list.addView(TextView(context).apply {
                    text = str(R.string.no_birthdays_yet)
                    textSize = 16f
                    setTextColor(resources.getColor(R.color.text_secondary, null))
                    setPadding(0, 0, 0, px(12))
                })
            }
            birthdays.forEach { b ->
                list.addView(TextView(context).apply {
                    text = "${b.name}  ·  ${b.dateLabel}"
                    textSize = 18f
                    typeface = resources.getFont(R.font.inter)
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(px(24), 0, px(24), 0)
                    minHeight = px(48)
                    setBackgroundResource(R.drawable.bg_settings_tile)
                    isFocusable = true
                    contentDescription = str(R.string.select_remove, b.name, b.dateLabel)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = px(8) }
                    setOnClickListener {
                        PortalDialog.Builder(context)
                            .setTitle(str(R.string.remove_birthday, b.name))
                            .setDestructive()
                            .setMessage(b.dateLabel)
                            .setPositiveButton(str(R.string.remove)) { _, _ ->
                                BirthdayStore.remove(context, b.id)
                                refresh()
                            }
                            .setNegativeButton(str(R.string.cancel), null)
                            .show()
                    }
                })
            }
        }

        view.findViewById<TextView>(R.id.opt_add_birthday).setOnClickListener {
            val name = android.widget.EditText(context).apply {
                hint = str(R.string.name)
                setSingleLine(true)
                setPadding(px(16), px(16), px(16), px(16))
            }
            val monthNames = java.time.Month.values().map {
                com.portal.tv.text.Dates.month(it.value)
            }
            var month = java.time.LocalDate.now().monthValue
            var day = java.time.LocalDate.now().dayOfMonth

            // Month and day are plain buttons that open a list, which works with a remote's
            // up/down/OK, unlike wheel pickers.
            fun chip() = TextView(context).apply {
                textSize = 18f
                typeface = resources.getFont(R.font.inter)
                setTextColor(resources.getColor(R.color.text_primary, null))
                gravity = android.view.Gravity.CENTER
                setPadding(px(24), 0, px(24), 0)
                minHeight = px(48)
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(12) }
            }
            val monthChip = chip()
            val dayChip = chip()
            fun showDate() {
                monthChip.text = monthNames[month - 1]
                dayChip.text = day.toString()
            }
            monthChip.setOnClickListener {
                PortalDialog.Builder(context)
                    .setTitle(str(R.string.month))
                    .setSingleChoiceItems(monthNames.toTypedArray(), month - 1) { d, which ->
                        month = which + 1
                        day = minOf(day, BirthdayStore.maxDay(month))
                        showDate()
                        d.dismiss()
                    }
                    .show()
            }
            dayChip.setOnClickListener {
                val days = (1..BirthdayStore.maxDay(month)).map { it.toString() }.toTypedArray()
                PortalDialog.Builder(context)
                    .setTitle(str(R.string.day))
                    .setSingleChoiceItems(days, day - 1) { d, which ->
                        day = which + 1
                        showDate()
                        d.dismiss()
                    }
                    .show()
            }
            showDate()

            val dateRow = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                setPadding(0, px(16), 0, px(8))
                addView(monthChip)
                addView(dayChip)
            }
            val box = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(px(24), px(8), px(24), 0)
                addView(name)
                addView(dateRow)
            }
            PortalDialog.Builder(context)
                .setTitle(str(R.string.add_birthday))
                .setView(box)
                .setPositiveButton(str(R.string.add)) { _, _ ->
                    val who = name.text.toString().trim()
                    if (who.isEmpty()) {
                        Toast.makeText(context, str(R.string.name_cant_empty), Toast.LENGTH_SHORT).show()
                    } else {
                        BirthdayStore.add(context, who, month, day)
                        refresh()
                    }
                }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
        refresh()
    }

    /** The Extensions page: what is installed, and what an adult has allowed. A kid's Settings never shows it. */
    private fun setupExtensions(view: View) {
        if (com.portal.tv.repo.ProfileManager.isActiveKids(requireContext())) return
        val page = ExtensionsPage(requireContext(), viewLifecycleOwner.lifecycleScope, { startActivity(it) }, { found, allowed, updates ->
            extensionsSummary = com.portal.tv.extensions.ExtensionLabels.summary(found, allowed, updates)
            refreshCategories?.invoke()
            refreshBackgroundChoices?.invoke()
            refreshWeatherSources?.invoke()
            refreshSaverLooks?.invoke()
        }) {
            // Back from the catalog lands on this page again.
            returnToCategory = R.id.cat_extensions
            parentFragmentManager.beginTransaction()
                .replace(R.id.container, ExtensionCatalogFragment())
                .addToBackStack("extension_catalog")
                .commit()
        }
        page.bind(view.findViewById(R.id.extensions_list))
        extensionsPage = page
        // After installing from the catalog, "Review" comes back here and opens that extension's page.
        parentFragmentManager.setFragmentResultListener(ExtensionCatalogFragment.REVIEW_KEY, viewLifecycleOwner) { _, result ->
            result.getString(ExtensionCatalogFragment.REVIEW_PACKAGE)?.let { page.review(it) }
        }
        refreshExtensions = page::refresh
        page.refresh()
    }

    /**
     * Reminders for the active profile: a row for each (select it to change or delete it), Add, what to do with a
     * reminder that came due while the TV was off, and the permission to show them over other apps.
     */
    private fun setupReminders(view: View) {
        val context = requireContext()
        val list = view.findViewById<android.widget.LinearLayout>(R.id.reminders_list)
        val add = view.findViewById<TextView>(R.id.opt_add_reminder)
        val label = view.findViewById<TextView>(R.id.reminders_label)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val profile = com.portal.tv.repo.ProfileManager.getActive(context)
        if (profile == null || profile.isKids) {
            // A kid's settings never show this page; with no profile there is nobody to set one for.
            add.visibility = View.GONE
            return
        }
        label.text = str(R.string.reminders_3, profile.name)

        fun refresh() {
            list.removeAllViews()
            val reminders = com.portal.tv.reminders.ReminderStore.forProfile(context, profile.id)
            if (reminders.isEmpty()) {
                list.addView(TextView(context).apply {
                    text = str(R.string.no_reminders_yet)
                    textSize = 16f
                    setTextColor(resources.getColor(R.color.text_secondary, null))
                    setPadding(0, 0, 0, px(12))
                })
            }
            val now = System.currentTimeMillis()
            // One lookup for each extension, not one for each of its reminders.
            val sourceNames = HashMap<String, String>()
            reminders.forEach { r ->
                val whenText = com.portal.tv.reminders.ReminderLogic.whenLabel(r.atMillis, now) +
                    (if (r.repeat == com.portal.tv.reminders.Reminder.Repeat.NONE) "" else "  ·  " + r.repeat.label.lowercase()) +
                    (r.source?.let { src -> str(R.string.via) + sourceNames.getOrPut(src) { com.portal.tv.extensions.ExtensionRegistry.find(context, src)?.name ?: src } } ?: "")
                list.addView(TextView(context).apply {
                    text = "${r.title}  ·  $whenText"
                    textSize = 18f
                    typeface = resources.getFont(R.font.inter)
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(px(24), 0, px(24), 0)
                    minHeight = px(48)
                    setBackgroundResource(R.drawable.bg_settings_tile)
                    isFocusable = true
                    contentDescription = str(R.string.select_change_or_delete, r.title, whenText)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = px(8) }
                    setOnClickListener {
                        ReminderDialogs.edit(context, profile, r) { refresh(); refreshCategories?.invoke() }
                    }
                })
            }
        }
        add.setOnClickListener {
            ReminderDialogs.edit(context, profile, null) { refresh(); refreshCategories?.invoke() }
        }

        val missed = view.findViewById<TextView>(R.id.opt_reminder_missed)
        val missedHint = view.findViewById<TextView>(R.id.reminder_missed_hint)
        fun showMissed() {
            val policy = com.portal.tv.reminders.ReminderStore.missedPolicy(context)
            missed.text = policy.label
            missedHint.text = policy.hint
        }
        missed.setOnClickListener {
            val all = com.portal.tv.reminders.MissedPolicy.values().toList()
            PortalDialog.Builder(context)
                .setTitle(str(R.string.reminder_came_due_while_tv_off))
                .setSingleChoiceItems(
                    all.map { it.label }.toTypedArray(),
                    all.indexOf(com.portal.tv.reminders.ReminderStore.missedPolicy(context))
                ) { d, which ->
                    com.portal.tv.reminders.ReminderStore.setMissedPolicy(context, all[which])
                    showMissed()
                    d.dismiss()
                }
                .show()
        }
        showMissed()

        val overlay = view.findViewById<TextView>(R.id.opt_reminder_overlay)
        val overlayHint = view.findViewById<TextView>(R.id.reminder_overlay_hint)
        val adb = "adb shell appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"
        fun showOverlay() {
            val granted = android.provider.Settings.canDrawOverlays(context)
            overlay.text = if (granted) str(R.string.reminders_over_apps_on) else str(R.string.reminders_over_apps_off_select_allow)
            overlayHint.text = if (granted) str(R.string.card_shows_on_top_whatever_app_open)
            else str(R.string.without_reminder_ordinary_notification)
        }
        overlay.setOnClickListener {
            if (android.provider.Settings.canDrawOverlays(context)) return@setOnClickListener
            val intent = Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:${context.packageName}")
            )
            if (intent.resolveActivity(context.packageManager) != null) startActivity(intent)
            else PortalDialog.Builder(context)
                .setTitle(str(R.string.allow_display_over_other_apps))
                .setMessage(str(R.string.tv_has_no_screen_for_permission_from, adb))
                .setPositiveButton("OK", null)
                .show()
        }
        refreshReminderOverlay = ::showOverlay
        showOverlay()
        refresh()
    }

    /**
     * Preview tiles for the bundled videos (the default and the space clips). Shown while the
     * Video background is selected; choosing one saves it and the home screen plays it.
     */
    /** A choice in a row of video tiles: [key] null is the Automatic one, which gets a card instead of a picture. */
    private class PickTile(val key: String?, val label: String, val thumbAsset: String?)

    /** Adds a tile for each of [tiles] to [row]: a preview picture over its name. */
    private fun addPickerTiles(
        row: android.widget.LinearLayout,
        tiles: List<PickTile>
    ): List<Triple<String?, android.widget.FrameLayout, android.widget.LinearLayout>> {
        val context = requireContext()
        fun px(v: Int) = (v * resources.displayMetrics.density).toInt()
        return tiles.map { t ->
            val ring = android.widget.FrameLayout(context).apply { setPadding(px(3), px(3), px(3), px(3)) }
            val tile = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(px(8), px(8), px(8), px(6))
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) }
                addView(ring)
                addView(TextView(context).apply {
                    text = t.label
                    textSize = 14f
                    setTextColor(resources.getColor(R.color.text_secondary, null))
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, px(4), 0, 0)
                })
            }
            if (t.thumbAsset == null) {
                ring.addView(TextView(context).apply {
                    text = str(R.string.switches_between_them)
                    textSize = 16f
                    setTextColor(resources.getColor(R.color.text_primary, null))
                    gravity = android.view.Gravity.CENTER
                    setBackgroundColor(0xFF1A1A2E.toInt())
                }, android.widget.FrameLayout.LayoutParams(px(176), px(99)))
            } else {
                val thumb = android.widget.ImageView(context).apply {
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(0xFF1A1A2E.toInt())
                }
                ring.addView(thumb, android.widget.FrameLayout.LayoutParams(px(176), px(99)))
                viewLifecycleOwner.lifecycleScope.launch {
                    VideoThumbnails.load(context, t.thumbAsset)?.let { thumb.setImageBitmap(it) }
                }
            }
            row.addView(tile)
            Triple(t.key, ring, tile)
        }
    }

    /** "Next: Thanksgiving, Nov 26", or why there is none, for under the Holidays button. */
    private fun holidaysSummaryText(context: android.content.Context): String {
        if (!BackgroundSettings.getHolidayVideos(context)) return str(R.string.off)
        val today = java.time.LocalDate.now()
        val soon = HolidayStore.load(context).minByOrNull { Holidays.nextDate(it.rule, today) } ?: return str(R.string.no_holidays_yet)
        return str(R.string.next_2, soon.name, Holidays.shortDate(Holidays.nextDate(soon.rule, today)))
    }

    private fun setupVideoChoices(view: View) {
        val context = requireContext()
        val group = view.findViewById<View>(R.id.video_choice_group)
        val row = view.findViewById<android.widget.LinearLayout>(R.id.video_choice_row)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        // Downloading videos is for the people running the TV, not the kids.
        val getVideos = view.findViewById<View>(R.id.opt_get_videos)
        val isKid = com.portal.tv.repo.ProfileManager.getActive(context)?.isKids == true
        getVideos.visibility = if (isKid) View.GONE else View.VISIBLE
        getVideos.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.container, VideoBrowserFragment())
                .addToBackStack("videos")
                .commit()
        }

        view.findViewById<View>(R.id.opt_my_media).apply {
            visibility = if (isKid) View.GONE else View.VISIBLE
            setOnClickListener { openMyMedia() }
        }

        // Three tiles: Random (a new video each day), the video in use, and Select, which opens a window to choose
        // from all of them (there may be many once videos have been downloaded).
        class VideoTile(val thumb: android.widget.ImageView, val ring: android.widget.FrameLayout,
                        val tile: android.widget.LinearLayout, val name: TextView)
        fun buildTile(label: String): VideoTile {
            val thumb = android.widget.ImageView(context).apply {
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0xFF1A1A2E.toInt())
                clipToOutline = true
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: android.graphics.Outline) {
                        outline.setRoundRect(0, 0, v.width, v.height, px(10).toFloat())
                    }
                }
            }
            // The ring around the thumbnail marks the current choice.
            val ring = android.widget.FrameLayout(context).apply {
                setPadding(px(3), px(3), px(3), px(3))
                addView(thumb, android.widget.FrameLayout.LayoutParams(px(150), px(84)))
            }
            val name = TextView(context).apply {
                text = label
                textSize = 14f
                setTextColor(resources.getColor(R.color.text_secondary, null))
                gravity = android.view.Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, px(4), 0, 0)
            }
            val tile = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(px(8), px(8), px(8), px(6))
                setBackgroundResource(R.drawable.bg_settings_tile)
                isFocusable = true
                contentDescription = label
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = px(8) }
                addView(ring)
                addView(name, android.widget.LinearLayout.LayoutParams(px(156), android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            row.addView(tile)
            return VideoTile(thumb, ring, tile, name)
        }
        fun card(tile: VideoTile, words: String) {
            // No preview frame: a plain card that says what it does.
            tile.ring.addView(TextView(context).apply {
                text = words
                textSize = 16f
                setTextColor(resources.getColor(R.color.text_primary, null))
                gravity = android.view.Gravity.CENTER
            }, android.widget.FrameLayout.LayoutParams(px(150), px(84)))
        }

        val random = buildTile(str(R.string.random)).also { card(it, str(R.string.new_video_each_day)) }
        val inUse = buildTile("")
        val sound = soundBadge(context)
        inUse.ring.addView(sound, android.widget.FrameLayout.LayoutParams(px(22), px(22), android.view.Gravity.TOP or android.view.Gravity.START)
            .apply { setMargins(px(9), px(9), 0, 0) })
        val select = buildTile(str(R.string.select)).also { card(it, str(R.string.browse_all_videos)) }
        var inUseAsset = ""

        /** Shows the video in use (today's, when the choice is Random) on the middle tile. */
        fun showInUse() {
            val asset = BackgroundRepository.selectedVideo(context)
            inUseAsset = asset
            val label = BackgroundRepository.availableVideos(context).firstOrNull { it.asset == asset }?.label
                ?: BackgroundRepository.nameFor(asset)
            val today = BackgroundRepository.isRandom(context)
            inUse.name.text = if (today) str(R.string.today_2, label) else label
            inUse.tile.contentDescription = if (today) str(R.string.todays_video, label) else label
            inUse.thumb.setImageDrawable(null)
            sound.visibility = View.GONE
            viewLifecycleOwner.lifecycleScope.launch {
                VideoThumbnails.load(context, asset)?.let { if (inUseAsset == asset) inUse.thumb.setImageBitmap(it) }
                if (VideoThumbnails.hasAudio(context, asset) && inUseAsset == asset) sound.visibility = View.VISIBLE
            }
        }

        fun refresh() {
            // The saved choice, which may be Random rather than the video it picked today.
            val randomOn = BackgroundRepository.isRandom(context)
            group.visibility = View.VISIBLE
            for ((tile, on) in listOf(random to randomOn, inUse to !randomOn, select to false)) {
                tile.ring.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = px(13).toFloat()
                    setStroke(px(if (on) 3 else 0), android.graphics.Color.WHITE)
                }
            }
        }

        random.tile.setOnClickListener {
            BackgroundSettings.setVideo(context, BackgroundRepository.RANDOM)
            refresh()
            onBackgroundChanged?.invoke()
        }
        inUse.tile.setOnClickListener {
            BackgroundSettings.setVideo(context, inUseAsset)
            showInUse()
            refresh()
            onBackgroundChanged?.invoke()
        }
        select.tile.setOnClickListener {
            VideoPickerDialog.show(
                context, viewLifecycleOwner, BackgroundRepository.availableVideos(context), inUseAsset
            ) { picked ->
                BackgroundSettings.setVideo(context, picked.asset)
                showInUse()
                refresh()
                onBackgroundChanged?.invoke()
            }
        }
        showInUse()
        // Holidays have a page of their own; this is the way in, with the next one for a glance.
        val holidaysButton = view.findViewById<View>(R.id.opt_holidays)
        val holidaysSummary = view.findViewById<TextView>(R.id.holidays_summary)
        val kidHere = com.portal.tv.repo.ProfileManager.isActiveKids(context)
        holidaysButton.visibility = if (kidHere) View.GONE else View.VISIBLE
        holidaysSummary.visibility = if (kidHere) View.GONE else View.VISIBLE
        holidaysSummary.text = holidaysSummaryText(context)
        holidaysButton.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.container, HolidaysFragment())
                .addToBackStack("holidays")
                .commit()
        }

        // Which birthday video, when there is more than one.
        val birthdayGroup = view.findViewById<View>(R.id.birthday_video_group)
        val birthdayRow = view.findViewById<android.widget.LinearLayout>(R.id.birthday_video_row)
        val birthdayVideos = BackgroundRepository.birthdayVideos(context)
        val birthdayTiles = addPickerTiles(
            birthdayRow,
            listOf(PickTile(null, str(R.string.automatic), null)) + birthdayVideos.map { PickTile(it.asset, it.label, it.asset) }
        )
        fun styleBirthdayVideos() {
            birthdayGroup.visibility = if (birthdayVideos.size > 1 && !com.portal.tv.repo.ProfileManager.isActiveKids(context))
                View.VISIBLE else View.GONE
            val chosen = BackgroundSettings.getBirthdayVideo(context).takeIf { c -> birthdayVideos.any { it.asset == c } }
            birthdayTiles.forEach { (file, ring, _) ->
                val on = file == chosen
                ring.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = px(13).toFloat()
                    setStroke(px(if (on) 3 else 0), android.graphics.Color.WHITE)
                }
            }
        }
        birthdayTiles.forEach { (file, _, tile) ->
            tile.setOnClickListener {
                BackgroundSettings.setBirthdayVideo(context, file ?: "")
                styleBirthdayVideos()
                onBackgroundChanged?.invoke()
            }
        }
        styleBirthdayVideos()

        val weatherOn = view.findViewById<TextView>(R.id.opt_weatherbg_on)
        val weatherOff = view.findViewById<TextView>(R.id.opt_weatherbg_off)
        fun styleWeather() {
            val on = BackgroundSettings.getWeatherBackground(context)
            for ((tile, selected) in listOf(weatherOn to on, weatherOff to !on)) {
                tile.setBackgroundResource(if (selected) R.drawable.bg_app_tile_selected else R.drawable.bg_settings_tile)
                tile.setTextColor(resources.getColor(if (selected) R.color.text_primary else R.color.text_secondary, null))
            }
        }
        weatherOn.setOnClickListener { BackgroundSettings.setWeatherBackground(context, true); styleWeather() }
        weatherOff.setOnClickListener { BackgroundSettings.setWeatherBackground(context, false); styleWeather() }
        styleWeather()

        // Piggyback on the shader picker's refresh so both follow the background mode.
        val previous = refreshShaderColors
        refreshShaderColors = { previous?.invoke(); refresh() }
        refresh()
    }
}
