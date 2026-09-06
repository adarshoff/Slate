package com.slate.app.ai

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInference.LlmInferenceOptions
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.LlmInferenceSessionOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * On-device generation with Gemma via MediaPipe LLM Inference.
 * Runs on GPU where available, falling back to CPU.
 */
class GemmaLlmEngine(
    private val appContext: Context,
    private val modelPath: String,
) : BaseLlmEngine() {

    @Volatile private var llm: LlmInference? = null

    override suspend fun ensureLoaded() {
        if (llm != null) {
            _state.value = EngineState.Ready
            return
        }
        _state.value = EngineState.Loading
        withContext(Dispatchers.IO) {
            val errors = StringBuilder()
            for (backend in listOf(LlmInference.Backend.GPU, LlmInference.Backend.CPU)) {
                try {
                    val options = LlmInferenceOptions.builder()
                        .setModelPath(modelPath)
                        // maxTokens is the TOTAL context (prompt + output). 1536 was too small:
                        // a grade-calibrated prompt plus "write 5 questions" — or a whole lesson
                        // pasted in for translation — filled it, leaving nothing for the answer.
                        .setMaxTokens(4096)
                        .setPreferredBackend(backend)
                        .build()
                    llm = LlmInference.createFromOptions(appContext, options)
                    activeBackend = backend
                    _state.value = EngineState.Ready
                    return@withContext
                } catch (t: Throwable) {
                    android.util.Log.e("SlateLlm", "load failed on $backend", t)
                    errors.append(backend).append(": ").append(t.message).append("; ")
                }
            }
            _state.value = EngineState.Failed(errors.toString().ifBlank { "model load failed" })
            error(errors.toString())
        }
    }

    @Volatile var activeBackend: LlmInference.Backend? = null
        private set

    override fun generate(prompt: String, params: GenParams): Flow<String> = callbackFlow {
        if (llm == null) runCatching { ensureLoaded() }
        val engine = llm ?: run {
            close(IllegalStateException("model still loading — try again in a moment"))
            return@callbackFlow
        }
        val sessionOptions = LlmInferenceSessionOptions.builder()
            .setTopK(params.topK)
            .setTopP(params.topP)
            .setTemperature(params.temperature)
            .build()
        val session = LlmInferenceSession.createFromOptions(engine, sessionOptions)
        session.addQueryChunk(prompt)
        session.generateResponseAsync { partial, done ->
            trySend(partial)
            if (done) close()
        }
        awaitClose { runCatching { session.close() } }
    }.flowOn(Dispatchers.IO)

    override fun close() {
        runCatching { llm?.close() }
        llm = null
        _state.value = EngineState.Idle
    }
}
