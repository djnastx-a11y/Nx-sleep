package com.nx.sleep.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EventEntity
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.PlayerState
import com.nx.sleep.ui.components.Chip
import com.nx.sleep.ui.components.EmptyState
import com.nx.sleep.ui.components.GlassCard
import com.nx.sleep.ui.components.Overline
import com.nx.sleep.ui.components.WaveformSeek
import com.nx.sleep.ui.components.classColor
import com.nx.sleep.ui.components.classIcon
import com.nx.sleep.ui.theme.Nx

data class LibraryActions(
    val play: (EventEntity) -> Unit = {},
    val seek: (Float) -> Unit = {},
    val skip: (Long) -> Unit = {},
    val stop: () -> Unit = {},
    val favorite: (EventEntity, Boolean) -> Unit = { _, _ -> },
    val relabel: (EventEntity, SoundClass?) -> Unit = { _, _ -> },
    val share: (EventEntity) -> Unit = {},
    val delete: (EventEntity) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(clips: List<EventEntity>, player: PlayerState, actions: LibraryActions) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) } // nom de classe, "FAV" ou null
    var openId by remember { mutableStateOf<Long?>(null) }
    val filtered = clips.filter {
        when (filter) { null -> true; "FAV" -> it.favorite; else -> it.effectiveType == filter }
    }
    val counts = clips.groupingBy { it.effectiveType }.eachCount()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(14.dp))
            Overline("Bibliothèque audio")
            Text("Sons de vos nuits", style = MaterialTheme.typography.headlineMedium, color = Nx.Text)
            Text("${clips.size} extraits · classés automatiquement sur l'appareil", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
            Spacer(Modifier.height(12.dp))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("Tous · ${clips.size}", filter == null, { filter = null }) }
            item { Chip("Favoris", filter == "FAV", { filter = "FAV" }, color = Nx.Pink, icon = Icons.Rounded.Favorite) }
            items(SoundClass.userAssignable) { c ->
                Chip("${c.label} · ${counts[c.name] ?: 0}", filter == c.name, { filter = c.name }, color = classColor(c), icon = classIcon(c))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.padding(20.dp)) {
                EmptyState(Icons.Rounded.LibraryMusic, if (clips.isEmpty()) "Aucun son enregistré" else "Aucun son dans ce filtre",
                    "Les ronflements, toux, paroles et autres sons détectés pendant vos nuits apparaîtront ici, prêts à être écoutés.")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("library_list"), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 130.dp)) {
                val groups = filtered.groupBy { Fmt.nightDay(it.startMs) }
                for ((day, list) in groups) {
                    item(key = "h$day") {
                        Text("Nuit du ${Fmt.shortDate(day + 12 * 3_600_000L)}", style = MaterialTheme.typography.titleSmall, color = Nx.Lavender, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                    }
                    items(list, key = { it.id }) { e ->
                        ClipCard(e, player, onOpen = { openId = e.id; actions.play(e) }, onPlay = { actions.play(e) })
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    val open = clips.firstOrNull { it.id == openId }
    if (open != null) {
        var confirmDelete by remember { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { openId = null; actions.stop() }, containerColor = Nx.NightUp) {
            Column(Modifier.padding(horizontal = 22.dp).navigationBarsPadding().padding(bottom = 18.dp)) {
                val c = SoundClass.of(open.effectiveType)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(classIcon(c), null, tint = classColor(c))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.label, style = MaterialTheme.typography.titleLarge, color = Nx.Text)
                        Text("${Fmt.shortDate(open.startMs)} à ${Fmt.timeSec(open.startMs)} · confiance ${(open.confidence * 100).toInt()} %", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                    }
                    IconButton(onClick = { actions.favorite(open, !open.favorite) }) {
                        Icon(if (open.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", tint = Nx.Pink)
                    }
                }
                open.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim, modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.height(16.dp))
                val isThis = player.eventId == open.id
                WaveformSeek(if (isThis) player.envelope else FloatArray(90) { 0.05f }, if (isThis && player.durationMs > 0) player.positionMs / player.durationMs.toFloat() else 0f, actions.seek)
                Row(Modifier.fillMaxWidth()) {
                    Text(Fmt.mmss(if (isThis) player.positionMs else 0), style = MaterialTheme.typography.labelMedium, color = Nx.TextMuted)
                    Spacer(Modifier.weight(1f))
                    Text(Fmt.mmss(if (isThis) player.durationMs else (open.durationSec * 1000).toLong()), style = MaterialTheme.typography.labelMedium, color = Nx.TextMuted)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { actions.skip(-5000) }) { Icon(Icons.Rounded.Replay5, "Reculer de 5 s", tint = Nx.Text) }
                    Spacer(Modifier.width(18.dp))
                    Box(Modifier.size(64.dp).clip(CircleShape).background(Nx.brandGradient).clickable { actions.play(open) }, contentAlignment = Alignment.Center) {
                        Icon(if (isThis && player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Lecture", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    IconButton(onClick = { actions.skip(5000) }) { Icon(Icons.Rounded.Forward5, "Avancer de 5 s", tint = Nx.Text) }
                }
                Spacer(Modifier.height(16.dp))
                Text("Ce son est mal classé ? Indiquez ce que c'est :", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in SoundClass.userAssignable) Chip(k.label, open.effectiveType == k.name, { actions.relabel(open, if (k.name == open.type) null else k) }, color = classColor(k))
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.nx.sleep.ui.components.GhostButton("Exporter", { actions.share(open) }, Modifier.weight(1f), icon = Icons.Rounded.Share)
                    com.nx.sleep.ui.components.GhostButton("Supprimer", { confirmDelete = true }, Modifier.weight(1f), icon = Icons.Rounded.DeleteOutline, color = Nx.Danger)
                }
            }
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Nx.Surface,
            title = { Text("Supprimer cet extrait ?") }, text = { Text("L'audio sera effacé définitivement de l'appareil.") },
            confirmButton = { TextButton({ confirmDelete = false; openId = null; actions.delete(open) }) { Text("Supprimer", color = Nx.Danger) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun ClipCard(e: EventEntity, player: PlayerState, onOpen: () -> Unit, onPlay: () -> Unit) {
    val c = SoundClass.of(e.effectiveType)
    GlassCard(Modifier.fillMaxWidth(), onClick = onOpen, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(classColor(c).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(classIcon(c), null, tint = classColor(c))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.label, style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                    if (e.favorite) { Spacer(Modifier.width(6.dp)); Icon(Icons.Rounded.Favorite, null, tint = Nx.Pink, modifier = Modifier.size(14.dp)) }
                    if (e.userLabel != null) Text("  · corrigé", style = MaterialTheme.typography.labelSmall, color = Nx.Success)
                }
                Text("${Fmt.timeSec(e.startMs)} · ${"%.1f".format(e.durationSec)} s · +${"%.0f".format(e.aboveFloorDb)} dB", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted)
                e.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim, maxLines = 1) }
            }
            PlayButton(player.eventId == e.id && player.playing, onPlay)
        }
    }
}
