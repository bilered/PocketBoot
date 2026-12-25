package com.pocketboot.app

import java.util.Locale

/**
 * Pure formatting and data models extracted from UsbGadgetEngine.kt so helpers
 * stay small, cohesive, and JVM-unit-testable without Android dependencies.
 */
object StorageFormatters {

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun formatRelativeAge(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L || timestampMs > nowMs + 60_000L) return ""
        val deltaSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
        return when {
            deltaSec < 60L -> "just now"
            deltaSec < 3600L -> "${deltaSec / 60L}m ago"
            deltaSec < 86_400L -> "${deltaSec / 3600L}h ago"
            deltaSec < 7L * 86_400L -> "${deltaSec / 86_400L}d ago"
            else -> "${deltaSec / (7L * 86_400L)}w ago"
        }
    }
}
