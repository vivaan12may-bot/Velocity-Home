package app.jarvis

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.concurrent.thread

enum class VoiceState { IDLE, LISTENING, THINKING, SPEAKING }

object Live {
    private val main = Handler(Looper.getMainLooper())
    val lines = CopyOnWriteArraySet<(ChatLine, String) -> Unit>()
    val tasks = CopyOnWriteArraySet<() -> Unit>()
    val appearance = CopyOnWriteArraySet<() -> Unit>()
    val brainStatusLines = CopyOnWriteArraySet<(String) -> Unit>()

    @Volatile var brainStatus: String = "BRAIN: WAITING"
        private set

    @Volatile var voice = VoiceState.IDLE
    @Volatile var answer: ((String) -> Boolean)? = null

    private fun onMain(run: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) run() else main.post(run)
    }

    fun line(l: ChatLine, session: String) = onMain { lines.forEach { it(l, session) } }
    fun tasksChanged() = onMain { tasks.forEach { it() } }
    fun appearanceChanged() = onMain {
        appearance.forEach { it() }
    }

    fun brainStatusChanged(value: String) = onMain {
        brainStatus = value
        brainStatusLines.forEach { it(value) }
    }
}

class Jarvis(context: Context) {
    private val ctx = context.applicationContext
    private val cfg = Config(ctx)
    private val store = Store(ctx)
    private val bridge = Bridge(cfg.bridgeUrl)
    private val main = Handler(Looper.getMainLooper())

    private var alarmsFreeAt = 0L

    fun say(line: ChatLine, session: String? = null) {
        val into = if (session == null) store.addChat(line) else store.addChat(line, session)
        Live.line(line, into)
    }

    private fun needsPersonalContext(message: String): Boolean {
        val text = message.lowercase(Locale.ROOT)
        return listOf(
            "task", "todo", "to-do", "reminder", "alarm", "schedule",
            "plan", "habit", "routine", "journal", "today", "tomorrow",
            "yesterday", "my book", "my idea", "my mood", "what did i",
            "what have i", "money", "spent", "earned"
        ).any { it in text }
    }
    private fun context(): String {
        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMMM yyyy EEEE HH:mm", Locale.ENGLISH))
        val todos = store.todos().joinToString("; ") { (if (it.done) "[x] " else "[ ] ") + it.text }
        val day = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
        val week = (0L..7L).joinToString(", ") { store.todayDate.plusDays(it).let { d -> "${d.format(day)}=$d" } }
        val later = store.agenda().entries.joinToString("; ") { (d, l) -> "$d: ${l.joinToString(", ")}" }
        val routines = store.routines().joinToString("; ") { "${it.text} (days ${it.days.sorted().joinToString(",")})" }
        val days = store.recentMoods().takeLast(7).joinToString(",")
        val date = store.today
        val habits = store.habits().joinToString("; ") { h ->
            val t = h.taper
            val m = h.measure
            val parts = partNames(h).joinToString(", ") { p -> "$p ${dose(h.parts[p]?.get(date) ?: 0.0)}" }
            when {
                t != null -> "${h.name} (taper, unit ${t.unit}): today ${dose(h.log[date] ?: 0.0)}, target at most ${dose(taperLimit(t, store.todayDate))}"
                m != null && m.split -> {
                    val book = store.expenses()
                    val month = monthTotals(book, java.time.YearMonth.from(store.todayDate))
                    "${h.name} (money book, written with the money action; spending categories: ${categoriesOf(book, false).take(15).joinToString(", ")}; income categories: ${categoriesOf(book, true).take(8).joinToString(", ")}): spent today ${dose(h.log[date] ?: 0.0)}, spent this month ${amountText(month.spent)}, earned this month ${amountText(month.earned)}"
                }
                m != null -> "${h.name} (tracker, unit ${m.unit}${if (m.parts.isEmpty()) "" else "; alongside ${m.parts.joinToString(", ")} (${m.partUnit})"}): today ${dose(h.log[date] ?: 0.0)}${if (parts.isEmpty()) "" else " ($parts)"}"
                else -> "${h.name}: this week ${weekCount(h, store.todayDate)}/${h.perWeek}"
            }
        }
        val hourly = store.schedules().entries.joinToString("; ") { (d, l) -> "$d: ${l.joinToString(", ") { "${clockText(it.start)}-${clockText(it.end)} ${it.text}" }}" }
        val pastDays = (7L downTo 1L).joinToString(", ") { store.todayDate.minusDays(it).let { d -> "${d.format(day)}=$d" } }
        val done = store.habits().joinToString("; ") { h ->
            "${h.name}: " + (7L downTo 0L).map { store.todayDate.minusDays(it).toString() }.filter { (h.log[it] ?: 0.0) > 0 }
                .joinToString(", ") { "$it=${dose(h.log.getValue(it))}" }.ifEmpty { "none" }
        }
        val reminders = remindersForContext(store.reminders(), LocalDateTime.now())
        return "Pending reminders (when they fire and text): $reminders. Hourly plan: $hourly. Habits: $habits. Habit log of the last 8 days: $done. Dates of past days: $pastDays. Date and time: $now. Dates of the lists (from today): $week. Later tasks: $later. Weekly routines (1 Monday, 7 Sunday): $routines. Now: ${store.phase(cfg)}. Today's list: $todos. Tomorrow's plan (moves to today's list at wake-up time): ${store.plan().joinToString("; ")}. Recent days (oldest first): ${days.ifEmpty { "no record" }}. Today's verdict (the user's own word): ${store.selfMood?.name ?: "not given"}. Book being read: ${store.book}. Things you may suggest: ${store.ideas.joinToString("; ")}. Recent ideas: ${store.vault.recentIdeas(15).joinToString("; ").ifEmpty { "none yet" }}"
    }

