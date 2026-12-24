package com.portal.tv.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.portal.tv.R
import com.portal.tv.text.Dates
import com.portal.tv.data.AppInfo
import com.portal.tv.data.Profile
import com.portal.tv.repo.AppRepository
import com.portal.tv.repo.ProfileManager
import com.portal.tv.text.str
import com.portal.tv.text.strCount
import com.portal.tv.ui.HomeFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Search, shown as a glass panel over the dimmed home screen. Typing finds installed apps; pressing
 * Enter opens the best match, or, when nothing matches and the profile may use the AI, asks the AI
 * instead. The conversation is saved per profile until it is cleared.
 */
class SearchDialogFragment : DialogFragment() {

    private lateinit var profile: Profile
    private lateinit var level: SearchLevel
    private var apps: List<AppInfo> = emptyList()
    private var matches: List<AppInfo> = emptyList()
    private val history = mutableListOf<ChatMessage>()

    /** Summary of messages that were compacted away to keep the chat inside the model's context. */
    private var summary = ""
    private var streamJob: Job? = null

    /** An app the model asked to open; it opens once the model has finished its reply. */
    private var pendingLaunch: AppInfo? = null
    private var recognizer: SpeechRecognizer? = null

    // Spoken replies: set when the question was spoken, and consumed by the next question asked.
    private var askedByVoice = false
    private var speakReply = false
    private var splitter = SpeechText.SentenceSplitter()

    // The reply being read aloud, and how far into it the voice has got, for highlighting the spoken word.
    private var replyBubble: TextView? = null
    private var wordCursor = 0
    private var highlight: IntRange? = null
    private var replyRaw = ""   // the reply being shown, as the model wrote it (markdown)

    // "Thinking" (or what Portal is doing) beside animated dots, shown while nothing has arrived yet.
    private var dotsTarget: TextView? = null
    private val dotsHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val dotsFrame = object : Runnable {
        override fun run() {
            val target = dotsTarget ?: return
            target.invalidate()
            dotsHandler.postDelayed(this, 33)
        }
    }

    private fun startDots(bubble: TextView, label: String) {
        stopDots()
        dotsTarget = bubble
        bubble.text = label
        val dots = ThinkingDrawable(dp(22), resources.getColor(R.color.accent_soft, null))
        bubble.compoundDrawablePadding = dp(12)
        bubble.setCompoundDrawablesRelativeWithIntrinsicBounds(dots, null, null, null)
        dots.start()
        dotsHandler.post(dotsFrame)
    }

    private fun stopDots() {
        dotsHandler.removeCallbacks(dotsFrame)
        val target = dotsTarget ?: return
        (target.compoundDrawablesRelative[0] as? ThinkingDrawable)?.stop()
        target.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
        dotsTarget = null
    }

