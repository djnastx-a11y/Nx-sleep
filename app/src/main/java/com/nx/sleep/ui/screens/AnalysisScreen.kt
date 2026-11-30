package com.nx.sleep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.audio.Intensity
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EventEntity
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.PlayerState
import com.nx.sleep.ui.components.ActivityTimeline
import com.nx.sleep.ui.components.BarItem
import com.nx.sleep.ui.components.ConfidenceBadge
import com.nx.sleep.ui.components.EmptyState
import com.nx.sleep.ui.components.EstimateTag
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.InfoNote
import com.nx.sleep.ui.components.LineChart
import com.nx.sleep.ui.components.MetricTile
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.PillTabs
import com.nx.sleep.ui.components.ScoreRing
import com.nx.sleep.ui.components.SectionTitle
import com.nx.sleep.ui.components.StackedBar
import com.nx.sleep.ui.components.StatLine
import com.nx.sleep.ui.components.TimeBars
import com.nx.sleep.ui.components.TrendBars
import com.nx.sleep.ui.components.classColor
import com.nx.sleep.ui.components.classIcon
import com.nx.sleep.ui.theme.Nx

enum class AnalysisTab(val label: String) { SLEEP("Sommeil"), SNORE("Ronflements"), BREATH("Respiration") }

@Composable
fun AnalysisScreen(
    reports: List<NightReport>?, selectedId: Long?, events: List<EventEntity>, player: PlayerState,
    onSelect: (Long) -> Unit, onPlay: (EventEntity) -> Unit, initialTab: AnalysisTab = AnalysisTab.SLEEP,
    onPlayFull: (Long) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val report = reports?.firstOrNull { it.night.id == selectedId } ?: reports?.firstOrNull()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(14.dp))
            Overline("Analyse de la nuit")
            Text(report?.let { Fmt.longDate(it.startMs) } ?: "Analyse", style = MaterialTheme.typography.headlineMedium, color = Nx.Text)
            Spacer(Modifier.height(12.dp))
        }
        if (reports.isNullOrEmpty() || report == null) {
            Box(Modifier.padding(20.dp)) {
                EmptyState(Icons.Rounded.Insights, "Aucune nuit à analyser", "Lancez une première nuit depuis l'accueil. L'analyse apparaîtra ici dès le réveil.")
            }
            return
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reports.take(30), key = { it.night.id }) { r ->
                val sel = r.night.id == report.night.id
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(if (sel) Nx.brandGradient else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Nx.Surface, Nx.Surface)))
                        .clickable { onSelect(r.night.id) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(Fmt.weekday1(r.startMs) + " " + Fmt.dayMonth(r.startMs), style = MaterialTheme.typography.labelMedium, color = if (sel) Color.White else Nx.TextDim)
                    Text(r.sleepScore?.toString() ?: Fmt.durationShort(r.durationMin), style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PillTabs(AnalysisTab.entries.map { it to it.label }, tab, { tab = it }, Modifier.padding(horizontal = 20.dp).testTag("analysis_tabs"))
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            when (tab) {
                AnalysisTab.SLEEP -> SleepTab(report, reports, events, player, onPlay, onPlayFull)
                AnalysisTab.SNORE -> SnoreTab(report, reports, events, player, onPlay)
                AnalysisTab.BREATH -> BreathTab(report, events, player, onPlay)
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

@Composable
private fun SleepTab(r: NightReport, all: List<NightReport>, events: List<EventEntity>, player: PlayerState, onPlay: (EventEntity) -> Unit, onPlayFull: (Long) -> Unit) {
    var selectedMs by remember(r.night.id) { mutableStateOf<Long?>(null) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(r.sleepScore, "Score", size = 120.dp, stroke = 11.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Score de sommeil", style = MaterialTheme.typography.titleMedium, color = Nx.Text); Spacer(Modifier.width(6.dp)); EstimateTag() }
                Spacer(Modifier.height(4.dp))
                Text(r.scoreReason, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
                Spacer(Modifier.height(6.dp))
                ConfidenceBadge(if (r.sleepScore == null) 0.0 else r.onsetConfidence)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Chronologie de la nuit", subtitle = "Activité acoustique · touchez un moment pour l'inspecter")
        ActivityTimeline(r.segments, r.startMs, r.endMs, onsetMs = r.sleepOnsetMs, wakeUps = r.wakeUps, height = 140.dp, selectedMs = selectedMs, onSelect = { selectedMs = it })
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 6.dp)) {
            Legend(Nx.Success, "Endormissement estimé"); Legend(Nx.Warning, "Réveil potentiel")
        }
        selectedMs?.let { t ->
            val near = events.filter { kotlin.math.abs(it.startMs - t) < 4 * 60_000 }.sortedBy { kotlin.math.abs(it.startMs - t) }.take(4)
            Spacer(Modifier.height(10.dp))
            Text("Autour de ${Fmt.time(t)}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            if (near.isEmpty()) Text("Aucun son marquant dans les 4 minutes.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            near.forEach { EventRow(it, player, onPlay) }
            if (r.night.audioPath != null) com.nx.sleep.ui.components.GhostButton("Écouter l'enregistrement intégral à ${Fmt.time(t)}", { onPlayFull(t) }, Modifier.padding(top = 8.dp))
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MetricTile(Icons.Rounded.Bedtime, "Endormissement", r.sleepOnsetMs?.let { Fmt.time(it) } ?: "—", Modifier.weight(1f),
            sub = r.latencyMin?.let { "après $it min" } ?: "données insuffisantes", accent = Nx.Success)
        MetricTile(Icons.Rounded.WarningAmber, "Réveils potentiels", r.wakeUps.size.toString(), Modifier.weight(1f),
            sub = r.wakeUps.take(3).joinToString(" · ") { Fmt.time(it) }.ifEmpty { "aucun détecté" }, accent = Nx.Warning)
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Calme et agitation")
        StackedBar(listOf(r.calmPct to Nx.Indigo, (100 - r.calmPct - r.agitatedPct) to Nx.VioletSoft, r.agitatedPct to Nx.Pink))
        Spacer(Modifier.height(8.dp))
        StatLine("Périodes calmes", "%.0f %%".format(r.calmPct))
        StatLine("Périodes légères", "%.0f %%".format(100 - r.calmPct - r.agitatedPct))
        StatLine("Périodes agitées", "%.0f %%".format(r.agitatedPct))
        StatLine("Durée enregistrée", Fmt.duration(r.recordedMin))
        StatLine("Qualité des données", "%.0f %%".format(r.dataQuality * 100), valueColor = if (r.dataQuality > 0.8) Nx.Success else Nx.Warning)
    }
    Spacer(Modifier.height(14.dp))
    val recent = all.take(7).reversed()
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Comparaison des nuits", subtitle = "Durée des ${recent.size} dernières nuits (heures)")
        TrendBars(recent.map { BarItem(Fmt.weekday1(it.startMs), it.durationMin / 60.0, it.night.id == r.night.id) }, format = { "%.1f".format(it) }, color = Nx.Indigo)
        val reg = NightAnalyzer.scheduleRegularity(all.take(7).map { it.night })
        StatLine("Régularité des horaires", reg?.let { "$it / 100" } ?: "3 nuits minimum")
    }
    Spacer(Modifier.height(14.dp))
    InfoNote("NX Sleep n'utilise que le microphone : il ne mesure ni les phases de sommeil (léger, profond, paradoxal) ni l'activité cérébrale. L'endormissement, les réveils et le score sont des estimations déduites du calme acoustique.",
        title = "Ce que le micro peut (et ne peut pas) mesurer")
}

@Composable
private fun SnoreTab(r: NightReport, all: List<NightReport>, events: List<EventEntity>, player: PlayerState, onPlay: (EventEntity) -> Unit) {
    val s = r.snore
    var sel by remember(r.night.id) { mutableStateOf<Int?>(null) }
    var period by rememberSaveable { mutableStateOf(0) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(s.score, "Score ronflement", size = 130.dp, stroke = 12.dp, colors = listOf(Nx.Sky, Nx.Violet, Nx.Pink, Nx.Sky))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                StatLine("Événements", s.events.toString())
                StatLine("Durée cumulée", Fmt.minutes(s.totalSec))
                StatLine("Part de la nuit", "%.1f %%".format(s.percentOfNight))
            }
        }
        Spacer(Modifier.height(10.dp))
        StackedBar(listOf(s.bySeverity[Intensity.LIGHT]!! to Nx.Light, s.bySeverity[Intensity.MODERATE]!! to Nx.Moderate, s.bySeverity[Intensity.LOUD]!! to Nx.Loud))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            for (i in Intensity.entries) Legend(when (i) { Intensity.LIGHT -> Nx.Light; Intensity.MODERATE -> Nx.Moderate; Intensity.LOUD -> Nx.Loud },
                "${i.label} · ${Fmt.minutes(s.bySeverity[i]!!)}")
        }
        Spacer(Modifier.height(6.dp))
        Text("Intensité relative au bruit de fond de votre chambre (léger < 12 dB, modéré 12–22 dB, fort > 22 dB au-dessus du fond). L'indice NX pondère la durée par l'intensité.",
            style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Ronflements au fil de la nuit", subtitle = "Touchez ou glissez pour écouter un passage")
        TimeBars(s.perEpochSec, r.startMs, r.endMs, maxValue = 30.0, selected = sel, onSelect = { sel = it },
            color = { v -> if (v > 18) Nx.Loud else if (v > 8) Nx.Moderate else Nx.Light })
        sel?.let { i ->
            val t = s.perEpochSec.getOrNull(i)?.first ?: return@let
            val near = events.filter { SoundClass.of(it.effectiveType) == SoundClass.SNORE && it.startMs >= t - 30_000 && it.startMs < t + 60_000 }.take(3)
            Spacer(Modifier.height(8.dp))
            Text("${Fmt.time(t)} · ${Fmt.minutes(s.perEpochSec[i].second)} de ronflement", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            if (near.isEmpty()) Text("Aucun ronflement à ce moment.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            near.forEach { EventRow(it, player, onPlay) }
        }
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Passages les plus forts")
        if (s.loudest.isEmpty()) Text("Aucun ronflement détecté cette nuit.", style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim)
        s.loudest.forEach { EventRow(it, player, onPlay) }
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Évolution")
        PillTabs(listOf(0 to "Jour", 1 to "Semaine", 2 to "Mois"), period, { period = it })
        Spacer(Modifier.height(12.dp))
        val items = when (period) {
            0 -> all.take(7).reversed().map { BarItem(Fmt.weekday1(it.startMs), it.snore.score.toDouble(), it.night.id == r.night.id) }
            1 -> Periods.weeks(all, 6).map { (label, rs) -> BarItem(label, rs.takeIf { it.isNotEmpty() }?.map { it.snore.score }?.average()) }
            else -> Periods.months(all, 6).map { (label, rs) -> BarItem(label, rs.takeIf { it.isNotEmpty() }?.map { it.snore.score }?.average()) }
        }
        TrendBars(items, maxValue = 100.0, color = Nx.Violet)
        Text("Indice de ronflement moyen (0–100). Les périodes sans nuit enregistrée restent vides.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
    }
    Spacer(Modifier.height(14.dp))
    InfoNote("La télévision, un ventilateur, un animal ou un partenaire peuvent produire des sons proches. Corrigez une classification depuis la bibliothèque : NX Sleep s'en servira pour les nuits suivantes.",
        title = "Faux positifs", icon = Icons.Rounded.WarningAmber, color = Nx.Warning)
}

@Composable
private fun BreathTab(r: NightReport, events: List<EventEntity>, player: PlayerState, onPlay: (EventEntity) -> Unit) {
    val b = r.breathing
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Overline("Fréquence respiratoire"); Spacer(Modifier.width(6.dp)); EstimateTag() }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(b.medianBpm?.let { "%.1f".format(it) } ?: "—", style = MaterialTheme.typography.displaySmall, color = Nx.Text)
                    Text(" resp/min", style = MaterialTheme.typography.bodyMedium, color = Nx.TextMuted, modifier = Modifier.padding(bottom = 6.dp))
                }
                if (b.p10 != null && b.p90 != null) Text("Plage habituelle : %.0f – %.0f resp/min".format(b.p10, b.p90), style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
                else Text("Respiration trop peu audible pour une estimation fiable.", style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
            }
            Icon(Icons.Rounded.Air, null, tint = Nx.Cyan, modifier = Modifier.size(42.dp))
        }
        Spacer(Modifier.height(10.dp))
        ConfidenceBadge(b.confidence)
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Rythme au fil de la nuit", subtitle = "Points pâles = estimation peu sûre")
        if (b.series.size < 2) Text("Pas assez de signal respiratoire exploitable cette nuit. Rapprochez le téléphone du lit (30–60 cm) dans une pièce calme.",
            style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim)
        else LineChart(b.series, r.startMs, r.endMs, yMin = 6.0, yMax = 26.0, band = if (b.p10 != null && b.p90 != null) b.p10 to b.p90 else null)
    }
    Spacer(Modifier.height(14.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MetricTile(Icons.Rounded.Insights, "Régularité", b.regularity?.toString() ?: "—", Modifier.weight(1f), unit = if (b.regularity != null) "/100" else null,
            sub = b.variability?.let { "± %.1f rpm".format(it) } ?: "insuffisant", accent = Nx.Sky)
        MetricTile(Icons.Rounded.Air, "Signal exploitable", "%.0f".format(b.coverage * 100), Modifier.weight(1f), unit = "%", sub = "de la nuit", accent = Nx.Cyan)
    }
    Spacer(Modifier.height(14.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Irrégularités acoustiques", style = MaterialTheme.typography.titleLarge, color = Nx.Text, modifier = Modifier.weight(1f))
            EstimateTag("EXPÉRIMENTAL")
        }
        Spacer(Modifier.height(6.dp))
        Text("Silences d'au moins 10 s survenant après une respiration régulière et audible.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        Spacer(Modifier.height(8.dp))
        if (b.irregularities.isEmpty()) Text("Aucune irrégularité repérée.", style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim)
        b.irregularities.take(10).forEach { e ->
            val after = events.firstOrNull { it.clipPath != null && it.startMs >= e.endMs - 1000 && it.startMs < e.endMs + 5000 }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Nx.Danger))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("${Fmt.time(e.startMs)} · silence de ${Fmt.minutes(e.durationSec)}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                    Text(e.detail ?: "", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                }
                if (after != null) PlayButton(player.eventId == after.id && player.playing) { onPlay(after) }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    InfoNote("Un silence audio n'est pas une apnée : le téléphone peut simplement ne plus entendre la respiration (position, couverture, distance). NX Sleep ne pose aucun diagnostic. Si vous ronflez fort, vous sentez fatigué·e en journée ou si l'on observe des pauses respiratoires, parlez-en à un médecin.",
        title = "Limites du microphone", icon = Icons.Rounded.WarningAmber, color = Nx.Warning)
}

@Composable
fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Nx.TextDim)
    }
}

@Composable
fun PlayButton(playing: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Nx.brandGradient).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Lire", tint = Color.White)
    }
}

@Composable
fun EventRow(e: EventEntity, player: PlayerState, onPlay: (EventEntity) -> Unit, onClick: (() -> Unit)? = null) {
    val c = SoundClass.of(e.effectiveType)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(classColor(c).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(classIcon(c), null, tint = classColor(c), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${c.label}${if (e.userLabel != null) " ✓" else ""}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Text("${Fmt.timeSec(e.startMs)} · ${"%.1f".format(e.durationSec)} s · +${"%.0f".format(e.aboveFloorDb)} dB${e.detail?.let { " · $it" } ?: ""}",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, maxLines = 1)
        }
        if (e.clipPath != null) PlayButton(player.eventId == e.id && player.playing) { onPlay(e) }
    }
}
