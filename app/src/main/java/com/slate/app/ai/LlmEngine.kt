package com.slate.app.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface EngineState {
    data object Idle : EngineState
    data object Loading : EngineState
    data object Ready : EngineState
    data class Failed(val message: String) : EngineState
}

/**
 * Decoding settings for one generation. Creative agents (Content, Tutor) want
 * variety; the JSON-emitting agents (Grading, Visual aids, Planner, Reading,
 * Knowledge, Assessment) need the model to stay on-format, so they run near-greedy.
 */
data class GenParams(
    val temperature: Float = 0.8f,
    val topK: Int = 40,
    val topP: Float = 0.9f,
) {
    companion object {
        /**
         * Steady — for structured / JSON output. Not fully greedy: a small
         * quantised model at temp≈0.2 collapses into repetition loops
         * ("antsantsants…"), so keep just enough entropy to break them.
         */
        val PRECISE = GenParams(temperature = 0.5f, topK = 40, topP = 0.9f)
        val CREATIVE = GenParams()
    }
}

/**
 * Text generation backend. One implementation runs Gemma on the NPU/GPU via
 * MediaPipe ([GemmaLlmEngine]); the other is a canned stand-in ([MockLlmEngine])
 * so the app is fully usable in the emulator before the model file is side-loaded.
 */
interface LlmEngine {

    val state: StateFlow<EngineState>

    /** Idempotent. Loads the model into memory. */
    suspend fun ensureLoaded()

    /** Emits incremental text deltas until the response is complete. */
    fun generate(prompt: String, params: GenParams = GenParams()): Flow<String>

    fun close()
}

abstract class BaseLlmEngine : LlmEngine {
    protected val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state
}
