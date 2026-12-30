package com.example.util

import com.example.domain.model.TempUnit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unavailable"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatTemperature(tempC: Float?, unit: TempUnit): String {
        if (tempC == null) return "Unavailable"
        val display = if (unit == TempUnit.FAHRENHEIT) tempC * 9f / 5f + 32f else tempC
        return String.format(Locale.US, "%.1f %s", display, unit.symbol)
    }

    fun convertTemperatureValue(tempC: Float, unit: TempUnit): Float {
        return if (unit == TempUnit.FAHRENHEIT) tempC * 9f / 5f + 32f else tempC
    }

    fun formatDurationMinutes(minutes: Int?): String {
        if (minutes == null || minutes <= 0) return "Estimating…"
        val hrs = minutes / 60
        val mins = minutes % 60
        return when {
            hrs >= 24 -> "${hrs / 24}d ${hrs % 24}h"
            hrs > 0 -> "${hrs}h ${mins}m"
            else -> "${mins}m"
        }
    }

    fun formatTimestamp(ms: Long): String {
        return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ms))
    }

    fun formatTimeShort(ms: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
    }

    fun formatCurrentMa(currentMa: Int?): String {
        if (currentMa == null) return "Unavailable"
        val sign = when {
            currentMa > 0 -> "+"
            currentMa < 0 -> "-"
            else -> ""
        }
        return "$sign${abs(currentMa)} mA"
    }
}
