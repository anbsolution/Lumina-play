package com.example.ui.components

import java.util.Locale

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFrequencyHz(hz: Int): String {
    return if (hz >= 1000) {
        val khz = hz / 1000f
        if (khz == khz.toInt().toFloat()) "${khz.toInt()}k"
        else String.format(Locale.US, "%.1fk", khz)
    } else {
        "$hz"
    }
}
