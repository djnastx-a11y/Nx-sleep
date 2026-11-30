package com.nx.sleep.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.nx.sleep.analysis.EpochState
import com.nx.sleep.analysis.NightReport
import com.nx.sleep.audio.Intensity
import com.nx.sleep.audio.SoundClass
import com.nx.sleep.data.EventEntity
import com.nx.sleep.ui.Fmt
import java.io.File
import java.util.Locale

object CsvExporter {
    private fun esc(s: String?) = s?.let { if (it.contains(',') || it.contains('"')) "\"" + it.replace("\"", "\"\"") + "\"" else it } ?: ""

    /** Une ligne par nuit : uniquement des valeurs calculées à partir des enregistrements réels. */
    fun nights(reports: List<NightReport>): String = buildString {
        appendLine("date,coucher,lever,duree_min,score_sommeil_estime,endormissement_estime,reveils_potentiels,calme_pct,agite_pct," +
            "ronflements_nb,ronflement_min,score_ronflement,ronf_leger_s,ronf_modere_s,ronf_fort_s,resp_median_rpm,resp_couverture_pct," +
            "irregularites,toux,paroles,qualite_donnees_pct,ia_utilisee")
        for (r in reports.sortedBy { it.startMs }) {
            val s = r.snore
            appendLine(listOf(
                Fmt.isoDate(r.startMs), Fmt.time(r.startMs), Fmt.time(r.endMs), r.durationMin, r.sleepScore ?: "",
                r.sleepOnsetMs?.let { Fmt.time(it) } ?: "", r.wakeUps.size, "%.1f".format(Locale.ROOT, r.calmPct), "%.1f".format(Locale.ROOT, r.agitatedPct),
                s.events, "%.1f".format(Locale.ROOT, s.totalSec / 60), s.score,
                "%.0f".format(Locale.ROOT, s.bySeverity[Intensity.LIGHT]), "%.0f".format(Locale.ROOT, s.bySeverity[Intensity.MODERATE]),
                "%.0f".format(Locale.ROOT, s.bySeverity[Intensity.LOUD]),
                r.breathing.medianBpm?.let { "%.1f".format(Locale.ROOT, it) } ?: "", "%.0f".format(Locale.ROOT, r.breathing.coverage * 100),
                r.breathing.irregularities.size, r.countsByClass[SoundClass.COUGH] ?: 0, r.countsByClass[SoundClass.SPEECH] ?: 0,
                "%.0f".format(Locale.ROOT, r.dataQuality * 100), if (r.modelUsed) "oui" else "non",
            ).joinToString(","))
        }
    }

    fun events(events: List<EventEntity>): String = buildString {
        appendLine("debut,fin,duree_s,classe,classe_corrigee,confiance,detail,pic_dbfs,bruit_fond_dbfs,au_dessus_fond_db,favori")
        for (e in events) appendLine(listOf(Fmt.isoDateTime(e.startMs), Fmt.isoDateTime(e.endMs), "%.1f".format(Locale.ROOT, e.durationSec),
            e.type, e.userLabel ?: "", "%.2f".format(Locale.ROOT, e.confidence), esc(e.detail), "%.1f".format(Locale.ROOT, e.peakDb),
            "%.1f".format(Locale.ROOT, e.floorDb), "%.1f".format(Locale.ROOT, e.aboveFloorDb), if (e.favorite) "1" else "0").joinToString(","))
    }
}

object PdfExporter {
    private const val W = 595; private const val H = 842 // A4 @ 72 dpi

