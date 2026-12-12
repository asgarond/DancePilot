package de.dancepilot.domain

/** Milliseconds as `mm:ss`. Minutes go beyond 59 instead of turning into hours. */
fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${(seconds / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
}
