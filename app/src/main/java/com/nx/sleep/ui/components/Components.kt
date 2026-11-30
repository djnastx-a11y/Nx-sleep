package com.nx.sleep.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Sick
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TrendingFlat
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.ui.theme.Nx
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Fond immersif : dégradé nocturne et champ d'étoiles discret. */
@Composable
fun NxBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val stars = remember { List(70) { Triple(Random(it * 31).nextFloat(), Random(it * 17 + 3).nextFloat(), Random(it * 7 + 1).nextFloat()) } }
    Box(
        modifier.fillMaxSize().background(Nx.backdrop).drawBehind {
            Offset(size.width * 0.85f, size.height * 0.05f).let { c -> drawCircle(Brush.radialGradient(listOf(Color(0x447C3AED), Color.Transparent), center = c, radius = size.width * 0.9f), radius = size.width * 0.9f, center = c) }
            Offset(0f, size.height * 0.45f).let { c -> drawCircle(Brush.radialGradient(listOf(Color(0x302563EB), Color.Transparent), center = c, radius = size.width * 0.8f), radius = size.width * 0.8f, center = c) }
            for ((x, y, s) in stars) drawCircle(Color.White.copy(alpha = 0.08f + s * 0.25f), radius = 0.6f + s * 1.3f, center = Offset(x * size.width, y * size.height * 0.6f))
        },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 18.dp,
    brush: Brush = Nx.cardGradient,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .clip(shape)
            .background(brush)
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0x33C4B5FD), Color(0x0FFFFFFF), Color(0x227DD3FC)))), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Nx.Text)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted) }
        }
        trailing?.invoke()
    }
}

@Composable
fun Overline(text: String, color: Color = Nx.Lavender) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color)

/** Anneau de score animé. [score] null = non estimable (affiche un tiret, jamais un faux chiffre). */
@Composable
fun ScoreRing(
    score: Int?, label: String, modifier: Modifier = Modifier, size: Dp = 168.dp, stroke: Dp = 14.dp,
    colors: List<Color> = listOf(Nx.Violet, Nx.Indigo, Nx.Sky, Nx.Violet), caption: String? = null,
) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(score) { anim.snapTo(0f); anim.animateTo((score ?: 0) / 100f, tween(1400, easing = FastOutSlowInEasing)) }
    Box(modifier.size(size).semantics { contentDescription = "$label : ${score ?: "non estimé"}" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(Color(0x1FFFFFFF), 135f, 270f, false, tl, arcSize, style = Stroke(s, cap = StrokeCap.Round))
            if (score != null) {
                drawArc(Brush.sweepGradient(colors), 135f, 270f * anim.value, false, tl, arcSize, style = Stroke(s, cap = StrokeCap.Round))
                val ang = Math.toRadians((135 + 270 * anim.value).toDouble())
                val r = arcSize.width / 2
                drawCircle(Color.White, s * 0.32f, Offset(center.x + (r * cos(ang)).toFloat(), center.y + (r * sin(ang)).toFloat()))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (score == null) "—" else (anim.value * 100).toInt().toString(),
                style = if (size > 140.dp) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium, color = Nx.Text,
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = Nx.TextDim, textAlign = TextAlign.Center)
            caption?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Nx.TextMuted) }
        }
    }
}

@Composable
fun MetricTile(
    icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier, unit: String? = null,
    sub: String? = null, accent: Color = Nx.Lavender, badge: @Composable (() -> Unit)? = null,
) {
    GlassCard(modifier, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = Nx.TextDim, modifier = Modifier.weight(1f), maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = Nx.Text, maxLines = 1)
            unit?.let { Text(" $it", style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, modifier = Modifier.padding(bottom = 3.dp)) }
        }
        if (sub != null || badge != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                badge?.invoke()
                sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Nx.TextMuted, maxLines = 1, modifier = Modifier.padding(start = if (badge != null) 6.dp else 0.dp)) }
            }
        }
    }
}

