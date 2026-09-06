package com.slate.app.ai

import android.content.Context
import com.slate.app.knowledge.KnowledgeStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The single entry point the UI talks to. Chooses the real on-device engine when
 * a model file is present, otherwise the mock, and exposes agent-level calls.
 * Optionally grounds a call in retrieved NCERT passages ([KnowledgeStore]).
 */
class AiRepository(context: Context) {

    private val appContext = context.applicationContext

    val models = ModelManager(appContext)
    val knowledge = KnowledgeStore(appContext)
    val usingOnDeviceModel: Boolean = models.isPresent()

    private val engine: LlmEngine =
        if (usingOnDeviceModel) {
            GemmaLlmEngine(appContext, models.modelFile.absolutePath)
        } else {
            MockLlmEngine()
        }

    val engineState: StateFlow<EngineState> get() = engine.state

    /** "GPU" / "CPU" once a real model is loaded, else null. */
    val backend: String? get() = (engine as? GemmaLlmEngine)?.activeBackend?.name

    /** Human label for the running model — e.g. "Qwen 2.5 1.5B" or "demo engine". */
    val modelLabel: String
        get() = if (!usingOnDeviceModel) "demo engine" else models.activeName().orEmpty().lowercase().let { n ->
            when {
                "qwen" in n -> "on-device Qwen 2.5 1.5B"
                "3n" in n -> "on-device Gemma 3n E2B"
                "gemma2" in n || "2-2b" in n || "2b" in n -> "on-device Gemma 2 2B"
                "gemma" in n -> "on-device Gemma 3 1B"
                else -> "on-device model"
            }
        }

    suspend fun warmUp() = engine.ensureLoaded()

    fun route(userInput: String): Agent = AgentRouter.route(userInput)

    /**
     * Run [agent] on [userInput]. When [ground] and an NCERT pack is present, the
     * top matching textbook passages are retrieved and prepended as context.
     */
    fun ask(agent: Agent, userInput: String, ctx: LessonContext, ground: Boolean = false): Flow<String> {
        val input = if (ground && knowledge.available()) {
            val block = knowledge.contextBlock(userInput, ctx)
            if (block.isBlank()) userInput else "$block\n---\n$userInput"
        } else {
            userInput
        }
        val params = when {
            // Quiz/game content wants a little variety across items, still mostly on-format.
            agent == Agent.ASSESSMENT -> GenParams(temperature = 0.55f, topK = 40, topP = 0.9f)
            // Translation must not invent — stay as close to greedy as the sampler allows.
            agent == Agent.TRANSLATE -> GenParams.PRECISE
            agent in STRUCTURED_AGENTS -> GenParams.PRECISE
            else -> GenParams.CREATIVE
        }
        return engine.generate(AgentPrompts.build(agent, input, ctx), params)
    }

    private companion object {
        /** Agents whose prompt demands strict JSON — run near-greedy so a 1B model stays on-format. */
        val STRUCTURED_AGENTS = setOf(
            Agent.GRADING, Agent.VISUAL_AIDS, Agent.PLANNER,
            Agent.READING, Agent.KNOWLEDGE, Agent.ASSESSMENT, Agent.DIFFERENTIATION, Agent.RESOURCES,
        )
    }

    fun ncertCitations(query: String, ctx: LessonContext): List<String> =
        knowledge.citations(query, ctx)

    fun shutdown() = engine.close()
}
