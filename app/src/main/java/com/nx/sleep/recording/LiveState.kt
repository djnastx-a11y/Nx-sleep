package com.nx.sleep.recording

import com.nx.sleep.audio.SoundClass
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class LiveDetection(val type: SoundClass, val atMs: Long, val confidence: Double, val detail: String?)

data class LiveState(
    val running: Boolean = false,
    val starting: Boolean = false,
    val nightId: Long? = null,
    val startedAt: Long = 0,
    val levelDb: Double = -90.0,
    val floorDb: Double = -60.0,
    val active: Boolean = false,
    val levels: List<Float> = emptyList(),
    val counts: Map<SoundClass, Int> = emptyMap(),
    val lastDetection: LiveDetection? = null,
    val bpm: Double? = null,
    val bpmConfidence: Double = 0.0,
    val modelLoaded: Boolean = false,
    val micOk: Boolean = true,
    val error: String? = null,
    val alarmTarget: Long? = null,
    val alarmWindowStart: Long? = null,
    val recordMode: String = "EVENTS",
)

object RecordingState {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state
    fun update(f: (LiveState) -> LiveState) = _state.update(f)
    fun reset() { _state.value = LiveState() }
}
