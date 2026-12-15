package com.hibernet.app.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Utilitas format tampilan (durasi, tanggal, persentase). */
object Formatters {

    /** 3600000 -> "01:00:00" */
    fun duration(ms: Long): String {
        val totalSeconds = if (ms < 0) 0 else ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun dateTime(epochMs: Long): String {
        if (epochMs <= 0) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy - HH:mm", Locale.getDefault())
        return sdf.format(Date(epochMs))
    }

    /** 85 -> "85%", -1 -> "-" */
    fun percent(p: Int): String = if (p in 0..100) "$p%" else "-"

    fun temperature(c: Float?): String {
        return if (c != null) String.format(Locale.US, "%.1f °C", c) else "-"
    }

    fun voltage(mv: Int?): String {
        return if (mv != null && mv > 0) String.format(Locale.US, "%.2f V", mv / 1000f) else "-"
    }
}
