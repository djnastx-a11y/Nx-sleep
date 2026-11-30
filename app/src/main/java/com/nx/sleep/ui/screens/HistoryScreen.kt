package com.nx.sleep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.components.BarItem
import com.nx.sleep.ui.components.EmptyState
import com.nx.sleep.ui.components.GhostButton
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.PillTabs
import com.nx.sleep.ui.components.SectionTitle
import com.nx.sleep.ui.components.StatLine
import com.nx.sleep.ui.components.TrendBars
import com.nx.sleep.ui.theme.Nx
import java.util.Calendar

enum class Metric(val label: String, val color: Color, val max: Double?) {
    SCORE("Score sommeil", Nx.Violet, 100.0), SNORE("Ronflement", Nx.Pink, 100.0), DURATION("Durée (h)", Nx.Indigo, null), BREATH("Respiration", Nx.Cyan, 25.0)
}

private fun NightReport.metric(m: Metric): Double? = when (m) {
    Metric.SCORE -> sleepScore?.toDouble()
    Metric.SNORE -> snore.score.toDouble()
    Metric.DURATION -> durationMin / 60.0
    Metric.BREATH -> breathing.medianBpm
}

@Composable
fun HistoryScreen(
    reports: List<NightReport>?, onOpenNight: (Long) -> Unit,
    onExportPdf: (List<NightReport>, String) -> Unit, onExportCsv: (List<NightReport>) -> Unit,
) {
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    var period by rememberSaveable { mutableIntStateOf(1) }
    var metric by rememberSaveable { mutableStateOf(Metric.SCORE) }
    var compareA by remember { mutableStateOf<Long?>(null) }
    var compareB by remember { mutableStateOf<Long?>(null) }
    val all = reports.orEmpty()
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Overline("Historique")
        Text("Vos nuits", style = MaterialTheme.typography.headlineMedium, color = Nx.Text)
        Spacer(Modifier.height(14.dp))
        if (reports != null && all.isEmpty()) {
            EmptyState(Icons.Rounded.CalendarMonth, "Pas encore d'historique", "Chaque nuit enregistrée s'ajoutera au calendrier, aux rapports et aux tendances.")
            Spacer(Modifier.height(120.dp)); return@Column
        }
        // ---- Calendrier ----
        GlassCard(Modifier.fillMaxWidth()) {
            val month = Calendar.getInstance().apply { add(Calendar.MONTH, monthOffset); set(Calendar.DAY_OF_MONTH, 1) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthOffset-- }) { Icon(Icons.Rounded.ChevronLeft, "Mois précédent", tint = Nx.TextDim) }
                Text(Fmt.month(month.timeInMillis), style = MaterialTheme.typography.titleMedium, color = Nx.Text, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton(onClick = { if (monthOffset < 0) monthOffset++ }) { Icon(Icons.Rounded.ChevronRight, "Mois suivant", tint = if (monthOffset < 0) Nx.TextDim else Nx.TextMuted) }
            }
            CalendarGrid(month, all, compareA, compareB) { r ->
                when {
                    compareA == null || (compareA != null && compareB != null) -> { compareA = r.night.id; compareB = null }
                    compareA == r.night.id -> onOpenNight(r.night.id)
                    else -> compareB = r.night.id
                }
            }
            Text("Touchez une nuit pour la sélectionner, une seconde pour comparer ; touchez deux fois la même nuit pour l'ouvrir.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(14.dp))
        // ---- Comparaison ----
        val a = all.firstOrNull { it.night.id == compareA }
        val b = all.firstOrNull { it.night.id == compareB }
        if (a != null) {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CompareArrows, null, tint = Nx.Lavender)
                    Spacer(Modifier.width(8.dp))
                    Text(if (b == null) "Nuit du ${Fmt.shortDate(a.startMs)}" else "Comparaison", style = MaterialTheme.typography.titleLarge, color = Nx.Text)
                }
                Spacer(Modifier.height(8.dp))
                CompareTable(a, b)
                Spacer(Modifier.height(8.dp))
                GhostButton("Ouvrir l'analyse détaillée", { onOpenNight(a.night.id) }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(14.dp))
        }
        // ---- Rapports ----
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Rapports")
            PillTabs(listOf(0 to "Jour", 1 to "Semaine", 2 to "Mois"), period, { period = it })
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in Metric.entries) com.nx.sleep.ui.components.Chip(m.label, metric == m, { metric = m }, color = m.color)
            }
            Spacer(Modifier.height(12.dp))
            val groups: List<Pair<String, List<NightReport>>> = when (period) {
                0 -> all.take(10).reversed().map { Fmt.dayMonth(it.startMs) to listOf(it) }
                1 -> Periods.weeks(all, 8)
                else -> Periods.months(all, 6)
            }
            val items = groups.map { (l, rs) -> BarItem(l, rs.mapNotNull { it.metric(metric) }.takeIf { it.isNotEmpty() }?.average()) }
            TrendBars(items, maxValue = metric.max, color = metric.color, height = 170.dp, format = { if (metric == Metric.DURATION || metric == Metric.BREATH) "%.1f".format(it) else "%.0f".format(it) })
            val current = groups.lastOrNull()?.second.orEmpty()
            Spacer(Modifier.height(8.dp))
            val label = when (period) { 0 -> "Dernière nuit"; 1 -> "Cette semaine"; else -> "Ce mois-ci" }
            Text("$label · ${current.size} nuit(s)", style = MaterialTheme.typography.titleSmall, color = Nx.Lavender)
            if (current.isNotEmpty()) {
                StatLine("Durée moyenne", Fmt.duration(current.map { it.durationMin }.average().toInt()))
                StatLine("Score sommeil estimé", current.mapNotNull { it.sleepScore }.takeIf { it.isNotEmpty() }?.average()?.let { "%.0f".format(it) } ?: "non estimable")
                StatLine("Ronflement cumulé", Fmt.minutes(current.sumOf { it.snore.totalSec }))
                StatLine("Respiration médiane", current.mapNotNull { it.breathing.medianBpm }.takeIf { it.isNotEmpty() }?.average()?.let { "%.1f rpm".format(it) } ?: "signal insuffisant")
                StatLine("Irrégularités (expérimental)", current.sumOf { it.breathing.irregularities.size }.toString())
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("PDF", { onExportPdf(current.ifEmpty { all.take(1) }, label) }, Modifier.weight(1f), icon = Icons.Rounded.PictureAsPdf)
                GhostButton("CSV", { onExportCsv(current.ifEmpty { all.take(1) }) }, Modifier.weight(1f), icon = Icons.Rounded.Description)
            }
        }
        Spacer(Modifier.height(14.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Toutes les nuits", subtitle = "${all.size} nuit(s) enregistrée(s)")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Tout en PDF", { onExportPdf(all, "Historique complet") }, Modifier.weight(1f), icon = Icons.Rounded.PictureAsPdf)
                GhostButton("Tout en CSV", { onExportCsv(all) }, Modifier.weight(1f), icon = Icons.Rounded.Description)
            }
            Spacer(Modifier.height(8.dp))
            all.take(15).forEach { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenNight(r.night.id) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.shortDate(r.startMs), style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                        Text("${Fmt.time(r.startMs)} → ${Fmt.time(r.endMs)} · ${Fmt.duration(r.durationMin)}${if (r.night.status == "RECOVERED") " · récupérée" else ""}",
                            style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                    }
                    Text(r.sleepScore?.toString() ?: "—", style = MaterialTheme.typography.titleLarge, color = scoreColor(r.sleepScore))
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}

