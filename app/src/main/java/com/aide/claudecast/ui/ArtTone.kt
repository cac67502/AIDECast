package com.aide.claudecast.ui

import kotlin.math.abs

/** The colour a picture is mostly made of: hue in degrees (0 to 360) and strength (0 to 1). */
data class ArtTone(val hue: Float, val saturation: Float)

private const val SLICES = 24

/**
 * Finds the main colour of a picture given as ARGB pixels, or null when the picture is
 * (nearly) black and white. Strong colours count for more than greyish, dark or washed-out ones.
 */
fun mainTone(pixels: IntArray): ArtTone? {
    val weight = FloatArray(SLICES)
    val hues = FloatArray(SLICES)
    val saturations = FloatArray(SLICES)
    for (p in pixels) {
        if ((p ushr 24) < 128) continue   // see-through
        val r = ((p shr 16) and 0xFF) / 255f
        val g = ((p shr 8) and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val chroma = max - min
        if (chroma < 0.15f) continue
        val turn = when (max) {
            r -> ((g - b) / chroma + 6f) % 6f
            g -> (b - r) / chroma + 2f
            else -> (r - g) / chroma + 4f
        }
        val hue = (turn * 60f).coerceIn(0f, 359.9f)
        val slice = (hue / (360f / SLICES)).toInt().coerceIn(0, SLICES - 1)
        weight[slice] += chroma
        hues[slice] += hue * chroma
        saturations[slice] += chroma / (1f - abs(max + min - 1f)) * chroma
    }
    if (pixels.isEmpty() || weight.sum() / pixels.size < 0.03f) return null
    // A colour often straddles two slices, so neighbours count for half.
    val best = weight.indices.maxByOrNull { i ->
        weight[i] + (weight[(i + 1) % SLICES] + weight[(i + SLICES - 1) % SLICES]) / 2
    } ?: return null
    if (weight[best] == 0f) return null
    return ArtTone(hues[best] / weight[best], (saturations[best] / weight[best]).coerceIn(0f, 1f))
}
