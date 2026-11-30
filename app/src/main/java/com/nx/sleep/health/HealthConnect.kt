package com.nx.sleep.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneId

/**
 * Health Connect : NX Sleep y écrit la durée de la session de sommeil (début/fin), uniquement si l'utilisateur l'active.
 * Samsung Health peut lire ces données via sa propre synchronisation Health Connect.
 * Aucune phase de sommeil n'est écrite : le microphone ne permet pas de les mesurer.
 */
object HealthConnect {
    val permissions = setOf(HealthPermission.getWritePermission(SleepSessionRecord::class))

    fun status(context: Context): Int = HealthConnectClient.getSdkStatus(context)
    fun available(context: Context) = status(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun hasPermission(context: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions().containsAll(permissions)
    }.getOrDefault(false)

    suspend fun writeSleepSession(context: Context, start: Long, end: Long): Boolean = runCatching {
        if (!available(context) || !hasPermission(context) || end - start < 15 * 60_000) return false
        val zone = ZoneId.systemDefault()
        val s = Instant.ofEpochMilli(start); val e = Instant.ofEpochMilli(end)
        HealthConnectClient.getOrCreate(context).insertRecords(listOf(
            SleepSessionRecord(
                startTime = s, startZoneOffset = zone.rules.getOffset(s),
                endTime = e, endZoneOffset = zone.rules.getOffset(e),
                title = "NX Sleep", notes = "Session estimée par NX Sleep (microphone)",
                metadata = Metadata.manualEntry(),
            )
        ))
        true
    }.getOrDefault(false)
}
