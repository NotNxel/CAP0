package com.cap0.studio.render

import com.cap0.studio.data.model.StyleId

/** How the 3D studio is lit and finished for each app theme. Colours are ARGB ints. */
data class RenderLook(
    val style: StyleId,
    /** mannequin finish used when the body profile follows the theme */
    val finish: Int,
    /** sample garment colour for theme previews */
    val previewTop: Int,
    val accent: Int,
    val platformBase: Int,
    val platformTicks: Int,
    val sunIntensity: Float,
    val sunRgb: FloatArray,
    val rimIntensity: Float,
    val rimRgb: FloatArray,
    val iblIntensity: Float,
) {
    companion object {
        private val MONO = RenderLook(
            StyleId.MONO, finish = 0xFFE9E6E1.toInt(), previewTop = 0xFF8F8D89.toInt(), accent = 0xFFF2F1EE.toInt(),
            platformBase = 0xFF141416.toInt(), platformTicks = 0xFF4A4A4E.toInt(),
            sunIntensity = 60_000f, sunRgb = floatArrayOf(1f, 0.99f, 0.97f),
            rimIntensity = 95_000f, rimRgb = floatArrayOf(0.93f, 0.95f, 1f), iblIntensity = 25_000f,
        )
        private val GLASS = RenderLook(
            StyleId.GLASS, finish = 0xFFCFD3DC.toInt(), previewTop = 0xFF8B86B8.toInt(), accent = 0xFFB9B4FF.toInt(),
            platformBase = 0xFF151824.toInt(), platformTicks = 0xFF4A4F66.toInt(),
            sunIntensity = 54_000f, sunRgb = floatArrayOf(0.97f, 0.97f, 1f),
            rimIntensity = 135_000f, rimRgb = floatArrayOf(0.73f, 0.71f, 1f), iblIntensity = 21_000f,
        )
        private val ATELIER = RenderLook(
            StyleId.ATELIER, finish = 0xFFA48B74.toInt(), previewTop = 0xFFD8CEBD.toInt(), accent = 0xFF3F4F36.toInt(),
            platformBase = 0xFFE4DDD1.toInt(), platformTicks = 0xFFB5AB9B.toInt(),
            sunIntensity = 64_000f, sunRgb = floatArrayOf(1f, 0.985f, 0.965f),
            rimIntensity = 42_000f, rimRgb = floatArrayOf(1f, 0.97f, 0.94f), iblIntensity = 34_000f,
        )

        fun of(style: StyleId) = when (style) {
            StyleId.MONO -> MONO
            StyleId.GLASS -> GLASS
            StyleId.ATELIER -> ATELIER
        }
    }
}