    /**
     * Local Qwen3 handles normal conversation.
     * Recognized commands remain deterministic and are never invented by the model.
     */
    fun ask(
        message: String,
        shown: Boolean,
        onReply: (String, List<Action>) -> Unit = { _, _ -> },
        unreachable: () -> Unit,
        imageBase64: String? = null,
        imageMimeType: String = "image/jpeg"
    ) {
        val understanding = InteractionIntelligence.understand(message)
        val request = understanding.cleanedText
        if (request.isBlank()) return
        val session = store.activeChat().id
        if (shown) say(ChatLine("me", null, message), session)

        thread {
            val result = runCatching {
                if (cfg.bridgeUrl.isNotBlank()) {
                    // Optional PC journal sync must never block the on-device assistant.
                    thread { runCatching { bridge.syncJournal(store) } }
                }

                val memoryRequest = AIMemory.parseRememberCommand(request)
                if (memoryRequest != null) {
                    val saved = runCatching {
                        val memory = AIMemory(ctx)
                        try {
                            memory.remember(
                                content = memoryRequest.content,
                                owner = memoryRequest.owner,
                                kind = "explicit",
                                source = "user_command",
                                importance = 5
                            )
                        } finally {
                            memory.close()
                        }
                    }
                    val destination = if (memoryRequest.owner == AIMemory.SHARED_OWNER) {
                        "shared"
                    } else {
                        memoryRequest.owner.uppercase(Locale.ROOT)
                    }
                    if (saved.isSuccess) {
                        Pair("I'll keep that in " + destination + " memory.", emptyList())
                    } else {
                        Pair("I couldn't save that memory. " + (saved.exceptionOrNull()?.message ?: "Please try again."), emptyList())
                    }
                } else {
                    val selectedProfile = AIProfile.current(ctx)
                    val interpreted = if (imageBase64 == null) {
                        PhoneIntentInterpreter.understand(ctx, selectedProfile.id, request)
                    } else {
                        PhoneIntentInterpreter.Result()
                    }
                    val delegation = interpreted.delegation
                        ?: if (imageBase64 != null && selectedProfile.id == "jarvis") {
                            SpecialistDelegation("vision", "image analysis")
                        } else null
                    val profile = delegation?.let { handoff ->
                        AIProfile.profiles.firstOrNull { it.id == handoff.profileId }
                    } ?: selectedProfile
                    val routingLabel = delegation?.let { "${selectedProfile.name} → ${profile.name} · " }.orEmpty()
                    val edithDraft = if (profile.id == "edith" && imageBase64 == null) {
                        EdithPlanner.parse(request, store.todayDate, LocalDateTime.now(), cfg.times.wakeFrom)
                    } else null
                    val command = if (edithDraft == null) {
                        parseHabit(request, store.habits().map { it.name }, store.todayDate)
                            ?: parseCommand(request, now = LocalDateTime.now())
                            ?: interpreted.action
                    } else null

                    if (edithDraft != null) {
                        Pair(EdithPlanner.apply(store, edithDraft), emptyList())
                    } else if (command != null) {
                    val failure = perform(command)
                    val reply = if (failure == null) confirmation(command) else failure
                    Pair(reply, listOf(command))
                } else {
                    val history = store.chatHistory(session).takeLast(5)
                    val historyText = history.joinToString("\n") { line ->
                        val role = if (line.who == "me" || line.who == "user") "user" else "assistant"
                        "$role: ${line.text}"
                    }

                    val memoryText = runCatching {
                        val memory = AIMemory(ctx)
                        try {
                            memory.search(request, profile.id, 5)
                                .joinToString("\n") { "- " + it.content.take(220) }
                                .take(900)
                        } finally {
                            memory.close()
                        }
                    }.getOrDefault("")
                    val prompt = buildString {
                        append("<|im_start|>system\n")
                        append(
                            "You are ${profile.name}, the VELOCITY specialist handling this request" +
                                if (delegation != null) " on behalf of JARVIS. " else ". "
                        )
                        append(profile.instruction)
                        append(" ")
                        append("Personality: ${InteractionIntelligence.personalityFor(profile.id)} ")
                        append("Conversational cue estimate: ${understanding.mood.name.lowercase(Locale.ROOT)} (confidence ${understanding.confidence}). ")
                        append("Response adaptation: ${understanding.likelyNeeds} ")
                        append("Treat mood as uncertain context, not a fact or diagnosis. Do not announce a mood label unless the user asks. ")
                        append("Never sound robotic, overly formal, repetitive or excessively verbose. ")
                        append("Give direct answers. Keep spoken replies short unless the user asks for detail. ")
                        append("Do not claim to have performed actions you did not perform. ")
                        append("Do not invent access to the computer, internet, files, sensors or apps. ")
                        append("Use the provided context only when relevant. ")
                        append("Relevant long-term memory: ")
                        append(memoryText.ifBlank { "No matching saved memory." })
                        append("\n")
                        append("Do not reveal hidden reasoning. ")
                        append("Do not execute commands or make up actions. ")
                        append("Current context: ${if (needsPersonalContext(request)) context() else "No personal context needed for this question."}\n")
                        append("<|im_end|>\n")

                        if (historyText.isNotBlank()) {
                            append("<|im_start|>user\n")
                            append("Previous conversation:\n$historyText\n")
                            append("<|im_end|>\n")
                        }

                        append("<|im_start|>user\n")
                        append(request.trim())
                        append("<|im_end|>\n")
                        append("<|im_start|>assistant\n")
                    }

                    // Direct phone-to-provider inference needs no hosted gateway.
                    // If credentials, network, provider access or the model are unavailable,
                    // use only this profile's dedicated offline model.
                    val onlineClient = OpenRouterDirectClient(ctx)
                    val onlineReply = if (onlineClient.hasCredential()) {
                        runCatching {
                            onlineClient.specialistChat(profile.id, prompt, imageBase64, imageMimeType)
                        }.getOrNull()?.let { app.jarvis.brain.SpecialistOnlineReplyPolicy.accept(profile.id, it) }
                    } else null

                    val reply = if (onlineReply != null) {
                        // Online inference does not need a resident GGUF; release any previously
                        // loaded offline specialist so online/offline switching does not waste RAM.
                        app.jarvis.brain.LocalBrain.unload()
                        Live.brainStatusChanged(routingLabel + "ONLINE · ${onlineReply.modelId}")
                        onlineReply.text
                    } else {
                        val localReply = if (imageBase64 != null && profile.id == "vision") {
                            app.jarvis.brain.LocalBrain.generateImage(
                                context = ctx,
                                prompt = prompt,
                                profileId = profile.id,
                                imageData = android.util.Base64.decode(imageBase64, android.util.Base64.DEFAULT),
                                maxTokens = 128,
                                temperature = 0.7f,
                                topP = 0.9f
                            )
                        } else {
                            app.jarvis.brain.LocalBrain.generate(
                                context = ctx,
                                prompt = prompt,
                                profileId = profile.id,
                                maxTokens = 128,
                                temperature = 0.7f,
                                topP = 0.9f
                            )
                        }
                        val localModel = app.jarvis.brain.SpecialistModelRegistry.forProfile(profile.id).relativePath
                        Live.brainStatusChanged(
                            if (localReply.startsWith("ERROR:", ignoreCase = true)) {
                                routingLabel + "OFFLINE · ${profile.name} unavailable"
                            } else {
                                routingLabel + "OFFLINE · $localModel"
                            }
                        )
                        localReply
                    }

                    if (reply.startsWith("ERROR:", ignoreCase = true)) {
                        Pair("My ${if (onlineReply == null) "offline" else "online"} brain encountered an error: ${reply.removePrefix("ERROR:").trim()}", emptyList())
                    } else Pair(reply.trim(), emptyList())
                    }
                }
            }.getOrElse { e ->
                Pair("Something went wrong while processing that: ${e.message ?: e.javaClass.simpleName}", emptyList())
            }

            main.post {
                val line = ChatLine("jarvis", "normal", result.first)
                if (result.second.any { it == Action.ReadScreen }) Live.line(line, session) else say(line, session)
                onReply(line.text, result.second)
            }
        }
    }

