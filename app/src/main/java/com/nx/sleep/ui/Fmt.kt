package com.nx.sleep.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Fmt {
    private val fr = Locale.FRANCE
    fun time(ms: Long): String = SimpleDateFormat("HH:mm", fr).format(Date(ms))
    fun timeSec(ms: Long): String = SimpleDateFormat("HH:mm:ss", fr).format(Date(ms))
    fun isoDate(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(ms))
    fun isoDateTime(ms: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(Date(ms))
    fun longDate(ms: Long): String = SimpleDateFormat("EEEE d MMMM yyyy", fr).format(Date(ms)).replaceFirstChar { it.uppercase() }
    fun shortDate(ms: Long): String = SimpleDateFormat("EEE d MMM", fr).format(Date(ms)).replaceFirstChar { it.uppercase() }
    fun dayMonth(ms: Long): String = SimpleDateFormat("d MMM", fr).format(Date(ms))
    fun month(ms: Long): String = SimpleDateFormat("MMMM yyyy", fr).format(Date(ms)).replaceFirstChar { it.uppercase() }
    fun weekday1(ms: Long): String = SimpleDateFormat("EEE", fr).format(Date(ms)).trimEnd('.').take(3).replaceFirstChar { it.uppercase() }

    /** Nuit « du » : une nuit commencée après minuit appartient à la veille. */
    fun nightDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms - 12 * 3_600_000L
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun duration(min: Int): String = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)}"
    fun durationShort(min: Int): String = if (min < 60) "${min}m" else "${min / 60}h${"%02d".format(min % 60)}"
    fun minutes(sec: Double): String = when {
        sec < 60 -> "${sec.roundToInt()} s"
        sec < 3600 -> "${(sec / 60).roundToInt()} min"
        else -> duration((sec / 60).roundToInt())
    }
    fun chrono(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
    }
    fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }
    fun bytes(b: Long): String = when {
        b < 1024 * 1024 -> "${b / 1024} Ko"
        b < 1024L * 1024 * 1024 -> "%.1f Mo".format(b / 1048576.0)
        else -> "%.2f Go".format(b / 1073741824.0)
    }
    fun signed(v: Double, decimals: Int = 0): String = (if (v > 0) "+" else if (v < 0) "−" else "±") + "%.${decimals}f".format(kotlin.math.abs(v))
    fun greeting(now: Long = System.currentTimeMillis()): String {
        val h = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return when (h) { in 5..11 -> "Bonjour"; in 12..17 -> "Bon après-midi"; in 18..21 -> "Bonsoir"; else -> "Bonne nuit" }
    }
}
