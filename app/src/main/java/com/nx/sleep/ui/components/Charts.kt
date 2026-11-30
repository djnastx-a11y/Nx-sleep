package com.nx.sleep.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.sleep.analysis.EpochState
import com.nx.sleep.analysis.Segment
import com.nx.sleep.ui.Fmt
import com.nx.sleep.ui.theme.Manrope
import com.nx.sleep.ui.theme.Nx
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

private val axisStyle = TextStyle(fontFamily = Manrope, fontSize = 10.sp, color = Nx.TextMuted)

@Composable
private fun rememberReveal(key: Any?): Float {
    val a = remember { Animatable(0f) }
    LaunchedEffect(key) { a.snapTo(0f); a.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    return a.value
}

private fun DrawScope.hourTicks(tm: TextMeasurer, start: Long, end: Long, top: Float, bottom: Float) {
    if (end <= start) return
    val c = Calendar.getInstance().apply { timeInMillis = start; set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.HOUR_OF_DAY, 1) }
    val hours = (end - start) / 3_600_000.0
    val step = if (hours > 7) 2 else 1
    while (c.timeInMillis < end) {
        val x = size.width * (c.timeInMillis - start) / (end - start).toFloat()
        if (c.get(Calendar.HOUR_OF_DAY) % step == 0) {
            drawLine(Color(0x14FFFFFF), Offset(x, top), Offset(x, bottom), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
            val t = tm.measure("%02dh".format(c.get(Calendar.HOUR_OF_DAY)), axisStyle)
            if (x - t.size.width / 2 > 0 && x + t.size.width / 2 < size.width) drawText(t, topLeft = Offset(x - t.size.width / 2, bottom + 4))
        }
        c.add(Calendar.HOUR_OF_DAY, 1)
    }
}

/** Chronologie calme / léger / agité de la nuit, avec repères d'endormissement et de réveils potentiels. */
@Composable
fun ActivityTimeline(
    segments: List<Segment>, start: Long, end: Long, modifier: Modifier = Modifier, onsetMs: Long? = null,
    wakeUps: List<Long> = emptyList(), height: Dp = 120.dp, selectedMs: Long? = null, onSelect: ((Long) -> Unit)? = null,
) {
    val tm = rememberTextMeasurer()
    val reveal = rememberReveal(segments.size)
    Canvas(
        modifier.fillMaxWidth().height(height).pointerInput(start, end) {
            detectTapGestures { o -> val g = 40.dp.toPx(); onSelect?.invoke(start + ((end - start) * ((o.x - g).coerceAtLeast(0f) / (size.width - g))).toLong()) }
        },
    ) {
        val bottom = size.height - 18.dp.toPx()
        val gutter = 40.dp.toPx()
        val span = (end - start).coerceAtLeast(1).toFloat()
        val w = size.width - gutter
        fun xOf(t: Long) = gutter + w * (t - start) / span
        val levels = mapOf(EpochState.CALM to 0.82f, EpochState.LIGHT to 0.5f, EpochState.AGITATED to 0.18f)
        val cols = mapOf(EpochState.CALM to Nx.Indigo, EpochState.LIGHT to Nx.VioletSoft, EpochState.AGITATED to Nx.Pink)
        // Libellés de niveaux
        listOf("Calme" to 0.82f, "Léger" to 0.5f, "Agité" to 0.18f).forEach { (l, y) ->
            drawLine(Color(0x0FFFFFFF), Offset(gutter, bottom * (1 - y)), Offset(size.width, bottom * (1 - y)), 1f)
            val t = tm.measure(l, axisStyle)
            drawText(t, topLeft = Offset(0f, bottom * (1 - y) - t.size.height / 2))
        }
        val visibleEnd = start + (span * reveal).toLong()
        for (s in segments) {
            if (s.startMs > visibleEnd) continue
            val x0 = xOf(s.startMs)
            val x1 = xOf(minOf(s.endMs, visibleEnd))
            if (s.state == EpochState.GAP) {
                drawRect(Color(0x10FFFFFF), Offset(x0, 0f), Size(x1 - x0, bottom)); continue
            }
            val lv = levels[s.state]!!
            val y = bottom * (1 - lv)
            val c = cols[s.state]!!
            drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.15f)), startY = y, endY = bottom), Offset(x0, y), Size(maxOf(1.5f, x1 - x0), bottom - y), CornerRadius(3f))
        }
        onsetMs?.let {
            val x = xOf(it)
            drawLine(Nx.Success, Offset(x, 0f), Offset(x, bottom), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
            drawCircle(Nx.Success, 5f, Offset(x, 6f))
        }
        for (wk in wakeUps) {
            val x = xOf(wk)
            drawCircle(Nx.Warning, 5f, Offset(x, 6f)); drawLine(Nx.Warning.copy(alpha = 0.6f), Offset(x, 6f), Offset(x, bottom), 1.5f)
        }
        selectedMs?.let { drawLine(Color.White, Offset(xOf(it), 0f), Offset(xOf(it), bottom), 2f) }
        hourTicksShifted(tm, start, end, bottom, gutter)
    }
}

