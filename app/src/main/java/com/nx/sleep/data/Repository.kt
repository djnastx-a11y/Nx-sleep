package com.nx.sleep.data

import android.content.Context
import com.nx.sleep.analysis.NightAnalyzer
import com.nx.sleep.analysis.NightReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class NightRepository(private val context: Context, val db: NxDatabase) {
    val clipsDir get() = File(context.filesDir, "clips").apply { mkdirs() }
    val nightsDir get() = File(context.filesDir, "nights").apply { mkdirs() }

    fun observeNights() = db.nights().observeFinished()
    fun observeClips() = db.events().observeWithClips()

    suspend fun report(nightId: Long): NightReport? = withContext(Dispatchers.Default) {
        val n = db.nights().get(nightId) ?: return@withContext null
        NightAnalyzer.analyze(n, db.epochs().forNight(nightId), db.events().forNight(nightId))
    }

    suspend fun reports(nights: List<NightEntity>): List<NightReport> = withContext(Dispatchers.Default) {
        if (nights.isEmpty()) return@withContext emptyList()
        val ids = nights.map { it.id }
        val ep = db.epochs().forNights(ids).groupBy { it.nightId }
        val ev = db.events().forNights(ids).groupBy { it.nightId }
        nights.map { NightAnalyzer.analyze(it, ep[it.id].orEmpty(), ev[it.id].orEmpty()) }
    }

    suspend fun setFavorite(e: EventEntity, fav: Boolean) = db.events().update(e.copy(favorite = fav))
    suspend fun relabel(e: EventEntity, label: String?) = db.events().update(e.copy(userLabel = label))

    suspend fun deleteEvent(e: EventEntity) {
        e.clipPath?.let { File(it).delete() }
        db.events().delete(e.id)
    }

    suspend fun deleteNight(id: Long) {
        db.events().forNight(id).forEach { ev -> ev.clipPath?.let { File(it).delete() } }
        db.nights().get(id)?.audioPath?.let { File(it).delete() }
        db.nights().delete(id)
    }

    /**
     * Récupère les nuits restées « en cours » après un arrêt brutal (process tué, redémarrage) :
     * les données déjà écrites (époques, événements, audio ADTS) sont conservées et la nuit est clôturée.
     */
    suspend fun recoverInterrupted(isServiceRunning: Boolean): Int {
        if (isServiceRunning) return 0
        val stuck = db.nights().recording()
        for (n in stuck) {
            val lastEpoch = db.epochs().forNight(n.id).lastOrNull()
            val end = maxOf(n.lastHeartbeat, lastEpoch?.let { it.startMs + NightAnalyzer.EPOCH_MS } ?: n.startedAt)
            db.nights().update(n.copy(status = NightStatus.RECOVERED, endedAt = end))
        }
        return stuck.size
    }

    /** Suppression automatique des extraits audio plus anciens que [days] (favoris conservés si demandé). */
    suspend fun applyRetention(days: Int, keepFavorites: Boolean): Int {
        if (days <= 0) return 0
        val limit = System.currentTimeMillis() - days * 86_400_000L
        var removed = 0
        for (e in db.events().all()) {
            if (e.clipPath != null && e.startMs < limit && !(keepFavorites && e.favorite)) {
                File(e.clipPath).delete(); db.events().clearClip(e.id); removed++
            }
        }
        for (n in db.nights().all()) if (n.audioPath != null && n.startedAt < limit) {
            File(n.audioPath).delete(); db.nights().update(n.copy(audioPath = null))
        }
        return removed
    }

    fun storageBytes(): Pair<Long, Long> {
        val clips = clipsDir.walk().filter { it.isFile }.sumOf { it.length() }
        val full = nightsDir.walk().filter { it.isFile }.sumOf { it.length() }
        return clips to full
    }
}
