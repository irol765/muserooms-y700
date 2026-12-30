package io.github.muserooms.ui

import android.Manifest
import io.github.muserooms.phone.CallFace
import io.github.muserooms.phone.Callee
import io.github.muserooms.phone.ContactPhotos
import io.github.muserooms.R
import io.github.muserooms.ui.standby.CARD_RADIUS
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
import io.github.muserooms.ui.standby.SIDE_CARD_IN_DELAY_MS
import io.github.muserooms.ui.standby.SIDE_CARD_IN_MS
import io.github.muserooms.ui.standby.SIDE_CARD_OUT_MS
import io.github.muserooms.ui.standby.SIDE_CARD_SHIFT_PX
import io.github.muserooms.ui.standby.StandbyWidgets
import io.github.muserooms.ui.standby.WIDGET_GLASS_TINT
import io.github.muserooms.ui.standby.WidgetCard
import io.github.muserooms.ui.standby.WidgetPages
import io.github.muserooms.ui.standby.WidgetStack
import io.github.muserooms.ui.standby.appBadge
import io.github.muserooms.ui.standby.blockLocalServiceWorkers
import io.github.muserooms.ui.standby.roundedOutline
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
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.muserooms.service.Pictures
import io.github.muserooms.service.USER_LINE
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
import io.github.muserooms.service.PhoneCaller
import io.github.muserooms.service.PhoneNotices
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.Sensors
import io.github.muserooms.service.RoomControls
import io.github.muserooms.service.SpaceControls
import io.github.muserooms.service.Widget
import io.github.muserooms.service.WidgetControls
import io.github.muserooms.service.BluetoothMusic
import io.github.muserooms.service.RoomCue
import io.github.muserooms.service.SceneKind
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.ScreenStage
import io.github.muserooms.muse.protocol.AvatarAssets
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
    private lateinit var callContainer: FrameLayout
    private lateinit var setupContainer: FrameLayout
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var musePanel: MuseWebPanel
    private lateinit var callGlass: FrameLayout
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
    private val fadeTargets = HashMap<View, Boolean>()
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
        val clockShown = if (chromeFull || talkLook || notices.up || ringShown) View.INVISIBLE else View.VISIBLE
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
        if (callEngaged) return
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

    private lateinit var callHeaderText: TextView
    private lateinit var callLiveVideoView: TextureView
    private lateinit var callLiveVideoCover: View
    private lateinit var callAvatarImage: ImageView
    private lateinit var callBodyFrame: FrameLayout
    private lateinit var stageVisualizer: StageVisualizerView
    private lateinit var captionScrollView: ScrollView
    private lateinit var captionTextView: TextView
    private lateinit var jumpLatestBtn: TextView

    private var loadedStillKey: String? = null
    private var loadedStillBitmap: Bitmap? = null
    private var resumed = false
    private var callLiveSurface: Surface? = null
    private var lastLiveVideoW: Int = 0
    private var lastLiveVideoH: Int = 0

    private lateinit var setupStepHeader: TextView
    private lateinit var setupCloseBtn: TextView
    private lateinit var setupTitle: TextView
    private lateinit var setupStatus: TextView
    private lateinit var setupPrimaryBtn: TextView
    private lateinit var setupSecondaryBtn: TextView
    private lateinit var setupHelpTitle: TextView
    private lateinit var setupHelp: TextView

    private var userScrolledUp = false
    private var lastAutoScrollResetJob: Job? = null
    private var lastRenderedTranscript = ""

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
    /**
     * The frosted card behind the conversation: the right of two equal panes, 22 units from the
     * outer edges with a 20-unit gap on the centre line, so the call reads balanced (490, 22,
     * 448x436 at 960x480).
     */
    private val glassX: Int get() = geo.glass.x
    private val glassY: Int get() = geo.glass.y
    private val glassW: Int get() = geo.glass.w
    private val glassH: Int get() = geo.glass.h
    /** A widget mirrors the call card: as wide, 22 units from its edge, bottoms on one line (see [ScreenGeometry.widgetBox]). */
    private val widgetX: Int get() = geo.leftPaneX

    companion object {
        private const val SUSPENDED_TIP_MS = 5_000L
        /** How quickly the captions catch up with a new line (about 90% in 2.3 of these). */
        private const val CAPTION_FOLLOW_TAU_MS = 90f
        /** Height of the soft fades that show there are more captions above or below: about a line and a half. */
        private const val CAPTION_FADE_PX = 72
        /** Blank space under the newest line when it is at rest. */
        private const val CAPTION_REST_PX = 42
        private const val CAPTION_TOP_INSET_PX = 18
        /** This close to the end counts as showing the newest line. */
        private const val CAPTION_AT_LATEST_PX = 12
        private const val CALL_HEADER_ALPHA = 0.62f
        private const val VOLUME_HUD_W = 300
        private const val VOLUME_HUD_MS = 1_600L
        /** The dark edge under the white clock, and the light one around the deep ink clock. */
        private const val CLOCK_SHADOW = 0xCC000000.toInt()
        private const val CLOCK_HALO = 0xF2FFFFFF.toInt()
        private const val CALL_MUSIC_CARD_MS = 8_000L
        /** After a touch on it: time to read the playlist or press again. */
        private const val CALL_MUSIC_TOUCHED_MS = 20_000L
        /** How long a call waits before opening the card, for an end word to close it first. */
        private const val ENGAGE_DELAY_MS = 800L
        /** The conversation card slides this far in from the right as a call starts. */
        private const val CARD_SLIDE_PX = 140
        private const val CARD_SLIDE_MS = 600L
        /** Bars that come and go change the window for a moment. */
        private const val FIT_SCREEN_MS = 700L
        private const val NOTICE_MAX_W = 840
        private const val RING_GONE_MS = 800L
        /** The date under or beside the time: one size everywhere. */
        private const val DATE_SIZE = 22
        /** A little more room between the Muse mark and the time than [ScreenGeometry.MARK_ROOM] keeps. */
        private const val CLOCK_AFTER_MARK = 8
        private const val DATE_H = 32
        /** Longer than the clock's fade out (160 ms) when a drag starts. */
        private const val DATE_FADE_WAIT_MS = 200L
        /** Setup screens with a number: token, pairing, passcode. The done screen comes after them. */
        private const val SETUP_STEPS = 3
        /**
         * The setup version each numbered screen came in (token, pairing, passcode). When an update
         * adds a screen, give it the next number and raise [SETUP_VERSION]: devices set up before
         * then see only the new screens, once, after the update.
         */
        private val SETUP_STEP_SINCE = intArrayOf(1, 1, 2)
        private const val SETUP_VERSION = 2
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
                if (stageVisualizer.visibility == View.VISIBLE) {
                    stageVisualizer.updateState(MuseRoomsRuntime.state.value.callPhase, rms)
                }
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
                if (shown != null && !callEngaged) {
                    look.pick = null
                    look.side = null
                    look.centre = false
                    if (talkLook) setTalkLook(false)
                }
                // Asked for last: it takes the player's place.
                if (shown != null) musicAskedInCall = false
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
                if (widgetCard.shown?.name == NOW_PLAYING_NAME || callWidgetShown?.name == NOW_PLAYING_NAME) nowPlaying.bind()
                updateCallWidget(callEngaged && MuseRoomsRuntime.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.videoCallEnabled })
                if (System.currentTimeMillis() / 1000 % 30 == 0L) RoomControls.refreshTime()
                refreshGlasses(force = true)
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
        if (::ringCard.isInitialized) { ringCard.removeCallbacks(callTick); ringCard.rest() }
        markPulse?.cancel()
        markPulse = null
        widgetCard.destroy()
        callWidgetWeb?.destroy()
        callWidgetWeb = null
        questions.dismissHosts()
        io.github.muserooms.service.BrowserControls.bridge = null
        musePanel.release()
        room.release()
        MuseRoomsRuntime.attachVideoSurface(null)
        callLiveSurface?.release()
        callLiveSurface = null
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
            if (st.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || callHoldsRoom()) listOf(room.restShift)
            else buildList {
                // The left stop is always there: with no widget yet, a widget says how to get one.
                add(widgetShiftPx)
                add(0f)
                add(-callShiftPx) // the talk card, where a call's captions go
            }
        }
        room.onSnap = snap@{ to ->
            if (MuseRoomsRuntime.state.value.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || callHoldsRoom()) return@snap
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

        standbyContainer = buildStandbyLayout()
        callContainer = buildCallLayout()
        setupContainer = buildSetupLayout()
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
        rootFrame.addView(callScrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // One window for the talk card and the call's card, under both layers' contents: it follows
        // whichever is up, so a call started from the talk card keeps the same window.
        val cardLayer = FrameLayout(this)
        cardGlass = FrameLayout(this).frosted(CARD_RADIUS, 0x8C10162A.toInt()).apply {
            visibility = View.GONE
        }
        cardLayer.place(cardGlass, glassX, glassY, glassW, glassH)
        rootFrame.addView(cardLayer, canvasParams(cardLayer))
        rootFrame.addView(standbyContainer, canvasParams(standbyContainer))
        rootFrame.addView(callContainer, canvasParams(callContainer))
        rootFrame.viewTreeObserver.addOnPreDrawListener { followCard(); true }
        // Over the call layer, not in it: the way out shows from the moment a call starts,
        // before the conversation card. At the screen's lower right, the card's corner.
        rootFrame.placeScaled(hangupBtn, glassX + glassW - 76, glassY + glassH - 76, 60, 60)
        rootFrame.addView(setupContainer, canvasParams(setupContainer))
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
        // Its window is [cardGlass], shared with the call: a call started here keeps the same window.
        talkCard = FrameLayout(context).apply {
            visibility = View.GONE
            setOnClickListener {
                val st = MuseRoomsRuntime.state.value
                if (st.effectiveStage == ScreenStage.STANDBY && st.errorSeverity == ErrorSeverity.NONE && !st.hardwareMicMuted) {
                    val wasEngaged = callEngaged
                    val wasFromTalk = callFromTalkMs
                    callEngaged = true // straight to the captions, as after a tap in a call
                    // The card is already where the call's card goes: it becomes that card in place.
                    callFromTalkMs = SystemClock.elapsedRealtime()
                    // Refused (just hung up, or the phone is away): nothing changes, so neither does the card.
                    if (!MuseRoomsRuntime.startVoiceCall()) {
                        callEngaged = wasEngaged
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
        place(talkCard, glassX, glassY, glassW, glassH)
        // A call, in the same window; over the talk card.
        ringCard = buildCallCard()
        place(ringCard, glassX, glassY, glassW, glassH)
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
        override val callEngaged get() = this@MainActivity.callEngaged
        override val ringShown get() = this@MainActivity.ringShown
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
        override fun showPlayerInCall() = this@MainActivity.showPlayerInCall()
        override fun putPlayerAwayInCall() { callWidget.removeCallbacks(musicCardAway); musicCardAway.run() }
        override fun postDelayed(what: Runnable, ms: Long) { rootFrame.postDelayed(what, ms) }
        override fun removeCallbacks(what: Runnable) { rootFrame.removeCallbacks(what) }
    }

    private val chrome = object : HomeChrome {
        override val dragging get() = homeDragging || dragSettling()
        override fun move(right: Boolean, full: Boolean) = moveChrome(right, full)
        override fun applyClockVisibility() = this@MainActivity.applyClockVisibility()
    }

    private val glass = object : CardGlass {
        override fun frost(card: FrameLayout, radius: Float, tint: Int) = card.frosted(radius, tint)
        override fun forget(card: FrameLayout) { glasses.removeAll { it.host === card } }
        override fun refresh(force: Boolean) = refreshGlasses(force)
    }

    private fun updateWidget() {
        if (::widgets.isInitialized) widgets.update()
    }

    /** The notice line names the track: it gives way to a widget, unlike a real notice. */
    private var musicNoticeShown = false
    private var realNoticeShown = false

    /** The owner slid Muse left to the talk card: the last conversation, and a tap talks. */
    private var talkLook = false
    /** The last conversation's captions, kept in memory only, for the talk card. */
    private var lastTalk = ""
    private lateinit var talkCard: FrameLayout
    private lateinit var talkText: LastTalkView
    private lateinit var talkHint: TextView

    private fun setTalkLook(on: Boolean) {
        if (talkLook == on) return
        talkLook = on
        if (on) {
            talkText.show(emphasiseLatest(lastTalk))
            talkHint.text = getString(R.string.talk_card_hint, MuseRoomsRuntime.state.value.museName.ifBlank { getString(R.string.ring_muse_name) })
            // Alone it stands in the middle, else under the last conversation.
            val alone = lastTalk.isBlank()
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
        val home = st.effectiveStage == ScreenStage.STANDBY && !talkLook && !ringShown && !homeDragging
        val allowed = (home || st.effectiveStage == ScreenStage.CALL) &&
            settingsOverlay.visibility != View.VISIBLE && !musePanel.isOpen
        notices.show(if (allowed) PhoneNotices.shown.value else emptyList(), PhoneNotices.icons.value,
            right = chromeRight, columnFree = widgetCard.shown == null)
    }

    // A call, the iPhone's or Muse's: Muse steps aside as for a conversation, and its window shows the call.
    // While the iPhone rings Muse plays its ringing loop if it made one.
    private lateinit var ringCard: CallCard
    private val callerPhoto by lazy { CallerPhoto(uiScope, ContactPhotos(this)::of) { renderCallCard(MuseRoomsRuntime.state.value) } }
    /** The call card is up (or on its way out): the clock, widgets and notices stay away meanwhile. */
    private var ringShown = false
    private var ringGoneAt = 0L

    /**
     * The call card has the side of the room: a touch there must not open the talk card behind it, to
     * show when the call ends. A tap meant for the card can land just after it has left, too.
     */
    private fun callHoldsRoom() = ringShown || SystemClock.elapsedRealtime() - ringGoneAt < RING_GONE_MS
    /** The owner closed the call card: it stays away until this call stops ringing. */
    private var ringDismissed = false
    /** Counts the length of the call on the card. */
    private val callTick = Runnable { renderCallCard(MuseRoomsRuntime.state.value) }

    private fun buildCallCard(): CallCard {
        val close = roundButton(R.drawable.ic_close, getString(R.string.cd_close)) {
            ringDismissed = true
            renderCallCard(MuseRoomsRuntime.state.value)
        }
        return CallCard(this, glassW, glassH, markBitmap(Color.WHITE, false), close, ::onCallAction).apply { visibility = View.GONE }
    }

    private fun onCallAction(action: CallAction) {
        val st = MuseRoomsRuntime.state.value
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (st.callFace == null) {
            CallOut.card.value?.let { card ->
                if (action == CallAction.CALL) owner.withOwner(card) { CallOut.answer(card, true) }
                if (action == CallAction.CANCEL) CallOut.answer(card, false)
            }
            if (action == CallAction.ANSWER) MuseRoomsRuntime.answerMuseCall()
            if (action == CallAction.DECLINE) MuseRoomsRuntime.declineMuseCall()
            return
        }
        val phone = MuseRoomsRuntime.echoPhone ?: return
        when (action) {
            CallAction.ANSWER -> phone.line.answer()
            CallAction.DECLINE -> phone.line.decline()
            CallAction.HANG_UP -> {
                phone.line.hangUp()
                if (st.phoneHeld) MuseRoomsRuntime.hangupCall()
            }
            CallAction.BACK -> MuseRoomsRuntime.hangupCall()
            CallAction.TO_PHONE -> phone.line.moveToPhone()
            CallAction.MUTE -> phone.muted = !phone.muted
            CallAction.RECORD -> phone.recording = !phone.recording
            CallAction.MUSE -> MuseRoomsRuntime.talkInPhoneCall()
            CallAction.CALL, CallAction.CANCEL -> Unit  // only before a call
        }
    }

    /** With its bold words. Read once: each reading makes a new text, which would look like a change. */
    private val museUnclearText by lazy { getText(R.string.ring_muse_unclear) }

    /** What the call card shows now, or null. The iPhone comes first, then a call to make, then Muse. */
    private fun callLook(st: MuseRoomsUiState): CallLook? {
        st.callFace?.let { face ->
            // A held call stays on screen while the owner talks to Muse.
            if (st.effectiveStage != ScreenStage.STANDBY && !st.phoneHeld || face is CallFace.Ringing && ringDismissed) return null
            return CallLook.of(face, SystemClock.elapsedRealtime(), st.hardwareMicMuted, st.phoneHeld, st.callRecording) { id, args -> getString(id, *args) }
        }
        CallOut.card.value?.let { return CallLook.callOut(it.callee.name, numberAndKind(it.callee), it.placing) { id -> getString(id) } }
        val connecting = !st.museCalling && st.museConnecting
        if (!st.museCalling && !connecting) return null
        val topic = st.museCallTopic
        // After the message the microphone is open for the answer: the card says so.
        val sub = if (connecting) getString(R.string.ring_muse_connecting)
            else if (st.museUnclear) museUnclearText
            else if (st.callPhase == CallPhase.LISTENING) getString(R.string.ring_muse_listening)
            else if (topic.isNullOrEmpty()) getString(R.string.ring_muse) else getString(R.string.ring_muse_about, topic)
        // The avatar's own name, as the caller.
        return CallLook.muse(st.museName.ifBlank { getString(R.string.ring_muse_name) }, sub, answered = connecting, hint = !connecting && st.museUnclear)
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

    /** Shows the call card while there is a call, and takes it away after. */
    private fun renderCallCard(st: MuseRoomsUiState) {
        if (!::ringCard.isInitialized) return
        if (st.callFace !is CallFace.Ringing) ringDismissed = false
        when (callArrival.follow(st.callFace)) {
            CallArrival.Step.COMES -> { wakeForPhone(); rootFrame.post { uncoverCall() } }
            // A widget's question may have waited for the call to end.
            CallArrival.Step.ENDS -> rootFrame.post { questions.askWidgetHosts() }
            CallArrival.Step.NONE -> Unit
        }
        if (st.callFace == null) restAfterPhone()
        val look = callLook(st)
        // Muse calling wakes the screen from rest, as a ringing phone would.
        if (look != null && st.callFace == null && st.resting) {
            wakeForPhone()
        }
        callerPhoto.follow(st.callFace?.caller ?: CallOut.card.value?.callee?.let { PhoneCaller(it.name, number = it.number) })
        look?.let { ringCard.show(it, if (it.icon == CallLook.Icon.MUSE) loadedStillBitmap else callerPhoto.bitmap) }
        ringCard.removeCallbacks(callTick)
        (st.callFace as? CallFace.Talking)?.let {
            ringCard.postDelayed(callTick, 1_000L - (SystemClock.elapsedRealtime() - it.since) % 1_000L)
        }
        val want = look != null
        if (want == ringShown) return
        ringShown = want
        if (!want) ringGoneAt = SystemClock.elapsedRealtime()
        if (want) {
            if (talkLook) setTalkLook(false)
            // In from the right as the talk card comes, while Muse slides over to the left.
            ringCard.translationX = SIDE_CARD_SHIFT_PX
            ringCard.alpha = 0f
            ringCard.visibility = View.VISIBLE
            ringCard.animate().translationX(0f).alpha(1f).setDuration(SIDE_CARD_IN_MS).setStartDelay(SIDE_CARD_IN_DELAY_MS)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).withEndAction(null).start()
            ringCard.arrive(SIDE_CARD_IN_DELAY_MS + 80L)
        } else {
            ringCard.animate().translationX(SIDE_CARD_SHIFT_PX).alpha(0f).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L)
                .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
                .withEndAction { ringCard.visibility = View.GONE; ringCard.rest() }.start()
        }
        applyClockVisibility()
        updateWidget()
        renderNotices()
        renderState(MuseRoomsRuntime.state.value)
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
            refreshGlasses(force = true)
        }, 520L)
    }

    /**
     * Frosted glass behind a card over the room: a tiny copy of the part of the scene behind it,
     * scaled back up (bilinear), under a tint. Every card on the room gets one ([frosted]).
     */
    private class Glass(val host: View, val image: ImageView) {
        var key: Any? = null
        /** Shown at the last refresh: a card that has just appeared needs new glass at once. */
        var wasShown = false
    }
    private val glasses = mutableListOf<Glass>()
    private var glassAtMs = 0L

    /** Puts frosted glass under this card's children, with [tint] over it and corners of [radius]. */
    private fun FrameLayout.frosted(radius: Float, tint: Int): FrameLayout {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
        background = null
        val image = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
        addView(image, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(View(context).apply { setBackgroundColor(tint) }, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        glasses += Glass(this, image)
        return this
    }

    /** Renews the glass of every card on screen; a still scene that has not moved keeps its glass. */
    private fun refreshGlasses(force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        val shown = glasses.filter { it.host.isShown && it.host.width > 0 }
        val appeared = shown.filter { !it.wasShown }
        glasses.forEach { it.wasShown = it in shown }
        // Glass left from the last time a card was up shows an old frame: renew it as the card appears.
        appeared.forEach { it.key = null }
        if (!force && appeared.isEmpty() && now - glassAtMs < 250L) return
        if (shown.isEmpty() || room.width <= 0 || room.height <= 0) return
        glassAtMs = now
        val look = room.lookKey
        val sw = 96
        val sh = (sw * room.height / room.width).coerceAtLeast(2)
        val origin = IntArray(2).also { room.getLocationOnScreen(it) }
        val at = IntArray(2)
        var small: Bitmap? = null
        for (g in shown) {
            g.host.getLocationOnScreen(at)
            val box = glassBox(at[0] - origin[0], at[1] - origin[1], g.host.width * geo.scale, g.host.height * geo.scale,
                room.width, room.height, sw, sh) ?: continue
            val key = look?.let { it to box }
            if (key != null && key == g.key && g.image.drawable != null) continue
            val snap = small ?: room.snapshot(sw, sh)?.also { small = it } ?: return
            val part = Bitmap.createBitmap(snap, box.left, box.top, box.width, box.height)
            // Down to a few pixels; the FIT_XY image view scales it back up with bilinear smoothing.
            g.image.setImageBitmap(Bitmap.createScaledBitmap(part, (box.width / 3).coerceAtLeast(2), (box.height / 3).coerceAtLeast(2), true))
            if (part !== snap) part.recycle()
            g.key = key
        }
        small?.recycle()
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
        if (st.effectiveStage == ScreenStage.CALL && callEngaged) {
            interruptIfSpeaking()
            return
        }
        if (st.effectiveStage == ScreenStage.CALL && !callEngaged) {
            callEngaged = true
            renderState(st)
            return
        }
        if (st.effectiveStage != ScreenStage.STANDBY) return
        val (l, r) = room.characterSpan()
        if (x in l..r) {
            room.performClick()
            return
        }
        if (callHoldsRoom()) return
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
        if (fadeTargets[talk] == true && talk.visibility == View.VISIBLE) {
            talk.alpha = 0f
            talk.animate().alpha(1f).setDuration(420L).start()
        }
    }

    private val pageCrashes = PageCrashes()

    /** The widget's page is of no use any more: it goes, and loads again in a new one after a moment. */
    private fun replaceWidgetPage(gone: android.webkit.WebView) {
        val standby = widgetCard.letGo(gone)
        val call = gone === callWidgetWeb
        if (call) callWidgetWeb = null
        (gone.parent as? ViewGroup)?.removeView(gone)
        gone.destroy()
        rootFrame.postDelayed({
            if (isDestroyed) return@postDelayed
            if (standby) widgetCard.reload()
            if (call && callWidgetWeb == null) callWidgetShown?.takeIf { it.html }?.let { callWidgetWeb = widgetPages.bind(callWidget, callWidgetImage, null, it) }
        }, pageCrashes.wait(SystemClock.elapsedRealtime()))
    }

    // In a call, a widget Muse shows takes the left pane, the twin of the conversation card.
    private lateinit var callWidget: FrameLayout
    private lateinit var callWidgetImage: ImageView
    private var callWidgetWeb: android.webkit.WebView? = null
    private var callWidgetShown: Widget? = null
    /** The widget the owner tapped away in this call; it stays away until the call ends. */
    private var callWidgetDismissed: String? = null
    private lateinit var callScrim: View
    private lateinit var cardGlass: FrameLayout

    /** Moves the shared card window with the call's card or the talk card, each frame. */
    private fun followCard() {
        val call = callGlass.isShown
        val ring = !call && ringCard.isShown
        val talk = !call && !ring && talkCard.isShown
        val (alpha, tx, ty) = when {
            call -> Triple(callContainer.alpha * callGlass.alpha, callGlass.translationX, callContainer.translationY)
            ring -> Triple(standbyContainer.alpha * ringCard.alpha, ringCard.translationX, standbyContainer.translationY + ringCard.translationY)
            talk -> Triple(standbyContainer.alpha * talkCard.alpha, talkCard.translationX, standbyContainer.translationY + talkCard.translationY)
            else -> Triple(0f, 0f, 0f)
        }
        val vis = if (call || ring || talk) View.VISIBLE else View.GONE
        if (cardGlass.visibility != vis) {
            cardGlass.visibility = vis
            // Up again: its glass from last time shows an old frame, so renew it now.
            if (vis == View.VISIBLE) cardGlass.post { refreshGlasses() }
        }
        if (cardGlass.alpha != alpha) cardGlass.alpha = alpha
        if (cardGlass.translationX != tx) cardGlass.translationX = tx
        if (cardGlass.translationY != ty) cardGlass.translationY = ty
    }
    private lateinit var hangupBtn: TextView

    /**
     * Two panels side by side: the mark steps away, the room dims, and the hang-up button moves
     * into the conversation card's corner with the captions ending above it.
     */
    /** Set when Muse plays or changes the music during this call. */
    private var musicAskedInCall = false
    private val musicCardAway = Runnable {
        musicAskedInCall = false
        refreshCallWidget()
    }

    private fun refreshCallWidget() =
        updateCallWidget(callEngaged && MuseRoomsRuntime.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.videoCallEnabled })

    /** The player was asked for in a conversation: beside it, also when it had been tapped away. */
    private fun showPlayerInCall() {
        musicAskedInCall = true
        callWidgetDismissed = null
        scheduleMusicCardAway()
        refreshCallWidget()
    }

    /**
     * The music card in a call is a brief look: it slides away after [CALL_MUSIC_CARD_MS], or the time
     * Muse gave. In use it stays at least [atLeast] from the last touch.
     */
    private fun scheduleMusicCardAway(atLeast: Long = 0L) {
        callWidget.removeCallbacks(musicCardAway)
        callWidget.postDelayed(musicCardAway, (BluetoothMusic.askedMs ?: CALL_MUSIC_CARD_MS).coerceAtLeast(atLeast))
    }

    /** The player is what shows beside the conversation. */
    private val playerInCall get() = callWidgetShown?.name == NOW_PLAYING_NAME

    /** A widget in a call slides in from the left edge and slides back out to it; [travel] is how far. */
    private fun slideCallWidget(show: Boolean, travel: Int) {
        if (fadeTargets[callWidget] == show && (callWidget.visibility == View.VISIBLE) == show) return
        fadeTargets[callWidget] = show
        callWidget.animate().cancel()
        if (show) {
            if (callWidget.visibility != View.VISIBLE) {
                callWidget.translationX = -travel.toFloat()
                callWidget.alpha = 1f
                callWidget.visibility = View.VISIBLE
            }
            callWidget.animate().translationX(0f).setDuration(460L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).withEndAction(null).start()
        } else if (callWidget.visibility == View.VISIBLE) {
            callWidget.animate().translationX(-travel.toFloat()).setDuration(300L)
                .setInterpolator(android.view.animation.AccelerateInterpolator(1.6f))
                .withEndAction { callWidget.visibility = View.GONE; callWidget.translationX = 0f }.start()
        }
    }

    /** Puts the now-playing card in [parent]: the standby widget card, or the call's widget slot. */
    private fun moveNowPlayingCard(parent: FrameLayout) {
        if (nowPlaying.view.parent === parent) return
        (nowPlaying.view.parent as? android.view.ViewGroup)?.removeView(nowPlaying.view)
        parent.addView(nowPlaying.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        nowPlaying.view.visibility = if (parent === callWidget || widgetCard.shown?.name == NOW_PLAYING_NAME) View.VISIBLE else View.GONE
    }

    private fun setCallWidgetLayout(on: Boolean) {
        callScrim.fadeTo(on, ms = 520L)
        if (on) museMark.visibility = View.GONE  // the next render brings it back when off
    }

    private fun updateCallWidget(inCall: Boolean) {
        // The one flipped to in the stack, if any, so a call does not jump back to another widget.
        if (!inCall) { callWidgetDismissed = null; musicAskedInCall = false }
        // In a call only what Muse shows there (widget.show, or a widget it saves during the call),
        // not the scheduled ones or the memo: those belong to the home screen. The music card shows
        // once Muse plays or changes the music in the call, or shows the player. Its time to be at the
        // front of the home screen does not count here.
        val shown = WidgetControls.shown.value?.takeIf { System.currentTimeMillis() < it.until }
        val music = if (inCall && musicAskedInCall && !this.music.hidden) this.music.entry(front = false) else null
        val due = (music ?: if (!inCall || shown == null) null else WidgetControls.widgets.value.firstOrNull { it.name == shown.name })
            ?.takeIf { it.name != callWidgetDismissed }
        val same = due?.name == callWidgetShown?.name && due?.stamp == callWidgetShown?.stamp
        if (same) return
        if ((due != null) != (callWidgetShown != null)) setCallWidgetLayout(due != null)
        callWidgetShown = due
        if (due != null) {
            // Where and how big it is on standby, so it neither moves nor reflows as a call opens.
            val box = geo.widgetBox(due.full)
            callWidget.layoutParams = (callWidget.layoutParams as FrameLayout.LayoutParams).apply {
                width = box.w; height = box.h
                leftMargin = box.x
                topMargin = box.y
            }
            if (due.name == NOW_PLAYING_NAME) {
                // The same card as on standby, moved into the call's slot while it shows there.
                callWidgetWeb?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
                callWidgetImage.setImageDrawable(null)
                moveNowPlayingCard(callWidget)
                nowPlaying.bind()
            } else {
                moveNowPlayingCard(widgetCard.view)
                callWidgetWeb = widgetPages.bind(callWidget, callWidgetImage, callWidgetWeb, due)
            }
            slideCallWidget(true, box.x + box.w)
            if (due.name == NOW_PLAYING_NAME) scheduleMusicCardAway()
        } else {
            slideCallWidget(false, callWidget.left + callWidget.width)
            callWidget.postDelayed({
                if (callWidgetShown == null) {
                    moveNowPlayingCard(widgetCard.view)
                    callWidgetWeb?.let { callWidget.removeView(it); it.destroy() }
                    callWidgetWeb = null
                    callWidgetImage.setImageDrawable(null)
                }
            }, 420L)
        }
    }

    /**
     * Muse's newest reply, and anything the user said after it, reads bright; older paragraphs dim.
     * What the user said is a step smaller and quieter than Muse's replies.
     */
    private fun emphasiseLatest(text: String): CharSequence {
        val parts = text.split("\n\n")
        val current = parts.indexOfLast { !it.startsWith(USER_LINE) }.coerceAtLeast(0)
        val out = android.text.SpannableStringBuilder()
        val flag = android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        parts.forEachIndexed { i, raw ->
            if (i > 0) {
                val gap = out.length
                out.append("\n\n")
                // The blank line between paragraphs is a half-height gap, not a full empty line.
                out.setSpan(android.text.style.RelativeSizeSpan(0.45f), gap + 1, gap + 2, flag)
            }
            val user = raw.startsWith(USER_LINE)
            val start = out.length
            out.append(if (user) raw.substring(1) else raw)
            val end = out.length
            if (end == start) return@forEachIndexed
            val latest = i >= current
            val colour = when {
                user && latest -> 0xB3FFFFFF.toInt()
                user -> 0x59FFFFFF
                latest -> null
                else -> 0x73FFFFFF
            }
            colour?.let { out.setSpan(android.text.style.ForegroundColorSpan(it), start, end, flag) }
            if (user) out.setSpan(android.text.style.RelativeSizeSpan(0.85f), start, end, flag)
        }
        return out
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

    /** Fades [this] in or out once per change of target, like a polished product would. */
    private fun View.fadeTo(show: Boolean, ms: Long = 420L, rise: Float = 0f) {
        if (fadeTargets[this] == show && (visibility == View.VISIBLE) == show) return
        fadeTargets[this] = show
        animate().cancel()
        if (show) {
            if (visibility != View.VISIBLE) {
                alpha = 0f
                translationY = rise
                visibility = View.VISIBLE
            }
            animate().alpha(1f).translationY(0f).setDuration(ms)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).withEndAction(null).start()
        } else if (visibility == View.VISIBLE) {
            animate().alpha(0f).translationY(-rise).setDuration(ms * 2 / 3)
                .setInterpolator(android.view.animation.AccelerateInterpolator())
                .withEndAction { visibility = View.GONE; translationY = 0f }.start()
        }
    }

    private var cardShown = false
    /** When a tap on the talk card started a call, so its card turns into the call's card in place. */
    private var callFromTalkMs = 0L

    /**
     * The conversation card slides in from the right as a call starts and back out as it ends,
     * under the call layer's own fade. The card, its captions and button move as one; the hang-up button stays put.
     */
    private fun slideCallCard(show: Boolean) {
        if (cardShown == show) return
        cardShown = show
        val parts = listOf<View>(callGlass, captionScrollView, callHeaderText, jumpLatestBtn)
        val shift = CARD_SLIDE_PX.toFloat()
        for (v in parts) {
            v.animate().cancel()
            if (show) {
                v.translationX = shift
                v.animate().translationX(0f).setDuration(CARD_SLIDE_MS)
                    .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start()
            } else {
                v.animate().translationX(shift).setDuration(CARD_SLIDE_MS * 2 / 3)
                    .setInterpolator(android.view.animation.AccelerateInterpolator(1.5f))
                    .withEndAction { v.translationX = 0f }.start()
            }
        }
    }

    // The call sits on top of the room: Muse stays at the left, and a soft gradient carries the captions.
    private fun buildCallLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        // As Siri does it: Muse stays clear on the left, and the conversation floats on a
        // frosted glass card on the right (a blurred copy of the scene under a translucent tint).
        // Clear: it only marks where the card is and how it moves; the card itself is [cardGlass],
        // the one window the talk card and the call share.
        callGlass = FrameLayout(context)
        place(callGlass, glassX, glassY, glassW, glassH)
        // With a widget beside the captions, the room behind steps back (under the card, in the root).
        callScrim = View(context).apply {
            visibility = View.GONE
            setBackgroundColor(0x80000000.toInt())
        }
        // A page takes no touches: a tap anywhere on it closes it for the rest of the call. The player's
        // buttons work as on the home screen; a tap beside them closes it, but not one in their row,
        // which is a button just missed.
        callWidget = object : FrameLayout(context) {
            var missedButton = false
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    missedButton = playerInCall && ev.y >= nowPlaying.buttonsTop
                    if (playerInCall) scheduleMusicCardAway(CALL_MUSIC_TOUCHED_MS)
                }
                return super.dispatchTouchEvent(ev)
            }
            override fun onInterceptTouchEvent(ev: MotionEvent) = !playerInCall
            override fun performClick() = missedButton || super.performClick()
        }.apply {
            setOnClickListener {
                val w = callWidgetShown ?: return@setOnClickListener
                callWidgetDismissed = w.name
                if (w.name == NOW_PLAYING_NAME) music.endCallTime()
                if (WidgetControls.shown.value?.name == w.name) WidgetControls.hideShown()
                updateCallWidget(true)
            }
            visibility = View.GONE
            frosted(CARD_RADIUS, WIDGET_GLASS_TINT)
        }
        callWidgetImage = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        callWidget.addView(callWidgetImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // The mirror of the conversation card about the centre line.
        place(callWidget, geo.designW - glassX - glassW, glassY, glassW, glassH)
        // Only Muse's mark, at the top left on Muse's side; the right column is all captions.
        val orb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 396f
            setGradientCenter(.65f, .28f)
            colors = intArrayOf(0xFFD3FFF7.toInt(), 0xFF47C9D6.toInt(), 0xFF6158C7.toInt(), 0xFFFFABAF.toInt())
        }
        callBodyFrame = FrameLayout(context).apply {
            outlineProvider = roundedOutline(210f)
            clipToOutline = true
            visibility = View.GONE
        }
        // In the left pane, centred on the height (30, 30 at 960x480).
        place(callBodyFrame, widgetX + 8 + (glassW - 448) / 2, (geo.designH - 420) / 2, 420, 420)
        callLiveVideoView = TextureView(context).apply {
            visibility = View.GONE
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    callLiveSurface?.release()
                    val surf = Surface(st)
                    callLiveSurface = surf
                    MuseRoomsRuntime.attachVideoSurface(surf)
                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                    }
                }

                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                    }
                }

                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    MuseRoomsRuntime.attachVideoSurface(null)
                    callLiveSurface?.release()
                    callLiveSurface = null
                    return true
                }

                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
        val videoBackdrop = View(context).apply { setBackgroundColor(Color.WHITE) }
        callBodyFrame.addView(videoBackdrop, MATCH_PARENT, MATCH_PARENT)
        callBodyFrame.place(callLiveVideoView, 35, 35, 350, 350)
        callLiveVideoCover = View(context).apply { setBackgroundColor(Color.WHITE) }
        callBodyFrame.addView(callLiveVideoCover, MATCH_PARENT, MATCH_PARENT)
        callAvatarImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
        }
        callBodyFrame.place(callAvatarImage, 19, 38, 382, 382)
        stageVisualizer = StageVisualizerView(context).apply { background = orb }
        callBodyFrame.addView(stageVisualizer, MATCH_PARENT, MATCH_PARENT)
        // A quiet status line; the captions below are what matters.
        callHeaderText = label("", 17, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(mint)
            alpha = CALL_HEADER_ALPHA
            letterSpacing = 0.02f
        }
        place(callHeaderText, glassX + 26, glassY + glassH - 44, 330, 32)
        // The words fade to clear toward an edge only while there are more of them past it, over a
        // length that grows with how much is hidden, so a line is never cut by a hard edge.
        captionScrollView = object : ScrollView(context) {
            override fun getBottomFadingEdgeStrength() =
                ((captionBottom() - scrollY).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)
            override fun getTopFadingEdgeStrength() =
                ((scrollY - captionWordsTop()).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)

            // Drags and flings stop at the first line instead of running on into the blank space
            // above it. The follower uses scrollTo, so it still glides up through that space.
            override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
                val top = minOf(captionWordsTop(), captionBottom(), this.scrollY)
                super.onOverScrolled(scrollX, scrollY.coerceAtLeast(top), clampedX, clampedY)
            }
        }.apply {
            // No padding: the fades end at the view's own edges. In padding, words drew unfaded
            // and were cut at the edge.
            isVerticalScrollBarEnabled = false
            // Only a real drag counts as reading back; a tap leaves the captions following along.
            val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
            var downY = 0f
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> downY = ev.y
                    MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(ev.y - downY) > slop &&
                        captionBottom() > captionWordsTop() &&  // all of it already shows: nothing to read back
                        captionBottom() - scrollY > CAPTION_AT_LATEST_PX
                    ) {
                        userScrolledUp = true
                        showJumpLatest(true)
                        scheduleAutoScrollResume()
                    }
                }
                false
            }
            // Back at the newest words by hand: follow along again, as the button would.
            setOnScrollChangeListener { _, _, y, _, _ ->
                if (userScrolledUp && captionBottom() - y <= CAPTION_AT_LATEST_PX) {
                    lastAutoScrollResetJob?.cancel()
                    userScrolledUp = false
                    showJumpLatest(false)
                    glideToLatest()
                }
            }
            setOnClickListener { interruptIfSpeaking() }
            captionTextView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 26f)
                setLineSpacing(0f, 1.36f)
                letterSpacing = 0.01f
                setTextColor(0xFFFFFFFF.toInt())
                setShadowLayer(12f, 0f, 1f, 0x40000000)
                gravity = Gravity.START
            }
            // Words that came before the card was laid out: the follower had stopped at the old end.
            captionTextView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop && !userScrolledUp) glideToLatest()
            }
            addView(captionTextView, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(CAPTION_FADE_PX)
            // Like Siri: the newest words sit at the bottom and the conversation grows upward.
            // A blank space one card tall above the words lets even the first line sit at the
            // bottom by scrolling, so every new line moves up the same smooth way.
            addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
                val h = bottom - top
                if (h != oldBottom - oldTop && captionTextView.paddingTop != h) {
                    captionTextView.setPadding(0, h, 0, CAPTION_REST_PX)
                    v.post { (v as ScrollView).scrollTo(0, captionBottom()) }
                }
            }
        }
        // The card's full height for words now that the hang-up button sits beside Muse.
        // From the card's top edge, so old lines fade out inside it; the bottom stays where it was.
        place(captionScrollView, glassX + 24, glassY, glassW - 48, 40 - glassY + glassH - 70)  // 24 units in from both sides; ends above the hang-up button
        jumpLatestBtn = TextView(context).apply {
            text = getString(R.string.call_jump_latest)
            // In the canvas's units like every label: it is scaled to the screen with it.
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(14, 0, 14, 0)
            // The dark pill of the volume display, a step lighter than the card and nearly solid:
            // the words pass behind it.
            background = roundedBg(0xF2383C47.toInt(), 22f, 0x33FFFFFF, 1)
            visibility = View.GONE
            setOnClickListener {
                userScrolledUp = false
                showJumpLatest(false)
                captionScrollView.post { glideToLatest() }
            }
        }
        // Centered in the card, on the hang-up button's row.
        place(jumpLatestBtn, glassX + (glassW - 140) / 2, glassY + glassH - 46 - 22, 140, 44)
        // Hang up: a round red button with only the handset, as on a phone.
        hangupBtn = TextView(context).apply {
            // Clearly the way out without shouting: a clean coral red, slightly translucent.
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xD9F2555A.toInt())
            }
            contentDescription = getString(R.string.call_hangup)
            val handset = getDrawable(R.drawable.ic_hangup)!!.mutate().apply { setTint(Color.WHITE) }
            foreground = android.graphics.drawable.InsetDrawable(handset, 9)
            setOnClickListener { MuseRoomsRuntime.hangupCall() }
            visibility = View.GONE
        }
    }

    private lateinit var setupProgress: LinearLayout
    private val SETUP_DONE_COLUMN = 220
    private lateinit var setupAvatar: FrameLayout
    private lateinit var setupAvatarImage: ImageView
    private val setupPrefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    /** True while the setup shows only what an update added. */
    private var setupForUpdate = false
    private var setupUpdateChecked = false

    /** The setup version this device has been through; a device set up before versions were kept is 1. */
    private fun setupDone(): Int = setupPrefs.getInt("done", 1)

    private fun finishSetup() {
        setupPrefs.edit().putInt("done", SETUP_VERSION).apply()
        setupForUpdate = false
        MuseRoomsRuntime.openSetupStep(null)
    }

    /** Once per start, on standby: shows the setup screens an update added since this device was set up. */
    private fun offerNewSetup(st: MuseRoomsUiState) {
        if (setupUpdateChecked || !st.hasSdkToken || !st.isPaired || st.effectiveStage != ScreenStage.STANDBY) return
        setupUpdateChecked = true
        val done = setupDone()
        val first = SETUP_STEP_SINCE.indexOfFirst { it > done }
        if (first < 0) return
        setupForUpdate = true
        MuseRoomsRuntime.openSetupStep(first + 1)
    }

    /**
     * Setup in four screens: the SDK token, pairing with the Muse app, the passcode, and done. The
     * same ground and buttons as the settings; a bar at the top shows how far along it is.
     */
    private fun buildSetupLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        setBackgroundColor(0xFF11172E.toInt())
        isClickable = true
        place(ImageView(context).apply {
            setImageBitmap(markBitmap(MUSE_BLUE, false))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, geo.mark.x, geo.mark.y, geo.mark.w, geo.mark.h)
        setupProgress = LinearLayout(context).apply { gravity = Gravity.CENTER }
        repeat(SETUP_STEPS) { i ->
            setupProgress.addView(View(context), LinearLayout.LayoutParams(72, 6).apply { if (i > 0) marginStart = 10 })
        }
        place(setupProgress, (geo.designW - 300) / 2, 44, 300, 6)
        setupCloseBtn = roundButton(R.drawable.ic_close, getString(R.string.cd_back_to_standby)) {
            // Closing what an update added counts as seen: it is not offered again.
            if (setupForUpdate) finishSetup() else MuseRoomsRuntime.openSetupStep(null)
        }
        place(setupCloseBtn, geo.designW - 94, 24, 54, 54)
        fun text(size: Int, color: Int, bold: Boolean = false) = label("", size, bold).apply {
            gravity = Gravity.START or Gravity.TOP
            setTextColor(color)
            setLineSpacing(6f, 1f)
        }
        setupStepHeader = text(17, 0xFF8FA3CC.toInt(), bold = true)
        place(setupStepHeader, 48, 92, geo.designW - 96, 26)
        setupTitle = text(32, Color.WHITE, bold = true)
        place(setupTitle, 48, 120, geo.designW - 96, 46)
        setupStatus = text(20, 0xFFD4DAEF.toInt())
        place(setupStatus, 48, 174, geo.designW - 96, 64)
        setupHelpTitle = text(17, 0xFF8FA3CC.toInt(), bold = true)
        place(setupHelpTitle, 48, 246, geo.designW - 96, 26)
        setupHelp = text(18, 0xFFD4DAEF.toInt())
        place(setupHelp, 48, 274, geo.designW - 96, 100)
        val actions = LinearLayout(context).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        setupSecondaryBtn = label("", 20, true).apply {
            background = roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
            setPadding(28, 0, 28, 0)
        }
        actions.addView(setupSecondaryBtn, LinearLayout.LayoutParams(WRAP_CONTENT, 56).apply { marginEnd = 14 })
        setupPrimaryBtn = label("", 20, true).apply { setPadding(32, 0, 32, 0) }
        actions.addView(setupPrimaryBtn, WRAP_CONTENT, 56)
        place(actions, 48, geo.designH - 92, geo.designW - 96, 56)
        // The owner's Muse in a round frame on the done screen.
        setupAvatarImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) = outline.setOval(0, 0, view.width, view.height)
            }
            clipToOutline = true
        }
        setupAvatar = FrameLayout(context).apply {
            visibility = View.GONE
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x12FFFFFF)
                setStroke(4, MUSE_BLUE)
            }
            setPadding(8, 8, 8, 8)
            addView(setupAvatarImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        // Centred over the done button, which takes the column's width on that screen.
        place(setupAvatar, geo.designW - 48 - SETUP_DONE_COLUMN / 2 - 92, 124, 184, 184)
    }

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

    private fun numberAndKind(c: Callee): String {
        val kind = when (c.kind) {
            "mobile" -> R.string.number_mobile
            "home" -> R.string.number_home
            "work" -> R.string.number_work
            else -> return c.number
        }
        return getString(R.string.number_with_kind, c.number, getString(kind))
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

    private var followLastMs = 0L

    /**
     * Eases the captions toward their newest line, frame by frame. Words arrive in many small
     * pieces; restarting an animation for each one moved the text in jerky steps, while this
     * follower simply keeps going toward the latest end and settles there.
     */
    private val captionFollow = object : Runnable {
        override fun run() {
            if (userScrolledUp) return
            val target = captionBottom()
            val y = captionScrollView.scrollY
            val d = target - y
            if (kotlin.math.abs(d) <= 1) {
                captionScrollView.scrollTo(0, target)
                followLastMs = 0L
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = if (followLastMs == 0L) 16L else (now - followLastMs).coerceIn(1L, 64L)
            followLastMs = now
            val k = 1f - kotlin.math.exp(-dt / CAPTION_FOLLOW_TAU_MS)
            var step = (d * k).toInt()
            if (step == 0) step = if (d > 0) 1 else -1
            captionScrollView.scrollTo(0, y + step)
            captionScrollView.postOnAnimation(this)
        }
    }

    private fun captionBottom(): Int {
        val child = captionScrollView.getChildAt(0) ?: return 0
        return (child.height + captionScrollView.paddingTop + captionScrollView.paddingBottom -
            captionScrollView.height).coerceAtLeast(0)
    }

    /** Where the captions are scrolled to when their first line sits at the top of the card. */
    private fun captionWordsTop(): Int = (captionTextView.paddingTop - CAPTION_TOP_INSET_PX).coerceAtLeast(0)

    /** The button shares its row with the countdown line, which steps aside while it shows. */
    private fun showJumpLatest(show: Boolean) {
        jumpLatestBtn.fadeTo(show, ms = 240L)
        callHeaderText.animate().alpha(if (show) 0f else CALL_HEADER_ALPHA).setDuration(160L).start()
    }

    /** A new call starts without the button, with no fade left over from the last one. */
    private fun resetJumpLatest() {
        jumpLatestBtn.animate().cancel()
        jumpLatestBtn.visibility = View.GONE
        fadeTargets[jumpLatestBtn] = false
        callHeaderText.animate().cancel()
        callHeaderText.alpha = CALL_HEADER_ALPHA
    }

    private fun glideToLatest() {
        captionScrollView.removeCallbacks(captionFollow)
        followLastMs = 0L
        captionScrollView.postOnAnimation(captionFollow)
    }

    private fun scheduleAutoScrollResume() {
        lastAutoScrollResetJob?.cancel()
        lastAutoScrollResetJob = uiScope.launch {
            delay(4000L)
            userScrolledUp = false
            showJumpLatest(false)
            captionScrollView.post { glideToLatest() }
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
    /** A call wakes the screen once, when it comes; resting again during it is the owner's choice. */
    private val callArrival = CallArrival()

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

    /**
     * Whether the call screen is up. Right after the wake word the home screen stays as it
     * is, with only the edge glow listening; the call screen comes in once there is
     * something to show (Muse thinking or speaking, captions, video) or the owner taps.
     */
    private var callEngaged = false
    private var callTurned = false
    private var engageAt = 0L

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
        perimeterView.post { refreshGlasses() }
        val stage = st.effectiveStage
        // The link came back while another screen showed: the next outage counts from its own start.
        if (offlineSince != 0L && st.linkConnected) {
            offlineSince = 0L
            talk.removeCallbacks(offlineTick)
        }
        if (st.callPhase == CallPhase.IDLE || stage != ScreenStage.CALL) { callEngaged = false; engageAt = 0L }
        // Muse calling and nobody has answered: the ring card, not the conversation.
        else if (st.museCalling) { callEngaged = false; engageAt = 0L }
        // A word with Muse in a phone call: the call's card stays, with the way back to it.
        else if (st.phoneHeld) { callEngaged = false; engageAt = 0L }
        // Whether to call someone: the call card takes the conversation's place until the owner answers.
        else if (CallOut.card.value != null) { callEngaged = false; engageAt = 0L }
        // The answer to Muse's call: the conversation opens on the right at once, and closes when it ends.
        else if (st.museCallTalk) callEngaged = true
        else if (st.videoCallEnabled) callEngaged = true
        // A short request Muse may run as a quick action: the card waits; the call may just close.
        else if (st.quickPending) engageAt = 0L
        else if (!callEngaged && (st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.SPEAKING ||
                st.transcriptText.isNotBlank())) {
            // A short wait first: "Hey Muse ... never mind" ends the call within it, so the card
            // does not open just to close.
            val now = SystemClock.uptimeMillis()
            if (engageAt == 0L) {
                engageAt = now + ENGAGE_DELAY_MS
                rootFrame.postDelayed({ renderState(MuseRoomsRuntime.state.value) }, ENGAGE_DELAY_MS + 16)
            } else if (now >= engageAt) callEngaged = true
        }
        val callShown = stage == ScreenStage.CALL && callEngaged
        val homeLook = stage == ScreenStage.STANDBY || (stage == ScreenStage.CALL && !callEngaged)
        if (stage != ScreenStage.STANDBY || !st.isPaired) pickers.dismiss()
        if (stage != lastRenderedStage) {
            lastRenderedStage = stage
            applyImmersiveFullscreen()
            if (stage == ScreenStage.CALL) {
                settingsOverlay.visibility = View.GONE  // inside renderState: no re-render
                userScrolledUp = false
                resetJumpLatest()
                lastLiveVideoW = 0
                lastLiveVideoH = 0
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
        if (callShown && !cardShown && talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) {
            // Started from the talk card: the call's card is already in place, so no slide or fade in.
            callFromTalkMs = 0L
            cardShown = true
            fadeTargets[callContainer] = true
            callContainer.animate().cancel()
            callContainer.alpha = 1f
            callContainer.translationY = 0f
            callContainer.visibility = View.VISIBLE
            talkCard.animate().cancel()
            talkCard.visibility = View.GONE
        }
        if (!callShown && callFromTalkMs != 0L && !talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) callFromTalkMs = 0L
        slideCallCard(callShown)
        hangupBtn.fadeTo(stage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE && !st.museCalling && !st.phoneHeld && CallOut.card.value == null, ms = CARD_SLIDE_MS)
        callContainer.fadeTo(callShown, ms = CARD_SLIDE_MS)
        updateCallWidget(callShown && !st.videoCallEnabled)
        setupContainer.fadeTo(stage == ScreenStage.SETUP)

        ensureStillBitmapLoaded(st.avatarAssets)
        // Live H.264 and avatar clips share the hardware decoder, so the room steps aside for live video.
        val liveCall = stage == ScreenStage.CALL && st.videoCallEnabled
        val roomShown = stage != ScreenStage.SETUP && (!showSuspended || sleepClip != null)
        // muse.ai covers everything but the call edge; the room pauses underneath.
        val museShown = musePanel.isOpen && roomShown
        musePanel.fadeTo(museShown, ms = 360L)
        updateMuseMark(st, stage != ScreenStage.SETUP && !museShown && callWidgetShown == null)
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
            (talkLook || ringShown) && !callShown -> -callShiftPx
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
                it == "idle" && ringShown && st.callFace is CallFace.Ringing && RoomControls.actionFile("incoming") != null -> "incoming"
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
        room.setAvatar(loadedStillBitmap, when (st.callPhase) {
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> assets.wakingClip ?: assets.idleClip
            CallPhase.THINKING -> assets.workingClip ?: assets.idleClip
            else -> assets.idleClip
        })

        when (stage) {
            ScreenStage.STANDBY -> if (!showSuspended) renderStandby(st)
            ScreenStage.CALL -> renderCall(st)
            ScreenStage.SETUP -> renderSetup(st)
        }
        if (settingsOverlay.visibility == View.VISIBLE) settings.render(st) else owner.unlocked = false
        renderNotices()
        if (music.followPhone(st.phoneCalls.busy)) rootFrame.postDelayed({ updateWidget(); renderState(MuseRoomsRuntime.state.value) }, MusicHold.SETTLED_MS + 50)
        renderCallCard(st)
        if (resumed) offerNewSetup(st)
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
            // A call has the whole screen ([renderCallCard]); the pill waits.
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
        if (!room.hasScene && chromeLaidOut && !callEngaged) setChromeInk(dark = true)
    }

    private fun renderCall(st: MuseRoomsUiState) {
        // The home screen's hints (how to get a room, tap to talk) are not for a call.
        talk.fadeTo(false, rise = 8f)
        val countdown = st.callPhase == CallPhase.LISTENING && st.hangupSeconds > 0
        callHeaderText.setTextColor(if (countdown) 0xFFFFB648.toInt() else mint)
        callHeaderText.text = when {
            // The edge glow already says listening, thinking or speaking; words only when they help.
            countdown -> getString(R.string.call_phase_countdown, st.hangupSeconds)
            else -> ""
        }
        // TextureView only creates its surface while VISIBLE, so a cover hides it until live video starts.
        val live = st.videoCallEnabled && st.liveVideoActive
        callLiveVideoView.visibility = if (st.videoCallEnabled) View.VISIBLE else View.GONE
        callLiveVideoCover.visibility = if (live) View.GONE else View.VISIBLE
        if (live && st.liveVideoWidth > 0 && st.liveVideoHeight > 0 &&
            (st.liveVideoWidth != lastLiveVideoW || st.liveVideoHeight != lastLiveVideoH)) {
            lastLiveVideoW = st.liveVideoWidth
            lastLiveVideoH = st.liveVideoHeight
            applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
        }
        // In a voice call Muse is the figure in the room; the round frame is only for live video
        // or when there is no avatar to show.
        val inRoom = !st.videoCallEnabled && (room.hasScene ||
            (st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia))
        callBodyFrame.fadeTo(!inRoom)
        val still = !live && loadedStillBitmap != null
        if (still) callAvatarImage.setImageBitmap(loadedStillBitmap)
        callAvatarImage.visibility = if (still) View.VISIBLE else View.GONE
        val visualize = !inRoom && !live && !still
        stageVisualizer.visibility = if (visualize) View.VISIBLE else View.GONE
        if (visualize) stageVisualizer.updateState(st.callPhase, MuseRoomsRuntime.state.value.micRms)
        val transcript = st.transcriptText
        if (transcript.isNotBlank()) lastTalk = transcript
        if (transcript != lastRenderedTranscript) {
            lastRenderedTranscript = transcript
            captionTextView.text = emphasiseLatest(transcript)
            if (!userScrolledUp) captionScrollView.post { glideToLatest() }
        }
    }

    private fun renderSetup(st: MuseRoomsUiState) {
        val step = st.effectiveSetupStep
        setupCloseBtn.visibility = if (st.hasSdkToken && st.isPaired) View.VISIBLE else View.GONE
        if (step > SETUP_STEPS) ensureStillBitmapLoaded(st.avatarAssets)
        val avatar = loadedStillBitmap?.takeIf { step > SETUP_STEPS }
        if (setupAvatarImage.drawable == null || (setupAvatarImage.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap !== avatar) {
            setupAvatarImage.setImageBitmap(avatar)
        }
        setupAvatar.visibility = if (avatar != null) View.VISIBLE else View.GONE
        setupPrimaryBtn.minWidth = if (avatar != null) SETUP_DONE_COLUMN else 0
        for (i in 0 until setupProgress.childCount) {
            setupProgress.getChildAt(i).background = roundedBg(if (i < step) MUSE_BLUE else 0x2BFFFFFF, 3f)
        }
        setupStepHeader.text = when {
            step > SETUP_STEPS -> ""
            setupForUpdate -> getString(R.string.setup_new_header)
            else -> getString(R.string.setup_step_of, step, SETUP_STEPS)
        }
        fun primary(text: String, filled: Boolean = true, action: () -> Unit) = setupPrimaryBtn.apply {
            this.text = text
            background = if (filled) roundedBg(MUSE_BLUE, 28f) else roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
            setTextColor(Color.WHITE)
            setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); action() }
        }
        fun secondary(text: String?, action: () -> Unit = {}) = setupSecondaryBtn.apply {
            visibility = if (text == null) View.GONE else View.VISIBLE
            this.text = text.orEmpty()
            setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); action() }
        }
        when (step) {
            1 -> {
                setupTitle.text = getString(R.string.setup_token_title)
                if (st.hasSdkToken) {
                    setupStatus.text = getString(R.string.setup_token_done, st.sdkTokenMasked)
                    primary(getString(R.string.setup_next)) { MuseRoomsRuntime.openSetupStep(2) }
                    secondary(getString(R.string.setup_token_again)) { tokenDialog.show() }
                } else {
                    setupStatus.text = getString(R.string.setup_token_lead)
                    primary(getString(R.string.setup_token_enter)) { tokenDialog.show() }
                    secondary(null)
                }
                setupHelpTitle.text = getString(R.string.setup_token_help_title)
                setupHelp.text = getString(R.string.setup_token_help)
            }
            2 -> {
                setupTitle.text = getString(R.string.setup_pair_title)
                if (st.pairingWindowOpen) {
                    setupStatus.text = getString(R.string.setup_pair_open, st.pairingRemainingSec / 60, st.pairingRemainingSec % 60) +
                        st.pairingStatusText.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
                    primary(getString(R.string.setup_pair_stop), filled = false) { MuseRoomsRuntime.stopBlePairing() }
                } else {
                    setupStatus.text = st.pairingStatusText.ifEmpty {
                        getText(if (st.needsPairingRepair) R.string.setup_pair_repair else R.string.setup_pair_lead)
                    }
                    primary(getString(R.string.setup_pair_start)) { MuseRoomsRuntime.startBlePairing(force = st.isPaired) }
                }
                secondary(getString(R.string.setup_back)) {
                    MuseRoomsRuntime.stopBlePairing()
                    MuseRoomsRuntime.openSetupStep(1)
                }
                setupHelpTitle.text = getString(R.string.setup_pair_help_title)
                setupHelp.text = getString(R.string.setup_pair_help, st.bleName)
            }
            3 -> {
                setupTitle.text = getString(R.string.setup_pin_title)
                if (ownerPin.isSet) {
                    setupStatus.text = getString(R.string.setup_pin_done)
                    primary(getString(R.string.setup_next)) { MuseRoomsRuntime.openSetupStep(4) }
                    secondary(getString(R.string.setup_pin_again)) { owner.setNewPin { renderSetup(MuseRoomsRuntime.state.value) } }
                } else {
                    setupStatus.text = getString(R.string.setup_pin_lead)
                    primary(getString(R.string.setup_pin_set)) { owner.setNewPin { MuseRoomsRuntime.openSetupStep(4) } }
                    secondary(getString(R.string.setup_later)) { MuseRoomsRuntime.openSetupStep(4) }
                }
                setupHelpTitle.text = getString(R.string.setup_pin_help_title)
                setupHelp.text = getString(R.string.setup_pin_help)
            }
            else -> {
                setupStepHeader.text = getString(R.string.setup_done_header)
                setupTitle.text = if (setupForUpdate) getString(R.string.setup_done_update_title) else getString(R.string.setup_done_title, st.museName)
                setupStatus.text = getString(R.string.setup_done_lead)
                primary(getString(R.string.setup_done_start)) { finishSetup() }
                secondary(null)
                setupHelpTitle.text = getString(R.string.setup_done_help_title)
                setupHelp.text = getText(R.string.setup_done_help)
            }
        }
    }

    private fun stillCacheKey(assets: AvatarAssets): String? {
        val file = assets.stillFile?.takeIf { it.isFile } ?: return null
        return "${assets.ownerKey}|${file.absolutePath}|${assets.revision}|${assets.stillVersion}|${file.lastModified()}|${file.length()}"
    }

    private var stillAssets: AvatarAssets? = null

    private fun ensureStillBitmapLoaded(assets: AvatarAssets) {
        // The same assets object means nothing changed; skip the file checks on every render.
        if (assets === stillAssets) return
        stillAssets = assets
        val key = stillCacheKey(assets)
        if (key == loadedStillKey) return
        loadedStillKey = key
        val path = assets.stillFile?.takeIf { it.isFile }?.absolutePath
        if (path == null) {
            loadedStillBitmap = null
            return
        }
        uiScope.launch {
            val bitmap = withContext(Dispatchers.IO) { Pictures.load(File(path)) }
            // The call card shows it small.
            bitmap?.setHasMipMap(true)
            if (loadedStillKey != key) return@launch
            loadedStillBitmap = bitmap
            renderState(MuseRoomsRuntime.state.value)
        }
    }

    private fun applyAspectFitMatrix(view: TextureView, videoW: Int, videoH: Int) {
        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
        val videoAspect = videoW.toFloat() / videoH.toFloat()
        val viewAspect = vw / vh
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        } else {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        }
        val m = Matrix()
        m.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
        view.setTransform(m)
    }

}
