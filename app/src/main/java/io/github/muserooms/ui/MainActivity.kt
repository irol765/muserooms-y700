package io.github.muserooms.ui

import android.Manifest
import io.github.muserooms.phone.CallFace
import io.github.muserooms.R
import io.github.muserooms.ui.call.CAPTION_FADE_PX
import io.github.muserooms.ui.call.CallOpening
import io.github.muserooms.ui.call.CallScreen
import io.github.muserooms.ui.call.CallWidget
import io.github.muserooms.ui.call.CardWindow
import io.github.muserooms.ui.call.RingCard
import io.github.muserooms.ui.call.RingHost
import io.github.muserooms.ui.call.emphasiseLatest
import io.github.muserooms.ui.setup.SetupHost
import io.github.muserooms.ui.setup.SetupScreen
import io.github.muserooms.ui.standby.CardGlass
import io.github.muserooms.ui.standby.HomeChrome
import io.github.muserooms.ui.standby.HomeLook
import io.github.muserooms.ui.standby.HomeScreen
import io.github.muserooms.ui.standby.MuseWidgets
import io.github.muserooms.ui.standby.MusicFront
import io.github.muserooms.ui.standby.NOTICE_ICON
import io.github.muserooms.ui.standby.NOW_PLAYING_NAME
import io.github.muserooms.ui.standby.NowPlayingCard
import io.github.muserooms.ui.standby.OwnWidgets
import io.github.muserooms.ui.standby.PhoneMusic
import io.github.muserooms.ui.standby.PhoneNoticeCards
import io.github.muserooms.ui.standby.StandbyWidgets
import io.github.muserooms.ui.standby.WidgetCard
import io.github.muserooms.ui.standby.WidgetPages
import io.github.muserooms.ui.standby.WidgetStack
import io.github.muserooms.ui.standby.appBadge
import io.github.muserooms.ui.standby.blockLocalServiceWorkers
import io.github.muserooms.ui.standby.showNoticeIcon
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.fitScreenGeometry
import io.github.muserooms.screen.readScreenGeometry
import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.KeyEvent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.ui.settings.AppBadges
import io.github.muserooms.ui.settings.ConsentCards
import io.github.muserooms.ui.settings.MuseCards
import io.github.muserooms.ui.settings.OwnerGate
import io.github.muserooms.ui.settings.OwnerQuestions
import io.github.muserooms.ui.settings.PinPad
import io.github.muserooms.ui.settings.RestTime
import io.github.muserooms.ui.settings.SettingsHost
import io.github.muserooms.ui.settings.SettingsPickers
import io.github.muserooms.ui.settings.SettingsScreen
import io.github.muserooms.ui.settings.TokenDialog
import io.github.muserooms.ui.settings.VoiceCard
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import io.github.muserooms.service.AppUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.muserooms.service.CallPhase
import io.github.muserooms.service.MuseBusy
import io.github.muserooms.service.CommandPermissions
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.CallOut
import io.github.muserooms.service.MuseReadGate
import io.github.muserooms.service.RecordAsk
import io.github.muserooms.service.VoiceRecorder
import io.github.muserooms.service.WakeAsk
import io.github.muserooms.service.WakeWords
import io.github.muserooms.service.OwnerAsk
import io.github.muserooms.service.PhoneNotices
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.Sensors
import io.github.muserooms.service.RoomControls
import io.github.muserooms.service.SpaceControls
import io.github.muserooms.service.WidgetControls
import io.github.muserooms.service.BluetoothMusic
import io.github.muserooms.service.RoomCue
import io.github.muserooms.service.SceneKind
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.ScreenStage
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.sin

class MainActivity : Activity() {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clockJob: Job? = null

    private lateinit var rootFrame: FrameLayout
    private var commandBanner: TextView? = null
    /** On top of everything, in design units: holds [commandBanner]. Takes no touches itself. */
    private lateinit var bannerLayer: FrameLayout
    private lateinit var perimeterView: PerimeterFrameView
    private lateinit var dimScrimView: View
    /** Over the room while resting: dims it right down, or a little over a sleeping clip. */
    private lateinit var restShade: View

    private lateinit var standbyContainer: FrameLayout
    private lateinit var suspendedPanel: FrameLayout
    private lateinit var suspendedBackdrop: View
    private lateinit var suspendedTitle: TextView
    private lateinit var suspendedHint: TextView
    private var sleepLook = false
    private lateinit var suspendedTip: LinearLayout
    // The tip: the whole screen greys over and the words fade in, then it all fades away.
    private val hideSuspendedTip = Runnable { suspendedTip.animate().alpha(0f).setDuration(700L).start() }
    // The conversation with Muse, and the calls of the phone and of Muse.
    private val opening = CallOpening()
    private lateinit var callScreen: CallScreen
    private lateinit var callWidget: CallWidget
    private lateinit var ringCard: RingCard
    private lateinit var cardWindow: CardWindow
    private lateinit var setup: SetupScreen
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var musePanel: MuseWebPanel
    private lateinit var museMark: ImageView
    private var markState = ""
    private var markPulse: android.animation.ValueAnimator? = null
    /** A sweep left to run off its last pass; cancelled when the mark changes again. */
    private var markTrail: android.animation.ValueAnimator? = null

    private var markShown = false
    private var lastMuted: Boolean? = null
    private val markRecheck = Runnable { updateMuseMark(MuseRoomsRuntime.state.value, markShown) }

