package com.nx.sleep.ui.screens

import com.nx.sleep.analysis.NightReport
import com.nx.sleep.ui.Fmt
import java.util.Calendar

/** Regroupements calendaires des nuits (semaines ISO, mois), du plus ancien au plus récent. */
object Periods {
    fun weeks(all: List<NightReport>, count: Int, now: Long = System.currentTimeMillis()): List<Pair<String, List<NightReport>>> {
        val c = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; timeInMillis = Fmt.nightDay(now) + 12 * 3_600_000L
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val out = ArrayList<Pair<String, List<NightReport>>>()
        for (i in 0 until count) {
            val start = c.timeInMillis; val end = start + 7 * 86_400_000L
            out += "S${c.get(Calendar.WEEK_OF_YEAR)}" to all.filter { Fmt.nightDay(it.startMs) in start until end }
            c.add(Calendar.WEEK_OF_YEAR, -1)
        }
        return out.reversed()
    }

    fun months(all: List<NightReport>, count: Int, now: Long = System.currentTimeMillis()): List<Pair<String, List<NightReport>>> {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val out = ArrayList<Pair<String, List<NightReport>>>()
        val names = arrayOf("Jan", "Fév", "Mar", "Avr", "Mai", "Juin", "Juil", "Août", "Sep", "Oct", "Nov", "Déc")
        for (i in 0 until count) {
            val m = c.get(Calendar.MONTH); val y = c.get(Calendar.YEAR)
            out += names[m] to all.filter { val d = Calendar.getInstance().apply { timeInMillis = Fmt.nightDay(it.startMs) }; d.get(Calendar.MONTH) == m && d.get(Calendar.YEAR) == y }
            c.add(Calendar.MONTH, -1)
        }
        return out.reversed()
    }
}