    fun write(context: Context, reports: List<NightReport>, title: String, out: File): File {
        val doc = PdfDocument()
        val sorted = reports.sortedBy { it.startMs }
        var pageNo = 1
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 24, 60); textSize = 11f }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val muted = Paint(text).apply { color = Color.rgb(110, 115, 150); textSize = 9f }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(124, 92, 246) }

        fun newPage(): PdfDocument.Page {
            val p = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo++).create())
            val c = p.canvas
            c.drawRect(0f, 0f, W.toFloat(), 70f, Paint().apply { color = Color.rgb(11, 17, 48) })
            c.drawText("NX SLEEP", 36f, 40f, Paint(bold).apply { color = Color.WHITE; textSize = 20f })
            c.drawText(title, 36f, 58f, Paint(text).apply { color = Color.rgb(196, 181, 253) })
            c.drawText("Rapport généré localement · estimations acoustiques, non médicales", 36f, H - 24f, muted)
            return p
        }

        var page = newPage(); var y = 100f
        if (sorted.size > 1) {
            page.canvas.drawText("Synthèse sur ${sorted.size} nuits", 36f, y, Paint(bold).apply { textSize = 14f }); y += 22
            val scores = sorted.mapNotNull { it.sleepScore }
            page.canvas.drawText("Durée moyenne : ${Fmt.duration(sorted.map { it.durationMin }.average().toInt())}", 36f, y, text); y += 16
            page.canvas.drawText("Score de sommeil estimé moyen : ${if (scores.isEmpty()) "non estimable" else scores.average().toInt()}", 36f, y, text); y += 16
            page.canvas.drawText("Score de ronflement moyen : ${sorted.map { it.snore.score }.average().toInt()} / 100", 36f, y, text); y += 16
            val bpm = sorted.mapNotNull { it.breathing.medianBpm }
            page.canvas.drawText("Respiration médiane : ${if (bpm.isEmpty()) "signal insuffisant" else "%.1f resp/min".format(bpm.average())}", 36f, y, text); y += 24
            // Histogramme des scores de ronflement
            val chart = RectF(36f, y, W - 36f, y + 120f)
            page.canvas.drawRect(chart, Paint().apply { color = Color.rgb(244, 243, 255) })
            val bw = chart.width() / sorted.size
            sorted.forEachIndexed { i, r ->
                val h = chart.height() * r.snore.score / 100f
                page.canvas.drawRect(chart.left + i * bw + bw * 0.15f, chart.bottom - h, chart.left + (i + 1) * bw - bw * 0.15f, chart.bottom, accent)
            }
            page.canvas.drawText("Score de ronflement par nuit", 36f, chart.bottom + 14, muted)
            y = chart.bottom + 40
        }
        for (r in sorted) {
            if (y > H - 250) { doc.finishPage(page); page = newPage(); y = 100f }
            val c = page.canvas
            c.drawText("Nuit du ${Fmt.longDate(r.startMs)}", 36f, y, Paint(bold).apply { textSize = 14f }); y += 18
            c.drawText("${Fmt.time(r.startMs)} → ${Fmt.time(r.endMs)} · ${Fmt.duration(r.durationMin)} · score estimé : ${r.sleepScore ?: "—"}", 36f, y, text); y += 14
            c.drawText(r.scoreReason, 36f, y, muted); y += 16
            c.drawText("Endormissement estimé : ${r.sleepOnsetMs?.let { Fmt.time(it) } ?: "non déterminé"} · réveils potentiels : ${r.wakeUps.size}", 36f, y, text); y += 14
            c.drawText("Ronflements : ${r.snore.events} événements, ${Fmt.minutes(r.snore.totalSec)} (${"%.1f".format(r.snore.percentOfNight)} % de la nuit), score ${r.snore.score}/100", 36f, y, text); y += 14
            c.drawText("Respiration : ${r.breathing.medianBpm?.let { "%.1f resp/min (estimation, confiance %d %%)".format(it, (r.breathing.confidence * 100).toInt()) } ?: "signal insuffisant"}", 36f, y, text); y += 14
            c.drawText("Irrégularités acoustiques (expérimental) : ${r.breathing.irregularities.size} · qualité des données : ${(r.dataQuality * 100).toInt()} %", 36f, y, text); y += 16
            // Chronologie calme/agité
            val bar = RectF(36f, y, W - 36f, y + 18f)
            val span = (r.endMs - r.startMs).coerceAtLeast(1).toFloat()
            for (s in r.segments) {
                val col = when (s.state) { EpochState.CALM -> Color.rgb(99, 102, 241); EpochState.LIGHT -> Color.rgb(167, 139, 250); EpochState.AGITATED -> Color.rgb(244, 114, 182); EpochState.GAP -> Color.LTGRAY }
                c.drawRect(bar.left + bar.width() * (s.startMs - r.startMs) / span, bar.top, bar.left + bar.width() * (s.endMs - r.startMs) / span, bar.bottom, Paint().apply { color = col })
            }
            y = bar.bottom + 12
            c.drawText("Calme ${"%.0f".format(r.calmPct)} % · agité ${"%.0f".format(r.agitatedPct)} %", 36f, y, muted); y += 28
        }
        doc.finishPage(page)
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
        return out
    }
}

object Share {
    fun exportsDir(context: Context) = File(context.cacheDir, "exports").apply { mkdirs() }

    fun uri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)

    fun share(context: Context, file: File, mime: String, chooserTitle: String) {
        val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri(context, file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(i, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