/**
 * Barres temporelles interactives (ronflements par époque, etc.) : toucher ou glisser pour inspecter un moment précis.
 */
@Composable
fun TimeBars(
    values: List<Pair<Long, Double>>, start: Long, end: Long, modifier: Modifier = Modifier, height: Dp = 130.dp,
    color: (Double) -> Color = { Nx.Violet }, maxValue: Double? = null, selected: Int? = null, onSelect: ((Int) -> Unit)? = null,
) {
    val tm = rememberTextMeasurer()
    val reveal = rememberReveal(values.size)
    val max = maxValue ?: (values.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0)
    fun indexAt(x: Float, w: Float): Int? {
        if (values.isEmpty()) return null
        val t = start + ((end - start) * (x / w)).toLong()
        return values.indices.minByOrNull { kotlin.math.abs(values[it].first - t) }
    }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .pointerInput(values) { detectTapGestures { o -> indexAt(o.x, size.width.toFloat())?.let { onSelect?.invoke(it) } } }
            .pointerInput(values) { detectDragGestures { ch, _ -> indexAt(ch.position.x, size.width.toFloat())?.let { onSelect?.invoke(it) } } },
    ) {
        val bottom = size.height - 18.dp.toPx()
        val span = (end - start).coerceAtLeast(1).toFloat()
        val bw = maxOf(2f, size.width * 30_000f / span - 1f)
        drawLine(Color(0x22FFFFFF), Offset(0f, bottom), Offset(size.width, bottom), 1f)
        values.forEachIndexed { i, (t, v) ->
            if (v <= 0) return@forEachIndexed
            val x = size.width * (t - start) / span
            val h = (bottom - 6) * (v / max).toFloat().coerceIn(0f, 1f) * reveal
            val c = color(v)
            drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.35f)), startY = bottom - h, endY = bottom), Offset(x, bottom - h), Size(bw, h), CornerRadius(bw / 2))
            if (selected == i) drawRoundRect(Color.White, Offset(x - 1, bottom - h - 1), Size(bw + 2, h + 2), CornerRadius(bw / 2), style = Stroke(1.5f))
        }
        selected?.let { i ->
            values.getOrNull(i)?.let { (t, _) ->
                val x = size.width * (t - start) / span
                drawLine(Color(0x88FFFFFF), Offset(x + bw / 2, 0f), Offset(x + bw / 2, bottom), 1f)
            }
        }
        hourTicks(tm, start, end, 0f, bottom)
    }
}

