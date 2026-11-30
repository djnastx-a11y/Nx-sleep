package com.nx.sleep.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.recording.LiveState
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.components.BreathingOrb
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.HoldButton
import com.nx.sleep.ui.components.LiveWaveform
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.classColor
import com.nx.sleep.ui.components.classIcon
import com.nx.sleep.ui.theme.Nx
import kotlinx.coroutines.delay

@Composable
fun RecordingScreen(live: LiveState, dimByDefault: Boolean, onStop: () -> Unit, onBack: () -> Unit, nowProvider: () -> Long = { System.currentTimeMillis() }) {
    var now by remember { mutableLongStateOf(nowProvider()) }
    var dim by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(nowProvider()) }
    LaunchedEffect(Unit) { while (true) { now = nowProvider(); if (dimByDefault && !dim && now - lastTouch > 45_000) dim = true; delay(500) } }
    val activity = LocalContext.current as? Activity
    DisposableEffect(dim) {
        // En mode veille l'écran reste allumé au minimum (noir OLED) ; sinon on laisse le système le verrouiller normalement.
        activity?.window?.let { w ->
            if (dim) { w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); w.attributes = w.attributes.apply { screenBrightness = 0.01f } }
            else { w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
        onDispose { activity?.window?.let { w -> w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } } }
    }
    BackHandler { if (dim) dim = false else onBack() } // le retour ne stoppe jamais la nuit

    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { lastTouch = now; dim = false }) {
        AnimatedVisibility(!dim, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour", tint = Nx.TextDim) }
                    Spacer(Modifier.weight(1f))
                    MicChip(live)
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { dim = true }, modifier = Modifier.testTag("dim")) { Icon(Icons.Rounded.DarkMode, "Mode écran éteint", tint = Nx.Lavender) }
                }
                Spacer(Modifier.height(4.dp))
                Overline(if (live.starting) "Préparation…" else "Nuit en cours depuis ${Fmt.time(live.startedAt)}")
                Spacer(Modifier.height(6.dp))
                Text(Fmt.chrono((now - live.startedAt).coerceAtLeast(0)), style = MaterialTheme.typography.displayLarge.copy(fontSize = 60.sp), color = Nx.Text,
                    modifier = Modifier.testTag("chrono"))
                Text("Heure : ${Fmt.time(now)}", style = MaterialTheme.typography.bodyMedium, color = Nx.TextMuted)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BreathingOrb(size = 230.dp, intensity = if (live.active) 1f else 0f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Inspirez… expirez", style = MaterialTheme.typography.titleMedium, color = Color(0xFF1E1B4B))
                    }
                }
                LiveWaveform(live.levels, active = live.active, height = 70.dp)
                Spacer(Modifier.height(10.dp))
                GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Counter("Ronflements", live.counts[SoundClass.SNORE] ?: 0, Nx.Violet)
                        Counter("Toux", live.counts[SoundClass.COUGH] ?: 0, Nx.Warning)
                        Counter("Paroles", live.counts[SoundClass.SPEECH] ?: 0, Nx.Pink)
                        Counter("Sons", live.counts.values.sum(), Nx.Sky)
                    }
                    Spacer(Modifier.height(10.dp))
                    val d = live.lastDetection
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (d != null) {
                            Icon(classIcon(d.type), null, tint = classColor(d.type), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Dernier son : ${d.type.label}${d.detail?.let { " · $it" } ?: ""} à ${Fmt.time(d.atMs)}", style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
                        } else Text("Aucun son détecté pour l'instant — c'est bon signe.", style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Memory, null, tint = if (live.modelLoaded) Nx.Success else Nx.Warning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (live.modelLoaded) "IA locale active (YAMNet) · aucune donnée envoyée" else "Analyse acoustique sans IA (modèle indisponible)",
                            style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                    }
                    live.alarmTarget?.let { t ->
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Alarm, null, tint = Nx.Warning, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Réveil entre ${Fmt.time(live.alarmWindowStart ?: t)} et ${Fmt.time(t)}", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                        }
                    }
                }
                live.error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Nx.Danger, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(14.dp))
                HoldButton("Maintenir pour terminer la nuit", onStop, Modifier.fillMaxWidth().testTag("stop"))
                Spacer(Modifier.height(6.dp))
                Text("Vous pouvez verrouiller l'écran : l'enregistrement continue.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                Spacer(Modifier.height(12.dp))
            }
        }
        if (dim) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(0.35f)) {
                    Text(Fmt.time(now), style = MaterialTheme.typography.displayMedium, color = Color(0xFF5B5F8F))
                    Text("Touchez pour réafficher", style = MaterialTheme.typography.bodySmall, color = Color(0xFF3B3F6B))
                }
            }
        }
    }
}

@Composable
private fun MicChip(live: LiveState) {
    val ok = live.micOk && (live.running || live.starting)
    Row(Modifier.clip(CircleShape).background((if (ok) Nx.Success else Nx.Danger).copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Rounded.Mic else Icons.Rounded.MicOff, null, tint = if (ok) Nx.Success else Nx.Danger, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (ok) "Micro actif · 16 kHz" else "Micro inactif", style = MaterialTheme.typography.labelMedium, color = if (ok) Nx.Success else Nx.Danger)
    }
}

@Composable
private fun Counter(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall, color = color)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Nx.TextMuted)
    }
}
