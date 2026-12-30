package io.github.muserooms.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.muserooms.voice.WakeWish
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import io.github.muserooms.muse.wakeword.WakeSensitivity
import org.json.JSONObject
import java.io.File

class AdminCommandReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SET_TOKEN = "io.github.muserooms.ACTION_SET_TOKEN"
        const val ACTION_START_PAIRING = "io.github.muserooms.ACTION_START_PAIRING"
        const val ACTION_STOP_PAIRING = "io.github.muserooms.ACTION_STOP_PAIRING"
        const val ACTION_START_CALL = "io.github.muserooms.ACTION_START_CALL"
        const val ACTION_HANGUP = "io.github.muserooms.ACTION_HANGUP"

        internal fun startCall(intent: Intent, start: (String?) -> Boolean): Boolean {
            if (!intent.hasExtra("thread_id")) return start(null)
            val threadId = intent.getStringExtra("thread_id")?.takeIf { it.isNotBlank() } ?: return false
            return start(threadId)
        }

        /** Android calls the app stuck when a command takes longer: 10 seconds at the strictest. */
        private const val ANSWER_MS = 8_000L

        /** What [work] came to, or that it still goes on after [ANSWER_MS]. The work itself is not stopped. */
        internal suspend fun answerSoon(work: Deferred<String>, ms: Long = ANSWER_MS): String =
            withTimeoutOrNull(ms) { work.await() } ?: "still going on; see the log (AppUpdater) for how it ends"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val act = intent?.action ?: return
        MuseRoomsRuntime.initialize(context)
        when (act) {
            ACTION_SET_TOKEN -> {
                val tok = intent.getStringExtra("token") ?: ""
                val res = MuseRoomsRuntime.setSdkToken(tok)
                resultCode = if (res.isSuccess) 0 else 1
                resultData = if (res.isSuccess) {
                    "OK: ${MuseRoomsRuntime.state.value.sdkTokenFingerprint}"
                } else {
                    "ERROR: ${res.exceptionOrNull()?.message}"
                }
            }
            ACTION_START_PAIRING -> {
                MuseRoomsRuntime.openSetupStep(2)
                MuseRoomsRuntime.startBlePairing(force = intent.getBooleanExtra("force", false))
                val state = MuseRoomsRuntime.state.value
                resultCode = if (state.pairingWindowOpen) 0 else 1
                resultData = if (state.pairingWindowOpen) "OK: BLE advertising as ${state.bleName}" else state.pairingStatusText
            }
            ACTION_STOP_PAIRING -> {
                MuseRoomsRuntime.stopBlePairing()
                resultCode = 0
                resultData = "OK: stopped"
            }
            ACTION_START_CALL -> {
                val started = startCall(intent) { MuseRoomsRuntime.startVoiceCall(threadId = it) }
                resultCode = if (started) 0 else 1
                resultData = if (started) "OK: starting call" else "ERROR: invalid thread_id or call unavailable"
            }
            ACTION_HANGUP -> {
                MuseRoomsRuntime.hangupCall()
                resultCode = 0
                resultData = "OK: hangup"
            }
            "io.github.muserooms.ACTION_KIOSK_ON" -> {
                resultData = io.github.muserooms.kiosk.Kiosk.turnOn(context)
                resultCode = if (resultData.startsWith("OK")) 0 else 1
            }
            "io.github.muserooms.ACTION_KIOSK_OFF" -> {
                resultData = io.github.muserooms.kiosk.Kiosk.turnOff(context)
                resultCode = if (resultData.startsWith("OK")) 0 else 1
            }
            "io.github.muserooms.ACTION_KIOSK_REMOVE_OWNER" -> {
                resultData = io.github.muserooms.kiosk.Kiosk.removeOwner(context)
                resultCode = if (resultData.startsWith("OK")) 0 else 1
            }
            "io.github.muserooms.ACTION_SCENE_ACTION" -> {
                val name = intent.getStringExtra("name") ?: ""
                resultData = RoomControls.playLocally(name)
                resultCode = if (resultData.startsWith("OK")) 0 else 1
            }
            "io.github.muserooms.ACTION_SHOW_WIDGET" -> {
                // adb check without Muse: --es name <widget> [--ei minutes N]; 0 minutes hides it.
                resultData = WidgetControls.showLocally(intent.getStringExtra("name") ?: "", intent.getIntExtra("minutes", 10))
                resultCode = if (resultData.startsWith("OK")) 0 else 1
            }
            "io.github.muserooms.ACTION_SEND_NOTICE" -> {
                // adb check without waiting for the time: --es name <notice>.
                val n = NoticeControls.forTest(intent.getStringExtra("name") ?: "")
                if (n == null) { resultData = "ERROR: no such notice"; resultCode = 1 }
                else { MuseRoomsRuntime.sendNoticeNow(n); resultData = "OK: sending ${n.name}"; resultCode = 0 }
            }
            "io.github.muserooms.ACTION_WAKE_TEST" -> {
                // Debug builds only: feeds cache/<file> (24 kHz mono 16-bit WAV) to a fresh detector.
                if (!io.github.muserooms.BuildConfig.DEBUG) { resultCode = 1; resultData = "ERROR: debug builds only"; return }
                val f = java.io.File(context.cacheDir, intent.getStringExtra("file") ?: "mic.wav")
                val sens = runCatching { io.github.muserooms.muse.wakeword.WakeSensitivity.valueOf(intent.getStringExtra("sensitivity") ?: "DEFAULT") }
                    .getOrDefault(io.github.muserooms.muse.wakeword.WakeSensitivity.DEFAULT)
                resultData = runCatching {
                    val b = f.readBytes()
                    val pcm = java.nio.ByteBuffer.wrap(b, 44, b.size - 44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val all = ShortArray(pcm.remaining()).also { pcm.get(it) }
                    val det = io.github.muserooms.muse.wakeword.WakeWordDetector(sens)
                    var hits = 0; var peak = 0f
                    try {
                        var i = 0
                        while (i < all.size) {
                            val n = minOf(480, all.size - i)
                            if (det.feed(all.copyOfRange(i, i + n), n)) { hits++; det.reset() }
                            peak = maxOf(peak, det.takePeakScore())
                            i += n
                        }
                    } finally { det.close() }
                    "OK: hits=$hits peak=${"%.2f".format(peak)} samples=${all.size} ($sens)"
                }.getOrElse { "ERROR: ${it.message}" }
                resultCode = 0
            }
            "io.github.muserooms.ACTION_MIC_TAP" -> {
                // Debug builds only: writes the last 8 s the wake word detector heard to cache/mic.wav.
                if (!io.github.muserooms.BuildConfig.DEBUG) { resultCode = 1; resultData = "ERROR: debug builds only"; return }
                val bytes = MicTap.writeWav(java.io.File(context.cacheDir, "mic.wav"))
                MicTap.clear()
                resultData = "OK: $bytes bytes"
                resultCode = 0
            }
            "io.github.muserooms.ACTION_WAKE_WORD" -> {
                // --es op status|install|own|hey_muse|delete; install reads files/wake.mrwake, put there with adb, and deletes it.
                // setup --es phrase X --es reading Y starts what wakeword.record does; ask --es what send|use --es phrase X only shows the question.
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    val answer = runCatching {
                        when (intent.getStringExtra("op") ?: "status") {
                            "status" -> "OK: ${WakeWords.state.value}"
                            "install" -> {
                                val file = File(context.filesDir, "wake.mrwake")
                                try { "OK: ${WakeWords.install(file.readBytes())}" } finally { file.delete() }
                            }
                            "own" -> if (MuseRoomsRuntime.useOwnWakeWord(true)) "OK" else "ERROR: no learned word"
                            "hey_muse" -> { MuseRoomsRuntime.useOwnWakeWord(false); "OK" }
                            "setup" -> "OK: " + WakeWordSetup.record(context.applicationContext,
                                WakeWish.of(intent.getStringExtra("phrase") ?: "", intent.getStringExtra("reading") ?: ""))
                            "ask" -> "OK: " + WakeAsk.ask(if (intent.getStringExtra("what") == "use") WakeAsk.What.USE else WakeAsk.What.SEND,
                                intent.getStringExtra("phrase") ?: "", 8_000L)
                            "delete" -> { MuseRoomsRuntime.deleteOwnWakeWord(); "OK" }
                            else -> "ERROR: unknown op"
                        }
                    }.getOrElse { "ERROR: ${it.message}" }
                    pending.resultCode = if (answer.startsWith("OK")) 0 else 1
                    pending.resultData = answer
                    pending.finish()
                }
            }
            "io.github.muserooms.ACTION_VOICE" -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    val answer = runCatching {
                        VoiceRecorder.command(context, intent.getStringExtra("op") ?: "list", intent.getStringExtra("who") ?: "owner",
                            intent.getStringExtra("phrase") ?: "", intent.getIntExtra("count", 20))
                    }.getOrElse { "ERROR: ${it.message}" }
                    pending.resultCode = if (answer.startsWith("OK")) 0 else 1
                    pending.resultData = answer
                    pending.finish()
                }
            }
            "io.github.muserooms.ACTION_BROWSER" -> {
                // Debug builds only: Muse's browser actions from adb, to check them without Muse.
                // --es op read|click|type|scroll|back, --ei id N, --es text T, --ez submit true, --es direction down
                if (!io.github.muserooms.BuildConfig.DEBUG) { resultCode = 1; resultData = "ERROR: debug builds only"; return }
                val params = JSONObject()
                intent.extras?.keySet()?.filter { it != "op" }?.forEach { k -> params.put(k, intent.extras?.get(k)) }
                val pending = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                    try {
                        val r = BrowserControls.perform(intent.getStringExtra("op") ?: "read", params)
                        pending.resultCode = 0
                        pending.resultData = r.toString().take(6000)
                    } catch (e: Exception) {
                        pending.resultCode = 1
                        pending.resultData = "ERROR: ${e.message}"
                    } finally { pending.finish() }
                }
            }
            "io.github.muserooms.ACTION_OPEN_MUSE" -> {
                // adb check without Muse: --es url <address, muse.ai path or words>, or --ez close true.
                if (intent.getBooleanExtra("close", false)) {
                    SpaceControls.close()
                    resultData = "OK: closed"
                } else {
                    val url = runCatching { SpaceControls.resolve(intent.getStringExtra("url") ?: "") }.getOrNull()
                    if (url == null) { resultCode = 1; resultData = "ERROR: http(s) pages only"; return }
                    SpaceControls.show(url)
                    resultData = "OK: $url"
                }
                resultCode = 0
            }
            "io.github.muserooms.ACTION_CHECK_UPDATE" -> {
                // Checks GitHub Releases now; --ez install true also installs a valid newer version.
                val install = intent.getBooleanExtra("install", false)
                val pending = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        // It can take minutes, and an install waits for a conversation to end: it goes on without this command.
                        val work = CoroutineScope(Dispatchers.IO).async {
                            if (install) MuseRoomsRuntime.updateApp() else AppUpdater.check()?.let { "found ${it.version}" } ?: "up to date"
                        }
                        work.invokeOnCompletion { e -> if (e != null) android.util.Log.w("AppUpdater", "update command failed: ${e.message}") }
                        pending.resultData = "OK: " + answerSoon(work)
                        pending.resultCode = 0
                    } catch (e: Exception) {
                        pending.resultCode = 1
                        pending.resultData = "ERROR: ${e.message}"
                    } finally { pending.finish() }
                }
            }
            "io.github.muserooms.ACTION_RESET_PIN" -> {
                // For an owner who forgot the settings PIN: needs ADB, like every action here.
                OwnerPin.of(context).clear()
                resultCode = 0
                resultData = "OK: settings PIN removed"
            }
            "io.github.muserooms.ACTION_PREVIEW_LOCALE" -> {
                // Debug builds only: --es locale en|ja (empty: the device's). The app restarts to apply it.
                if (!io.github.muserooms.BuildConfig.DEBUG) { resultCode = 1; resultData = "ERROR: debug builds only"; return }
                val tag = intent.getStringExtra("locale").orEmpty()
                PreviewLocale.set(context, tag)
                resultCode = 0
                resultData = "OK: locale=${tag.ifEmpty { "device" }}; the app restarts"
                // The language is read when the app starts: end the process; the home screen brings it back.
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 500)
            }
            "io.github.muserooms.ACTION_PREVIEW_UI" -> {
                val mode = intent.getStringExtra("mode") ?: "reset"
                MuseRoomsRuntime.applyUiPreview(mode)
                resultCode = 0
                resultData = "OK: preview=$mode"
            }
            "io.github.muserooms.ACTION_PHONE" -> {
                // The set phone's call from a computer: --es op answer|decline|hang_up|to_phone|here|mute|unmute.
                // renew_music connects the phone's music anew.
                // sound_on and sound_off run the call's sound without a call.
                val phone = MuseRoomsRuntime.echoPhone
                val known = phone != null && when (intent.getStringExtra("op")) {
                    "answer" -> { phone.line.answer(); true }
                    "decline" -> { phone.line.decline(); true }
                    "hang_up" -> { phone.line.hangUp(); true }
                    "renew_music" -> { BluetoothMusic.renewLinkNow(); true }
                    // The question with a made-up person; calls nobody.
                    "call_sample" -> {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { CallOut.sample(PreviewSamples.of(context.resources.configuration.locales[0])) }
                        true
                    }
                    // Logs the strength of the iPhone's signal once a second, --ei seconds N (60).
                    "signal" -> {
                        val seconds = intent.getIntExtra("seconds", 60).coerceIn(1, 300)
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            repeat(seconds) {
                                android.util.Log.i("MuseRoomsSignal", "phone signal " + (MuseRoomsRuntime.phoneSignal()?.let { "$it dBm" } ?: "none"))
                                kotlinx.coroutines.delay(1_000)
                            }
                        }
                        true
                    }
                    // --es to NAME or number: as phone.call does, with the question to the owner.
                    "call" -> {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                            val r = runCatching { CallOut.call(context, intent.getStringExtra("to").orEmpty()) }
                            android.util.Log.i("MuseRooms", "Test call out: " + (r.exceptionOrNull()?.message ?: "calling"))
                        }
                        true
                    }
                    "to_phone" -> { phone.line.moveToPhone(); true }
                    "here" -> { phone.line.moveHere(); true }
                    "sound_on" -> { phone.testSound(true); true }
                    "sound_off" -> { phone.testSound(false); true }
                    "mute" -> { phone.muted = true; true }
                    "unmute" -> { phone.muted = false; true }
                    else -> false
                }
                resultCode = if (known) 0 else 1
                resultData = when { phone == null -> "ERROR: no callaudio"; known -> "OK"; else -> "ERROR: op" }
            }
            "io.github.muserooms.ACTION_TEST_INCOMING_CALL" -> {
                // Screen check without a phone call: --es caller <name> [--es detail <area>] [--es number <n>] rings, --es op talk
                // answers it, --es op stop ends it.
                MuseRoomsRuntime.onPhoneCalls(when (intent.getStringExtra("op")) {
                    "stop" -> PhoneCalls()
                    "talk" -> PhoneCalls(talking = true)
                    else -> PhoneCalls(PhoneCaller(intent.getStringExtra("caller").orEmpty(), intent.getStringExtra("detail").orEmpty(),
                        intent.getStringExtra("number").orEmpty()))
                })
                resultCode = 0
                resultData = "OK: incoming call"
            }
            "io.github.muserooms.ACTION_TEST_NOTICE" -> {
                // Screen check without a phone: --es app <bundle id> --es name <app> --es title <t> --es message <m>.
                val n = PhoneNotice(
                    (System.nanoTime() and 0x7fffffff).toInt(),
                    intent.getStringExtra("app").orEmpty().ifEmpty { "io.github.muserooms.test" },
                    intent.getStringExtra("name").orEmpty(),
                    intent.getStringExtra("title").orEmpty(),
                    Ancs.firstLine(intent.getStringExtra("message").orEmpty()),
                )
                android.os.Handler(android.os.Looper.getMainLooper()).post { PhoneNotices.sample(n) }
                resultCode = 0
                resultData = "OK: notice"
            }
            "io.github.muserooms.ACTION_TEST_MUSE_READS" -> {
                // Screen check of Muse asking to read the notices, as phone.notifications does;
                // --es query NAME asks for the contacts instead, as phone.contacts does, --ez calls true for the calls, --es sensors light|light_log|nearby|nearby_log for those;
                // --es answer once|always|deny answers the question showing (this one or a widget's), as words said aloud do.
                val answer = when (intent.getStringExtra("answer")) {
                    "once" -> OwnerAsk.Answer.ONCE
                    "always" -> OwnerAsk.Answer.ALWAYS
                    "deny" -> OwnerAsk.Answer.DENY
                    else -> null
                }
                when {
                    answer != null -> OwnerAsk.voiceTarget?.let { t -> android.os.Handler(android.os.Looper.getMainLooper()).post { t(answer) } }
                    else -> kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        val query = intent.getStringExtra("query")
                        val sensors = intent.getStringExtra("sensors")
                        val r = runCatching {
                            when {
                                sensors == "light" -> LightCommands.now()
                                sensors == "light_log" -> LightCommands.log()
                                sensors == "nearby" -> PhoneNearby.tell()
                                sensors == "nearby_log" -> PhoneNearby.log()
                                intent.getBooleanExtra("calls", false) -> PhoneCommands.calls(context, null, query.orEmpty(), 100)
                                query != null -> PhoneCommands.contacts(context, query)
                                else -> PhoneNotices.listForMuse(1)
                            }
                        }
                        android.util.Log.i("MuseRooms", "Test Muse reads: " + (r.exceptionOrNull()?.message ?: "allowed, ${r.getOrNull()?.let { it.optInt("count", it.optInt("total")) }} found"))
                    }
                }
                resultCode = 0
                resultData = "OK: muse reads"
            }
        }
    }
}
