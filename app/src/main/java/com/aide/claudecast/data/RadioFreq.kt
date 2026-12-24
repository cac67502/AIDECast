package com.aide.claudecast.data

import java.util.Locale

/** Where a station sits on the radio dial: FM in MHz or AM in kHz. */
data class RadioFreq(val fm: Boolean, val value: Float) {
    val text: String
        get() = if (fm) String.format(Locale.US, "%.1f", value) else value.toInt().toString()
}

// "KEYN 103.7", "Q95.5", "98,5 FM", but not "128.5 kbps" or a version number like "1.98.5".
private val fmPoint = Regex("""(?<![\d.,])(8[7-9]|9\d|10[0-8])[.,](\d)(?![\d.]|\s*kb(?:ps|it|/s))""", RegexOption.IGNORE_CASE)
// "97 FM", "FM 101"
private val fmWhole = Regex("""(?<![\d.,])(8[7-9]|9\d|10[0-8])\s?FM\b|\bFM\s?(8[7-9]|9\d|10[0-8])(?![\d.,])""", RegexOption.IGNORE_CASE)
// "1070 AM", "AM 640", "1330 kHz"
private val am = Regex("""(?<![\d.,])(5[3-9]\d|[6-9]\d\d|1[0-7]\d\d)\s?(?:AM|kHz)\b|\bAM\s?(5[3-9]\d|[6-9]\d\d|1[0-7]\d\d)(?!\d)""", RegexOption.IGNORE_CASE)

/** The frequency in a station's name, or null: internet-only stations have none. */
fun radioFreq(name: String): RadioFreq? {
    fmPoint.find(name)?.let { m ->
        val mhz = "${m.groupValues[1]}.${m.groupValues[2]}".toFloat()
        if (mhz in 87.5f..108.0f) return RadioFreq(true, mhz)
    }
    fun MatchResult.number() = groupValues.drop(1).first { it.isNotEmpty() }.toFloat()
    fmWhole.find(name)?.let { return RadioFreq(true, it.number()) }
    am.find(name)?.let { return RadioFreq(false, it.number()) }
    return null
}
