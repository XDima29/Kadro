package com.saverapp.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return ""
        val hours = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "—"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.getDefault(), "%.2f ГБ", bytes / gb)
            bytes >= mb -> String.format(Locale.getDefault(), "%.1f МБ", bytes / mb)
            bytes >= kb -> String.format(Locale.getDefault(), "%.0f КБ", bytes / kb)
            else -> "$bytes Б"
        }
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return ""
        val sdf = SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("ru"))
        return sdf.format(Date(millis))
    }
}