    // Streamed text is drawn at most every 90 ms, so a fast stream can't flood the screen thread.
    private val latestText = java.util.concurrent.atomic.AtomicReference("")
    private val updatePending = java.util.concurrent.atomic.AtomicBoolean(false)

    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var chat: LinearLayout
    private lateinit var chatScroll: ScrollView

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening() else showStatus(str(R.string.allow_microphone_use_voice_input))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, R.style.Theme_Portal_Search)
    }

    /** This panel is a window of its own, so the activity never sees the keys and touches in it; say they happened. */
    override fun onCreateDialog(savedInstanceState: Bundle?): android.app.Dialog =
        object : androidx.activity.ComponentDialog(requireContext(), theme) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                (activity as? com.portal.tv.PortalActivity)?.noteActivity()
                return super.dispatchKeyEvent(event)
            }

            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                (activity as? com.portal.tv.PortalActivity)?.noteActivity()
                return super.dispatchTouchEvent(ev)
            }
        }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.dialog_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val context = requireContext()
        val active = ProfileManager.getActive(context)
        if (active == null || !SearchSettings.level(context, active).findsApps) {
            dismissAllowingStateLoss()
            return
        }
        profile = active
        level = SearchSettings.level(context, active)

        input = view.findViewById(R.id.search_input)
        val stopTalking = view.findViewById<View>(R.id.search_stop_speaking)
        stopTalking.setOnClickListener { Speaker.stop() }
        Speaker.onSpeakingChanged = { speaking ->
            if (isAdded) {
                stopTalking.visibility = if (speaking) View.VISIBLE else View.GONE
                if (!speaking) clearHighlight()
            }
        }
        Speaker.onWord = { word ->
            if (isAdded) {
                (activity as? com.portal.tv.PortalActivity)?.noteActivity()   // being read to is using the TV too
                highlightWord(word)
            }
        }
        // Wake the voice now if replies may be spoken, so the first sentence isn't held up by its start-up.
        if (SearchSettings.spoken(context, active.id) != SearchSettings.SpokenReplies.OFF && Speaker.isAvailable(context)) {
            Speaker.voiceName = SearchSettings.voice(context, active.id)
            Speaker.warmUp(context)
        }
        stopTalking.visibility = if (Speaker.isSpeaking) View.VISIBLE else View.GONE
        status = view.findViewById(R.id.search_status)
        chat = view.findViewById(R.id.search_chat)
        chatScroll = view.findViewById(R.id.search_chat_scroll)
        val clear = view.findViewById<View>(R.id.search_clear)
        val help = view.findViewById<TextView>(R.id.search_help)
        // While an answer is coming in, keep its last line in view as the chat grows: a new bubble, a note about a tool,
        // or a reply that has just wrapped onto another line. Following the spoken word takes over when replies are read.
        chat.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, oldBottom ->
            if (bottom != oldBottom && streamJob?.isActive == true && highlight == null) {
                chatScroll.post { chatScroll.scrollTo(0, chat.height) }
            }
        }

        // What the profile may use decides what the panel shows.
        view.findViewById<TextView>(R.id.search_title).text = if (level.usesAi) str(R.string.ask_ai_2) else str(R.string.search_apps)
        view.findViewById<View>(R.id.search_sparkle).visibility = if (level.usesAi) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.search_kid_badge).visibility =
            if (level.usesAi && profile.isKids) View.VISIBLE else View.GONE
        chatScroll.visibility = if (level.usesAi) View.VISIBLE else View.GONE
        input.hint = if (level.usesAi) str(R.string.search_apps_or_ask_question) else str(R.string.search_apps)

        if (level.usesAi) {
            ChatHistory.load(context, profile.id).let { saved ->
                summary = saved.summary
                history.addAll(saved.messages)
            }
            renderHistory()
            clear.setOnClickListener { clearChat() }
            updateClearButton()
            help.visibility = View.VISIBLE
            help.setOnClickListener { showHelp() }
        }

        viewLifecycleOwner.lifecycleScope.launch { loadApps() }

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                (activity as? com.portal.tv.PortalActivity)?.noteActivity()
            }
            override fun afterTextChanged(s: Editable?) = refreshMatches()
        })
        input.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                submit()
                true
            } else false
        }
        view.findViewById<TextView>(R.id.search_ask).setOnClickListener { ask(input.text.toString()) }
        setupMic(view)

        input.post {
            input.requestFocus()
            context.getSystemService(InputMethodManager::class.java).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    override fun onDestroyView() {
        stopDots()
        Speaker.onSpeakingChanged = null
        Speaker.onWord = null
        recognizer?.destroy()
        recognizer = null
        super.onDestroyView()
    }

    // ---------- Apps ----------

    /** Every app this profile may find: a kid sees only the apps a parent allowed; hidden apps are still found. */
    private suspend fun loadApps() {
        val all = AppRepository(requireContext()).getLaunchableApps()
        apps = if (profile.isKids) all.filter { it.packageName in profile.allowedApps } else all
        refreshMatches()
    }

    private fun refreshMatches() {
        val view = view ?: return
        val query = input.text.toString().trim()
        matches = AppSearch.match(apps, query) { it.label }

        val row = view.findViewById<LinearLayout>(R.id.search_apps_row)
        row.removeAllViews()
        matches.take(MAX_APP_RESULTS).forEach { app ->
            val item = layoutInflater.inflate(R.layout.item_search_app, row, false)
            item.findViewById<ImageView>(R.id.search_app_icon).setImageDrawable(app.icon)
            item.findViewById<TextView>(R.id.search_app_label).text = app.label
            item.setOnClickListener { open(app) }
            row.addView(item)
        }
        val any = matches.isNotEmpty()
        view.findViewById<View>(R.id.search_apps_label).visibility = if (any) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.search_apps_scroll).visibility = if (any) View.VISIBLE else View.GONE

        val ask = view.findViewById<TextView>(R.id.search_ask)
        ask.visibility = if (level.usesAi && query.isNotEmpty()) View.VISIBLE else View.GONE
        ask.text = str(R.string.ask_ai, query)
    }

    private fun open(app: AppInfo) {
        dismissAllowingStateLoss()
        (parentFragment as? HomeFragment)?.launchFromSearch(app)
    }

    /** Enter: open the best matching app; if there is none, ask the AI (when allowed). */
    private fun submit() {
        val query = input.text.toString().trim()
        if (query.isEmpty()) return
        val best = matches.firstOrNull()
        when {
            best != null -> { askedByVoice = false; open(best) }
            level.usesAi -> ask(query)
            else -> showStatus(str(R.string.no_apps_match, query))
        }
    }

    // ---------- Chat ----------

    private fun ask(text: String) {
        val question = text.trim()
        if (question.isEmpty() || !level.usesAi) return
        val context = requireContext()
        if (streamJob?.isActive == true) {
            showStatus(str(R.string.still_answering_last_question))
            return
        }
        if (!SearchSettings.isAiConfigured(context)) {
            showStatus(str(R.string.ai_isnt_set_up_yet_add_server_in_settings))
            return
        }

        // Read the answer aloud when the profile wants it: always, or after a spoken question.
        val mode = SearchSettings.spoken(context, profile.id)
        speakReply = Speaker.isAvailable(context) &&
            (mode == SearchSettings.SpokenReplies.ALWAYS || (mode == SearchSettings.SpokenReplies.AFTER_VOICE && askedByVoice))
        askedByVoice = false
        Speaker.stop()
        Speaker.voiceName = SearchSettings.voice(context, profile.id)
        splitter = SpeechText.SentenceSplitter()

        history += ChatMessage("user", question)
        saveChat()
        input.setText("")
        // Put the keyboard away so the answer is readable; select on the box brings it back.
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken, 0)
        renderHistory()
        updateClearButton()

        val bubble = addBubble("assistant", "")
        startDots(bubble, str(R.string.thinking))
        replyBubble = bubble
        replyRaw = ""
        wordCursor = 0
        highlight = null
        val base = SearchSettings.baseUrl(context)
        val model = SearchSettings.model(context)
        val key = SearchSettings.apiKey(context)
        val contextTokens = SearchSettings.contextTokens(context)

        streamJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Before sending, make room if the request is getting close to the context size.
                val size = Compaction.requestTokens(history, summary, profile.isKids)
                if (Compaction.needsCompaction(size, contextTokens)) {
                    compact(bubble, base, model, key, Compaction.KEEP_RECENT, contextTokens)
                }

                pendingLaunch = null
                val answer = send(bubble, base, model, key)
                stopDots()
                showReply(bubble, answer)
                history += ChatMessage("assistant", answer)
                saveChat()
                addReportLink(bubble, question, answer)
                // The model asked to open an app: let the reply be read for a moment, then open it.
                pendingLaunch?.let { app ->
                    kotlinx.coroutines.delay(LAUNCH_DELAY_MS)
                    open(app)
                    return@launch
                }
            } catch (e: LlmClient.LlmException) {
                Speaker.stop()
                stopDots()
                bubble.text = str(R.string.try_again, e.message)
                // The question went unanswered, so don't keep it in the chat; put it back to retry.
                if (history.lastOrNull()?.role == "user") history.removeAt(history.lastIndex)
                saveChat()
                input.setText(question)
                input.setSelection(question.length)
                updateClearButton()
            }
            if (highlight == null) scrollToEnd()
        }
    }

    /**
     * Sends the chat and streams the answer into [bubble]. The model may ask to run tools (open an
     * app, search the web) first; Portal runs them and sends the results back until it answers.
     * If the server says the chat is too long, summarizes harder and tries once more. The reply is
     * shown exactly as sent.
     */
    private suspend fun send(bubble: TextView, base: String, model: String, key: String?): String {
        val context = requireContext()
        var retried = false
        while (true) {
            val (openApp, web, reminders) = toolsNow()
            val listApps = openApp && SearchSettings.shareAppNames(context)
            val tools = Tools.definitions(openApp, web, reminders, listApps)
            val messages = ChatPrompt.build(
                history, profile.isKids, summary.ifEmpty { null }, Tools.note(openApp, web, reminders, listApps),
                language = Dates.answerLanguage()
            ).toMutableList()
            try {
                return runChat(bubble, base, model, key, messages, tools, web)
            } catch (e: LlmClient.ToolsNotSupportedException) {
                // This server can't do tools: remember that, say so once, and chat without them.
                SearchSettings.markToolsUnsupported(context)
                addNote(str(R.string.server_cant_use_tools_opening_apps_and), bubble)
            } catch (e: LlmClient.ContextTooLongException) {
                if (retried) throw e
                retried = true
                // The estimate was too hopeful: keep only the very latest messages this time.
                compact(bubble, base, model, key, Compaction.KEEP_RECENT_TIGHT, SearchSettings.contextTokens(context))
            }
        }
    }

    /** Which tools the model may use now: open apps, web search, reminders. */
    private fun toolsNow(): Triple<Boolean, Boolean, Boolean> {
        val context = requireContext()
        val tools = SearchSettings.toolsSupported(context)
        return Triple(
            apps.isNotEmpty() && tools,
            !profile.isKids && tools && SearchSettings.isWebSearchReady(context),
            // A kid can't set reminders, so the model isn't told it can.
            !profile.isKids && tools
        )
    }

    /** Shows in the chat what the AI can do right now and what is off. Only on screen: not saved, not sent to the model. */
    private fun showHelp() {
        val context = requireContext()
        val (openApp, web, reminders) = toolsNow()
        val provider = SearchSettings.provider(context)
        val text = Tools.help(
            service = if (provider == AiProvider.CUSTOM) str(R.string.your_own_server_2) else provider.label,
            model = SearchSettings.model(context),
            openApp = openApp, webSearch = web, reminders = reminders,
            toolsSupported = SearchSettings.toolsSupported(context),
            isKids = profile.isKids, webSetUp = SearchSettings.isWebSearchReady(context),
            listApps = openApp && SearchSettings.shareAppNames(context),
            appNamesAllowed = SearchSettings.shareAppNames(context)
        )
        // Replace the "Ask anything" placeholder rather than sit under it.
        if (history.isEmpty() && summary.isEmpty()) chat.removeAllViews()
        addBubble("assistant", text)
        scrollToEnd()
    }

    /** One pass through the tool loop: ask, run any tools the model calls, and ask again until it answers in words. */
    private suspend fun runChat(
        bubble: TextView, base: String, model: String, key: String?,
        messages: MutableList<ChatMessage>, tools: org.json.JSONArray?, web: Boolean
    ): String {
        var offered = tools
        repeat(MAX_TOOL_ROUNDS + 1) { round ->
            // After the last round, take away the tools and say so: a model left to notice by itself may stop without a
            // word. (As the person's turn, which every server accepts mid-chat; it isn't kept in the chat.)
            if (round == MAX_TOOL_ROUNDS) {
                offered = null
                messages += ChatMessage("user", FINAL_ROUND_NOTE)
            }
            val partial = StringBuffer()
            val shown = intArrayOf(0)   // how much of the visible reply has gone to the voice
            val reply = withContext(Dispatchers.IO) {
                LlmClient.streamWithTools(base, model, key, messages, offered) { piece ->
                    partial.append(piece)
                    // An answer being written is somebody using the TV, even if nobody is pressing keys.
                    (activity as? com.portal.tv.PortalActivity)?.runOnUiThread { (activity as? com.portal.tv.PortalActivity)?.noteActivity() }
                    // A tool call a model writes as text (<tool_call>...) is run, not shown or spoken.
                    val visible = ToolCallText.visiblePrefix(partial.toString())
                    if (speakReply && visible.length > shown[0]) {
                        // Straight to the voice, from this thread: it must not queue behind the screen updates.
                        val app = bubble.context.applicationContext
                        splitter.feed(visible.substring(shown[0])).forEach { sentence -> Speaker.speak(app, sentence) }
                        shown[0] = visible.length
                    }
                    if (visible.isBlank()) return@streamWithTools
                    latestText.set(visible)
                    if (updatePending.compareAndSet(false, true)) {
                        bubble.postDelayed({
                            updatePending.set(false)
                            stopDots()
                            showReply(bubble, latestText.get())
                            // While the voice is being followed, the view follows the spoken word instead of the end.
                            if (highlight == null) scrollToEnd()
                        }, 90)
                    }
                }
            }
            if (reply.toolCalls.isEmpty()) {
                if (speakReply) {
                    val app = bubble.context.applicationContext
                    splitter.flush()?.let { rest -> Speaker.speak(app, rest) }
                }
                return reply.text.trim()
            }
            splitter = SpeechText.SentenceSplitter()   // words said before a tool call aren't the answer

            messages += ChatMessage("assistant", reply.text, toolCalls = reply.toolCalls)
            for (call in reply.toolCalls) {
                messages += ChatMessage("tool", runTool(call, bubble, web), toolCallId = call.id)
            }
            startDots(bubble, str(R.string.thinking))
        }
        throw LlmClient.LlmException(str(R.string.model_kept_asking_for_tools))
    }

    /** Runs one tool call and returns what to tell the model. Failures are reported to the model, not thrown. */
    private suspend fun runTool(call: ToolCall, bubble: TextView, web: Boolean): String = when (call.name) {
        Tools.OPEN_APP -> openAppTool(call, bubble)
        Tools.LIST_APPS -> listAppsTool(bubble)
        Tools.WEB_SEARCH -> if (web) webSearchTool(call, bubble) else "Web search isn't available."
        Tools.SET_REMINDER, Tools.LIST_REMINDERS, Tools.UPDATE_REMINDER, Tools.DELETE_REMINDER -> reminderTool(call, bubble)
        else -> "Unknown tool ${call.name}."
    }

    /**
     * The app names the AI may be told: the profile's apps (a kid's allowed ones only), leaving out any hidden from the
     * home screen. Search and open_app still find a hidden app by name, as typing its name does.
     */
    private fun listedAppNames(): List<String> {
        val hidden = com.portal.tv.settings.AppSettings.hiddenApps(requireContext())
        return apps.filter { it.packageName !in hidden }.map { it.label }
    }

    /** Answers [Tools.LIST_APPS], and notes in the chat that the app names were shared. */
    private fun listAppsTool(bubble: TextView): String {
        if (!SearchSettings.shareAppNames(requireContext())) return "Listing apps is turned off."
        val names = listedAppNames()
        addNote(strCount(R.plurals.shared_name_your_app_with_ai, names.size, names.size), bubble)
        return Tools.appList(names)
    }

    private fun openAppTool(call: ToolCall, bubble: TextView): String {
        val name = Tools.argument(call.arguments, "name") ?: return "No app name was given."
        pendingLaunch?.let { return "Already opening ${it.label}." }
        val app = AppSearch.find(apps, name) { it.label }
        if (app == null) {
            // The names go to the AI only when the person allows it (Settings, Search).
            return if (SearchSettings.shareAppNames(requireContext())) {
                "There is no app called \"$name\". " + Tools.appList(listedAppNames())
            } else {
                "There is no app called \"$name\" on this TV."
            }
        }
        stopDots()
        bubble.text = str(R.string.opening, app.label)
        pendingLaunch = app
        return "Opening ${app.label} now."
    }

    /**
     * The reminder tools. The model can only see and change the active profile's reminders, and anything that changes
     * something is proposed first: the person sees it and says yes or no before it happens, so a model that misreads a
     * date, or a web page that tries to steer it, can't add, change or delete reminders on its own.
     */
    private suspend fun reminderTool(call: ToolCall, bubble: TextView): String {
        if (profile.isKids) return "Reminders aren't available."
        val context = requireContext()
        val now = System.currentTimeMillis()
        val mine = com.portal.tv.reminders.ReminderStore.forProfile(context, profile.id)
        return when (call.name) {
            Tools.LIST_REMINDERS -> ReminderTool.listText(mine)
            Tools.SET_REMINDER -> {
                val p = when (val r = ReminderTool.parse(call.arguments)) {
                    is ReminderTool.Result.Error -> return r.message
                    is ReminderTool.Result.Ok -> r
                }
                mine.firstOrNull { it.atMillis == p.atMillis && it.title.equals(p.title, ignoreCase = true) }
                    ?.let { return "That reminder already exists (id ${it.id})." }
                val draft = com.portal.tv.reminders.Reminder(0, profile.id, p.title, p.atMillis, p.repeat, p.tone, p.manual, p.snoozeMinutes)
                if (!confirmReminder(bubble, str(R.string.set_reminder), ReminderTool.summary(draft, now) + str(R.string.for_text, profile.name), str(R.string.add_reminder))) {
                    return declined(bubble, str(R.string.reminder_not_set, p.title))
                }
                com.portal.tv.reminders.ReminderStore.add(context, profile.id, p.title, p.atMillis, p.repeat, like = draft)
                addNote(str(R.string.reminder_set, p.title, com.portal.tv.reminders.ReminderLogic.whenLabel(p.atMillis, now)), bubble)
                "Reminder set for ${com.portal.tv.reminders.ReminderLogic.whenLabel(p.atMillis, now)}: \"${p.title}\"." + overlayWarning(context)
            }
            Tools.UPDATE_REMINDER -> {
                val u = when (val r = ReminderTool.parseUpdate(call.arguments)) {
                    is ReminderTool.UpdateResult.Error -> return r.message
                    is ReminderTool.UpdateResult.Ok -> r
                }
                val old = mine.firstOrNull { it.id == u.id } ?: return noSuchReminder(u.id)
                val changed = ReminderTool.apply(old, u.edits)
                if (!confirmReminder(bubble, str(R.string.change_reminder),
                        ReminderTool.summary(old, now) + str(R.string.to) + ReminderTool.summary(changed, now), str(R.string.change))) {
                    return declined(bubble, str(R.string.reminder_not_changed, old.title))
                }
                com.portal.tv.reminders.ReminderStore.update(context, changed)
                addNote(str(R.string.reminder_changed, changed.title, com.portal.tv.reminders.ReminderLogic.whenLabel(changed.atMillis, now)), bubble)
                "Reminder ${old.id} changed." + overlayWarning(context)
            }
            Tools.DELETE_REMINDER -> {
                val id = ReminderTool.parseId(call.arguments) ?: return "No reminder id was given. Use ${Tools.LIST_REMINDERS} to find it."
                val old = mine.firstOrNull { it.id == id } ?: return noSuchReminder(id)
                if (!confirmReminder(bubble, str(R.string.delete_reminder), ReminderTool.summary(old, now), str(R.string.delete), destructive = true)) {
                    return declined(bubble, str(R.string.reminder_not_deleted, old.title))
                }
                com.portal.tv.reminders.ReminderStore.remove(context, old.id)
                addNote(str(R.string.reminder_deleted, old.title), bubble)
                "Reminder ${old.id} (\"${old.title}\") deleted."
            }
            else -> "Unknown tool ${call.name}."
        }
    }

    private fun noSuchReminder(id: Int) = "There is no reminder with id $id. Use ${Tools.LIST_REMINDERS} to see the current ones."

    private fun overlayWarning(context: Context) =
        if (android.provider.Settings.canDrawOverlays(context)) ""
        else " It will be an ordinary notification, because Portal isn't allowed to show over other apps yet (Settings, Reminders)."

    private fun declined(bubble: TextView, note: String): String {
        addNote(note, bubble)
        startDots(bubble, str(R.string.thinking))
        return "The user declined, so nothing was changed."
    }

    /** Shows what the model wants to do and waits for the person to say yes or no. Backing out counts as no. */
    private suspend fun confirmReminder(bubble: TextView, title: String, message: String, yes: String, destructive: Boolean = false): Boolean {
        val context = requireContext()
        stopDots()
        bubble.text = str(R.string.waiting_for_you_confirm)
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            var answered = false
            fun answer(value: Boolean) {
                if (answered) return
                answered = true
                if (cont.isActive) cont.resumeWith(Result.success(value))
            }
            val builder = com.portal.tv.ui.PortalDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(yes) { _, _ -> answer(true) }
                .setNegativeButton(str(R.string.no_thanks)) { _, _ -> answer(false) }
                .setOnCancelListener { answer(false) }
                .setOnDismissListener { answer(false) }
            if (destructive) builder.setDestructive()
            val dialog = builder.show()
            cont.invokeOnCancellation { dialog.dismiss() }
        }
    }

    private suspend fun webSearchTool(call: ToolCall, bubble: TextView): String {
        val query = Tools.argument(call.arguments, "query") ?: return "No search query was given."
        val context = requireContext()
        // The search stays on screen above the answer, so you can see what was looked up and how it went.
        val note = addNote(str(R.string.searching_web_for, query), bubble)
        startDots(bubble, str(R.string.reading_results))
        val provider = SearchSettings.webProvider(context)
        val searxng = SearchSettings.searxngUrl(context)
        val brave = SearchSettings.braveKey(context)
        return try {
            val results = withContext(Dispatchers.IO) { WebSearch.search(provider, query, searxng, brave) }
            note.text = strCount(R.plurals.searched_web_for_result, results.size, query, results.size)
            WebSearch.format(query, results)
        } catch (e: WebSearch.SearchException) {
            note.text = str(R.string.web_search_for_failed, query, e.message)
            "Web search failed: ${e.message}."
        }
    }

    /**
     * Folds the older messages into the summary and keeps only the recent ones. If the model can't
     * produce a summary, the oldest messages are dropped instead so the chat still fits.
     */
    private suspend fun compact(
        bubble: TextView, base: String, model: String, key: String?, keepRecent: Int, contextTokens: Int
    ) {
        val parts = Compaction.split(history, keepRecent)
        if (parts == null) {
            val trimmed = Compaction.trimToFit(history, summary.ifEmpty { null }, profile.isKids, contextTokens)
            history.clear(); history.addAll(trimmed)
            saveChat()
            return
        }
        val (older, recent) = parts
        startDots(bubble, str(R.string.summarizing_earlier_messages))
        val request = Compaction.summaryRequest(summary.ifEmpty { null }, older)
        val newSummary = try {
            withContext(Dispatchers.IO) { LlmClient.stream(base, model, key, request) {} }.trim()
        } catch (e: LlmClient.LlmException) {
            null
        }
        if (newSummary != null && newSummary.isNotEmpty()) summary = newSummary
        // Whether or not the summary worked, the older messages leave the request.
        history.clear(); history.addAll(recent)
        if (newSummary == null) {
            val trimmed = Compaction.trimToFit(history, summary.ifEmpty { null }, profile.isKids, contextTokens)
            history.clear(); history.addAll(trimmed)
        }
        saveChat()
        startDots(bubble, str(R.string.thinking))
        addNote(if (newSummary != null) str(R.string.earlier_messages_were_summarized_make) else str(R.string.older_messages_were_dropped_make_room), bubble)
    }

    private fun saveChat() = ChatHistory.save(requireContext(), profile.id, ChatHistory.Chat(summary, history.toList()))

    private fun clearChat() {
        streamJob?.cancel()
        stopDots()
        Speaker.stop()
        history.clear()
        summary = ""
        ChatHistory.clear(requireContext(), profile.id)
        renderHistory()
        updateClearButton()
        showStatus(str(R.string.chat_cleared))
    }

    private fun updateClearButton() {
        view?.findViewById<View>(R.id.search_clear)?.visibility =
            if (level.usesAi && (history.isNotEmpty() || summary.isNotEmpty())) View.VISIBLE else View.GONE
    }

    private fun renderHistory() {
        chat.removeAllViews()
        if (history.isEmpty() && summary.isEmpty()) {
            chat.addView(TextView(requireContext()).apply {
                text = str(R.string.ask_anything_your_chat_saved_here_until)
                textSize = 17f
                setTextColor(resources.getColor(R.color.text_secondary, null))
                setPadding(0, dp(8), 0, 0)
            })
            return
        }
        if (summary.isNotEmpty()) addNote(str(R.string.earlier_messages_were_summarized_make))
        var question = ""
        history.forEach { message ->
            val bubble = addBubble(message.role, message.content)
            if (message.role == "user") question = message.content
            else if (message.role == "assistant") addReportLink(bubble, question, message.content)
        }
        scrollToEnd()
    }

    private fun addBubble(role: String, text: String): TextView {
        val mine = role == "user"
        val bubble = TextView(requireContext()).apply {
            // The model's replies are markdown; what you typed is shown as typed.
            this.text = if (mine) text else MarkdownText.toSpanned(text)
            textSize = 20f
            setLineSpacing(0f, 1.15f)
            setTextColor(resources.getColor(R.color.text_primary, null))
            setBackgroundResource(if (mine) R.drawable.bg_bubble_user else R.drawable.bg_bubble_ai)
            setPadding(dp(18), dp(12), dp(18), dp(14))
            maxWidth = (resources.displayMetrics.widthPixels * 0.55f).toInt()
        }
        chat.addView(bubble, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = if (mine) Gravity.END else Gravity.START
            topMargin = dp(10)
        })
        return bubble
    }

    /**
     * A small "Report this answer" under an AI answer, for one someone finds offensive or harmful. It asks first, then sends
     * the question and the answer to Portal's developer (see [AiReport]) and dims the answer.
     */
    private fun addReportLink(bubble: TextView, question: String, answer: String) {
        if (answer.isBlank()) return
        val link = TextView(requireContext()).apply {
            text = str(R.string.report_answer_2)
            textSize = 14f
            setTextColor(resources.getColor(R.color.text_secondary, null))
            setPadding(dp(12), dp(4), dp(12), dp(4))
            isFocusable = true
            setOnFocusChangeListener { v, focused ->
                (v as TextView).setTextColor(resources.getColor(if (focused) R.color.text_primary else R.color.text_secondary, null))
                v.setBackgroundResource(if (focused) R.drawable.bg_settings_tile else 0)
            }
        }
        link.setOnClickListener { confirmReport(bubble, link, question, answer) }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.START; topMargin = dp(2) }
        val index = chat.indexOfChild(bubble)
        if (index >= 0) chat.addView(link, index + 1, params) else chat.addView(link, params)
    }

    private fun confirmReport(bubble: TextView, link: TextView, question: String, answer: String) {
        val context = requireContext()
        if (!AiReport.isAvailable()) {
            Toast.makeText(context, str(R.string.reporting_isnt_available_in_version), Toast.LENGTH_LONG).show()
            return
        }
        com.portal.tv.ui.PortalDialog.Builder(context)
            .setTitle(str(R.string.report_answer))
            .setMessage(
                str(R.string.sends_your_question_and_answer_portals)
            )
            .setPositiveButton(str(R.string.report)) { _, _ ->
                val app = context.applicationContext
                val model = SearchSettings.model(app)
                val base = SearchSettings.baseUrl(app)
                viewLifecycleOwner.lifecycleScope.launch {
                    val sent = withContext(Dispatchers.IO) {
                        AiReport.send(question, answer, model, base, com.portal.tv.BuildConfig.VERSION_NAME)
                    }
                    if (sent) {
                        bubble.alpha = 0.45f
                        link.text = str(R.string.reported_thank_you)
                        link.isFocusable = false
                        link.setOnClickListener(null)
                    }
                    Toast.makeText(app, if (sent) str(R.string.thank_you_answer_reported) else str(R.string.couldnt_send_report_try_again_later), Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }

    /** A small centered line in the chat, placed just before [before] when given, else at the end. */
    private fun addNote(text: String, before: View? = null): TextView {
        val note = TextView(requireContext()).apply {
            this.text = text
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(resources.getColor(R.color.text_secondary, null))
        }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(12) }
        val index = before?.let { chat.indexOfChild(it) } ?: -1
        if (index >= 0) chat.addView(note, index, params) else chat.addView(note, params)
        return note
    }

    /** Lights up the word the voice is saying in the reply, and scrolls so that it is on screen. */
    private fun highlightWord(word: String) {
        val bubble = replyBubble ?: return
        val at = SpeechText.locate(bubble.text.toString(), word, wordCursor) ?: return
        wordCursor = at.last + 1
        highlight = at
        applyHighlight(bubble)
        bubble.post { scrollToHighlight(bubble, at) }
    }

    /** Shows [raw] (markdown) as styled text in the reply bubble, with the spoken word lit if one is being followed. */
    private fun showReply(bubble: TextView, raw: String) {
        replyRaw = raw
        applyHighlight(bubble)
    }

    /** Draws the reply as it is now: styled, and with the highlight on top when one is being followed. */
    private fun applyHighlight(bubble: TextView? = replyBubble) {
        bubble ?: return
        // While the bubble still says "Thinking" there is no reply to draw yet (the voice stopping lands here too).
        if (bubble === dotsTarget) return
        val styled = MarkdownText.toSpanned(replyRaw)
        val at = highlight
        if (at != null && at.last < styled.length) {
            styled.setSpan(
                android.text.style.BackgroundColorSpan(0xFF6C63FF.toInt()), at.first, at.last + 1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        bubble.text = styled
    }

    /** Scrolls the chat just enough that the line holding the highlighted word is fully visible, with room around it. */
    private fun scrollToHighlight(bubble: TextView, at: IntRange) {
        val layout = bubble.layout ?: return
        val line = layout.getLineForOffset(at.first.coerceAtMost((layout.text.length - 1).coerceAtLeast(0)))
        // The line's box in the chat's own coordinates, which the scroll position is measured in.
        val box = android.graphics.Rect(0, layout.getLineTop(line) + bubble.paddingTop, bubble.width, layout.getLineBottom(line) + bubble.paddingTop)
        chatScroll.offsetDescendantRectToMyCoords(bubble, box)
        val margin = dp(56)
        val viewTop = chatScroll.scrollY
        val viewBottom = chatScroll.scrollY + chatScroll.height
        val target = when {
            box.top - margin < viewTop -> box.top - margin
            box.bottom + margin > viewBottom -> box.bottom + margin - chatScroll.height
            else -> return
        }
        chatScroll.smoothScrollTo(0, target.coerceAtLeast(0))
    }

    /**
     * Takes the spoken-word highlight off the reply. With none showing there is nothing to redraw, and redrawing would
     * write over whatever the bubble says now: an error, or "Thinking" (the voice stopping calls this).
     */
    private fun clearHighlight() {
        if (highlight == null) return
        highlight = null
        applyHighlight()
    }

    /** Scrolls to the end once the chat has been laid out, so a bubble that has only just been added is counted. */
    private fun scrollToEnd() {
        chat.post { chatScroll.post { chatScroll.smoothScrollTo(0, chat.height) } }
    }

    // ---------- Voice ----------

    /** The mic shows only when this TV has a speech recognizer to listen with. */
    private fun setupMic(view: View) {
        val mic = view.findViewById<View>(R.id.search_mic)
        if (!SpeechRecognizer.isRecognitionAvailable(requireContext())) return
        mic.visibility = View.VISIBLE
        mic.setOnClickListener {
            val context = requireContext()
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startListening()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun startListening() {
        val context = requireContext()
        Speaker.stop()   // so the microphone doesn't hear the TV talking
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (text.isNullOrBlank()) { showStatus(str(R.string.didnt_catch_try_again)); return }
                    hideStatus()
                    input.setText(text)
                    input.setSelection(text.length)
                    askedByVoice = true
                    submit()
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        ?.let { input.setText(it); input.setSelection(it.length) }
                }

                override fun onError(error: Int) {
                    showStatus(
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                            str(R.string.didnt_catch_try_again)
                        else str(R.string.voice_input_isnt_available_right_now)
                    )
                }

                override fun onReadyForSpeech(params: Bundle?) = showStatus(str(R.string.listening))
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(
                android.content.Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    // Wait longer for the person to finish: the defaults cut off after about a second of quiet.
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3_500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3_000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 6_000L)
                }
            )
        }
    }

    // ---------- Helpers ----------

    private fun showStatus(message: String) {
        status.text = message
        status.visibility = View.VISIBLE
    }

    private fun hideStatus() {
        status.visibility = View.GONE
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val MAX_APP_RESULTS = 12
        const val MAX_TOOL_ROUNDS = 4
        const val FINAL_ROUND_NOTE = "(From Portal, not the user: no more tools can be used for this question. Answer now " +
            "with what you have found, and say briefly if something couldn't be found.)"
        const val LAUNCH_DELAY_MS = 1_200L
    }
}
