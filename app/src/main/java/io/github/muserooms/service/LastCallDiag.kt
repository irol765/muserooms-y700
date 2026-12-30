package io.github.muserooms.service

import android.content.Context
import android.content.SharedPreferences
import io.github.muserooms.muse.protocol.HttpStatusException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TEMP-WK424-CALLDIAG: the last call's forensics, kept on disk so the settings can show them
 * after the call is gone. A call that drops the moment it connects leaves nothing on screen;
 * this records, per call, the furthest stage the setup reached, whether the call's admission
 * had been sent, and the end in the words it arrived in. The end is the raw reason string
 * the call's run() returned, taken before CallDiagnostics can fold an unlisted reason into
 * "other", or, on the exception path, the exception's class
 * and message. Raw means raw: never trimmed, never reworded. What else the server or session
 * layer returned on the way (the VM list's HTTP status, the transport's exception, the voice
 * session's outcome) is kept too, after the end. The settings device page shows one line of
 * it next to the TEMP-WK424-DENSITY readout.
 *
 * Temporary: remove this file and every call into it before any final build.
 */
internal object LastCallDiag {
    private const val PREFS = "wk424_call_diag"
    private const val KEY_STAGE = "stage"
    private const val KEY_ADMISSION = "admission"
    private const val KEY_END = "end"
    private const val KEY_SERVER = "server"
    private const val KEY_AT = "at"

    @Volatile
    private var prefs: SharedPreferences? = null

    private fun store(context: Context?): SharedPreferences? {
        prefs?.let { return it }
        val ctx = context?.applicationContext ?: return null
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
    }

    /** A new call starts: the previous call's line is replaced. */
    fun begin(context: Context?) {
        runCatching {
            store(context)?.edit()
                ?.putString(KEY_STAGE, "start")
                ?.putString(KEY_ADMISSION, "not sent")
                ?.putString(KEY_END, "")
                ?.putString(KEY_SERVER, "")
                ?.putLong(KEY_AT, System.currentTimeMillis())
                ?.commit()
        }
    }

    /** The setup reached [name]; later stages overwrite earlier ones. */
    fun stage(context: Context?, name: String) {
        runCatching { store(context)?.edit()?.putString(KEY_STAGE, name)?.apply() }
    }

    /** Whether the call's admission had been sent when the call's run ended. */
    fun admission(context: Context?, sent: Boolean) {
        runCatching {
            store(context)?.edit()?.putString(KEY_ADMISSION, if (sent) "sent" else "not sent")?.apply()
        }
    }

    /** What the server or session layer returned, verbatim; each piece is kept, in order. */
    fun server(context: Context?, info: String) {
        if (info.isBlank()) return
        runCatching {
            val p = store(context) ?: return
            val old = p.getString(KEY_SERVER, "").orEmpty()
            p.edit().putString(KEY_SERVER, if (old.isEmpty()) info else "$old | $info").apply()
        }
    }

    /**
     * The branch that ended the call. The first end of a call wins: a hang-up asked for by the
     * owner is not overwritten by the teardown it causes.
     */
    fun end(context: Context?, branch: String) {
        runCatching {
            val p = store(context) ?: return
            if (!p.getString(KEY_END, "").isNullOrEmpty()) return
            p.edit()
                .putString(KEY_END, branch)
                .putLong(KEY_AT, System.currentTimeMillis())
                .commit()
        }
    }

    /** The settings line for the last call, or null when no call was recorded yet. */
    fun line(context: Context?): String? {
        val p = store(context) ?: return null
        val stage = p.getString(KEY_STAGE, null) ?: return null
        return lineFor(
            stage = stage,
            admission = p.getString(KEY_ADMISSION, "not sent").orEmpty(),
            end = p.getString(KEY_END, "").orEmpty(),
            server = p.getString(KEY_SERVER, "").orEmpty(),
            atMs = p.getLong(KEY_AT, 0L),
        )
    }

    /**
     * The head of the refusal body an [HttpStatusException] carries, decoded and kept whole:
     * the server's reason (a Live Voice refusal, say) is in that body, and nothing else reads
     * it. At most the first 500 characters; a shorter body stands entire.
     */
    internal fun httpBodyHead(e: Throwable): String? =
        (e as? HttpStatusException)?.let { String(it.body, Charsets.UTF_8).take(500) }

    /** The one settings line, whole: the end stands raw, nothing in it is cut. */
    internal fun lineFor(stage: String, admission: String, end: String, server: String, atMs: Long): String {
        val at = if (atMs > 0L) " " + SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(atMs)) else ""
        val base = "TEMP last call$at: stage=$stage admission=$admission end=${end.ifEmpty { "-" }}"
        return if (server.isEmpty()) base else "$base server=$server"
    }
}