    /**
     * Online: Muse blue. At work (thinking or waking in a call, or using this device's
     * commands): a light band sweeps across the bars. Offline or reconnecting: faint grey,
     * breathing slowly while it tries. Suspended: solid white, still. Hidden in setup and
     * over muse.ai.
     */
    private fun updateMuseMark(st: MuseRoomsUiState, shown: Boolean) {
        markShown = shown
        museMark.visibility = if (shown) View.VISIBLE else View.GONE
        val busy = st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.CONNECTING ||
            st.callPhase == CallPhase.WAKING_VM || MuseBusy.active()
        val state = when {
            st.suspendedVmId != null || (st.linkResting && !st.linkConnected) -> "suspended"
            // Grey: moving while it is still trying (the network is up), still when Wi-Fi is away.
            !st.linkConnected -> if (st.linkConnecting) "connecting" else "offline"
            // Resting comes first: a short press after the long press (mic off) puts Muse to sleep.
            st.resting -> "resting"
            st.hardwareMicMuted && st.micMuteQuiet -> "muted-quiet"
            st.hardwareMicMuted -> "muted"
            busy && shown -> "working"
            st.callPhase == CallPhase.LISTENING && shown -> "listening"
            else -> "online"
        }
        museMark.removeCallbacks(markRecheck)
        if (state == "working" && MuseBusy.active()) {
            museMark.postDelayed(markRecheck, MuseBusy.HOLD_MS - (SystemClock.elapsedRealtime() - MuseBusy.at.value) + 50L)
        }
        if (state == markState) return
        val wasWorking = markState == "working"
        markState = state
        markTrail?.cancel()
        markTrail = null
        if (wasWorking && (state == "online" || state == "listening")) {
            // Let the band run off the end rather than cut it mid-sweep.
            markPulse?.let { pulse ->
                pulse.repeatCount = 0
                markTrail = pulse
                pulse.addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        if (markTrail !== animation) return
                        markTrail = null
                        if (markState == "online") museMark.setImageBitmap(markBitmap(MUSE_BLUE, true))
                        if (markState == "listening") drawMarkLevel(0)
                    }
                })
                markPulse = null
                return
            }
        }
        markPulse?.cancel()
        markPulse = null
        museMark.animate().cancel()
        when (state) {
            "online" -> {
                museMark.setImageBitmap(markBitmap(MUSE_BLUE, true))
                museMark.animate().alpha(1f).setDuration(600L).start()
            }
            "listening" -> {
                markLevel = 0f
                museMark.animate().alpha(1f).setDuration(300L).start()
                drawMarkLevel(0)
            }
            "working" -> {
                museMark.animate().alpha(1f).setDuration(300L).start()
                markPulse = sweepAnimator(sweepFrames(MUSE_BLUE, MARK_GLOW), MARK_SWEEP_MS,
                    android.view.animation.LinearInterpolator())
            }
            "muted" -> {
                museMark.setImageBitmap(markBitmap(MARK_MUTED, true).also { slash(it, MARK_MUTED) })
                museMark.animate().alpha(1f).setDuration(300L).start()
            }
            "muted-quiet" -> {
                // The red light is off on purpose; the mark says it quietly.
                museMark.setImageBitmap(markBitmap(MARK_QUIET, true).also { slash(it, MARK_QUIET) })
                museMark.animate().alpha(0.8f).setDuration(300L).start()
            }
            "resting" -> {
                museMark.setImageBitmap(markBitmap(Color.WHITE, true))
                museMark.animate().alpha(0.45f).setDuration(600L).start()
            }
            "suspended" -> {
                museMark.setImageBitmap(markBitmap(Color.WHITE, true))
                museMark.animate().alpha(1f).setDuration(600L).start()
            }
            "connecting" -> {
                // Grey with a light band running across it, as "working" does in blue: on its way.
                museMark.animate().alpha(1f).setDuration(300L).start()
                markPulse = sweepAnimator(sweepFrames(MARK_GREY, MARK_GREY_GLOW), MARK_CONNECT_SWEEP_MS,
                    android.view.animation.LinearInterpolator())
            }
            else -> {
                // Grey, not white: it must read on a light room as well as a dark one. Still: nothing
                // to try until Wi-Fi is back.
                museMark.setImageBitmap(markBitmap(MARK_GREY, true))
                museMark.animate().alpha(0.7f).setDuration(600L).start()
            }
        }
    }

    /** The mark's five bars (ic_wave), each tinted by its own colour, with the same soft shadow. */
    /** The mark's own shape (ic_wave, whatever art the build carries) as a 44 px mask. */
    private val markMask: Bitmap by lazy {
        Bitmap.createBitmap(44, 44, Bitmap.Config.ARGB_8888).also { m ->
            getDrawable(R.drawable.ic_wave)!!.mutate().apply {
                setTint(Color.WHITE)
                setBounds(0, 0, 44, 44)
                draw(Canvas(m))
            }
        }
    }
    private val markHaloOffset = IntArray(2)
    private val markHalo: Bitmap by lazy {
        val blur = android.graphics.Paint().apply {
            maskFilter = android.graphics.BlurMaskFilter(4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        markMask.extractAlpha(blur, markHaloOffset)
    }
    private val markFill by lazy { Bitmap.createBitmap(44, 44, Bitmap.Config.ARGB_8888) }

    /** The mark in one colour, 56 px with room around it; the soft shadow lets it read on light rooms. */
    private fun markBitmap(color: Int, shadow: Boolean): Bitmap =
        Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888).also {
            drawMark(it, shadow, android.graphics.LinearGradient(0f, 0f, 0f, 44f, color, color, android.graphics.Shader.TileMode.CLAMP))
        }

    /** Draws the mark's shape filled by [fill] (in its 44 px box) into a 56 px frame. */
    private fun drawMark(out: Bitmap, shadow: Boolean, fill: android.graphics.Shader) {
        out.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(out)
        if (shadow) {
            canvas.drawBitmap(markHalo, 6f + markHaloOffset[0], 7f + markHaloOffset[1],
                android.graphics.Paint().apply { color = 0x73000000 })
        }
        markFill.eraseColor(Color.TRANSPARENT)
        val fc = Canvas(markFill)
        fc.drawBitmap(markMask, 0f, 0f, null)
        fc.drawRect(0f, 0f, 44f, 44f, android.graphics.Paint().apply {
            shader = fill
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        })
        canvas.drawBitmap(markFill, 6f, 6f, null)
    }

    /** A muted mark: a diagonal stroke across it, cut clear of the mark so it reads. */
    private fun slash(out: Bitmap, color: Int) {
        val c = Canvas(out)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeWidth = 9f
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        c.drawLine(12f, 10f, 46f, 46f, p)
        p.xfermode = null
        p.strokeWidth = 4.5f
        p.color = color
        p.setShadowLayer(3f, 0f, 1f, 0x73000000)
        c.drawLine(12f, 10f, 46f, 46f, p)
    }

    private fun blend(a: Int, b: Int, w: Float): Int {
        fun ch(shift: Int) = ((a shr shift and 0xFF) * (1 - w) + (b shr shift and 0xFF) * w).toInt() shl shift
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    private var markLevel = 0f
    private val markLevelFrame by lazy { Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888) }

    /** While listening, the mark fills with light from the bottom as the room gets louder. */
    private fun drawMarkLevel(micRms: Int) {
        val norm = (micRms / 1800f).coerceIn(0f, 1f)
        // Rise fast, fall slowly, so speech reads as one movement rather than flicker.
        markLevel = if (norm > markLevel) markLevel * 0.4f + norm * 0.6f else markLevel * 0.82f + norm * 0.18f
        val t = SystemClock.uptimeMillis() / 1000.0
        // The light colour fills the mark from the bottom up to the level, its edge rippling a little.
        val wave = (0.04 * kotlin.math.sin(t * 8.0)).toFloat()
        val edge = 5f
        // At silence the edge sits just below the mark, so it shows plain blue.
        val top = (54f * (1f - (markLevel + if (markLevel > 0.05f) wave else 0f)) - edge).coerceIn(-edge, 44f + edge)
        drawMark(markLevelFrame, true, android.graphics.LinearGradient(0f, top - edge, 0f, top + edge,
            MUSE_BLUE, MARK_GLOW, android.graphics.Shader.TileMode.CLAMP))
        museMark.setImageBitmap(markLevelFrame)
        museMark.invalidate()
    }

    /** One frame of the working sweep: a light band crosses the mark left to right, t from 0 to 1. */
    /**
     * The sweep drawn once into [MARK_SWEEP_FRAMES] frames per colour: the animation only picks a
     * frame. Drawing each frame afresh made new shaders and paints 60 times a second, and the
     * garbage collector's pauses showed as stutter on this 1 GB device.
     */
    private val sweepCache = HashMap<Int, Array<Bitmap>>()

    private fun sweepFrames(base: Int, glow: Int): Array<Bitmap> = sweepCache.getOrPut(base) {
        Array(MARK_SWEEP_FRAMES) { i ->
            Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888).also {
                drawMarkSweep(it, i / MARK_SWEEP_FRAMES.toFloat(), base, glow)
            }
        }
    }

    private fun sweepAnimator(
        frames: Array<Bitmap>,
        ms: Long,
        easing: android.animation.TimeInterpolator,
    ): android.animation.ValueAnimator {
        var shown = -1
        return android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = easing
            addUpdateListener {
                val i = ((it.animatedValue as Float) * frames.size).toInt().coerceIn(0, frames.size - 1)
                if (i != shown) {
                    shown = i
                    museMark.setImageBitmap(frames[i])
                }
            }
            start()
        }
    }

    private fun drawMarkSweep(out: Bitmap, t: Float, base: Int = MUSE_BLUE, glow: Int = MARK_GLOW) {
        // The band is diagonal and 28 px wide: it starts wholly before the mark's top-left corner and
        // ends wholly past its bottom-right one, so the loop's last and first frames are the plain
        // mark and the restart does not show.
        val cx = MARK_SWEEP_FROM + t * (MARK_SWEEP_TO - MARK_SWEEP_FROM)
        drawMark(out, true, android.graphics.LinearGradient(cx - 14f, 6f, cx + 14f, 38f,
            intArrayOf(base, glow, base), floatArrayOf(0f, 0.5f, 1f),
            android.graphics.Shader.TileMode.CLAMP))
    }

    // The cards of the home screen.
    private val look = HomeLook()
    private lateinit var widgetPages: WidgetPages
    private lateinit var nowPlaying: NowPlayingCard
    private lateinit var music: MusicFront
    private lateinit var widgetStack: WidgetStack
    private lateinit var widgetCard: WidgetCard
    private lateinit var widgets: StandbyWidgets
    private lateinit var notices: PhoneNoticeCards

    private lateinit var micState: TextView
    private lateinit var talk: TextView
    private lateinit var room: RoomView
    private val fades = Fades()
    private var chromeDrift = 0
    private var lastScenePhase = ""
    /** Whether [layoutChrome] has placed the clock once. */
    private var chromeLaidOut = false

    /** Which side the clock, date and widget are on, and whether a full-column widget hides the clock. */
    private var chromeRight = false
    private var chromeFull = false

    /**
     * Lays out the home screen chrome. With [right] the whole of it mirrors: clock, date and
     * widget on the right, the buttons on the left, so a widget can sit on either side of Muse.
     */
    private fun layoutChrome(right: Boolean = chromeRight, full: Boolean = chromeFull) {
        if (chromeLaidOut && chromeRight == right && chromeFull == full) return
        chromeLaidOut = true
        chromeRight = right
        chromeFull = full
        fun View.at(x: Int, y: Int, w: Int, h: Int) {
            layoutParams = (layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = if (right) geo.designW - x - w else x; topMargin = y; width = w; height = h
            }
        }
        val lead = if (right) Gravity.END else Gravity.START
        val trail = if (right) Gravity.START else Gravity.END
        clockTextView.gravity = lead or Gravity.CENTER_VERTICAL
        dateTextView.gravity = lead or Gravity.CENTER_VERTICAL
        micState.gravity = trail or Gravity.CENTER_VERTICAL
        // The Muse mark always holds the top left, so on the left the clock starts after it.
        val inset = if (right) 0 else ScreenGeometry.MARK_ROOM + CLOCK_AFTER_MARK
        clockTextView.at(30 + inset, 16, 300, 70)
        dateInline = null
        placeDate(animate = false)
        // At the trailing side, measured from the far edge (600 at 960).
        micState.at(geo.designW - 360, 82, 320, 40)

        // A full-column widget takes the clock's place.
        // Bottom on the call card's bottom edge, so in a call the two line up without the widget moving.
        geo.widgetBox(full).let { widgetCard.view.at(it.x, it.y, it.w, it.h) }
        applyClockVisibility()
    }

    /** The date sits beside the time while a widget is up (the column is busy), under it otherwise. */
    private var dateInline: Boolean? = null

    private fun placeDate(animate: Boolean = true) {
        if (!::dateTextView.isInitialized) return
        val inline = widgetCard.up
        val clockText = clockTextView.text.toString()
        val key = if (inline) "inline" else ""
        if (dateInline == inline && (dateTag == key)) return
        val moved = dateInline != null && dateInline != inline
        dateInline = inline
        dateTag = key
        val right = chromeRight
        val inset = if (right) 0 else ScreenGeometry.MARK_ROOM + CLOCK_AFTER_MARK
        fun apply() {
            val lp = dateTextView.layoutParams as FrameLayout.LayoutParams
            if (!inline) {
                lp.leftMargin = if (right) geo.designW - (34 + inset) - 300 else 34 + inset
                lp.topMargin = 84; lp.width = 300; lp.height = DATE_H
                dateTextView.gravity = (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            } else {
                // On the time's baseline, its end on the widget card's inner edge.
                val cm = clockTextView.paint.fontMetrics
                val dm = dateTextView.paint.fontMetrics
                val clockBase = 16 + (70 - (cm.descent - cm.ascent)) / 2f - cm.ascent
                // Not the fonts' baselines but a flat-bottomed digit's drawn bottom (round ones dip below the
                // line), so the two sit on one line to the pixel, in any language.
                val digits = "1"
                val cb = android.graphics.Rect().also { clockTextView.paint.getTextBounds(digits, 0, digits.length, it) }
                val db = android.graphics.Rect().also { dateTextView.paint.getTextBounds(digits, 0, digits.length, it) }
                val dateBase = clockBase + cb.bottom - db.bottom
                val h = DATE_H
                val dateTop = dateBase - ((h - (dm.descent - dm.ascent)) / 2f - dm.ascent)
                lp.leftMargin = if (right) geo.designW - geo.leftPaneX - geo.paneW else geo.leftPaneX + geo.paneW - 300
                lp.topMargin = kotlin.math.round(dateTop).toInt(); lp.width = 300; lp.height = h
                dateTextView.gravity = (if (right) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
                // Then, once both are laid out, close whatever is left between the drawn lines.
                val dip = cb.bottom - db.bottom
                dateTextView.post {
                    if (dateInline != true) return@post
                    val gap = (clockTextView.top + clockTextView.baseline + dip) - (dateTextView.top + dateTextView.baseline)
                    if (gap != 0) {
                        (dateTextView.layoutParams as FrameLayout.LayoutParams).topMargin += gap
                        dateTextView.requestLayout()
                    }
                }
            }
            dateTextView.layoutParams = lp
        }
        // While the clock is away (a drag, the talk card, a move) the date only changes place, once it
        // has faded out: moved while still fading, it would show at the new place for a moment.
        if (!animate || !moved || homeDragging || chromeMoving || talkLook || clockTextView.alpha < 1f) {
            if (!moved || dateTextView.alpha <= 0.01f) apply()
            else dateTextView.postDelayed({ if (dateInline == inline) apply() }, DATE_FADE_WAIT_MS)
            return
        }
        // Time and date go out and come back together: never one before the other.
        val pair = listOf(clockTextView, dateTextView)
        pair.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(140L).setStartDelay(0L).withEndAction(null).start() }
        clockTextView.postDelayed({
            apply()
            if (!homeDragging && !talkLook) pair.forEach { it.animate().alpha(1f).setDuration(260L).setStartDelay(0L).start() }
        }, 150L)
    }
    private var dateTag = ""

    /** The clock steps aside for a full widget, for the talk card where Muse stands under it, and for notices. */
    private fun applyClockVisibility() {
        val clockShown = if (chromeFull || talkLook || notices.up || ringCard.shown) View.INVISIBLE else View.VISIBLE
        clockTextView.visibility = clockShown
        dateTextView.visibility = clockShown
    }

    /** Moves the chrome to the other side with a quick fade out and back in. */
    private fun moveChrome(right: Boolean, full: Boolean) {
        if (chromeRight == right && chromeFull == full) return
        if (chromeMoving) return
        chromeMoving = true
        val views = listOf(clockTextView, dateTextView, micState)
        // Out where it was, then in where it goes: never a slide across the scene.
        views.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(320L).start() }
        clockTextView.postDelayed({
            chromeMoving = false
            // Read the wish again: a widget may have come or gone during the fade.
            layoutChrome(widgetCard.shown?.right ?: right, widgetCard.shown?.full ?: full)
            views.forEach { it.animate().alpha(1f).setDuration(480L).start() }
        }, 360L)
    }
    private var chromeMoving = false

    private var darkInk = false
    private var inkAnim: android.animation.ValueAnimator? = null

    /**
     * Over a bright part of the scene the clock turns a deep ink with a faint white halo;
     * over a dark part it is white with a soft shadow. No panel behind it, as on a phone's
     * lock screen. Re-read every few seconds, with a margin so it does not flicker.
     */
    private fun updateChromeInk() {
        if (opening.open) return
        if (!chromeLaidOut || standbyContainer.visibility != View.VISIBLE) return
        // A new room behind: decide afresh every second for a few seconds (its first frames may
        // still be coming), from that room alone, not from the colour the last room left.
        val key = room.sceneKey
        val nowMs = SystemClock.elapsedRealtime()
        if (key != inkSceneKey) { inkSceneKey = key; inkFreshUntil = nowMs + 3_000L }
        val fresh = nowMs < inkFreshUntil
        if (!fresh && System.currentTimeMillis() / 1000 % 3 != 0L) return
        // Read the scene where the clock stands now.
        val luma = when {
            chromeRight -> room.cornerLuma(geo.designW - 380, 0, geo.designW, 180, geo.designW, geo.designH)
            else -> room.cornerLuma(spaceW = geo.designW, spaceH = geo.designH)
        } ?: return setChromeInk(dark = false)
        // Deep ink only on a really bright wall (like the empty white room); white reads well elsewhere.
        setChromeInk(dark = chromeInkDark(luma, fresh, darkInk))
    }
    private var inkSceneKey = Long.MIN_VALUE
    private var inkFreshUntil = 0L

    private fun setChromeInk(dark: Boolean) {
        if (darkInk == dark) return
        darkInk = dark
        val ink = 0xFF262A33.toInt()
        val from = if (dark) 0f else 1f
        inkAnim?.cancel()
        inkAnim = android.animation.ValueAnimator.ofFloat(from, 1f - from).apply {
            duration = 900
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            val eval = android.animation.ArgbEvaluator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val text = eval.evaluate(t, Color.WHITE, ink) as Int
                // A close, strong edge in the opposite colour, so the time reads on any part of a room.
                val halo = eval.evaluate(t, CLOCK_SHADOW, CLOCK_HALO) as Int
                for (v in listOf(clockTextView, dateTextView)) {
                    v.setTextColor(text)
                    v.setShadowLayer(8f, 0f, 1f * (1f - t), halo)
                }
            }
            start()
        }
    }
    private lateinit var clockTextView: TextView
    /** Month, day and weekday, in the order and words of the device's language. */
    private val dateFormat by lazy {
        val locale = resources.configuration.locales[0]
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE"), locale)
    }
    private lateinit var dateTextView: TextView

    private val still = StillPicture(uiScope) { renderState(MuseRoomsRuntime.state.value) }
    private var resumed = false

    /**
     * This screen's sizes. Everything but the scene and muse.ai is laid out in design units
     * (960x480 or larger, see [ScreenGeometry]) and scaled to the screen; on a 960x480 screen
     * a design unit is a pixel.
     */
    private lateinit var geo: ScreenGeometry
    /** How far Muse moves right on the scene while a widget shows, in screen px (230 at 960x480). */
    private val widgetShiftPx: Float get() = geo.widgetShiftPx
    /** How far Muse moves left in a voice call: to the middle of the left pane (x 22-470 at 960x480). */
    private val callShiftPx: Float get() = geo.callShiftPx

    companion object {
        private const val SUSPENDED_TIP_MS = 5_000L
        private const val VOLUME_HUD_W = 300
        private const val VOLUME_HUD_MS = 1_600L
        /** The dark edge under the white clock, and the light one around the deep ink clock. */
        private const val CLOCK_SHADOW = 0xCC000000.toInt()
        private const val CLOCK_HALO = 0xF2FFFFFF.toInt()
        /** Bars that come and go change the window for a moment. */
        private const val FIT_SCREEN_MS = 700L
        private const val NOTICE_MAX_W = 840
        /** The date under or beside the time: one size everywhere. */
        private const val DATE_SIZE = 22
        /** A little more room between the Muse mark and the time than [ScreenGeometry.MARK_ROOM] keeps. */
        private const val CLOCK_AFTER_MARK = 8
        private const val DATE_H = 32
        /** Longer than the clock's fade out (160 ms) when a drag starts. */
        private const val DATE_FADE_WAIT_MS = 200L
        /** The light end of the working sweep on the mark. */
        private const val MARK_GLOW = 0xFF9BE3FF.toInt()
        private const val MARK_SWEEP_MS = 1800L
        /** Band centre (x, in the 44 px box) where it has not yet touched the mark and where it has left it. */
        private const val MARK_SWEEP_FROM = -60f
        private const val MARK_SWEEP_TO = 104f
        /** Slower than "working": trying to connect is a wait, not Muse at work. */
        private const val MARK_CONNECT_SWEEP_MS = 2600L
        /** Frames per sweep: enough for every display frame of the slower sweep (2.6 s at 60 Hz). */
        private const val MARK_SWEEP_FRAMES = 156
        private const val MARK_GREY = 0xFF8E949C.toInt()
        private const val MARK_GREY_GLOW = 0xFFF2F4F7.toInt()
        /** The mark while the mic is off, the same warm red as the device's light. */
        private const val MARK_MUTED = 0xFFFF5A5F.toInt()
        /** The mark while muted with the device's light turned off: grey, like the offline mark. */
        private const val MARK_QUIET = 0xFF8E949C.toInt()
        /** The top button: a press shorter than this rests; longer is the hardware's mute. */
        private const val REST_PRESS_MS = 800L
        /** How long Wi-Fi must stay away before the home screen says so in words. */
        private const val OFFLINE_WORDS_MS = 120_000L
        /**
         * Where the Echo Show 5's top (mic) button sits above the screen, in design units (screen
         * px on its 960x480 panel). Other devices have no such button where this points.
         */
        private const val MIC_BUTTON_X = 305
        private const val MIC_HINT_W = 260
        private val MIC_HINT_BG = 0xE61C1F26.toInt()
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private const val REQ_PERMISSIONS = 2001
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(io.github.muserooms.service.PreviewLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        geo = readScreenGeometry(this)
        ensureScreenUnlockedAndAwake()

        MuseRoomsRuntime.initialize(this)
        MuseRoomsService.start(this)

        blockLocalServiceWorkers()
        buildLayout()
        applyImmersiveFullscreen()
        window.decorView.post { applyImmersiveFullscreen() }
        requestRuntimePermissionsIfNeeded()

        // The mic level changes 25 times a second in a call; only the visualizer needs it,
        // so the rest of the screen renders only when something else changes.
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.copy(micRms = 0) }.distinctUntilChanged().collect { st ->
                renderState(st)
            }
        }
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.micRms }.distinctUntilChanged().collect { rms ->
                callScreen.setLevel(rms)
                if (markState == "listening" && markPulse == null && museMark.visibility == View.VISIBLE) drawMarkLevel(rms)
            }
        }
        uiScope.launch {
            RoomControls.background.collect { bg ->
                room.setScene(bg.file, bg.kind == SceneKind.VIDEO)
                // A new scene drops its state loop: choose it again for the new one.
                lastScenePhase = ""
                renderState(MuseRoomsRuntime.state.value)
            }
        }
        uiScope.launch { WidgetControls.widgets.collect { updateWidget(); questions.askWidgetHosts() } }
        uiScope.launch { PhoneNotices.shown.collect { wakeForNotices(it); renderNotices() } }
        uiScope.launch { PhoneNotices.icons.collect { renderNotices() } }
        uiScope.launch { MuseReadGate.question.collect { questions.askMuseReads(it) } }
        uiScope.launch { CallOut.card.collect { askCallOut(it) } }
        uiScope.launch { WakeWords.state.collect { settings.renderWakeWord(it); renderState(MuseRoomsRuntime.state.value) } }
        uiScope.launch { AppUpdater.notInstalled.collect { showCommandResult(getString(R.string.settings_update_not_installed)) } }
        uiScope.launch { VoiceRecorder.enrollment.session.collect { voiceCard.follow(it) } }
        uiScope.launch { WakeAsk.question.collect { consents.askWakeWord(it) } }
        uiScope.launch { RecordAsk.question.collect { q -> pinPad.drop(q); if (q != null) consents.askRecordCalls() else consents.dismissRecordCalls() } }
        // A newer version found: the standby pill says so, and the settings row follows.
        uiScope.launch {
            kotlinx.coroutines.flow.combine(AppUpdater.available, AppUpdater.working, AppUpdater.autoHour, AppUpdater.autoOn) { _, _, _, _ -> }
                .collect { settings.renderUpdate(); renderState(MuseRoomsRuntime.state.value) }
        }
        // A tap or "Hey Muse" while the device the owner set is away: the edge glows red once.
        uiScope.launch { MuseRoomsRuntime.talkRefused.collect { perimeterView.flash(MARK_MUTED) } }
        // A request that came during a call is asked about once the call is over.
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.callPhase == CallPhase.IDLE && !it.resting }.distinctUntilChanged().collect { free -> if (free) questions.askWidgetHosts() }
        }
        uiScope.launch { MuseBusy.at.collect { updateMuseMark(MuseRoomsRuntime.state.value, markShown) } }
        uiScope.launch {
            WidgetControls.shown.collect { shown ->
                // A widget asked for by name ("天気予報を表示して") comes forward over a look chosen earlier.
                if (shown != null && !opening.open) {
                    look.pick = null
                    look.side = null
                    look.centre = false
                    if (talkLook) setTalkLook(false)
                }
                // Asked for last: it takes the player's place.
                if (shown != null) callWidget.forgetPlayer()
                updateWidget()
            }
        }
        uiScope.launch { BluetoothMusic.putAway.collect { music.onPutAway(it) } }
        uiScope.launch { BluetoothMusic.stopping.collect { renderState(MuseRoomsRuntime.state.value) } }
        uiScope.launch { BluetoothMusic.state.collect { music.onState(it) } }
        uiScope.launch { BluetoothMusic.art.collect { nowPlaying.bind() } }
        uiScope.launch { BluetoothMusic.queueAsked.collect { music.onQueueAsked(it) } }
        uiScope.launch { BluetoothMusic.voicePaused.collect { music.onVoicePaused(it) } }
        uiScope.launch { BluetoothMusic.asked.collect { music.onAsked(it) } }
        uiScope.launch {
            io.github.muserooms.service.BrowserControls.allowed.collect { musePanel.showControl(it) }
        }
        uiScope.launch {
            io.github.muserooms.service.BrowserControls.control.collect {
                musePanel.setMuseWorking(it == io.github.muserooms.service.BrowserControls.Control.MUSE)
            }
        }
        uiScope.launch {
            SpaceControls.open.collect { req ->
                lastInteractionMs = SystemClock.elapsedRealtime()
                if (autoDimmed) restoreFromAutoDim()
                if (req != null) {
                    musePanel.open(req.url)
                } else {
                    // The page stays while the panel fades out, then goes.
                    musePanel.release(fadeMs = 420L)
                }
                renderState(MuseRoomsRuntime.state.value)
            }
        }
        uiScope.launch {
            RoomControls.cues.collect { cue ->
                lastInteractionMs = SystemClock.elapsedRealtime()
                if (autoDimmed) restoreFromAutoDim()
                when (cue) {
                    is RoomCue.Act -> room.playAction(cue.file)
                }
            }
        }
        clockJob = uiScope.launch {
            while (isActive) {
                updateClockText()
                autoDimTick()
                driftChrome()
                updateChromeInk()
                updateWidget()
                if (widgetCard.shown?.name == NOW_PLAYING_NAME || callWidget.playerShown) nowPlaying.bind()
                callWidget.refresh()
                if (System.currentTimeMillis() / 1000 % 30 == 0L) RoomControls.refreshTime()
                glass.refresh(force = true)
                // Wake on the next whole second, so the clock never runs late and the % checks hit.
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        ensureScreenUnlockedAndAwake()
        applyImmersiveFullscreen()
    }

    private fun ensureScreenUnlockedAndAwake() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        registerReceiver(volumeChanged, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
        renderState(MuseRoomsRuntime.state.value)
        applyImmersiveFullscreen()
        io.github.muserooms.kiosk.Kiosk.enter(this)
        MuseRoomsRuntime.refreshPermissions()
        val permissions = MuseRoomsRuntime.commandPermissions
        permissions.openSettings = ::openCommandSettings
        val command = permissions.takeOnReturn() ?: return
        uiScope.launch {
            val message = withContext(Dispatchers.IO) {
                command.retry(SystemClock.elapsedRealtime(), this@MainActivity) { name, params, owner ->
                    MuseRoomsRuntime.executeDeviceCommand(name, params, owner)
                }
            }
            showCommandResult(message)
        }
    }

    private fun openCommandSettings(command: CommandPermissions.Pending): Boolean {
        val intent = if (command.brightness) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(this, MediaAccessService::class.java).flattenToString(),
            )
        }
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showCommandResult(message: String) {
        commandBanner?.let { bannerLayer.removeView(it) }
        val banner = label(message, 23, true).apply {
            setTextColor(ink)
            background = roundedBg(mint, 25f)
            setPadding(24, 12, 24, 12)
            maxWidth = geo.designW - 96
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        commandBanner = banner
        val layout = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        layout.bottomMargin = 32
        bannerLayer.addView(banner, layout)
        banner.postDelayed({
            if (commandBanner === banner) {
                bannerLayer.removeView(banner)
                commandBanner = null
            }
        }, 5_000L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pinPad.isOpen) {
            pinPad.close()
            return
        }
        if (::settingsOverlay.isInitialized && settingsOverlay.visibility == View.VISIBLE) {
            setSettingsShown(false)
            return
        }
        if (::musePanel.isInitialized && musePanel.visibility == View.VISIBLE) {
            if (!musePanel.back()) SpaceControls.close()
            return
        }
        val st = MuseRoomsRuntime.state.value
        when (st.effectiveStage) {
            ScreenStage.CALL -> {
                MuseRoomsRuntime.hangupCall("back_button")
                return
            }
            ScreenStage.SETUP -> {
                if (st.setupOverrideStep != null && st.hasSdkToken && st.isPaired) {
                    MuseRoomsRuntime.openSetupStep(null)
                    return
                }
            }
            ScreenStage.STANDBY -> {
                // Ignore Back on STANDBY so the resident display never leaves the screen.
                return
            }
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        runCatching { unregisterReceiver(volumeChanged) }
        MuseRoomsRuntime.commandPermissions.openSettings = null
        resumed = false
        super.onPause()
        room.setActive(false)
    }

    private fun setSettingsShown(shown: Boolean) {
        settingsOverlay.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) owner.unlocked = false
        renderState(MuseRoomsRuntime.state.value)
    }

    override fun onDestroy() {
        if (::ringCard.isInitialized) ringCard.release()
        markPulse?.cancel()
        markPulse = null
        widgetCard.destroy()
        callWidget.destroy()
        questions.dismissHosts()
        io.github.muserooms.service.BrowserControls.bridge = null
        musePanel.release()
        room.release()
        callScreen.release()
        clockJob?.cancel()
        pickers.dismiss()
        uiScope.cancel()
        super.onDestroy()
    }

    /** Once the window has settled at a size the layout was not made for: makes it anew, for that size. */
    private val fitScreen = Runnable {
        val bars = rootFrame.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
        if (!isDestroyed && !bars && fitScreenGeometry(this, rootFrame.width, rootFrame.height)) recreate()
    }

    private fun applyImmersiveFullscreen() {
        window.insetsController?.let { ctrl ->
            ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        val needed = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), REQ_PERMISSIONS)
        } else {
            MuseRoomsRuntime.refreshPermissions()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MuseRoomsService.start(this)
        MuseRoomsRuntime.refreshPermissions()
    }

    private fun buildLayout() {
        rootFrame = FrameLayout(this).apply {
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                v.removeCallbacks(fitScreen)
                if (geo.misses(v.width, v.height)) v.postDelayed(fitScreen, FIT_SCREEN_MS)
            }
            setBackgroundColor(0xFF11172E.toInt())
        }
        // Tapping anywhere on the scene (outside the buttons) starts a call.
        room = RoomView(this, geo).apply {
            setOnClickListener {
                val st = MuseRoomsRuntime.state.value
                if (st.effectiveStage == ScreenStage.STANDBY && st.errorSeverity == ErrorSeverity.NONE &&
                    !st.hardwareMicMuted) {
                    MuseRoomsRuntime.startVoiceCall()
                }
                if (st.effectiveStage == ScreenStage.STANDBY && st.hardwareMicMuted) flashMicHint()
            }
        }
        room.onTap = { x -> onRoomTap(x) }
        // On the home screen a drag rests in one of three places: centre, or beside a side's widgets.
        room.snapStops = {
            val st = MuseRoomsRuntime.state.value
            // Elsewhere (a call, muse.ai) the scene springs back to where it rests.
            if (st.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || ringCard.holdsRoom()) listOf(room.restShift)
            else buildList {
                // The left stop is always there: with no widget yet, a widget says how to get one.
                add(widgetShiftPx)
                add(0f)
                add(-callShiftPx) // the talk card, where a call's captions go
            }
        }
        room.onSnap = snap@{ to ->
            if (MuseRoomsRuntime.state.value.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || ringCard.holdsRoom()) return@snap
            lastInteractionMs = SystemClock.elapsedRealtime()
            look.side = if (to > 0f) false else null
            look.centre = to == 0f
            setTalkLook(to < 0f)
            look.pick = null
            snapped = true
            updateWidget()
        }
        room.onDrag = { on -> if (!on || MuseRoomsRuntime.state.value.effectiveStage == ScreenStage.STANDBY) hideHomeForDrag(on) }
        rootFrame.addView(room, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        glass = RoomGlass(room, geo)
        standbyContainer = buildStandbyLayout()
        callWidget = CallWidget(this, geo, glass, fades, widgetPages, widgetCard, nowPlaying, music,
            conversing = { opening.open && MuseRoomsRuntime.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.videoCallEnabled } },
            onRoomDimmed = { museMark.visibility = View.GONE })  // the next render brings it back after
        callScreen = CallScreen(this, geo, uiScope, fades, callWidget, onTap = ::interruptIfSpeaking)
        setup = SetupScreen(this, geo, markBitmap(MUSE_BLUE, false), still, setupHost)
        suspendedPanel = buildSuspendedLayout()
        settingsOverlay = settings.build()

        perimeterView = PerimeterFrameView(this).apply {
            voiceLevel = { m ->
                if (m == PerimeterFrameView.SignalMode.SPEAKING) io.github.muserooms.service.VoiceLevel.current()
                else (MuseRoomsRuntime.state.value.micRms / 1800f).coerceIn(0f, 1f)
            }
        }
        dimScrimView = View(this).apply {
            setBackgroundColor(0x33000000)
            visibility = View.GONE
            isClickable = false
        }

        restShade = View(this).apply { visibility = View.GONE }
        rootFrame.addView(restShade, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(callWidget.scrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // One window for the talk card and the call's card, under both layers' contents: it follows
        // whichever is up, so a call started from the talk card keeps the same window.
        val cardLayer = FrameLayout(this)
        cardWindow = CardWindow(this, glass)
        geo.glass.let { cardLayer.place(cardWindow.view, it.x, it.y, it.w, it.h) }
        rootFrame.addView(cardLayer, canvasParams(cardLayer))
        rootFrame.addView(standbyContainer, canvasParams(standbyContainer))
        rootFrame.addView(callScreen.view, canvasParams(callScreen.view))
        val windowContents = listOf(
            CardWindow.Content(callScreen.view, callScreen.window.card),
            CardWindow.Content(standbyContainer, ringCard.view),
            CardWindow.Content(standbyContainer, talkCard),
        )
        rootFrame.viewTreeObserver.addOnPreDrawListener { cardWindow.follow(windowContents); true }
        // Over the call layer, not in it: the way out shows from the moment a call starts,
        // before the conversation card. At the screen's lower right, the card's corner.
        callScreen.window.corner.let { rootFrame.placeScaled(callScreen.hangUp, it.x, it.y, it.w, it.h) }
        rootFrame.addView(setup.view, canvasParams(setup.view))
        rootFrame.addView(suspendedPanel, canvasParams(suspendedPanel))
        musePanel = MuseWebPanel(this, geo) { SpaceControls.close() }.apply { visibility = View.GONE }
        // Muse reads and uses the page shown; each step counts as use, so the browser stays open.
        io.github.muserooms.service.BrowserControls.bridge = object : io.github.muserooms.service.BrowserControls.Bridge {
            override suspend fun eval(script: String): String? = withContext(Dispatchers.Main) {
                lastInteractionMs = SystemClock.elapsedRealtime()
                musePanel.eval(script)
            }
            override suspend fun back(): Boolean = withContext(Dispatchers.Main) {
                lastInteractionMs = SystemClock.elapsedRealtime()
                musePanel.isOpen && musePanel.back(fromMuse = true)
            }
            override suspend fun settle(maxMs: Long) = withContext(Dispatchers.Main) { musePanel.settle(maxMs) }
        }
        rootFrame.addView(musePanel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Muse's mark, top left on every screen; its colour tells online, offline or suspended.
        museMark = ImageView(this).apply {
            setImageBitmap(markBitmap(MUSE_BLUE, false))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        geo.mark.let { rootFrame.placeScaled(museMark, it.x, it.y, it.w, it.h) }
        micHint = buildMicHint()
        // Centred under the button: the pill is up to MIC_HINT_W wide.
        rootFrame.placeScaled(micHint, MIC_BUTTON_X - MIC_HINT_W / 2, 2, MIC_HINT_W, 46)
        volumeHud = buildVolumeHud()
        rootFrame.placeScaled(volumeHud, (geo.designW - VOLUME_HUD_W) / 2, 20, VOLUME_HUD_W, 48)
        museMark.contentDescription = getString(R.string.cd_settings)
        museMark.setOnClickListener {
            if (MuseRoomsRuntime.state.value.effectiveStage == ScreenStage.CALL) return@setOnClickListener
            lastInteractionMs = SystemClock.elapsedRealtime()
            openSettings()
        }
        // iPhone notices sit over the clock and over the mark, under the settings.
        notices = PhoneNoticeCards(this, geo, glass,
            onTouched = { lastInteractionMs = SystemClock.elapsedRealtime() },
            onDismiss = PhoneNotices::remove,
            onReleased = ::renderNotices,
            onUpChanged = {
                applyClockVisibility()
                // The scene pans for them, and back after.
                renderState(MuseRoomsRuntime.state.value)
            })
        notices.layer.translationX = standbyContainer.translationX
        rootFrame.addView(notices.layer, canvasParams(notices.layer))
        rootFrame.addView(settingsOverlay, canvasParams(settingsOverlay))
        rootFrame.addView(perimeterView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(dimScrimView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        bannerLayer = FrameLayout(this)
        rootFrame.addView(bannerLayer, canvasParams(bannerLayer))

        setContentView(rootFrame)
        updateClockText()
    }

    private val ink = 0xFF141414.toInt()

    /**
     * For a full-screen layer: lays [layer] out at the design size and scales it to fill the
     * screen from its top left corner. At a scale of 1 it simply fills the screen.
     */
    private fun canvasParams(layer: View): FrameLayout.LayoutParams {
        if (geo.scale == 1f) return FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        layer.scaleTo(geo.scale)
        return FrameLayout.LayoutParams(geo.designW, geo.designH)
    }

    /** Places [view] on the screen-sized root at a design-unit box, drawn at the screen's scale. */
    private fun FrameLayout.placeScaled(view: View, x: Int, y: Int, w: Int, h: Int) {
        view.scaleTo(geo.scale)
        addView(view, FrameLayout.LayoutParams(w, h).apply { leftMargin = geo.px(x); topMargin = geo.px(y) })
    }

    private fun View.scaleTo(scale: Float) {
        if (scale == 1f) return
        pivotX = 0f
        pivotY = 0f
        scaleX = scale
        scaleY = scale
    }

    // Our own volume display: the hardware keys change the media volume without Android's panel.
    private lateinit var volumeHud: FrameLayout
    private lateinit var volumeFill: View
    private val hideVolumeHud = Runnable { volumeHud.animate().alpha(0f).setDuration(360L).start() }
    private val volumeChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return
            // The call turning the music down or back up is not shown; a change from the phone is,
            // and Muse's voice follows it.
            if (io.github.muserooms.service.CallVolume.selfChange()) return
            if (!io.github.muserooms.service.CallVolume.ducked) io.github.muserooms.service.CallVolume.syncVoice(context)
            showVolumeHud()
        }
    }

    /**
     * Points at the device's top (mic) button, like a hardware-button hint on a tablet: shown
     * only when talking is wanted and the mic is off. A small pill under the top edge with a
     * notch pointing up at the button.
     */
    private lateinit var micHint: LinearLayout
    private var micHintUntil = 0L
    private val micHintTick = Runnable { updateMicHint(MuseRoomsRuntime.state.value) }

    private fun buildMicHint() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        alpha = 0f
        visibility = View.GONE
        addView(ImageView(context).apply {
            setImageBitmap(Bitmap.createBitmap(18, 9, Bitmap.Config.ARGB_8888).also { b ->
                val path = Path().apply { moveTo(0f, 9f); lineTo(9f, 0f); lineTo(18f, 9f); close() }
                Canvas(b).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MIC_HINT_BG })
            })
        }, LinearLayout.LayoutParams(18, 9))
        addView(label(getString(R.string.mic_hint_press), 17, true).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundedBg(MIC_HINT_BG, 17f, 0, 0)
            setPadding(18, 0, 18, 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 34))
    }

    private fun flashMicHint() {
        micHintUntil = SystemClock.uptimeMillis() + 3_000L
        updateMicHint(MuseRoomsRuntime.state.value)
    }

    private fun updateMicHint(st: MuseRoomsUiState) {
        if (!::micHint.isInitialized) return
        val now = SystemClock.uptimeMillis()
        val inCall = st.effectiveStage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE
        val show = st.hardwareMicMuted && (inCall || now < micHintUntil)
        micHint.removeCallbacks(micHintTick)
        if (show && !inCall) micHint.postDelayed(micHintTick, micHintUntil - now + 20L)
        if (!st.hardwareMicMuted) micHintUntil = 0L
        micHint.fadeTo(show, ms = 300L)
    }

    private fun buildVolumeHud() = FrameLayout(this).apply {
        alpha = 0f
        background = roundedBg(0xD11C1F26.toInt(), 24f, 0x1FFFFFFF, 1)
        elevation = 12f
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_volume)
            alpha = 0.92f
        }, FrameLayout.LayoutParams(26, 26).apply { leftMargin = 18; topMargin = 11 })
        val trackW = VOLUME_HUD_W - 62 - 22
        addView(View(context).apply { background = roundedBg(0x38FFFFFF, 3f, 0, 0) },
            FrameLayout.LayoutParams(trackW, 6).apply { leftMargin = 62; topMargin = 21 })
        volumeFill = View(context).apply { background = roundedBg(0xFFFFFFFF.toInt(), 3f, 0, 0) }
        addView(volumeFill, FrameLayout.LayoutParams(0, 6).apply { leftMargin = 62; topMargin = 21 })
    }

    private fun showVolumeHud() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val level = MuseRoomsRuntime.echoPhone?.takeIf { it.talking }?.loudness?.level
            ?: (io.github.muserooms.service.CallVolume.musicIndex(audio).toFloat() /
                io.github.muserooms.service.CallVolume.top(audio))
        val trackW = VOLUME_HUD_W - 62 - 22
        val target = (trackW * level).toInt()
        val lp = volumeFill.layoutParams as FrameLayout.LayoutParams
        if (volumeHud.alpha < 0.05f) {
            lp.width = target
            volumeFill.layoutParams = lp
        } else {
            android.animation.ValueAnimator.ofInt(lp.width, target).apply {
                duration = 160L
                addUpdateListener { lp.width = it.animatedValue as Int; volumeFill.layoutParams = lp }
                start()
            }
        }
        volumeHud.removeCallbacks(hideVolumeHud)
        volumeHud.animate().alpha(1f).setDuration(200L).start()
        volumeHud.postDelayed(hideVolumeHud, VOLUME_HUD_MS)
    }

    private var restKeyDown = 0L
    private var restKeyMuted = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The top (mic) button, remapped from POWER to F12 by the device's gating.kl. Holding it
        // mutes the mic in hardware; a short press while the mic is on rests or wakes the screen.
        if (event.keyCode == KeyEvent.KEYCODE_F12) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                restKeyDown = event.eventTime
                restKeyMuted = MuseRoomsRuntime.state.value.hardwareMicMuted
            } else if (event.action == KeyEvent.ACTION_UP && restKeyDown != 0L) {
                val short = event.eventTime - restKeyDown < REST_PRESS_MS
                android.util.Log.i("MuseRoomsRest", "top button held ${event.eventTime - restKeyDown} ms (muted at press: $restKeyMuted)")
                restKeyDown = 0L
                // A short press rests or wakes the screen, mic on or not. While muted the device also
                // turns its red light off and keeps the mic cut: muted and asleep.
                if (short) toggleRest()
            }
            return true
        }
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!up && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) {
            // On the phone the keys are the caller's volume.
            val phone = MuseRoomsRuntime.echoPhone?.takeIf { it.talking }
            phone?.loudness?.step(up)
            // While a call has the music down, the key moves the level it comes back to.
            if (phone == null && !io.github.muserooms.service.CallVolume.step(this, up)) {
                getSystemService(AudioManager::class.java)?.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                io.github.muserooms.service.CallVolume.syncVoice(this)
            }
            showVolumeHud()
        }
        return true
    }

    private fun toggleRest() {
        val st = MuseRoomsRuntime.state.value
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (st.resting) MuseRoomsRuntime.setResting(false)
        else if (st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) MuseRoomsRuntime.setResting(true)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && MuseRoomsRuntime.state.value.resting) {
            // A touch while resting only wakes the screen.
            autoDimmed = false
            MuseRoomsRuntime.setResting(false)
            lastInteractionMs = SystemClock.elapsedRealtime()
            swallowTouch = true
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lastInteractionMs = SystemClock.elapsedRealtime()
            if (autoDimmed) {
                // The touch that wakes the screen from auto night mode does nothing else.
                restoreFromAutoDim()
                swallowTouch = true
                return true
            }
        }
        if (swallowTouch) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                swallowTouch = false
            }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun buildSuspendedLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        // The lake and its veil, used when Muse has not saved a "sleeping" clip of its own.
        suspendedBackdrop = FrameLayout(context).apply {
            addView(ImageView(context).apply {
                setImageResource(R.drawable.lake)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, MATCH_PARENT, MATCH_PARENT)
            addView(View(context).apply { setBackgroundColor(0xC209152D.toInt()) }, MATCH_PARENT, MATCH_PARENT)
        }
        addView(suspendedBackdrop, MATCH_PARENT, MATCH_PARENT)
        // A calm status page: one clear line and a short hint; the mark at top left shows the state.
        suspendedTitle = label(getString(R.string.suspended_title), 34, true).apply { letterSpacing = 0.01f }
        suspendedHint = label(getString(R.string.suspended_hint), 20).apply { alpha = 0.65f }
        // A little below the middle, as at 960x480.
        val mid = (geo.designH - ScreenGeometry.DESIGN_H) / 2
        place(suspendedTitle, 0, mid + 186, geo.designW, 50)
        place(suspendedHint, 0, mid + 244, geo.designW, 32)
        // Over Muse's sleeping clip the words stay away until a tap, then leave on their own.
        suspendedTip = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xC22A2C31.toInt())
            setPadding(0, 32, 0, 0)
            alpha = 0f
            // A soft white title over a light grey hint, a little below the middle.
            addView(label(getString(R.string.suspended_title), 30).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFFF4F5F7.toInt())
                letterSpacing = 0.02f
            }, LinearLayout.LayoutParams(MATCH_PARENT, 44))
            addView(label(getString(R.string.suspended_hint), 18).apply {
                setTextColor(0xFFD9DCE2.toInt())
                letterSpacing = 0.02f
            }, LinearLayout.LayoutParams(MATCH_PARENT, 28).apply { topMargin = 14 })
        }
        addView(suspendedTip, MATCH_PARENT, MATCH_PARENT)
        setOnClickListener {
            if (!sleepLook) return@setOnClickListener
            removeCallbacks(hideSuspendedTip)
            suspendedTip.animate().alpha(1f).setDuration(450L).start()
            postDelayed(hideSuspendedTip, SUSPENDED_TIP_MS)
        }
    }

    /** With Muse's own sleeping clip the room alone says it: no lake, no words, just the faint mark. */
    private fun setSleepLook(on: Boolean) {
        if (on == sleepLook) return
        sleepLook = on
        val v = if (on) View.GONE else View.VISIBLE
        listOf(suspendedBackdrop, suspendedTitle, suspendedHint).forEach { it.visibility = v }
        suspendedPanel.removeCallbacks(hideSuspendedTip)
        suspendedTip.alpha = 0f
    }

    // The room (RoomView) sits behind this; standby only adds the clock and a few quiet controls.
    private fun buildStandbyLayout() = FrameLayout(this).apply {
        fun TextView.soften() = setShadowLayer(8f, 0f, 1f, CLOCK_SHADOW)
        // Always the small clock at the top left: there is always a room behind it.
        clockTextView = label("", 60).apply {
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.03f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            soften()
        }
        place(clockTextView, 40, 22, 520, 140)
        dateTextView = label("", DATE_SIZE).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            soften()
        }
        place(dateTextView, 48, 158, 500, 40)
        talk = label("", 19, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            // Room for a long notice on its one line: the screen less the margins of the mark and clock.
            maxWidth = NOTICE_MAX_W
            visibility = View.GONE
        }
        // At the bottom centre, away from the clock; only as wide as its words.
        addView(talk, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 52,
            Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = 28 })
        // A widget Muse made sits under the small clock; Muse moves over on the scene to make room.
        buildCards()
        geo.widgetBox(full = false).let { place(widgetCard.view, it.x, it.y, it.w, it.h) }
        // The talk card: where a call's captions sit, with the last conversation and a tap to talk.
        // Its window is [cardWindow], shared with the call: a call started here keeps the same window.
        talkCard = FrameLayout(context).apply {
            visibility = View.GONE
            setOnClickListener {
                val st = MuseRoomsRuntime.state.value
                if (st.effectiveStage == ScreenStage.STANDBY && st.errorSeverity == ErrorSeverity.NONE && !st.hardwareMicMuted) {
                    val wasOpen = opening.open
                    val wasFromTalk = callFromTalkMs
                    opening.open = true // straight to the captions, as after a tap in a call
                    // The card is already where the call's card goes: it becomes that card in place.
                    callFromTalkMs = SystemClock.elapsedRealtime()
                    // Refused (just hung up, or the phone is away): nothing changes, so neither does the card.
                    if (!MuseRoomsRuntime.startVoiceCall()) {
                        opening.open = wasOpen
                        callFromTalkMs = wasFromTalk
                    }
                }
                if (st.effectiveStage == ScreenStage.STANDBY && st.hardwareMicMuted) flashMicHint()
            }
        }
        talkText = LastTalkView(context, label("", 22).apply {
            setLineSpacing(0f, 1.25f)
            setTextColor(Color.WHITE)
            setPadding(0, 24, 0, 0)
        }, CAPTION_FADE_PX) { talkCard.performClick() }
        // From the card's top edge, so old lines fade out inside it.
        talkCard.addView(talkText, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(24, 0, 24, 76) })
        talkHint = label("", 19, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(0xD9FFFFFF.toInt())
        }
        talkCard.addView(talkHint, FrameLayout.LayoutParams(MATCH_PARENT, 52, Gravity.BOTTOM).apply { setMargins(24, 0, 24, 14) })
        val window = geo.glass
        place(talkCard, window.x, window.y, window.w, window.h)
        // A call, in the same window; over the talk card.
        ringCard = RingCard(this@MainActivity, window, uiScope, markBitmap(Color.WHITE, false), ringHost) { still.bitmap }
        place(ringCard.view, window.x, window.y, window.w, window.h)
        geo.widgetBox(full = false).let { place(widgetCard.dots, it.right + 4, it.y, 12, it.h) }
        micState = label("", 17, true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        place(micState, geo.designW - 360, 82, 320, 40)
        // Night mode turns on by itself after a while untouched, and settings open from the Muse
        // mark at top left, so the home screen has no buttons.
    }

    /** Makes the widget card, the music card on it, and what chooses between them. */
    private fun buildCards() {
        widgetPages = WidgetPages(this, uiScope, geo.paneW, onGone = ::replaceWidgetPage, onBroken = WidgetControls::refresh)
        nowPlaying = NowPlayingCard(this, geo.widgetBox(full = false), PhoneMusic, uiScope, { lastInteractionMs }) {
            lastInteractionMs = SystemClock.elapsedRealtime()
        }
        music = MusicFront(PhoneMusic, MuseWidgets, home, look, nowPlaying, cacheDir, uiScope, SystemClock::elapsedRealtime)
        val own = OwnWidgets(cacheDir, { MuseRoomsRuntime.state.value.pinnedNotice }) { getString(it) }
        widgetStack = WidgetStack(MuseWidgets, music::entry, own::memo, own::howTo)
        widgetCard = WidgetCard(this, glass, widgetPages, nowPlaying,
            onTap = { x -> onRoomTap(x * geo.scale) },
            onFlip = { dir -> widgets.flip(dir) },
            onUpChanged = { placeDate(); placeNotice() })
        widgets = StandbyWidgets(home, chrome, look, widgetStack, music, widgetCard)
    }

    /** What the cards see of this screen and ask of it. */
    private val home = object : HomeScreen {
        override val state get() = MuseRoomsRuntime.state.value
        override val callEngaged get() = opening.open
        override val ringShown get() = ringCard.shown
        override val talkLook get() = this@MainActivity.talkLook
        override val clear get() = !musePanel.isOpen && (talk.visibility != View.VISIBLE || !realNoticeShown)
        override val widgetShown get() = widgetCard.shown
        override var lastInteractionMs
            get() = this@MainActivity.lastInteractionMs
            set(value) { this@MainActivity.lastInteractionMs = value }
        override val pillTrace get() = "pill=${talk.visibility == View.VISIBLE}/music=$musicNoticeShown/real=$realNoticeShown"
        override fun leaveTalkLook() = setTalkLook(false)
        override fun updateWidget() = this@MainActivity.updateWidget()
        override fun render(st: MuseRoomsUiState) = renderState(st)
        override fun showPlayerInCall() = callWidget.showPlayer()
        override fun putPlayerAwayInCall() = callWidget.putPlayerAway()
        override fun postDelayed(what: Runnable, ms: Long) { rootFrame.postDelayed(what, ms) }
        override fun removeCallbacks(what: Runnable) { rootFrame.removeCallbacks(what) }
    }

    private val chrome = object : HomeChrome {
        override val dragging get() = homeDragging || dragSettling()
        override fun move(right: Boolean, full: Boolean) = moveChrome(right, full)
        override fun applyClockVisibility() = this@MainActivity.applyClockVisibility()
    }

    private lateinit var glass: CardGlass

    /** What the call card asks of this screen. */
    private val ringHost = object : RingHost {
        override fun touched() = this@MainActivity.touched()
        override fun withOwner(question: Any, action: () -> Unit) { owner.withOwner(question, action = action) }
        override fun wake() = wakeForPhone()
        override fun callComes() { wakeForPhone(); rootFrame.post { uncoverCall() } }
        // A widget's question may have waited for the call to end.
        override fun callEnds() { rootFrame.post { questions.askWidgetHosts() } }
        override fun noCall() = restAfterPhone()
        override fun leaveTalkLook() = setTalkLook(false)
        override fun shownChanged() {
            applyClockVisibility()
            updateWidget()
            renderNotices()
            renderState(MuseRoomsRuntime.state.value)
        }
    }

    private val setupHost = object : SetupHost {
        override val pinIsSet get() = ownerPin.isSet
        override fun touched() = this@MainActivity.touched()
        override fun enterToken() = tokenDialog.show()
        override fun setNewPin(onSet: () -> Unit) = owner.setNewPin(onSet)
    }

    private fun updateWidget() {
        if (::widgets.isInitialized) widgets.update()
    }

    /** The notice line names the track: it gives way to a widget, unlike a real notice. */
    private var musicNoticeShown = false
    private var realNoticeShown = false

    /** The owner slid Muse left to the talk card: the last conversation, and a tap talks. */
    private var talkLook = false
    private lateinit var talkCard: FrameLayout
    private lateinit var talkText: LastTalkView
    private lateinit var talkHint: TextView

    private fun setTalkLook(on: Boolean) {
        if (talkLook == on) return
        talkLook = on
        if (on) {
            talkText.show(emphasiseLatest(callScreen.lastTalk))
            talkHint.text = getString(R.string.talk_card_hint, MuseRoomsRuntime.state.value.museName.ifBlank { getString(R.string.ring_muse_name) })
            // Alone it stands in the middle, else under the last conversation.
            val alone = callScreen.lastTalk.isBlank()
            talkHint.gravity = if (alone) Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.START
            (talkHint.layoutParams as FrameLayout.LayoutParams).let { lp ->
                lp.gravity = if (alone) Gravity.CENTER_VERTICAL else Gravity.BOTTOM
                lp.bottomMargin = if (alone) 0 else 14
                talkHint.layoutParams = lp
            }
            talkCard.translationX = 60f
            talkCard.alpha = 0f
            talkCard.visibility = View.VISIBLE
            talkCard.animate().translationX(0f).alpha(1f).setDuration(520L).setStartDelay(120L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).withEndAction(null).start()
        } else {
            talkCard.animate().translationX(60f).alpha(0f).setDuration(320L).setStartDelay(0L)
                .withEndAction { talkCard.visibility = View.GONE }.start()
            // The clock faded out for the talk card; bring it back, or it stays invisible until the next move.
            if (!chromeMoving) listOf(clockTextView, dateTextView, micState).forEach {
                it.animate().alpha(1f).setDuration(420L).setStartDelay(0L).start()
            }
        }
        applyClockVisibility()
        renderState(MuseRoomsRuntime.state.value)
    }
    private var homeDragging = false
    private var settleUntil = 0L
    /** A swipe has just picked where the scene rests ([RoomView.onSnap] comes before the drag ends). */
    private var snapped = false
    private fun dragSettling() = SystemClock.uptimeMillis() < settleUntil

    /** Shows [PhoneNotices.shown] on the home screen only, out of the way of a drag, the talk card and a call. */
    private fun renderNotices() {
        if (!::notices.isInitialized) return
        val st = MuseRoomsRuntime.state.value
        // In a conversation with Muse too: a notice comes first, over the call's side of the screen.
        val home = st.effectiveStage == ScreenStage.STANDBY && !talkLook && !ringCard.shown && !homeDragging
        val allowed = (home || st.effectiveStage == ScreenStage.CALL) &&
            settingsOverlay.visibility != View.VISIBLE && !musePanel.isOpen
        notices.show(if (allowed) PhoneNotices.shown.value else emptyList(), PhoneNotices.icons.value,
            right = chromeRight, columnFree = widgetCard.shown == null)
    }

    /** A call begins: what lies over its card goes, or nobody could see who calls, answer or hang up. */
    private fun uncoverCall() {
        if (musePanel.isOpen) SpaceControls.close()
        closeCovers()
    }

    /** The settings, the passcode pad and open questions; a question left like this counts as not answered. */
    private fun closeCovers() {
        pinPad.close()
        if (settingsOverlay.visibility == View.VISIBLE) setSettingsShown(false)
        pickers.dismiss()
        cards.dismissAll()
    }

    /** While the owner drags the scene, the clock and the widget step aside; they come back once it rests. */
    private fun hideHomeForDrag(on: Boolean) {
        homeDragging = on
        renderNotices()
        val chrome = listOf(clockTextView, dateTextView, micState)
        if (on) {
            chrome.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(160L).setStartDelay(0L).start() }
            // The widget goes away outright once a drag starts; where the scene comes to rest
            // decides what shows next, and it comes in fresh.
            widgetCard.slide(false)
            widgetCard.dots.visibility = View.GONE
            return
        }
        // A swipe that came to a stop shows its widget now, in step with the talk card on the other side.
        if (snapped) {
            snapped = false
            settleUntil = 0L
            updateWidget()
        } else {
            settleUntil = SystemClock.uptimeMillis() + 480L
        }
        // After the slide settles; a side change moves the clock on its own fade.
        clockTextView.postDelayed({
            if (homeDragging) return@postDelayed
            if (!chromeMoving && !talkLook) chrome.forEach { it.animate().alpha(1f).setDuration(420L).setStartDelay(0L).start() }
            updateWidget()
            glass.refresh(force = true)
        }, 520L)
    }

    /** The microphone is off while Muse speaks, so a tap on the screen is how to cut in. */
    private fun interruptIfSpeaking() {
        if (MuseRoomsRuntime.state.value.callPhase == CallPhase.SPEAKING) MuseRoomsRuntime.bargeInCall()
    }

    /**
     * A tap on Muse starts a call; a tap to either side pans the camera to that side's
     * widget, and a second tap there (or a minute untouched) brings the view back.
     */
    private fun onRoomTap(x: Float) {
        lastInteractionMs = SystemClock.elapsedRealtime()
        val st = MuseRoomsRuntime.state.value
        if (st.effectiveStage == ScreenStage.CALL && opening.open) {
            interruptIfSpeaking()
            return
        }
        if (st.effectiveStage == ScreenStage.CALL && !opening.open) {
            opening.open = true
            renderState(st)
            return
        }
        if (st.effectiveStage != ScreenStage.STANDBY) return
        val (l, r) = room.characterSpan()
        if (x in l..r) {
            room.performClick()
            return
        }
        if (ringCard.holdsRoom()) return
        val right = x > r
        // The right is the talk card unless a right widget is up; a tap on the other side leaves it.
        if (talkLook || (right && WidgetControls.forSide(true, System.currentTimeMillis(), java.time.LocalTime.now()) == null)) {
            look.side = null
            look.centre = talkLook
            setTalkLook(!talkLook && right)
            updateWidget()
            return
        }
        look.side = when {
            look.side == right -> null // a second tap on the same side brings the view back
            (if (right) WidgetControls.forSide(true, System.currentTimeMillis(), java.time.LocalTime.now())
            else widgetStack.left(System.currentTimeMillis(), java.time.LocalTime.now())) != null -> right
            else -> look.side
        }
        if (look.side != null) look.centre = false
        updateWidget()
    }

    /** The notice at the bottom centre; beside a widget in the middle of the free side, not under the card. */
    private fun placeNotice() {
        val lp = talk.layoutParams as FrameLayout.LayoutParams
        // Centred, so a margin moves it by its whole width: from the screen's middle to the pane's.
        val aside = geo.rightPaneX + geo.paneW / 2 - geo.designW / 2
        val (left, right) = when {
            !widgetCard.up -> 0 to 0
            widgetCard.outward() > 0f -> 0 to aside
            else -> aside to 0
        }
        if (lp.leftMargin == left && lp.rightMargin == right) return
        lp.leftMargin = left
        lp.rightMargin = right
        talk.layoutParams = lp
        talk.maxWidth = if (widgetCard.up) geo.paneW else NOTICE_MAX_W
        // On the screen already: it fades in at its new place.
        if (fades.target(talk) == true && talk.visibility == View.VISIBLE) {
            talk.alpha = 0f
            talk.animate().alpha(1f).setDuration(420L).start()
        }
    }

    private val pageCrashes = PageCrashes()

    /** The widget's page is of no use any more: it goes, and loads again in a new one after a moment. */
    private fun replaceWidgetPage(gone: android.webkit.WebView) {
        val standby = widgetCard.letGo(gone)
        val call = callWidget.letGo(gone)
        (gone.parent as? ViewGroup)?.removeView(gone)
        gone.destroy()
        rootFrame.postDelayed({
            if (isDestroyed) return@postDelayed
            if (standby) widgetCard.reload()
            if (call) callWidget.reload()
        }, pageCrashes.wait(SystemClock.elapsedRealtime()))
    }

    /** Nudges the clock and buttons by a few pixels each minute so nothing burns in. */
    private fun driftChrome() {
        if (System.currentTimeMillis() / 1000 % 60 != 0L) return
        val shifts = listOf(0f to 0f, 3f to -2f, -2f to 3f, 2f to 2f, -3f to -3f)
        chromeDrift = (chromeDrift + 1) % shifts.size
        val (x, y) = shifts[chromeDrift]
        // Slowly, never a jump: a sideways step of a few pixels reads as the screen jerking.
        standbyContainer.animate().translationX(x).setDuration(2000).setStartDelay(0L).start()
        // The notices sit outside the standby layout, over the widget column: they move with it.
        if (::notices.isInitialized) notices.layer.animate().translationX(x).setDuration(2000).setStartDelay(0L).start()
        dateTextView.animate().translationY(y).setDuration(2000).start()
        clockTextView.animate().translationY(y).setDuration(2000).start()
    }

    private fun View.fadeTo(show: Boolean, ms: Long = 420L, rise: Float = 0f) = fades.fade(this, show, ms, rise)

    /** When a tap on the talk card started a call, so its card turns into the call's card in place. */
    private var callFromTalkMs = 0L

    private val ownerPin by lazy { io.github.muserooms.service.OwnerPin.of(this) }
    private val restTime by lazy { RestTime(getSharedPreferences("display", MODE_PRIVATE)) }

    // The settings and the questions to the owner, over the other screens. Each is made once, when first needed.
    private val touched: () -> Unit = { lastInteractionMs = SystemClock.elapsedRealtime() }
    private val cards by lazy { MuseCards(this, geo.scale, touched) }
    private val pinPad by lazy {
        PinPad(this, rootFrame, geo, uiScope, { markBitmap(MUSE_BLUE, false) }, touched) { questions.askWidgetHosts() }
    }
    private val owner by lazy {
        OwnerGate(this, ownerPin, pinPad, { MuseRoomsRuntime.state.value }) {
            if (settingsOverlay.visibility == View.VISIBLE) settings.render(MuseRoomsRuntime.state.value)
        }
    }
    private val pickers by lazy { SettingsPickers(this, uiScope) }
    private val questions: OwnerQuestions by lazy {
        OwnerQuestions(this, cards, owner, pinPad, uiScope, { pickers.isShowing }, ::wakeForQuestion)
    }
    private val consents by lazy { ConsentCards(this, cards, owner, ::wakeForQuestion) }
    private val voiceCard by lazy { VoiceCard(this, cards, uiScope) }
    private val tokenDialog by lazy { TokenDialog(this) }
    private val settings: SettingsScreen by lazy {
        SettingsScreen(this, geo, uiScope, settingsHost, cards, pickers, tokenDialog, owner, ownerPin, restTime, appBadges)
    }
    private val settingsHost = object : SettingsHost {
        override fun touched() = this@MainActivity.touched()
        // Through setSettingsShown, so the room (paused under the settings) plays again.
        override fun close() = setSettingsShown(false)
        override fun message(text: String) = showCommandResult(text)
        override fun askRecordCalls() = consents.askRecordCalls()
    }
    private val appBadges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = appBadge(app, name, icon, letterSize, radius)
        override fun fill(badge: FrameLayout, icon: Bitmap) {
            badge.findViewWithTag<ImageView>(NOTICE_ICON)?.let { if (it.drawable == null) showNoticeIcon(it, icon) }
        }
    }

    /** Opens the settings for the owner; [then] turns to what they came for. */
    private fun openSettings(then: () -> Unit = {}) = owner.withOwner {
        owner.unlocked = true
        settings.render(MuseRoomsRuntime.state.value)
        setSettingsShown(true)
        then()
    }

    /** Muse is asked to call someone: the call card asks the owner, who answers there or by voice. */
    private fun askCallOut(card: CallOut.Card?) {
        pinPad.drop(card)
        OwnerAsk.callTarget = null
        if (card != null && !card.placing) {
            wakeForQuestion()
            // The card is under a web page.
            if (musePanel.isOpen) SpaceControls.close()
            // A yes said aloud needs an owner no PIN is needed for.
            OwnerAsk.callTarget = { yes -> if (!yes || owner.trusted()) CallOut.answer(card, yes) }
        }
        renderState(MuseRoomsRuntime.state.value)
        if (card == null) questions.askWidgetHosts()
    }

    private fun updateNotice(): String =
        AppUpdater.available.value?.let { getString(R.string.standby_update_available, it.version) } ?: ""

    private fun updateClockText() {
        if (!::clockTextView.isInitialized) return
        val now = MuseRoomsRuntime.state.value.previewTime ?: LocalDateTime.now()
        val timeText = TIME_FMT.format(now)
        val dateText = dateFormat.format(now)
        if (clockTextView.text.toString() != timeText) {
            clockTextView.text = timeText
        }
        if (dateTextView.text.toString() != dateText) {
            dateTextView.text = dateText
        }
    }

    private var lastAppliedDimBrightness: Boolean? = null
    // The error the red frame last flashed for, and when it started.
    private var errorFrameKey: String? = null
    private var lastPreviewTime: LocalDateTime? = null
    private var errorFrameSinceMs = 0L

    // Auto night mode: dim after the standby screen has been idle for a while.
    private var lastInteractionMs = SystemClock.elapsedRealtime()
    private var autoDimmed = false
    /** The notices on screen, so only a new one wakes the screen. */
    private var noticeUidsSeen = emptySet<Int>()
    /** A notice, a ringing iPhone or a question woke the screen from rest: whether that rest listened for "Hey Muse", and when. */
    private var phoneWokeRest: Boolean? = null
    private var phoneWokeAt = 0L

    /** The phone has something to show: the screen wakes from rest. */
    private fun wakeForPhone() {
        val st = MuseRoomsRuntime.state.value
        if (!st.resting) return
        phoneWokeRest = st.restListens
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        phoneWokeAt = lastInteractionMs
        MuseRoomsRuntime.setResting(false)
    }

    /** The same for a question to the owner, once it shows. One that comes while a notice has the screen awake does not end that rest either. */
    private fun wakeForQuestion() {
        if (MuseRoomsRuntime.state.value.resting) return wakeForPhone()
        val untouched = phoneWokeRest != null && lastInteractionMs == phoneWokeAt
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (untouched) phoneWokeAt = lastInteractionMs
    }

    /**
     * Once the notices and the questions are gone and nobody rings any more, the screen goes back to the
     * rest it was in, unless somebody touched it since.
     */
    private fun restAfterPhone() {
        val listens = phoneWokeRest ?: return
        val st = MuseRoomsRuntime.state.value
        if (noticeUidsSeen.isNotEmpty() || st.callFace != null || st.museCalling || st.museConnecting || CallOut.card.value != null || covered()) return
        phoneWokeRest = null
        if (lastInteractionMs == phoneWokeAt && !st.resting &&
            st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) {
            autoDimmed = listens
            MuseRoomsRuntime.setResting(true, listens = listens)
        }
    }

    /** A new notice wakes the screen from rest, once. */
    private fun wakeForNotices(list: List<io.github.muserooms.service.PhoneNotice>) {
        val ids = list.mapTo(HashSet()) { it.uid }
        val fresh = !noticeUidsSeen.containsAll(ids)
        noticeUidsSeen = ids
        if (fresh) wakeForPhone() else if (ids.isEmpty()) restAfterPhone()
    }
    private var swallowTouch = false

    /** The settings, the passcode pad or a question covers the home screen. */
    private fun covered() = settingsOverlay.visibility == View.VISIBLE || pinPad.isOpen || cards.anyShowing

    /**
     * A page in the browser plays with sound. The phone's music plays there too as far as Android tells, so
     * with that on it cannot be known.
     */
    private fun pagePlays(): Boolean = musePanel.isOpen &&
        !BluetoothMusic.state.value.let { it.active && it.playback == "playing" } &&
        getSystemService(AudioManager::class.java)?.isMusicActive == true

    /** Called every second: does what [IdleScreen] says for the time nobody touched the screen. */
    private fun autoDimTick() {
        restAfterPhone()
        val st = MuseRoomsRuntime.state.value
        val now = SystemClock.elapsedRealtime()
        // Not while something goes on that needs no touch: a conversation, the setup, pairing, recording the wake word.
        val idle = st.effectiveStage == ScreenStage.STANDBY && !st.pairingWindowOpen && !VoiceRecorder.enrollment.active
        if (!idle) {
            if (now - lastInteractionMs > 5_000L) android.util.Log.i("MuseRoomsRest", "idle timer reset: busy (${st.effectiveStage} ${st.callPhase})")
            lastInteractionMs = now
            if (autoDimmed) restoreFromAutoDim()
            return
        }
        val restMs = if (restTime.enabled && !st.resting && !autoDimmed && st.callFace == null) restTime.minutes * 60_000L else null
        when (IdleScreen.step(now - lastInteractionMs, restMs, musePanel.isOpen, pagePlays(), covered())) {
            IdleScreen.Step.NONE -> Unit
            IdleScreen.Step.CLOSE_PAGE -> SpaceControls.close()
            IdleScreen.Step.CLOSE_COVERS -> {
                android.util.Log.i("MuseRoomsRest", "closing what was left open")
                closeCovers()
            }
            IdleScreen.Step.REST -> {
                // After a while untouched Muse goes to sleep, as with the top button, but still hears its name.
                autoDimmed = true
                android.util.Log.i("MuseRoomsRest", "resting after ${restTime.minutes} idle minutes")
                MuseRoomsRuntime.setResting(true, listens = true)
            }
        }
    }

    /** Wakes from an idle rest; a rest from the top button is left to the button or a touch. */
    private fun restoreFromAutoDim() {
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (MuseRoomsRuntime.state.value.restListens) MuseRoomsRuntime.setResting(false)
    }
    private var lastRenderedStage: ScreenStage? = null

    private var callTurned = false

    /** True while a new error is in its first [ERROR_FRAME_MS]; later it schedules a render to turn the frame off. */
    private fun errorFrameOn(st: MuseRoomsUiState): Boolean {
        val key = if (st.errorSeverity == ErrorSeverity.NONE) null else "${st.errorSeverity}|${st.errorMessage}"
        val now = SystemClock.elapsedRealtime()
        if (key != errorFrameKey) {
            errorFrameKey = key
            errorFrameSinceMs = now
            if (key != null) perimeterView.postDelayed({ renderState(MuseRoomsRuntime.state.value) }, ERROR_FRAME_MS + 50)
        }
        return errorFrameShows(key != null, errorFrameSinceMs, now)
    }

    private fun renderState(st: MuseRoomsUiState) {
        // A delayed re-render may still arrive after onDestroy.
        if (isDestroyed) return
        if (st.previewTime != lastPreviewTime) { lastPreviewTime = st.previewTime; updateClockText() }
        // A card that has just appeared gets its glass at once, not on the next second.
        perimeterView.post { glass.refresh() }
        val stage = st.effectiveStage
        // The link came back while another screen showed: the next outage counts from its own start.
        if (offlineSince != 0L && st.linkConnected) {
            offlineSince = 0L
            talk.removeCallbacks(offlineTick)
        }
        if (opening.follow(st, asking = CallOut.card.value != null, now = SystemClock.uptimeMillis())) {
            rootFrame.postDelayed({ renderState(MuseRoomsRuntime.state.value) }, CallOpening.WAIT_MS + 16)
        }
        val callShown = stage == ScreenStage.CALL && opening.open
        val homeLook = stage == ScreenStage.STANDBY || (stage == ScreenStage.CALL && !opening.open)
        if (stage != ScreenStage.STANDBY || !st.isPaired) pickers.dismiss()
        if (stage != lastRenderedStage) {
            lastRenderedStage = stage
            applyImmersiveFullscreen()
            if (stage == ScreenStage.CALL) {
                settingsOverlay.visibility = View.GONE  // inside renderState: no re-render
                callScreen.reset()
            }
        }
        val applyLowBrightness = (st.resting && stage == ScreenStage.STANDBY) && stage != ScreenStage.CALL
        dimScrimView.visibility = if (applyLowBrightness) View.VISIBLE else View.GONE
        if (lastAppliedDimBrightness != applyLowBrightness) {
            lastAppliedDimBrightness = applyLowBrightness
            val lp = window.attributes
            lp.screenBrightness = if (applyLowBrightness) Sensors.RESTING_PERCENT / 100f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }

        val sig = when {
            // Until the microphone listens again.
            st.museCalling && st.museUnclear && st.callPhase != CallPhase.LISTENING -> PerimeterFrameView.SignalMode.UNCLEAR
            st.callPhase == CallPhase.CONNECTING || st.callPhase == CallPhase.WAKING_VM ->
                PerimeterFrameView.SignalMode.CONNECTING
            st.callPhase == CallPhase.LISTENING -> PerimeterFrameView.SignalMode.LISTENING
            st.callPhase == CallPhase.THINKING -> PerimeterFrameView.SignalMode.THINKING
            st.callPhase == CallPhase.SPEAKING -> PerimeterFrameView.SignalMode.SPEAKING
            // Errors are red; amber is kept for the hang-up countdown and yellow for an unclear answer, so they never read alike.
            // Only for a short time when the error appears; the message stays on screen.
            errorFrameOn(st) -> PerimeterFrameView.SignalMode.ERROR
            else -> PerimeterFrameView.SignalMode.OFF
        }
        perimeterView.setSignal(sig, applyLowBrightness)
        perimeterView.setCountdown(if (sig == PerimeterFrameView.SignalMode.LISTENING) st.hangupSeconds else 0)

        val showSuspended = stage == ScreenStage.STANDBY && st.suspendedVmId != null
        val resting = stage == ScreenStage.STANDBY && st.resting && !showSuspended
        // Muse may leave a "sleep" loop for this; the VM cannot make one while it sleeps.
        val sleepClip = if (showSuspended || resting) RoomControls.actionFile("sleep") else null
        setSleepLook(sleepClip != null)
        suspendedPanel.fadeTo(showSuspended)
        // Resting without a sleeping clip: the room stays, dimmed right down.
        restShade.fadeTo(resting, ms = 600L)
        restShade.setBackgroundColor(if (sleepClip != null) 0x59000000 else 0xB3000000.toInt())
        standbyContainer.fadeTo(homeLook && !showSuspended && !resting, rise = 12f)
        if (callShown && !callScreen.window.shown && talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) {
            // Started from the talk card: the call's card is already in place, so no slide or fade in.
            callFromTalkMs = 0L
            callScreen.appear()
            talkCard.animate().cancel()
            talkCard.visibility = View.GONE
        }
        if (!callShown && callFromTalkMs != 0L && !talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) callFromTalkMs = 0L
        callScreen.show(callShown, canHangUp = stage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE &&
            !st.museCalling && !st.phoneHeld && CallOut.card.value == null)
        callWidget.update(callShown && !st.videoCallEnabled)
        setup.view.fadeTo(stage == ScreenStage.SETUP)

        still.follow(st.avatarAssets)
        // Live H.264 and avatar clips share the hardware decoder, so the room steps aside for live video.
        val liveCall = stage == ScreenStage.CALL && st.videoCallEnabled
        val roomShown = stage != ScreenStage.SETUP && (!showSuspended || sleepClip != null)
        // muse.ai covers everything but the call edge; the room pauses underneath.
        val museShown = musePanel.isOpen && roomShown
        musePanel.fadeTo(museShown, ms = 360L)
        updateMuseMark(st, stage != ScreenStage.SETUP && !museShown && callWidget.shown == null)
        updateMicHint(st)
        // The moment the mic goes off the edge glows red, like the device's own light, then clears.
        if (st.hardwareMicMuted && lastMuted == false && stage != ScreenStage.SETUP) perimeterView.flash(MARK_MUTED)
        lastMuted = st.hardwareMicMuted
        // Settings cover the whole screen; the scene need not decode underneath.
        room.setActive(resumed && roomShown && !liveCall && !museShown && settingsOverlay.visibility != View.VISIBLE)
        room.setCall(callShown)
        // The video call has a round frame of its own.
        room.setFrameHidden(liveCall && callShown)
        // The panorama slides so Muse stands clear of what is on screen: left of the captions
        // in a call, right of a widget on the home screen. RoomControls.brief tells Muse these zones.
        room.setRestShift(when {
            resting -> 0f
            callShown && !st.videoCallEnabled -> -callShiftPx
            (talkLook || ringCard.shown) && !callShown -> -callShiftPx
            widgetCard.shown != null -> if (widgetCard.shown?.right == true) -widgetShiftPx else widgetShiftPx
            // Notices over an empty column: Muse makes room as for a widget.
            notices.up -> if (chromeRight) -widgetShiftPx else widgetShiftPx
            else -> 0f
        })
        // Muse's voice from sound.speak, outside a call: Muse talks in its room, even from sleep.
        // Muse asking "今いい？" while its call rings talks in its room too.
        val museAsking = st.museCalling && st.callPhase == CallPhase.SPEAKING
        val phase = if (!callShown && (st.museSpeaking || museAsking)) "speak"
            else if (sleepClip != null) "sleep"
            else if (!callShown) "idle" else when (st.callPhase) {
            CallPhase.IDLE -> "idle"
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> "connect"
            CallPhase.LISTENING -> "listen"
            CallPhase.THINKING -> "think"
            CallPhase.SPEAKING -> "speak"
        }
        // Opening the call keeps the loop that is already playing: switching to a listening clip
        // that looks the same restarted Muse from its first frame. The state clips take over once
        // Muse first thinks or speaks.
        if (!callShown) callTurned = false
        else if (phase == "think" || phase == "speak") callTurned = true
        val loopPhase = (if (!callTurned && (phase == "connect" || phase == "listen")) "idle" else phase).let {
            when {
                // While the owner's iPhone rings, Muse's own incoming-call loop if it made one.
                it == "idle" && ringCard.shown && st.callFace is CallFace.Ringing && RoomControls.actionFile("incoming") != null -> "incoming"
                // While the phone's music plays on standby, Muse's own music loop if it made one.
                it == "idle" && music.playsInRoom && musicLoop() != null -> "music"
                else -> it
            }
        }
        if (loopPhase != lastScenePhase) {
            val phase = loopPhase
            lastScenePhase = loopPhase
            room.setStateLoop(if (phase == "idle") null
                else if (phase == "sleep") sleepClip
                else if (phase == "music") musicLoop()
                else RoomControls.actionFile(phase))
        }
        val assets = st.avatarAssets
        room.setLoading(st.errorSeverity == ErrorSeverity.NONE && st.avatarLoading)
        // No room yet: on the home screen with nothing beside it, Muse stands in the middle, and
        // so does the ring while Muse's avatar is still on its way.
        room.setCentred(!room.hasScene && (stage == ScreenStage.STANDBY || stage == ScreenStage.CALL) &&
            !showSuspended && widgetCard.shown == null &&
            st.errorSeverity == ErrorSeverity.NONE && (assets.hasAnyMedia || st.avatarLoading))
        room.setAvatar(still.bitmap, when (st.callPhase) {
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> assets.wakingClip ?: assets.idleClip
            CallPhase.THINKING -> assets.workingClip ?: assets.idleClip
            else -> assets.idleClip
        })

        when (stage) {
            ScreenStage.STANDBY -> if (!showSuspended) renderStandby(st)
            ScreenStage.CALL -> {
                // The home screen's hints (how to get a room, tap to talk) are not for a call.
                talk.fadeTo(false, rise = 8f)
                callScreen.render(st, still.bitmap, room.hasScene)
            }
            ScreenStage.SETUP -> setup.render(st)
        }
        if (settingsOverlay.visibility == View.VISIBLE) settings.render(st) else owner.unlocked = false
        renderNotices()
        if (music.followPhone(st.phoneCalls.busy)) rootFrame.postDelayed({ updateWidget(); renderState(MuseRoomsRuntime.state.value) }, MusicHold.SETTLED_MS + 50)
        ringCard.render(st)
        if (resumed) setup.offerNew(st)
    }

    /** Muse's loop for music on standby, saved as "music". */
    private fun musicLoop(): File? = RoomControls.actionFile("music")

    private var offlineSince = 0L
    private val offlineTick = Runnable { renderState(MuseRoomsRuntime.state.value) }

    private fun offlineLong(st: MuseRoomsUiState): Boolean {
        // Any link outage (no Wi-Fi, or Wi-Fi up but Muse out of reach) that has lasted a while.
        // The link loop does not always raise a warning (an unreachable host only drops the link),
        // so the link itself decides; a sleeping VM and a needed re-pair have their own screens.
        val linkDown = st.linkBlocksTalk
        val now = SystemClock.elapsedRealtime()
        if (!linkDown) { offlineSince = 0L; talk.removeCallbacks(offlineTick); return false }
        if (offlineSince == 0L) {
            offlineSince = now
            talk.postDelayed(offlineTick, OFFLINE_WORDS_MS + 50L)
        }
        return now - offlineSince >= OFFLINE_WORDS_MS
    }

    private fun renderStandby(st: MuseRoomsUiState) {
        val muted = st.hardwareMicMuted
        val blocked = muted && st.errorSeverity == ErrorSeverity.NONE
        val hasAvatar = st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia
        // Tapping Muse starts a call, so the pill only appears when something needs attention.
        val outage = offlineLong(st)
        val phoneAway = st.phoneRequired && st.phoneName.isNotEmpty() && !st.phoneConnected
        val notice = when {
            // A call has the whole screen ([RingCard]); the pill waits.
            st.callFace != null -> ""
            st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> st.errorMessage.ifEmpty { getString(R.string.standby_action_repair) }
            // The device sends a pending call end again on its own; no button for that.
            // It reconnects by itself (at once when Wi-Fi returns); the grey mark says it is offline.
            // Words only when Wi-Fi has stayed away a good while.
            outage -> getString(
                if (st.errorMessage == getString(R.string.error_wifi_disconnected)) R.string.standby_no_wifi else R.string.standby_no_link)
            // A link problem makes hasAvatar false; tapping would only reconnect, so say nothing yet.
            st.errorSeverity != ErrorSeverity.NONE -> ""
            // Right after pairing: Muse's avatar is on its way. Both hints step aside for the talk card.
            room.waiting && !talkLook -> getString(R.string.standby_avatar_loading)
            // No room yet: how to get one, in place of the other notices.
            room.centred && !talkLook -> getString(R.string.standby_room_hint)
            phoneAway -> getString(R.string.standby_phone_away)
            WakeWords.state.value.unreadable && !talkLook -> getString(R.string.standby_wake_unreadable)
            !hasAvatar -> getString(R.string.standby_action_tap_to_talk)
            // These two would lie over the talk card's hint; they come back when it goes.
            talkLook -> ""
            // The track playing comes first; a newer version waits behind it.
            else -> music.notice().ifEmpty { updateNotice() }
        }
        val musicNotice = notice.isNotEmpty() && notice == music.notice()
        val updateShown = notice.isNotEmpty() && notice == updateNotice()
        val wakeShown = notice == getString(R.string.standby_wake_unreadable)
        musicNoticeShown = musicNotice
        // Only a real notice keeps the widgets away; the track name (also while it fades out) and a
        // newer version or an unreadable wake word, which may wait for days, do not.
        // The room hint and the avatar loading line are only hints: the owner can still look around.
        val hintShown = notice == getString(R.string.standby_room_hint) || notice == getString(R.string.standby_avatar_loading)
        realNoticeShown = notice.isNotEmpty() && !musicNotice && !updateShown && !wakeShown && !hintShown
        // Going away, the pill keeps its words and colours while it fades: emptied, it would shrink
        // to a white dot first.
        if (notice.isNotEmpty() && talk.text != notice) {
            talk.text = notice
            talk.setPadding(24, 0, 24, 0)
            val calm = blocked || phoneAway || room.centred || room.waiting || musicNotice || updateShown || wakeShown
            // Deep enough to read on the white empty room as well as on Muse's rooms.
            talk.background = roundedBg(if (calm) 0xA61B2338.toInt() else mint, 26f, if (calm) 0x33FFFFFF else 0, if (calm) 1 else 0)
            talk.setTextColor(if (calm) Color.WHITE else ink)
            if (musicNotice) talk.icon(R.drawable.ic_music_note, 24, Color.WHITE)
            else if (updateShown) talk.icon(R.drawable.ic_update, 24, Color.WHITE)
            else if (!hasAvatar && !room.waiting && st.errorSeverity == ErrorSeverity.NONE && !blocked && !phoneAway) talk.icon(R.drawable.ic_mic, 28, ink)
            else talk.setCompoundDrawables(null, null, null, null)
        }
        placeNotice()
        talk.fadeTo(notice.isNotEmpty(), rise = 8f)
        talk.setOnClickListener {
            when {
                // The track on the notice line: its card comes up, to play from the screen.
                musicNotice -> { music.bring(); updateWidget() }
                // A newer version: the settings, at the update row (behind the passcode, as always).
                updateShown -> openSettings { settings.showUpdate() }
                // The settings, where the wake word is chosen.
                wakeShown -> openSettings { settings.showWakeWord() }
                st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> MuseRoomsRuntime.openSetupStep(2)
                outage || st.errorSeverity == ErrorSeverity.NETWORK_WARNING -> MuseRoomsRuntime.reconnectNow()
                // Refused while the device is away; the refusal flashes the edge red.
                phoneAway -> MuseRoomsRuntime.startVoiceCall()
                else -> if (!blocked) MuseRoomsRuntime.startVoiceCall() else flashMicHint()
            }
        }
        talk.setOnLongClickListener(if (st.errorSeverity == ErrorSeverity.NETWORK_WARNING) View.OnLongClickListener {
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            true
        } else null)
        if (micState.tag != muted) {
            micState.tag = muted
            // The Muse mark and the device's red light say it; no words on screen.
            micState.text = ""
            micState.contentDescription = if (muted) getString(R.string.cd_mic_off) else getString(R.string.cd_mic_on)
            micState.setTextColor(0xFFFF949A.toInt())
            micState.setCompoundDrawables(null, null, null, null)
        }
        if (!chromeMoving) layoutChrome(chromeRight)
        // The empty room is white: deep ink from the first frame, not after the next brightness check.
        if (!room.hasScene && chromeLaidOut && !opening.open) setChromeInk(dark = true)
    }
}
