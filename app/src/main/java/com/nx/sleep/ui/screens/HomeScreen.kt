package com.nx.sleep.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.recording.LiveState
import com.nx.sleep.settings.AppSettings
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.components.ActivityTimeline
import com.nx.sleep.ui.components.DeltaChip
import com.nx.sleep.ui.components.EmptyState
import com.nx.sleep.ui.components.EstimateTag
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.GradientButton
import com.nx.sleep.ui.components.InfoNote
import com.nx.sleep.ui.components.MetricTile
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.ScoreRing
import com.nx.sleep.ui.components.SectionTitle
import com.nx.sleep.ui.theme.Nx

@Composable
fun HomeScreen(
    reports: List<NightReport>?, live: LiveState, settings: AppSettings, recovered: Int,
    onStart: () -> Unit, onOpenRecording: () -> Unit, onOpenNight: (Long) -> Unit, onOpenSettings: () -> Unit,
) {
    val last = reports?.firstOrNull()
    val prev = reports?.getOrNull(1)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline(Fmt.longDate(System.currentTimeMillis()))
                Text(Fmt.greeting(), style = MaterialTheme.typography.headlineLarge, color = Nx.Text)
            }
            Icon(Icons.Rounded.NightsStay, null, tint = Nx.Lavender, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(18.dp))

        if (recovered > 0) {
            InfoNote("$recovered nuit(s) interrompue(s) ont été récupérées : les données enregistrées avant l'arrêt sont conservées.", title = "Nuit récupérée")
            Spacer(Modifier.height(14.dp))
        }

        if (live.running || live.starting) {
            GlassCard(Modifier.fillMaxWidth(), onClick = onOpenRecording, brush = Nx.brandGradient) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = androidx.compose.ui.graphics.Color.White)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Nuit en cours", style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White)
                        Text("Depuis ${Fmt.time(live.startedAt)} · touchez pour ouvrir", style = MaterialTheme.typography.bodySmall, color = Nx.Moon)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = androidx.compose.ui.graphics.Color.White)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (reports != null && last == null) {
            EmptyState(
                Icons.Rounded.Bedtime, "Votre première nuit vous attend",
                "Posez le téléphone sur la table de chevet, micro vers le lit, branché si possible. NX Sleep analyse localement ronflements, respiration audible et sons de la nuit.",
            )
        } else if (last != null) {
            LastNightCard(last, prev, onOpenNight)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(Icons.Rounded.Schedule, "Durée", Fmt.durationShort(last.durationMin), Modifier.weight(1f), accent = Nx.Sky,
                    sub = "vs veille", badge = { DeltaChip(NightAnalyzer.delta(last.durationMin, prev?.durationMin), " min") })
                MetricTile(Icons.Rounded.Bedtime, "Ronflements", Fmt.minutes(last.snore.totalSec), Modifier.weight(1f), accent = Nx.Violet,
                    sub = "${last.snore.events} év.", badge = { DeltaChip(NightAnalyzer.delta(last.snore.score, prev?.snore?.score), lowerIsBetter = true) })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile(Icons.Rounded.GraphicEq, "Intensité sonore", last.meanDb?.let { "%.0f".format(it) } ?: "—", Modifier.weight(1f), unit = "dBFS",
                    accent = Nx.Pink, sub = last.floorDb?.let { "fond %.0f dBFS".format(it) })
                MetricTile(Icons.Rounded.Air, "Respiration", last.breathing.medianBpm?.let { "%.1f".format(it) } ?: "—", Modifier.weight(1f), unit = "rpm",
                    accent = Nx.Cyan, sub = if (last.breathing.medianBpm == null) "signal insuffisant" else "estimée",
                    badge = { DeltaChip(NightAnalyzer.delta(last.breathing.medianBpm, prev?.breathing?.medianBpm), decimals = 1, lowerIsBetter = true) })
            }
        }
        Spacer(Modifier.height(20.dp))
        GradientButton(
            if (live.running) "Ouvrir la nuit en cours" else "Démarrer ma nuit",
            if (live.running) onOpenRecording else onStart, Modifier.fillMaxWidth(), icon = Icons.Rounded.Bedtime, height = 64.dp,
            enabled = !live.starting,
        )
        Spacer(Modifier.height(10.dp))
        GlassCard(Modifier.fillMaxWidth(), onClick = onOpenSettings, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Alarm, null, tint = if (settings.smartAlarmEnabled) Nx.Warning else Nx.TextMuted)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (settings.smartAlarmEnabled) "Réveil intelligent ${"%02d:%02d".format(settings.alarmHour, settings.alarmMinute)}" else "Réveil intelligent désactivé",
                        style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                    Text(if (settings.smartAlarmEnabled) "Fenêtre de ${settings.alarmWindowMin} min · se déclenche sur vos mouvements" else "Activez-le dans les réglages",
                        style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = Nx.TextMuted)
            }
        }
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun LastNightCard(r: NightReport, prev: NightReport?, onOpen: (Long) -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = { onOpen(r.night.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline("Dernière nuit · ${Fmt.shortDate(r.startMs)}")
            Spacer(Modifier.weight(1f))
            EstimateTag()
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(r.sleepScore, "Score sommeil", size = 150.dp, caption = if (r.sleepScore == null) "non estimable" else null)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                TimeRow(Icons.Rounded.Bedtime, "Coucher", Fmt.time(r.startMs))
                TimeRow(Icons.Rounded.WbSunny, "Réveil", Fmt.time(r.endMs))
                TimeRow(Icons.Rounded.NightsStay, "Endormi·e", r.sleepOnsetMs?.let { "≈ " + Fmt.time(it) } ?: "—")
                Spacer(Modifier.height(4.dp))
                DeltaChip(NightAnalyzer.delta(r.sleepScore, prev?.sleepScore), " pts")
            }
        }
        if (r.sleepScore == null) {
            Spacer(Modifier.height(8.dp))
            Text(r.scoreReason, style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        }
        Spacer(Modifier.height(10.dp))
        ActivityTimeline(r.segments, r.startMs, r.endMs, onsetMs = r.sleepOnsetMs, wakeUps = r.wakeUps, height = 84.dp)
        SectionTitle("", Modifier.height(0.dp))
    }
}

@Composable
private fun TimeRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Nx.TextMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = Nx.Text)
    }
}

@Suppress("unused") @Composable private fun Unused() = Box {}
