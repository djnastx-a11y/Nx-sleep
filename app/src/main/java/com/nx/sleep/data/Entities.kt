package com.nx.sleep.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object NightStatus { const val RECORDING = "RECORDING"; const val COMPLETE = "COMPLETE"; const val RECOVERED = "RECOVERED" }

@Entity(tableName = "nights")
data class NightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: String = NightStatus.RECORDING,
    val recordMode: String = "EVENTS",
    val audioPath: String? = null,
    val initialFloorDb: Double = -60.0,
    val sensitivity: Float = 0.5f,
    val modelUsed: Boolean = true,
    val lastHeartbeat: Long = startedAt,
    val note: String? = null,
    val healthConnectSynced: Boolean = false,
)

@Entity(
    tableName = "epochs",
    foreignKeys = [ForeignKey(entity = NightEntity::class, parentColumns = ["id"], childColumns = ["nightId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("nightId")],
)
data class EpochEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nightId: Long,
    val startMs: Long,
    val meanDb: Double,
    val peakDb: Double,
    val floorDb: Double,
    val activity: Double,
    val events: Int,
    val bpm: Double?,
    val bpmConfidence: Double,
)

@Entity(
    tableName = "events",
    foreignKeys = [ForeignKey(entity = NightEntity::class, parentColumns = ["id"], childColumns = ["nightId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("nightId"), Index("type")],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nightId: Long,
    val startMs: Long,
    val endMs: Long,
    val type: String,
    val confidence: Double,
    val detail: String?,
    val peakDb: Double,
    val meanDb: Double,
    val floorDb: Double,
    val clipPath: String? = null,
    val clipStartMs: Long = startMs,
    val favorite: Boolean = false,
    /** Classe corrigée par l'utilisateur (prioritaire sur [type]). */
    val userLabel: String? = null,
    val fingerprint: String? = null,
    @ColumnInfo(defaultValue = "1") val modelUsed: Boolean = true,
) {
    val effectiveType get() = userLabel ?: type
    val durationSec get() = (endMs - startMs) / 1000.0
    val aboveFloorDb get() = peakDb - floorDb
}