    /** Offline command fallback retained for callers that still use it. */
    fun offline(spoken: String): Pair<String, Action?> {
        val a = parseHabit(spoken, store.habits().map { it.name }, store.todayDate) ?: parseCommand(spoken, now = LocalDateTime.now())
        val failure = a?.let(::perform)
        if (a == null) store.queueSaid(PendingSaid(LocalDateTime.now().withNano(0).toString(), spoken.trim()))
        val line = when {
            a == null -> ChatLine("jarvis", "normal", "I cannot reach your computer, sir. I have kept what you said and will see to it once the connection is back. To save it as an idea or a note right away, start with \"idea:\" or \"note:\".")
            failure != null -> ChatLine("jarvis", "caution", failure)
            else -> ChatLine("jarvis", "positive", confirmation(a))
        }
        if (a == Action.ReadScreen) Live.line(line, store.activeChat().id) else say(line)
        return line.text to a
    }

    fun perform(a: Action): String? = when (a) {
        is Action.AddTodo -> {
            val date = a.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: store.todayDate
            if (store.addOn(date, a.text)) { Live.tasksChanged(); null } else "$date is in the past, sir; I did not add it."
        }
        is Action.EditTodo -> withTask(a.text) { store.rename(it, a.newText); null }
        is Action.MoveTodo -> withTask(a.text) { t ->
            val date = runCatching { LocalDate.parse(a.date) }.getOrNull()
            if (date != null && store.move(t, date)) null else "${a.date} is not a valid date, sir; I did not move it."
        }
        is Action.AddRoutine -> {
            store.saveRoutines(store.routines().filter { normalize(it.text) != normalize(a.text) } + Routine(a.text, a.days))
            Live.tasksChanged()
            null
        }
        is Action.LogHabit -> withHabit(a.text) {
            val day = habitDay(a.date, store.todayDate)
            val m = it.measure
            when {
                day == null -> "${a.date} has not come yet or is not a valid date, sir; I did not log it."
                m != null && a.amount == null && (!m.split || a.parts.isEmpty()) -> "I did not hear how much for ${it.name}, sir; I did not log it."
                m == null && a.amount != null && a.amount > 50 -> "${dose(a.amount)} looks like too much for ${it.name}, sir; I did not log it."
                else -> {
                    store.logHabit(it.name, a.amount ?: if (m != null) null else usualAmount(it, day), day.toString(), if (m != null) a.parts else emptyMap())
                    null
                }
            }
        }
        is Action.Money -> {
            val day = habitDay(a.date, store.todayDate)
            if (day == null) "${a.date} has not come yet or is not a valid date, sir; I did not write it down."
            else {
                val c = categoriesOf(store.expenses(), a.income).firstOrNull { normalize(it) == normalize(a.category) } ?: a.category.trim()
                store.addExpense(Expense(day.toString(), a.amount, c, a.note.trim(), a.income))
                Live.tasksChanged()
                null
            }
        }
        is Action.AddMeasure -> {
            store.saveHabits(store.habits().filter { normalize(it.name) != normalize(a.text) } + Habit(a.text, null, null, measure = Measure(a.unit, a.parts, a.partUnit, a.split)))
            Live.tasksChanged()
            null
        }
        is Action.AddHabit -> {
            store.saveHabits(store.habits().filter { normalize(it.name) != normalize(a.text) } + Habit(a.text, a.perWeek, null))
            Live.tasksChanged()
            null
        }
        is Action.AddTaper -> {
            store.saveHabits(store.habits().filter { normalize(it.name) != normalize(a.text) } + Habit(a.text, null, Taper(a.start, a.step, store.today, a.unit)))
            Live.tasksChanged()
            null
        }
        is Action.RemoveHabit -> withHabit(a.text) { hit -> store.saveHabits(store.habits().filter { it.name != hit.name }); null }
        is Action.RemoveRoutine -> {
            val have = store.routines()
            val hit = matchLine(a.text, have.map { it.text })
            if (hit == null) "I could not find \"${a.text}\" in your routines, sir." else {
                store.saveRoutines(have.filter { it.text != hit })
                Live.tasksChanged()
                null
            }
        }
        is Action.AddPlan -> {
            store.addToPlan(a.text)
            Live.tasksChanged()
            null
        }
        is Action.CompleteTodo -> {
            val have = store.todos()
            val hit = matchTodo(a.text, have)
            if (hit == null) {
                "I could not find a task clearly matching \"${a.text}\", sir."
            } else {
                store.saveTodos(have.map { if (it === hit) it.copy(done = true) else it })
                Live.tasksChanged()
                null
            }
        }
        is Action.RemoveTodo -> withTask(a.text) { store.remove(it); null }
        is Action.SetAlarm -> setAlarm(a)
        is Action.AddReminder -> {
            val at = reminderTime(a.date, a.time, a.inMinutes, LocalDateTime.now())
            if (at == null) "The reminder time has passed or is unclear, sir; I did not set it." else {
                Reminders.add(ctx, a.text, at)
                null
            }
        }
        is Action.RemoveReminder -> {
            val have = pendingReminders(store.reminders(), LocalDateTime.now())
            val hit = matchLine(a.text, have.map { it.text }.distinct())
            if (hit == null) "No pending reminder clearly matches \"${a.text}\", sir."
            else {
                have.filter { it.text == hit }.forEach { Reminders.remove(ctx, it.id) }
                null
            }
        }
        is Action.LogDay -> {
            store.logJournal(JSONObject().put("did", a.text).put("via", "ses"))
            thread { runCatching { bridge.syncJournal(store) } }
            null
        }
        is Action.Capture -> {
            store.vault.capture(a, store.today)
            null
        }
        Action.Listen -> if (VoiceService.current?.dictate() != null) null else "The microphone is off, sir. You can turn it on from the home screen."
        Action.ListenPlan -> if (VoiceService.current?.dictate(plan = true) != null) null else "The microphone is off, sir. You can turn it on from the home screen."
        is Action.OpenApp -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.APP_NAVIGATION)) {
                "App navigation is not available to the active profile, sir."
            } else openInstalledApp(a.name)
        }
        is Action.AppTask -> if (WatcherService.runUiAction(a)) null else "I could not start app control. Enable VELOCITY Accessibility in Android Settings and make sure the app is installed, sir."
        Action.CalibrateGameControls -> if (WatcherService.runUiAction(a)) null else "I could not start game calibration. Open Rocket League Sideswipe first, or make sure it is installed and VELOCITY Accessibility is enabled."
        is Action.BrowserSearch -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.BROWSER_ACCESS)) {
                "Browser access is not available to the active profile, sir."
            } else try {
                val searchUri = Uri.Builder()
                    .scheme("https")
                    .authority("www.google.com")
                    .path("/search")
                    .appendQueryParameter("q", a.query)
                    .build()
                ctx.startActivity(Intent(Intent.ACTION_VIEW, searchUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                null
            } catch (_: ActivityNotFoundException) {
                "I couldn't find a browser to open, sir."
            }
        }
        is Action.OpenWebLink -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.BROWSER_ACCESS)) {
                "Browser access is not available to the active profile, sir."
            } else try {
                val link = Uri.parse(a.url)
                val host = link.host?.lowercase(Locale.ROOT).orEmpty()
                val approved = host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" ||
                    host == "instagram.com" || host.endsWith(".instagram.com") ||
                    host == "instagr.am" || host.endsWith(".instagr.am")
                if (!link.scheme.equals("https", ignoreCase = true) || link.userInfo != null ||
                    (link.port != -1 && link.port != 443) || !approved) {
                    "I only open HTTPS links from YouTube and Instagram through this command, sir."
                } else if (Intent(Intent.ACTION_VIEW, link).resolveActivity(ctx.packageManager) == null) {
                    "I couldn't find an app or browser to open that link, sir."
                } else {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    null
                }
            } catch (_: ActivityNotFoundException) {
                "I couldn't find an app or browser to open that link, sir."
            } catch (_: SecurityException) {
                "Android did not allow that link to open, sir."
            }
        }
        is Action.DraftEmail -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.MAIL_DRAFT)) {
                "Email drafting is not available to the active profile, sir."
            } else try {
                ctx.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${a.address}"))
                        .putExtra(Intent.EXTRA_SUBJECT, a.subject)
                        .putExtra(Intent.EXTRA_TEXT, a.body)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "I've prepared the email draft. Review the recipient, subject and message in your mail app; it has not been sent, sir."
            } catch (_: ActivityNotFoundException) {
                "I couldn't find a mail app to open, sir."
            }
        }
        Action.OpenEmailInbox -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.MAIL_READ)) {
                "Email access is not available to the active profile, sir."
            } else try {
                val emailIntent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_APP_EMAIL)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (emailIntent.resolveActivity(ctx.packageManager) == null) {
                    "I couldn't find an installed email app, sir."
                } else {
                    ctx.startActivity(emailIntent)
                    "I've opened your email app. Say \"read screen\" to read the visible inbox content locally. I cannot access hidden messages or attachments through this screen view, sir."
                }
            } catch (_: ActivityNotFoundException) {
                "I couldn't find an installed email app, sir."
            } catch (_: SecurityException) {
                "Android did not allow the email app to open, sir."
            }
        }
        is Action.CreateCalendarEvent -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.CALENDAR_CREATE)) {
                "Calendar creation is not available to the active profile, sir."
            } else try {
                val date = LocalDate.parse(a.date)
                val start = java.time.LocalTime.parse(a.startTime)
                val end = java.time.LocalTime.parse(a.endTime)
                val zone = ZoneId.systemDefault()
                val beginMillis = date.atTime(start).atZone(zone).toInstant().toEpochMilli()
                val endMillis = date.atTime(end).atZone(zone).toInstant().toEpochMilli()
                ctx.startActivity(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, a.title)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                    .putExtra(CalendarContract.Events.EVENT_LOCATION, a.location)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "The event draft is open. Review the details and tap Save in your calendar app, sir."
            } catch (_: ActivityNotFoundException) {
                "I couldn't find a calendar app to open, sir."
            } catch (_: Exception) {
                "I couldn't prepare that event. Please check the date and time, sir."
            }
        }
        is Action.ReadCalendar -> {
            if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, DeviceCapability.CALENDAR_READ)) {
                "Calendar access is not available to the active profile, sir."
            } else if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                "Calendar permission is needed. Enable it in VELOCITY Settings, then ask me again, sir."
            } else {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val (from, until, heading) = when (a.range) {
                    "today" -> Triple(today.atStartOfDay(zone).toInstant().toEpochMilli(), today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), "today")
                    "tomorrow" -> Triple(today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), today.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(), "tomorrow")
                    "this_week" -> Triple(today.atStartOfDay(zone).toInstant().toEpochMilli(), today.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli(), "this week")
                    else -> Triple(System.currentTimeMillis(), null, "upcoming")
                }
                val events = DeviceCalendar(ctx).upcomingEvents(fromMillis = from, untilMillis = until, limit = 20)
                if (events == null) "I couldn't read your calendar. Check that Calendar access is still enabled and try again, sir."
                else if (events.isEmpty()) "I couldn't find any $heading calendar events, sir." else {
                    val formatter = DateTimeFormatter.ofPattern("EEE, d MMM · HH:mm", Locale.ENGLISH)
                    "Your $heading calendar events:\n" + events.joinToString("\n") { event ->
                        val start = Instant.ofEpochMilli(event.startMillis).atZone(zone).format(formatter)
                        val end = Instant.ofEpochMilli(event.endMillis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH))
                        "• $start–$end  ${event.title.ifBlank { "Untitled event" }}" + event.location.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    }
                }
            }
        }
        is Action.CallNumber -> startNumberAction("call", a.number, null)
        is Action.MessageNumber -> startNumberAction("message", a.number, a.message)
        is Action.CallContact -> startContactAction("call", a.name, null)
        is Action.MessageContact -> startContactAction("message", a.name, a.message)
        Action.ReadScreen -> WatcherService.readVisibleScreen()?.let { "Visible screen text (kept on this device):\n$it" }
            ?: "I cannot read the current screen. Make sure the VELOCITY Accessibility Service is enabled and a screen is open, sir."
        Action.GoBack, Action.GoHome, is Action.Scroll ->
            if (WatcherService.runPhoneControl(a)) null
            else "Phone navigation is unavailable. Enable VELOCITY's Accessibility Service in Android Settings, then try again, sir."
        is Action.TapText, is Action.TapAndType, is Action.TypeText, Action.SubmitSearch, is Action.PlayVideoResult, is Action.YouTubeSearchAndPlay, Action.StopPhoneControl ->
            if (WatcherService.runUiAction(a)) null
            else "I could not safely find that control or focused field. Check the visible screen and try a more exact command, sir."
        is Action.SetSchedule -> {
            val date = a.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: store.todayDate
            if (date.isBefore(store.todayDate)) "$date is in the past, sir; I did not plan it." else {
                store.saveSchedule(date, a.blocks)
                Live.tasksChanged()
                null
            }
        }
        Action.PlanTomorrow -> {
            ctx.startActivity(
                Intent(ctx, ChatActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(ChatActivity.EXTRA_PLAN_TOMORROW, true)
                    .putExtra(ChatActivity.EXTRA_VOICE, true),
            )
            null
        }
    }

    fun pullNews() {
        val news = runCatching { bridge.news() }.getOrNull().orEmpty()
        main.post { news.forEach { say(ChatLine("jarvis", "positive", it)) } }
        syncPlans()
    }

    fun planOffline(day: LocalDate, text: String): String {
        val now = LocalDateTime.now()
        val nowMinute: Int? = if (day == store.todayDate) now.hour * 60 + now.minute else null
        val blocks = parseSpokenSchedule(text, nowMinute, cfg.times.wakeFrom)
        blocks?.forEach { store.placeOnSchedule(day, it) }
        store.queuePlan(PendingPlan(day.toString(), text, blocks?.let(::scheduleText).orEmpty()))
        Live.tasksChanged()
        val line = if (blocks == null) ChatLine(
            "jarvis", "caution",
            "I cannot reach your computer and could not put that on the clock, sir. I have kept it and will place it once the connection is back. You can also say it with times: \"gym at 9, class from 11 to 1\".",
        ) else ChatLine(
            "jarvis", "normal",
            "No connection, sir; for now I have placed it like this: ${scheduleText(blocks)}. I will look it over again once the connection is back.",
        )
        say(line)
        return line.text
    }

    fun syncPlans() {
        if (!syncing.compareAndSet(false, true)) return
        try {
            for (p in store.pendingPlans()) {
                if (runCatching { LocalDate.parse(p.date) }.getOrNull()?.isBefore(store.todayDate) != false) {
                    store.dropPendingPlan(p)
                    continue
                }
                val placed = if (p.placed.isEmpty()) "The phone could not put this on the clock; nothing was written to the plan." else "The phone placed it on its own like this: ${p.placed}."
                val message = "While offline I told you my hourly plan for ${p.date}: \"${p.text}\". $placed " +
                    "If anything is missing or misplaced compared with what I said, fix that day's plan with set_schedule; keep any changes I made later in the hourly plan in the context. " +
                    "If everything is right, leave the plan alone. Answer in one sentence."
                val session = store.activeChat().id
                val r = runCatching { bridge.chat(message, context(), session) }.getOrNull() ?: return
                store.dropPendingPlan(p)
                main.post {
                    val failures = r.actions.mapNotNull(::perform)
                    say(if (failures.isEmpty()) ChatLine("jarvis", r.tone, r.text) else ChatLine("jarvis", "caution", failures.joinToString(" ")), session)
                }
            }
            syncSaid()
        } finally {
            syncing.set(false)
        }
    }

    private fun syncSaid() {
        for (p in store.pendingSaid()) {
            val at = runCatching { LocalDateTime.parse(p.at) }.getOrNull()
            val whenSaid = at?.format(DateTimeFormatter.ofPattern("d MMMM EEEE HH:mm", Locale.ENGLISH)) ?: p.at
            val message = "While offline, at $whenSaid, I said this and the phone could not understand it, so it kept it: \"${p.text}\". " +
                "Do now whatever I meant: capture if it is an idea or a note; add_todo if it is a task (read relative times like \"tomorrow\" from when I said it); " +
                "log_day if I was telling you about my day; set it if it is a reminder or an alarm whose time has not passed. If it is a question or chat, answer briefly now. " +
                "Say what you did in one sentence, and mention that this was said while offline."
            val session = store.activeChat().id
            val r = runCatching { bridge.chat(message, context(), session) }.getOrNull() ?: return
            store.dropSaid(p)
            main.post {
                val failures = r.actions.mapNotNull(::perform)
                say(if (failures.isEmpty()) ChatLine("jarvis", r.tone, r.text) else ChatLine("jarvis", "caution", failures.joinToString(" ")), session)
            }
        }
    }

    private fun withHabit(name: String, act: (Habit) -> String?): String? {
        val all = store.habits()
        val hit = matchLine(name, all.map { it.name }) ?: return "I could not find \"$name\" in your habits, sir."
        val failure = act(all.first { it.name == hit })
        if (failure == null) Live.tasksChanged()
        return failure
    }

    private fun withTask(name: String, act: (Placed) -> String?): String? {
        val all = store.allTasks()
        val hit = matchLine(name, all.map { it.text }) ?: return "No task clearly matches \"$name\", sir."
        val failure = act(all.first { it.text == hit })
        if (failure == null) Live.tasksChanged()
        return failure
    }

    /** Opens only a uniquely identified app with a launcher activity; never guesses between matches. */
    private fun openInstalledApp(requested: String): String? {
        val query = normalize(requested).removeSuffix(" app").trim()
        if (query.isBlank()) return "Which app should I open, sir?"
        val matches = runCatching {
            ctx.packageManager.getInstalledApplications(0)
                .mapNotNull { info ->
                    val launch = ctx.packageManager.getLaunchIntentForPackage(info.packageName) ?: return@mapNotNull null
                    val label = ctx.packageManager.getApplicationLabel(info).toString()
                    Triple(label, info.packageName, launch)
                }
                .filter { (label, _, _) -> normalize(label) == query }
        }.getOrDefault(emptyList())
        val chosen = when {
            matches.size == 1 -> matches.single()
            matches.size > 1 -> return "I found more than one app named $requested, sir. Please choose the exact app."
            else -> {
                val partial = runCatching {
                    ctx.packageManager.getInstalledApplications(0)
                        .mapNotNull { info ->
                            val launch = ctx.packageManager.getLaunchIntentForPackage(info.packageName) ?: return@mapNotNull null
                            val label = ctx.packageManager.getApplicationLabel(info).toString()
                            Triple(label, info.packageName, launch)
                        }
                        .filter { (label, _, _) ->
                            val name = normalize(label)
                            name.startsWith(query) || query.startsWith(name)
                        }
                }.getOrDefault(emptyList())
                if (partial.size == 1) partial.single()
                else if (partial.isEmpty()) return "I couldn't find an installed app named $requested, sir."
                else return "Several apps match $requested, sir. Please give me the full app name."
            }
        }
        return try {
            ctx.startActivity(chosen.third.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        } catch (_: ActivityNotFoundException) {
            "Android could not open ${chosen.first}, sir."
        } catch (_: SecurityException) {
            "Android did not allow ${chosen.first} to open, sir."
        }
    }

    private fun startNumberAction(mode: String, number: String, message: String?): String? {
        val capability = if (mode == "call") DeviceCapability.PHONE_CALL else DeviceCapability.SMS_SEND
        if (!DeviceCapabilityPolicy.canAccess(AIProfile.current(ctx).id, capability)) {
            return "Phone control is not available to the active VELOCITY profile, sir."
        }
        return try {
            ctx.startActivity(Intent(ctx, ContactActionActivity::class.java)
                .putExtra(ContactActionActivity.EXTRA_MODE, mode)
                .putExtra(ContactActionActivity.EXTRA_NUMBER, number)
                .putExtra(ContactActionActivity.EXTRA_MESSAGE, message)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        } catch (_: ActivityNotFoundException) {
            "I could not open the phone action, sir."
        } catch (_: SecurityException) {
            "Android did not allow the phone action, sir."
        }
    }

    private fun startContactAction(mode: String, name: String, message: String?): String? {
        val profileId = AIProfile.current(ctx).id
        val capability = if (mode == "call") DeviceCapability.PHONE_CALL else DeviceCapability.SMS_SEND
        if (!DeviceCapabilityPolicy.canAccess(profileId, DeviceCapability.CONTACTS_READ) ||
            !DeviceCapabilityPolicy.canAccess(profileId, capability)
        ) {
            return "Contact or phone control is not available to the active profile, sir."
        }
        return try {
            ctx.startActivity(Intent(ctx, ContactActionActivity::class.java)
                .putExtra(ContactActionActivity.EXTRA_MODE, mode)
                .putExtra(ContactActionActivity.EXTRA_NAME, name)
                .putExtra(ContactActionActivity.EXTRA_MESSAGE, message)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            null
        } catch (_: ActivityNotFoundException) {
            "I could not open the contact chooser, sir."
        } catch (_: SecurityException) {
            "Android did not allow contact lookup, sir."
        }
    }

    private fun setAlarm(a: Action.SetAlarm): String? {
        if (alarmWouldRingToday(LocalDateTime.now(), a, cfg.times.wakeFrom)) {
            return "I did not set the alarm, sir: Android alarms have no date, %02d:%02d would ring today. Ask again this evening and I will set it for tomorrow.".format(a.hour, a.minute)
        }
        val now = SystemClock.uptimeMillis()
        val (at, free) = alarmSlot(now, alarmsFreeAt)
        alarmsFreeAt = free
        if (at <= now) return launchAlarm(a)
        main.postAtTime({ launchAlarm(a)?.let { say(ChatLine("jarvis", "caution", it)) } }, at)
        return null
    }

    private fun launchAlarm(a: Action.SetAlarm): String? = try {
        ctx.startActivity(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, a.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, a.minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
        )
        null
    } catch (_: ActivityNotFoundException) {
        "I could not find a clock app that can set alarms on this phone, sir."
    }

    private companion object {
        val syncing = java.util.concurrent.atomic.AtomicBoolean(false)
    }
}


