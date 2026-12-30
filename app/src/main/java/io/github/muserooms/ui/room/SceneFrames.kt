package io.github.muserooms.ui.room

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.view.TextureView
import android.view.View
import android.widget.ImageView

/** Reads what the scene shows now, from its video or its picture. */
internal class SceneFrames(
    private val room: View,
    private val video: TextureView,
    private val picture: ImageView,
    /** Whether a clip plays (or prepares) in [video]. */
    private val playsVideo: () -> Boolean,
) {
    private val pictureUp: Boolean get() = picture.visibility == View.VISIBLE

    /** Average brightness, 0..1, inside a box of a [spaceW]x[spaceH] space; null when there is no scene to read. */
    fun luma(left: Int, top: Int, right: Int, bottom: Int, spaceW: Int, spaceH: Int): Float? {
        val small = when {
            playsVideo() -> video.getBitmap(SMALL_W, SMALL_H)
            pictureUp && picture.drawable != null -> drawnPicture(SMALL_W, SMALL_H)
            else -> null
        } ?: return null
        val luma = averageLuma(smallBox(left, top, right, bottom, spaceW, spaceH), small::getPixel)
        small.recycle()
        return luma
    }

    /** The scene as shown, shrunk to [w]x[h], or null without a scene frame. */
    fun snapshot(w: Int, h: Int): Bitmap? = when {
        playsVideo() && room.width > 0 -> video.getBitmap(w, h)?.let { raw ->
            // getBitmap ignores the view's transform; apply it (scale and pan) at this size.
            val sx = w.toFloat() / room.width
            val sy = h.toFloat() / room.height
            val m = Matrix().apply {
                setScale(1f / sx, 1f / sy)
                postConcat(video.getTransform(null))
                postScale(sx, sy)
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                val c = Canvas(it)
                (room.background as? ColorDrawable)?.let { bg -> c.drawColor(bg.color) }
                c.drawBitmap(raw, m, Paint(Paint.FILTER_BITMAP_FLAG))
                raw.recycle()
            }
        }
        pictureUp && picture.drawable != null && room.width > 0 -> drawnPicture(w, h)
        else -> null
    }

    private fun drawnPicture(w: Int, h: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.scale(w.toFloat() / room.width, h.toFloat() / room.height)
            picture.draw(c)
        }

    /** The current frame in the room's full size, or null when nothing shows. */
    fun full(): Bitmap? = when {
        // getBitmap() ignores the view's transform (the crop and pan), so draw it with that
        // matrix; otherwise the held frame shows the whole panorama squeezed for a moment.
        playsVideo() -> video.bitmap?.let { raw ->
            roomSized().also {
                Canvas(it).drawBitmap(raw, video.getTransform(null), Paint(Paint.FILTER_BITMAP_FLAG))
                raw.recycle()
            }
        }
        pictureUp -> picture.drawable?.let { roomSized().also { picture.draw(Canvas(it)) } }
        else -> null
    }

    private fun roomSized(): Bitmap =
        Bitmap.createBitmap(room.width.coerceAtLeast(1), room.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)

    /** The colour at the edge of the video that [pan] has brought into view, or null when it cannot be read. */
    fun edgeColour(pan: Float): Int? {
        val small = video.getBitmap(SMALL_W, SMALL_H) ?: return null
        // The frame is read as shown, already moved: take the colour just inside the scene's edge.
        val colour = columnColour(edgeColumn(pan, room.width), small::getPixel)
        small.recycle()
        return colour
    }
}