fun scoreColor(s: Int?): Color = when { s == null -> Nx.TextMuted; s >= 80 -> Nx.Success; s >= 60 -> Nx.Sky; s >= 40 -> Nx.Warning; else -> Nx.Pink }

@Composable
private fun CalendarGrid(month: Calendar, all: List<NightReport>, a: Long?, b: Long?, onPick: (NightReport) -> Unit) {
    val byDay = all.groupBy { Fmt.nightDay(it.startMs) }
    val first = month.clone() as Calendar
    first.set(Calendar.HOUR_OF_DAY, 0); first.set(Calendar.MINUTE, 0); first.set(Calendar.SECOND, 0); first.set(Calendar.MILLISECOND, 0)
    val lead = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7 // lundi = 0
    val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    Row(Modifier.fillMaxWidth()) { for (d in listOf("L", "M", "M", "J", "V", "S", "D")) Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Nx.TextMuted) }
    Spacer(Modifier.height(6.dp))
    val cells = lead + days
    for (row in 0 until (cells + 6) / 7) {
        Row(Modifier.fillMaxWidth()) {
            for (col in 0 until 7) {
                val idx = row * 7 + col - lead
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (idx in 0 until days) {
                        val day = (first.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, idx) }.timeInMillis
                        val r = byDay[day]?.firstOrNull()
                        val sel = r != null && (r.night.id == a || r.night.id == b)
                        Box(
                            Modifier.fillMaxSize().clip(CircleShape)
                                .background(if (r != null) scoreColor(r.sleepScore).copy(alpha = 0.22f) else Color.Transparent)
                                .then(if (sel) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                                .then(if (r != null) Modifier.clickable { onPick(r) } else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = if (r != null) Nx.Text else Nx.TextMuted)
                            if (r != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp).clip(CircleShape).background(scoreColor(r.sleepScore)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareTable(a: NightReport, b: NightReport?) {
    @Composable fun row(label: String, va: String, vb: String?) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
            Text(va, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Nx.Text, textAlign = TextAlign.End)
            if (b != null) Text(vb ?: "", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Nx.Sky, textAlign = TextAlign.End)
        }
    }
    if (b != null) row("", Fmt.dayMonth(a.startMs), Fmt.dayMonth(b.startMs))
    row("Durée", Fmt.duration(a.durationMin), b?.let { Fmt.duration(it.durationMin) })
    row("Score estimé", a.sleepScore?.toString() ?: "—", b?.let { it.sleepScore?.toString() ?: "—" })
    row("Coucher / lever", "${Fmt.time(a.startMs)}–${Fmt.time(a.endMs)}", b?.let { "${Fmt.time(it.startMs)}–${Fmt.time(it.endMs)}" })
    row("Ronflement", "${a.snore.score} · ${Fmt.minutes(a.snore.totalSec)}", b?.let { "${it.snore.score} · ${Fmt.minutes(it.snore.totalSec)}" })
    row("Respiration", a.breathing.medianBpm?.let { "%.1f".format(it) } ?: "—", b?.let { it.breathing.medianBpm?.let { v -> "%.1f".format(v) } ?: "—" })
    row("Réveils potentiels", a.wakeUps.size.toString(), b?.wakeUps?.size?.toString())
    row("Calme", "%.0f %%".format(a.calmPct), b?.let { "%.0f %%".format(it.calmPct) })
}
