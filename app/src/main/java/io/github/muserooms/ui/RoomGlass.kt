package io.github.muserooms.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.standby.CardGlass
import io.github.muserooms.ui.standby.roundedOutline

/**
 * Frosted glass behind a card over the room: a tiny copy of the part of the scene behind it,
 * scaled back up (bilinear), under a tint. Every card on the room gets one ([frost]).
 */
internal class RoomGlass(private val room: RoomView, private val geo: ScreenGeometry) : CardGlass {
    private class Glass(val host: View, val image: ImageView) {
        var key: Any? = null
        /** Shown at the last refresh: a card that has just appeared needs new glass at once. */
        var wasShown = false
    }

    private val glasses = mutableListOf<Glass>()
    private var refreshedMs = 0L

    override fun frost(card: FrameLayout, radius: Float, tint: Int): FrameLayout {
        card.clipToOutline = true
        card.outlineProvider = roundedOutline(radius)
        card.background = null
        val image = ImageView(card.context).apply { scaleType = ImageView.ScaleType.FIT_XY }
        card.addView(image, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        card.addView(View(card.context).apply { setBackgroundColor(tint) }, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        glasses += Glass(card, image)
        return card
    }

    override fun forget(card: FrameLayout) { glasses.removeAll { it.host === card } }

    /** Renews the glass of every card on screen; a still scene that has not moved keeps its glass. */
    override fun refresh(force: Boolean) {
        val now = SystemClock.uptimeMillis()
        val shown = glasses.filter { it.host.isShown && it.host.width > 0 }
        val appeared = shown.filter { !it.wasShown }
        glasses.forEach { it.wasShown = it in shown }
        // Glass left from the last time a card was up shows an old frame: renew it as the card appears.
        appeared.forEach { it.key = null }
        if (!force && appeared.isEmpty() && now - refreshedMs < 250L) return
        if (shown.isEmpty() || room.width <= 0 || room.height <= 0) return
        refreshedMs = now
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
}