/** Variation par rapport à la nuit précédente. [lowerIsBetter] colore en vert les baisses. */
@Composable
fun DeltaChip(delta: Double?, suffix: String = "", lowerIsBetter: Boolean = false, decimals: Int = 0) {
    if (delta == null) return
    val neutral = kotlin.math.abs(delta) < 0.5 * Math.pow(10.0, -decimals.toDouble())
    val good = if (lowerIsBetter) delta < 0 else delta > 0
    val color = if (neutral) Nx.TextDim else if (good) Nx.Success else Nx.Warning
    val icon = when { neutral -> Icons.Rounded.TrendingFlat; delta > 0 -> Icons.AutoMirrored.Rounded.TrendingUp; else -> Icons.AutoMirrored.Rounded.TrendingDown }
    Row(Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(com.nx.sleep.ui.Fmt.signed(delta, decimals) + suffix, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
fun GradientButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true,
    brush: Brush = Nx.brandGradient, height: Dp = 60.dp,
) {
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier.height(height).clip(shape).background(if (enabled) brush else Brush.linearGradient(listOf(Nx.SurfaceHigh, Nx.SurfaceHigh)))
            .border(1.dp, Color(0x33FFFFFF), shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, tint = Color.White, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = if (enabled) Color.White else Nx.TextMuted)
        }
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Nx.Lavender) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape).border(1.dp, color.copy(alpha = 0.35f), shape).background(color.copy(alpha = 0.07f)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Bouton à maintenir appuyé (protection contre l'arrêt accidentel de la nuit). */
@Composable
fun HoldButton(text: String, onConfirmed: () -> Unit, modifier: Modifier = Modifier, holdMs: Int = 1800, color: Color = Nx.Pink) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(58.dp).clip(shape).background(Color(0x1AFFFFFF)).border(1.dp, color.copy(alpha = 0.5f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val job = scope.launch {
                        progress.animateTo(1f, tween((holdMs * (1 - progress.value)).toInt(), easing = LinearEasing))
                        onConfirmed()
                    }
                    waitForUpOrCancellation()
                    if (progress.value < 1f) { job.cancel(); scope.launch { progress.animateTo(0f, tween(250)) } }
                }
            }
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), Nx.Violet.copy(alpha = 0.55f))), size = Size(size.width * progress.value, size.height))
        })
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
fun <T> PillTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(4.dp)) {
        for ((value, label) in options) {
            val sel = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) Nx.brandGradient else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onSelect(value) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else Nx.TextDim, maxLines = 1) }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, color: Color = Nx.Violet, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(if (selected) color.copy(alpha = 0.25f) else Color(0x0FFFFFFF))
            .border(1.dp, if (selected) color.copy(alpha = 0.8f) else Color(0x22FFFFFF), shape).clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, tint = if (selected) Color.White else color, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) Color.White else Nx.TextDim)
    }
}

/** Indicateur de confiance : distingue clairement une estimation fiable d'une estimation fragile. */
@Composable
fun ConfidenceBadge(confidence: Double, modifier: Modifier = Modifier) {
    val (label, color) = when {
        confidence >= 0.65 -> "Confiance élevée" to Nx.Success
        confidence >= 0.4 -> "Confiance moyenne" to Nx.Warning
        confidence > 0 -> "Confiance faible" to Nx.Danger
        else -> "Données insuffisantes" to Nx.TextMuted
    }
    Row(modifier.clip(CircleShape).background(color.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
fun EstimateTag(text: String = "ESTIMATION") {
    Text(text, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Nx.Sky,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nx.Sky.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
fun InfoNote(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.Info, color: Color = Nx.Sky, title: String? = null) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.08f)).border(1.dp, color.copy(alpha = 0.2f), RoundedCornerShape(18.dp)).padding(14.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            title?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = Nx.Text); Spacer(Modifier.height(2.dp)) }
            Text(text, style = MaterialTheme.typography.bodySmall, color = Nx.TextDim)
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    GlassCard(modifier.fillMaxWidth(), padding = 26.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Nx.Violet.copy(alpha = 0.45f), Color.Transparent))), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Nx.Lavender, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Nx.Text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim, textAlign = TextAlign.Center)
            action?.let { Spacer(Modifier.height(18.dp)); it() }
        }
    }
}

@Composable
fun StatLine(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Nx.Text, tag: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Nx.TextDim, modifier = Modifier.weight(1f))
        tag?.let { it(); Spacer(Modifier.width(8.dp)) }
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.W700), color = valueColor)
    }
}

fun classColor(c: SoundClass): Color = when (c) {
    SoundClass.SNORE -> Nx.Violet
    SoundClass.BREATHING -> Nx.Sky
    SoundClass.COUGH -> Nx.Warning
    SoundClass.SPEECH -> Nx.Pink
    SoundClass.AMBIENT -> Color(0xFF94A3B8)
    SoundClass.MOVEMENT -> Nx.Success
    SoundClass.UNKNOWN -> Nx.TextMuted
    SoundClass.IRREGULAR -> Nx.Danger
}

fun classIcon(c: SoundClass): ImageVector = when (c) {
    SoundClass.SNORE -> Icons.Rounded.Bedtime
    SoundClass.BREATHING -> Icons.Rounded.Air
    SoundClass.COUGH -> Icons.Rounded.Sick
    SoundClass.SPEECH -> Icons.Rounded.RecordVoiceOver
    SoundClass.AMBIENT -> Icons.Rounded.VolumeUp
    SoundClass.MOVEMENT -> Icons.Rounded.DirectionsWalk
    SoundClass.UNKNOWN -> Icons.Rounded.HelpOutline
    SoundClass.IRREGULAR -> Icons.Rounded.Timeline
}

@Suppress("unused") val waveIcon = Icons.Rounded.GraphicEq
