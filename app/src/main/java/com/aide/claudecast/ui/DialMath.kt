package com.aide.claudecast.ui

/** Minutes between two numbers on the seek dial: close together for songs, wide for long shows. */
fun dialStepMin(durationMs: Long): Int = when {
    durationMs < 12 * 60_000L -> 1
    durationMs < 45 * 60_000L -> 5
    else -> 10
}

/** A number on the seek dial: 50, 1h, 1h10. */
fun dialLabel(min: Int): String = when {
    min < 60 -> "$min"
    min % 60 == 0 -> "${min / 60}h"
    else -> "${min / 60}h" + (min % 60).toString().padStart(2, '0')
}

/** How far one press of left or right moves the seek dial. Holding the key goes faster and faster. */
fun dialNudgeMs(repeat: Int): Long = when {
    repeat < 6 -> 10_000L
    repeat < 20 -> 30_000L
    else -> 60_000L
}

/** A show's name cut down to what fits under its tile: "The Tin Foil Hat with Sam Tripoli" is "Tin Foil Hat". */
fun dialName(title: String): String {
    val short = title.trim()
        .replace(Regex("""\s+with\s+.*$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*[:|]\s+.*$"""), "")
        .replace(Regex("""^The\s+""", RegexOption.IGNORE_CASE), "")
        .trim()
    return short.ifBlank { title.trim() }
}
