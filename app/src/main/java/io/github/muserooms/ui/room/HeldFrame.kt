package io.github.muserooms.ui.room

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView

/** The last frame, held on top while the decoder switches clips, then faded away. */
internal class HeldFrame(context: Context) {
    val view = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        visibility = View.GONE
    }

    val up: Boolean get() = view.visibility == View.VISIBLE

    fun hold(frame: Bitmap) {
        view.animate().cancel()
        view.setImageBitmap(frame)
        view.alpha = 1f
        view.visibility = View.VISIBLE
    }

    fun release(ms: Long = SCENE_BLEND_MS) {
        if (!up) return
        view.animate().alpha(0f).setDuration(ms).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
            view.visibility = View.GONE
            view.setImageDrawable(null)
        }.start()
    }

    companion object {
        /** Blend when a clip starts or ends: short enough that two poses never show at once. */
        const val CLIP_SWAP_MS = 140L
        /** A new scene blends in slowly. */
        const val SCENE_BLEND_MS = 700L
    }
}