/** Courbe animée (respiration, tendances). Les points peu fiables sont dessinés plus transparents. */
@Composable
fun LineChart(
    points: List<Triple<Long, Double, Double>>, start: Long, end: Long, modifier: Modifier = Modifier, height: Dp = 150.dp,
    yMin: Double, yMax: Double, color: Color = Nx.Sky, unit: String = "", band: Pair<Double, Double>? = null,
) {
    val tm = rememberTextMeasurer()
    val reveal = rememberReveal(points.size)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val bottom = size.height - 18.dp.toPx(); val left = 30f
        val span = (end - start).coerceAtLeast(1).toFloat()
        fun x(t: Long) = left + (size.width - left) * (t - start) / span
        fun y(v: Double) = bottom - (bottom - 8) * ((v - yMin) / (yMax - yMin)).toFloat().coerceIn(0f, 1f)
        for (k in 0..3) {
            val v = yMin + (yMax - yMin) * k / 3
            drawLine(Color(0x12FFFFFF), Offset(left, y(v)), Offset(size.width, y(v)), 1f)
            drawText(tm.measure("%.0f".format(v), axisStyle), topLeft = Offset(0f, y(v) - 7))
        }
        band?.let { (a, b) -> drawRect(color.copy(alpha = 0.07f), Offset(left, y(b)), Size(size.width - left, y(a) - y(b))) }
        if (points.size >= 2) {
            val visible = points.take(maxOf(2, (points.size * reveal).toInt()))
            val path = Path()
            visible.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.first), y(p.second)) else {
                val prev = visible[i - 1]
                val gap = p.first - prev.first > 5 * 60_000
                if (gap) path.moveTo(x(p.first), y(p.second)) else path.lineTo(x(p.first), y(p.second))
            } }
            drawPath(path, Brush.horizontalGradient(listOf(color, Nx.Violet)), style = Stroke(4f, cap = StrokeCap.Round))
            for (p in visible) drawCircle(color.copy(alpha = (0.25 + 0.75 * p.third).toFloat().coerceIn(0.2f, 1f)), 3.5f, Offset(x(p.first), y(p.second)))
        } else if (points.size == 1) drawCircle(color, 5f, Offset(x(points[0].first), y(points[0].second)))
        hourTicksShifted(tm, start, end, bottom, left)
    }
}

private fun DrawScope.hourTicksShifted(tm: TextMeasurer, start: Long, end: Long, bottom: Float, left: Float) {
    val c = Calendar.getInstance().apply { timeInMillis = start; set(Calendar.MINUTE, 0); add(Calendar.HOUR_OF_DAY, 1) }
    val step = if ((end - start) > 7 * 3_600_000L) 2 else 1
    while (c.timeInMillis < end) {
        val x = left + (size.width - left) * (c.timeInMillis - start) / (end - start).toFloat()
        if (c.get(Calendar.HOUR_OF_DAY) % step == 0) {
            val t = tm.measure("%02dh".format(c.get(Calendar.HOUR_OF_DAY)), axisStyle)
            if (x + t.size.width / 2 < size.width) drawText(t, topLeft = Offset(x - t.size.width / 2, bottom + 4))
        }
        c.add(Calendar.HOUR_OF_DAY, 1)
    }
}

data class BarItem(val label: String, val value: Double?, val highlight: Boolean = false)

/** Barres de tendance (jours, semaines, mois). Une valeur null = pas de donnée (barre fantôme, jamais inventée). */
@Composable
fun TrendBars(
    items: List<BarItem>, modifier: Modifier = Modifier, height: Dp = 150.dp, maxValue: Double? = null,
    color: Color = Nx.Violet, format: (Double) -> String = { "%.0f".format(it) },
) {
    val tm = rememberTextMeasurer()
    val reveal = rememberReveal(items.map { it.value })
    val max = maxValue ?: (items.mapNotNull { it.value }.maxOrNull()?.takeIf { it > 0 } ?: 1.0)
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (items.isEmpty()) return@Canvas
        val bottom = size.height - 18.dp.toPx(); val top = 18.dp.toPx()
        val slot = size.width / items.size
        val bw = minOf(26f * density, slot * 0.58f)
        items.forEachIndexed { i, it ->
            val cx = slot * i + slot / 2
            drawRoundRect(Color(0x10FFFFFF), Offset(cx - bw / 2, top), Size(bw, bottom - top), CornerRadius(bw / 2))
            it.value?.let { v ->
                val h = (bottom - top) * (v / max).toFloat().coerceIn(0.02f, 1f) * reveal
                val c = if (it.highlight) Nx.Sky else color
                drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.45f)), startY = bottom - h, endY = bottom), Offset(cx - bw / 2, bottom - h), Size(bw, h), CornerRadius(bw / 2))
                val t = tm.measure(format(v), axisStyle.copy(color = Nx.TextDim, fontSize = 9.sp))
                drawText(t, topLeft = Offset(cx - t.size.width / 2, (bottom - h - t.size.height - 2).coerceAtLeast(0f)))
            }
            val l = tm.measure(it.label, axisStyle.copy(color = if (it.highlight) Nx.Text else Nx.TextMuted))
            drawText(l, topLeft = Offset(cx - l.size.width / 2, bottom + 4))
        }
    }
}

