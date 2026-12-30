package io.github.muserooms.ui.room

import io.github.muserooms.screen.ScreenGeometry

/** How much a video, which its view stretches to its own size, is scaled about the view's middle to look right. */
internal data class VideoScale(val x: Float, val y: Float)

/** The scene covers the panel: a wide one fills the height and runs off the sides, a narrow one fills the width. */
internal fun coverScale(videoAspect: Float, viewAspect: Float): VideoScale =
    if (videoAspect > viewAspect) VideoScale(videoAspect / viewAspect, 1f) else VideoScale(1f, viewAspect / videoAspect)

/** The avatar's clip fits inside its round frame, all of it showing. */
internal fun insideScale(videoAspect: Float, viewAspect: Float): VideoScale =
    if (videoAspect > viewAspect) VideoScale(1f, viewAspect / videoAspect) else VideoScale(videoAspect / viewAspect, 1f)

/** Where a picture is drawn on the panel: its scale and its top left corner. */
internal data class PicturePlace(val scale: Float, val x: Float, val y: Float)

/** A [picW]x[picH] picture covering a [w]x[h] panel, moved sideways by [pan]. */
internal fun scenePicture(picW: Float, picH: Float, w: Int, h: Int, pan: Float): PicturePlace {
    val s = maxOf(w / picW, h / picH)
    return PicturePlace(s, (w - picW * s) / 2f + pan, (h - picH * s) / 2f)
}

/** The empty room. On a wide phone it ends before Muse is at its place: it stops there, and only Muse goes on. */
internal fun emptyRoomPicture(picW: Float, picH: Float, w: Int, h: Int, pan: Float): PicturePlace {
    val place = scenePicture(picW, picH, w, h, pan)
    return place.copy(x = place.x.coerceIn(minOf(0f, w - picW * place.scale), 0f))
}

/** Where the round frame stands: its top left corner in screen px, and its scale from there. */
internal data class RoundPlace(val left: Int, val top: Int, val scale: Float)

/** The round frame's size in design units, before [CENTRED_SCALE]. */
internal const val CIRCLE = 400
/** The centred circle: 288 units across from y 80, clear of the notice line under it (y 400). */
private const val CENTRED_SCALE = 0.72f
private const val CENTRED_TOP = 80

/** Always in the middle of the room, 288 units across from y 80; the room's slide moves it. */
internal fun roundPlace(geo: ScreenGeometry) = RoundPlace(
    left = geo.px(((geo.designW - CIRCLE * CENTRED_SCALE) / 2).toInt()),
    top = geo.px(CENTRED_TOP),
    scale = geo.scale * CENTRED_SCALE,
)
