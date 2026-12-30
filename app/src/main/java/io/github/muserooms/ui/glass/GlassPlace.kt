package io.github.muserooms.ui.glass

/** A part of the scene: from its left and top edge, 0 to 1 across the whole of it. It may reach past the scene's edges. */
internal data class ScenePart(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** For the shaders, which count from the bottom: takes 0 to 1 across a pane to this part. */
    fun matrix(): FloatArray = FloatArray(16).also {
        it[0] = right - left
        it[5] = bottom - top
        it[10] = 1f
        it[15] = 1f
        it[12] = left
        it[13] = 1f - bottom
    }
}

/** Where the scene is drawn on the room: its top left corner and its size, in px. */
internal data class SceneBox(val x: Float, val y: Float, val w: Float, val h: Float) {
    /** The part of the scene behind a card at [left], [top] on the room; null when there is no scene or no card. */
    fun behind(left: Float, top: Float, width: Float, height: Float): ScenePart? =
        if (w <= 0f || h <= 0f || width <= 0f || height <= 0f) null
        else ScenePart((left - x) / w, (top - y) / h, (left + width - x) / w, (top + height - y) / h)
}

/** Leaves everything where it is. */
internal val UPRIGHT = ScenePart(0f, 0f, 1f, 1f).matrix()

/** Pictures come with their top line first, the other way round from what GL draws. */
internal val TOP_FIRST = FloatArray(16).also { it[0] = 1f; it[5] = -1f; it[10] = 1f; it[13] = 1f; it[15] = 1f }
