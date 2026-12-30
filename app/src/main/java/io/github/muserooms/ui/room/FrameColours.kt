package io.github.muserooms.ui.room

/** The size a frame is shrunk to when only its colours count. */
internal const val SMALL_W = 96
internal const val SMALL_H = 48

/** A part of the small frame, right and bottom not included. */
internal data class SmallBox(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Where a box of a [spaceW]x[spaceH] space lies on the small frame; at least one pixel. */
internal fun smallBox(left: Int, top: Int, right: Int, bottom: Int, spaceW: Int, spaceH: Int): SmallBox {
    val x0 = (SMALL_W * left / spaceW).coerceIn(0, SMALL_W - 1)
    val y0 = (SMALL_H * top / spaceH).coerceIn(0, SMALL_H - 1)
    return SmallBox(x0, y0, (SMALL_W * right / spaceW).coerceIn(x0 + 1, SMALL_W), (SMALL_H * bottom / spaceH).coerceIn(y0 + 1, SMALL_H))
}

/** Average brightness of [box], 0..1, as the eye weighs the colours. [pixel] gives the ARGB colour at x, y. */
internal fun averageLuma(box: SmallBox, pixel: (Int, Int) -> Int): Float {
    var sum = 0f
    for (y in box.top until box.bottom) for (x in box.left until box.right) {
        val p = pixel(x, y)
        sum += 0.2126f * red(p) + 0.7152f * green(p) + 0.0722f * blue(p)
    }
    return sum / ((box.right - box.left) * (box.bottom - box.top) * 255f)
}

/** The column of the small frame just inside the edge of a narrow scene moved over by [pan] on a panel [width] wide. */
internal fun edgeColumn(pan: Float, width: Int): Int {
    val edge = if (pan > 0) pan + 4f else width + pan - 4f
    return (edge / width.coerceAtLeast(1) * SMALL_W).toInt().coerceIn(0, SMALL_W - 1)
}

/** The average colour of column [x] of the small frame, opaque. */
internal fun columnColour(x: Int, pixel: (Int, Int) -> Int): Int {
    var r = 0
    var g = 0
    var b = 0
    for (y in 0 until SMALL_H) { val c = pixel(x, y); r += red(c); g += green(c); b += blue(c) }
    return (0xFF shl 24) or ((r / SMALL_H) shl 16) or ((g / SMALL_H) shl 8) or (b / SMALL_H)
}

private fun red(c: Int) = (c shr 16) and 0xFF
private fun green(c: Int) = (c shr 8) and 0xFF
private fun blue(c: Int) = c and 0xFF
