package com.nx.sleep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nx.sleep.BuildConfig
import com.nx.sleep.settings.AppSettings
import com.nx.sleep.settings.Quality
import com.nx.sleep.settings.RecordMode
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.components.GhostButton
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.InfoNote
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.PillTabs
import com.nx.sleep.ui.components.SectionTitle
import com.nx.sleep.ui.components.StatLine
import com.nx.sleep.ui.theme.Nx

data class PermissionStatus(
    val mic: Boolean = false, val notifications: Boolean = false, val exactAlarm: Boolean = false,
    val batteryUnrestricted: Boolean = false, val healthAvailable: Boolean = false, val healthGranted: Boolean = false,
)

data class SettingsActions(
    val update: ((AppSettings) -> AppSettings) -> Unit = {},
    val calibrate: () -> Unit = {},
    val requestMic: () -> Unit = {},
    val requestNotifications: () -> Unit = {},
    val requestExactAlarm: () -> Unit = {},
    val requestBattery: () -> Unit = {},
    val connectHealth: () -> Unit = {},
    val backup: (Boolean) -> Unit = {},
    val restore: () -> Unit = {},
    val purge: () -> Unit = {},
    val deleteAll: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    s: AppSettings, perms: PermissionStatus, storage: Pair<Long, Long>, calibration: Pair<Float, Double?>?, recording: Boolean, actions: SettingsActions,
) {
    var showTime by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var includeAudio by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Overline("Réglages")
        Text("Paramètres", style = MaterialTheme.typography.headlineMedium, color = Nx.Text)
        Spacer(Modifier.height(14.dp))
        if (recording) { InfoNote("Une nuit est en cours : les nouveaux réglages s'appliqueront à la prochaine nuit."); Spacer(Modifier.height(12.dp)) }

        Group(Icons.Rounded.Mic, "Microphone") {
            Text("Sensibilité : ${when { s.sensitivity < 0.34f -> "basse"; s.sensitivity < 0.67f -> "normale"; else -> "haute" }}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Slider(s.sensitivity, { v -> actions.update { it.copy(sensitivity = v) } }, colors = sliderColors())
            Text("Haute : capte les sons faibles (respiration) mais plus de bruits parasites. Seuil actuel : ${"%.1f".format(15 - 9 * s.sensitivity)} dB au-dessus du fond.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            Spacer(Modifier.height(12.dp))
            Text("Calibration acoustique", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Text(s.calibratedFloorDb?.let { "Bruit de fond mesuré : %.1f dBFS".format(it) } ?: "Non calibré : NX Sleep apprend le bruit de fond pendant les premières minutes.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            Spacer(Modifier.height(8.dp))
            if (calibration != null && calibration.second == null) LinearProgressIndicator(progress = { calibration.first }, modifier = Modifier.fillMaxWidth(), color = Nx.Violet)
            else GhostButton("Calibrer (8 s de silence)", actions.calibrate, Modifier.fillMaxWidth(), icon = Icons.Rounded.Tune)
        }
        Group(Icons.Rounded.GraphicEq, "Enregistrement") {
            PillTabs(RecordMode.entries.map { it to it.label }, s.recordMode, { m -> actions.update { it.copy(recordMode = m) } })
            Text(s.recordMode.description, style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(12.dp))
            Text("Qualité", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Spacer(Modifier.height(6.dp))
            PillTabs(Quality.entries.map { it to it.label }, s.quality, { q -> actions.update { it.copy(quality = q) } })
            Text("${s.quality.description} · AAC ${s.quality.aacBitrate / 1000} kb/s pour la nuit intégrale", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, modifier = Modifier.padding(top = 6.dp))
            Toggle("Conserver aussi les bruits ambiants", s.saveAmbientClips) { v -> actions.update { it.copy(saveAmbientClips = v) } }
            Toggle("Écran noir automatique la nuit", s.dimScreenDuringNight) { v -> actions.update { it.copy(dimScreenDuringNight = v) } }
        }
        Group(Icons.Rounded.Storage, "Stockage") {
            StatLine("Extraits audio", Fmt.bytes(storage.first))
            StatLine("Nuits intégrales", Fmt.bytes(storage.second))
            Text("Suppression automatique des sons après ${if (s.retentionDays == 0) "jamais" else "${s.retentionDays} jours"}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Slider(s.retentionDays.toFloat(), { v -> actions.update { it.copy(retentionDays = v.toInt()) } }, valueRange = 0f..120f, steps = 11, colors = sliderColors())
            Toggle("Toujours garder les favoris", s.keepFavorites, Icons.Rounded.Favorite) { v -> actions.update { it.copy(keepFavorites = v) } }
            Text("Les statistiques des nuits sont conservées ; seuls les fichiers audio sont supprimés.", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            Spacer(Modifier.height(8.dp))
            GhostButton("Appliquer maintenant", actions.purge, Modifier.fillMaxWidth())
        }
        Group(Icons.Rounded.Alarm, "Réveil intelligent") {
            Toggle("Activer le réveil intelligent", s.smartAlarmEnabled) { v -> actions.update { it.copy(smartAlarmEnabled = v) } }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { showTime = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Heure de réveil au plus tard", style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim, modifier = Modifier.weight(1f))
                Text("%02d:%02d".format(s.alarmHour, s.alarmMinute), style = MaterialTheme.typography.headlineSmall, color = Nx.Text)
            }
            Text("Fenêtre : ${s.alarmWindowMin} min avant", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Slider(s.alarmWindowMin.toFloat(), { v -> actions.update { it.copy(alarmWindowMin = v.toInt()) } }, valueRange = 10f..45f, steps = 6, colors = sliderColors())
            Text("Pendant la fenêtre, NX Sleep sonne dès qu'il entend que vous bougez (sommeil léger probable), sinon à l'heure choisie. L'enregistrement de la nuit doit être lancé.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        }
        Group(Icons.Rounded.MonitorHeart, "Health Connect et Samsung Health") {
            StatusRow("Health Connect", when { !perms.healthAvailable -> "non disponible"; perms.healthGranted -> "connecté"; else -> "non autorisé" }, perms.healthGranted)
            Toggle("Écrire mes nuits dans Health Connect", s.healthConnect && perms.healthGranted, enabled = perms.healthAvailable) { v ->
                if (v && !perms.healthGranted) actions.connectHealth() else actions.update { it.copy(healthConnect = v) }
            }
            Text("Seules l'heure de coucher et de lever sont écrites (session de sommeil). Samsung Health peut les récupérer via sa synchronisation Health Connect. Aucune phase de sommeil n'est inventée.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        }
        Group(Icons.Rounded.Lock, "Autorisations") {
            PermRow(Icons.Rounded.Mic, "Microphone", perms.mic, actions.requestMic)
            PermRow(Icons.Rounded.Notifications, "Notifications", perms.notifications, actions.requestNotifications)
            PermRow(Icons.Rounded.Alarm, "Alarmes exactes", perms.exactAlarm, actions.requestExactAlarm)
            PermRow(Icons.Rounded.BatteryChargingFull, "Sans restriction de batterie", perms.batteryUnrestricted, actions.requestBattery)
            Text("Sur Samsung, désactivez aussi « Mettre en veille » pour NX Sleep (Paramètres > Batterie) afin qu'Android n'interrompe pas la nuit.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        }
        Group(Icons.Rounded.Lock, "Confidentialité") {
            Text("Tout est traité sur ce téléphone, y compris l'IA. L'application ne demande même pas l'autorisation Internet : aucun son ni aucune donnée ne peut être envoyé vers un serveur. La sauvegarde cloud Android est désactivée. Les exports ne partent que lorsque vous les partagez vous-même.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
            Spacer(Modifier.height(10.dp))
            GhostButton("Effacer toutes mes données", { confirmWipe = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.DeleteForever, color = Nx.Danger)
        }
        Group(Icons.Rounded.Backup, "Sauvegarde et restauration") {
            Toggle("Inclure les fichiers audio", includeAudio) { includeAudio = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Sauvegarder", { actions.backup(includeAudio) }, Modifier.weight(1f), icon = Icons.Rounded.Backup)
                GhostButton("Restaurer", actions.restore, Modifier.weight(1f), icon = Icons.Rounded.Restore)
            }
            Text("Fichier .zip enregistré à l'emplacement de votre choix (stockage interne, carte, Drive…).", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, modifier = Modifier.padding(top = 6.dp))
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text("NX Sleep ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
            Text("Gratuit, sans publicité, sans abonnement. Classification audio : YAMNet (Google, Apache 2.0) via LiteRT. Police Manrope (SIL OFL). NX Sleep n'est pas un dispositif médical.",
                style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
        }
        Spacer(Modifier.height(130.dp))
    }

    if (showTime) {
        val st = rememberTimePickerState(s.alarmHour, s.alarmMinute, is24Hour = true)
        AlertDialog(onDismissRequest = { showTime = false }, containerColor = Nx.Surface,
            confirmButton = { TextButton({ actions.update { it.copy(alarmHour = st.hour, alarmMinute = st.minute) }; showTime = false }) { Text("OK") } },
            dismissButton = { TextButton({ showTime = false }) { Text("Annuler") } },
            text = { TimePicker(st) })
    }
    if (confirmWipe) AlertDialog(onDismissRequest = { confirmWipe = false }, containerColor = Nx.Surface,
        title = { Text("Tout effacer ?") }, text = { Text("Toutes les nuits, statistiques et fichiers audio seront supprimés définitivement.") },
        confirmButton = { TextButton({ confirmWipe = false; actions.deleteAll() }) { Text("Effacer", color = Nx.Danger) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Annuler") } })
}

@Composable
private fun sliderColors() = SliderDefaults.colors(thumbColor = Nx.Lavender, activeTrackColor = Nx.Violet, inactiveTrackColor = Nx.SurfaceHigh)

@Composable
private fun Group(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Nx.Violet.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Nx.Lavender, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            SectionTitle(title)
        }
        content()
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun Toggle(label: String, value: Boolean, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, null, tint = Nx.TextMuted, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (enabled) Nx.Text else Nx.TextMuted, modifier = Modifier.weight(1f))
        Switch(value, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = Nx.Violet, checkedThumbColor = androidx.compose.ui.graphics.Color.White))
    }
}

@Composable
private fun StatusRow(label: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim, modifier = Modifier.weight(1f))
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (ok) Nx.Success else Nx.Warning, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (ok) Nx.Success else Nx.Warning)
    }
}

@Composable
private fun PermRow(icon: ImageVector, label: String, granted: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !granted, onClick = onFix).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Nx.TextMuted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Nx.Text, modifier = Modifier.weight(1f))
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, null, tint = Nx.Success, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
            Text("Accordée", style = MaterialTheme.typography.labelMedium, color = Nx.Success)
        } else Text("Autoriser", style = MaterialTheme.typography.labelLarge, color = Nx.Lavender)
    }
}