/** Barre empilée horizontale (répartition léger / modéré / fort). */
@Composable
fun StackedBar(parts: List<Pair<Double, Color>>, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    val reveal = rememberReveal(parts.map { it.first })
    Canvas(modifier.fillMaxWidth().height(height)) {
        val total = parts.sumOf { it.first }
        drawRoundRect(Color(0x14FFFFFF), cornerRadius = CornerRadius(size.height / 2))
        if (total <= 0) return@Canvas
        var x = 0f
        for ((v, c) in parts) {
            val w = (size.width * (v / total).toFloat()) * reveal
            if (w > 0) drawRoundRect(c, Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2))
            x += w
        }
    }
}

/** Oscillogramme en direct pendant la nuit. */
@Composable
fun LiveWaveform(levels: List<Float>, modifier: Modifier = Modifier, active: Boolean = false, height: Dp = 90.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val n = 80
        val data = levels.takeLast(n)
        val slot = size.width / n
        val mid = size.height / 2
        for (i in 0 until n) {
            val v = data.getOrNull(i - (n - data.size)) ?: 0f
            val h = maxOf(3f, v * size.height * 0.95f)
            val recent = i > n - 6
            val c = if (recent && active) Nx.Pink else Nx.VioletSoft.copy(alpha = 0.35f + 0.65f * (i / n.toFloat()))
            drawRoundRect(c, Offset(i * slot + slot * 0.2f, mid - h / 2), Size(slot * 0.6f, h), CornerRadius(slot))
        }
    }
}

/** Orbe respiratoire : 4 s d'inspiration, 6 s d'expiration (cohérence cardiaque douce pour l'endormissement). */
@Composable
fun BreathingOrb(modifier: Modifier = Modifier, size: Dp = 230.dp, intensity: Float = 0f) {
    val tr = rememberInfiniteTransition(label = "orb")
    val phase by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(10_000, easing = androidx.compose.animation.core.LinearEasing)), label = "p")
    val glow by tr.animateFloat(0.6f, 1f, infiniteRepeatable(tween(3000), RepeatMode.Reverse), label = "g")
    val breath = if (phase < 0.4f) sin(phase / 0.4f * PI / 2).toFloat() else sin((1 - (phase - 0.4f) / 0.6f) * PI / 2).toFloat()
    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            val scale = 0.62f + 0.3f * breath
            drawCircle(Brush.radialGradient(listOf(Nx.Violet.copy(alpha = 0.35f * glow), Color.Transparent), radius = r), r)
            for (k in 3 downTo 1) {
                drawCircle(Nx.Lavender.copy(alpha = 0.05f * k), r * scale * (1 + k * 0.12f), style = Stroke(1.5f))
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE9E3FF), Nx.VioletSoft, Nx.Indigo, Color(0xFF1E1B4B)), radius = r * scale), r * scale)
            if (intensity > 0.05f) drawCircle(Nx.Pink.copy(alpha = 0.5f * intensity), r * scale * (1.05f + 0.15f * intensity), style = Stroke(3f))
        }
    }
}

/** Forme d'onde d'un extrait avec position de lecture ; toucher/glisser pour naviguer. */
@Composable
fun WaveformSeek(envelope: FloatArray, progress: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier, height: Dp = 72.dp) {
    Canvas(
        modifier.fillMaxWidth().height(height)
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectDragGestures { ch, _ -> onSeek((ch.position.x / size.width).coerceIn(0f, 1f)) } },
    ) {
        val n = envelope.size.coerceAtLeast(1)
        val slot = size.width / n
        val mid = size.height / 2
        for (i in 0 until n) {
            val h = maxOf(2f, envelope.getOrElse(i) { 0f } * size.height)
            val played = i / n.toFloat() <= progress
            drawRoundRect(if (played) Nx.Lavender else Color(0x33FFFFFF), Offset(i * slot + slot * 0.15f, mid - h / 2), Size(slot * 0.7f, h), CornerRadius(slot))
        }
        val x = size.width * progress
        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2f)
    }
}

@Suppress("unused") private fun label(ms: Long) = Fmt.time(ms)
