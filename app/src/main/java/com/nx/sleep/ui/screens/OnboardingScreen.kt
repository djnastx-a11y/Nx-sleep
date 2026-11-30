package com.nx.sleep.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nx.sleep.ui.components.BreathingOrb
import com.nx.sleep.ui.components.GhostButton
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.GradientButton
import com.nx.sleep.ui.theme.Nx

@Composable
fun OnboardingScreen(perms: PermissionStatus, onRequestMic: () -> Unit, onRequestNotif: () -> Unit, onRequestBattery: () -> Unit, onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(3) { i -> Box(Modifier.padding(4.dp).size(if (i == page) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == page) Nx.Lavender else Nx.SurfaceHigh)) }
        }
        AnimatedContent(page, Modifier.weight(1f), label = "onb") { p ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when (p) {
                    0 -> {
                        BreathingOrb(size = 200.dp)
                        Spacer(Modifier.height(18.dp))
                        Text("NX SLEEP", style = MaterialTheme.typography.displaySmall, color = Nx.Text)
                        Text("Vos nuits, enfin comprises.", style = MaterialTheme.typography.titleMedium, color = Nx.Lavender)
                        Spacer(Modifier.height(18.dp))
                        Feature(Icons.Rounded.Bedtime, "Ronflements", "Détection IA, intensité, extraits à réécouter")
                        Feature(Icons.Rounded.Air, "Respiration", "Rythme estimé et irrégularités acoustiques, avec niveau de confiance")
                        Feature(Icons.Rounded.GraphicEq, "Sons de la nuit", "Toux, paroles, mouvements, bruits ambiants")
                    }
                    1 -> {
                        Icon(Icons.Rounded.Lock, null, tint = Nx.Lavender, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("100 % privé, 100 % gratuit", style = MaterialTheme.typography.headlineMedium, color = Nx.Text, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Feature(Icons.Rounded.Memory, "IA sur le téléphone", "Aucun son ne quitte votre appareil, l'app n'a pas accès à Internet")
                        Feature(Icons.Rounded.Lock, "Sans compte ni publicité", "Pas d'abonnement, pas de fonctions bloquées")
                        Spacer(Modifier.height(10.dp))
                        Text("NX Sleep n'est pas un dispositif médical : il estime, il ne diagnostique pas.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, textAlign = TextAlign.Center)
                    }
                    else -> {
                        Text("Trois autorisations", style = MaterialTheme.typography.headlineMedium, color = Nx.Text)
                        Spacer(Modifier.height(16.dp))
                        Perm(Icons.Rounded.Mic, "Microphone", "Indispensable pour analyser la nuit", perms.mic, onRequestMic, "perm_mic")
                        Perm(Icons.Rounded.Notifications, "Notifications", "Notification permanente pendant la nuit et réveil", perms.notifications, onRequestNotif, "perm_notif")
                        Perm(Icons.Rounded.BatteryChargingFull, "Batterie sans restriction", "Évite qu'Android coupe l'enregistrement", perms.batteryUnrestricted, onRequestBattery, "perm_battery")
                    }
                }
            }
        }
        GradientButton(if (page < 2) "Continuer" else "Commencer", { if (page < 2) page++ else onDone() }, Modifier.fillMaxWidth().testTag("onboarding_next"))
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Nx.Violet.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Nx.Lavender) }
        Spacer(Modifier.width(14.dp))
        Column { Text(title, style = MaterialTheme.typography.titleMedium, color = Nx.Text); Text(body, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim) }
    }
}

@Composable
private fun Perm(icon: ImageVector, title: String, body: String, granted: Boolean, onClick: () -> Unit, tag: String) {
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (granted) Nx.Success else Nx.Lavender)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall, color = Nx.Text); Text(body, style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted) }
            if (granted) Text("✓", style = MaterialTheme.typography.titleLarge, color = Nx.Success)
            else GhostButton("Autoriser", onClick, Modifier.testTag(tag))
        }
    }
}
