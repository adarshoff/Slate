package com.slate.app.ui.kit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.slate.app.ai.Agent
import com.slate.app.ai.AiRepository
import com.slate.app.ai.LessonContext
import com.slate.app.ai.generateCounted
import com.slate.app.ai.generateEachItem
import com.slate.app.ai.generateFromPlan
import com.slate.app.util.ModelText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Shared run state for an agent screen: pipeline stage, busy flag, raw result, error. */
class AgentRunState {
    var stage by mutableIntStateOf(-1)
    var running by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var raw by mutableStateOf("")
    /** Optional progress line shown under the spinner — e.g. "3/5 — asking for 2 more…". */
    var note by mutableStateOf<String?>(null)

    val hasResult get() = !running && error == null && raw.isNotBlank()

    fun reset() {
        stage = -1; running = false; error = null; raw = ""; note = null
    }
}

/**
 * Runs [agent] with [input], advancing the pipeline [stageCount] stages while the
 * on-device model streams. Fills [state]; call from a button handler.
 */
fun runAgent(
    scope: CoroutineScope,
    ai: AiRepository,
    agent: Agent,
    input: String,
    ctx: LessonContext,
    stageCount: Int,
    state: AgentRunState,
    ground: Boolean = false,
) {
    if (state.running) return
    state.raw = ""; state.error = null; state.running = true; state.stage = 0
    scope.launch {
        val stepper = launch {
            while (isActive && state.stage < stageCount - 1) {
                delay(750)
                state.stage++
            }
        }
        val buf = StringBuilder()
        ai.ask(agent, input, ctx, ground)
            .catch { state.error = it.message ?: "generation failed" }
            .collect { buf.append(it); state.raw = buf.toString() }
        state.raw = ModelText.humanize(buf.toString())
        stepper.cancel()
        state.stage = stageCount
        state.running = false
    }
}

/**
 * Batch count-enforcement: asks for [perCall] items at a time (a small model handles
 * ~5 in one call), merges + dedupes, repeats until [target] or the model stalls, then
 * serializes with [wrap] so the screen's existing parser sees one JSON blob.
 */
fun <T> runAgentCounted(
    scope: CoroutineScope,
    ai: AiRepository,
    agent: Agent,
    ctx: LessonContext,
    stageCount: Int,
    state: AgentRunState,
    target: Int,
    buildPrompt: (n: Int, existing: List<T>) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    wrap: (List<T>) -> String,
    ground: Boolean = false,
    perCall: Int = 5,
) {
    if (state.running) return
    state.raw = ""; state.error = null; state.running = true; state.stage = 0; state.note = null
    scope.launch {
        val stepper = launch {
            while (isActive && state.stage < stageCount - 1) { delay(750); state.stage++ }
        }
        val items = runCatching {
            ai.generateCounted(
                agent, ctx, target, buildPrompt, extract, dedupeKey, ground, perCall,
                onProgress = { state.note = it },
            )
        }.getOrElse { emptyList() }
        stepper.cancel()
        state.note = null
        if (items.isEmpty()) state.error = "no valid items generated" else state.raw = wrap(items)
        state.stage = stageCount
        state.running = false
    }
}

/**
 * Like [runAgentCounted] but generates ONE item per model call (a small on-device
 * model is far more reliable one-at-a-time than emitting a long array). [buildPrompt]
 * gets the 1-based item index and the items so far.
 */
fun <T> runAgentEachItem(
    scope: CoroutineScope,
    ai: AiRepository,
    agent: Agent,
    ctx: LessonContext,
    stageCount: Int,
    state: AgentRunState,
    target: Int,
    buildPrompt: (index: Int, existing: List<T>) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    describe: (T) -> String,
    wrap: (List<T>) -> String,
    ground: Boolean = false,
) {
    if (state.running) return
    state.raw = ""; state.error = null; state.running = true; state.stage = 0; state.note = null
    scope.launch {
        val stepper = launch {
            while (isActive && state.stage < stageCount - 1) { delay(750); state.stage++ }
        }
        val items = runCatching {
            ai.generateEachItem(
                agent, ctx, target, buildPrompt, extract, dedupeKey, describe, ground,
                onProgress = { state.note = it },
            )
        }.getOrElse { emptyList() }
        stepper.cancel()
        state.note = null
        if (items.isEmpty()) state.error = "no valid items generated" else state.raw = wrap(items)
        state.stage = stageCount
        state.running = false
    }
}

/** Plan-then-generate: see [generateFromPlan]. */
fun <T> runAgentFromPlan(
    scope: CoroutineScope,
    ai: AiRepository,
    agent: Agent,
    ctx: LessonContext,
    stageCount: Int,
    state: AgentRunState,
    target: Int,
    planPrompt: String,
    itemPrompt: (seed: String, index: Int) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    wrap: (List<T>) -> String,
    ground: Boolean = false,
) {
    if (state.running) return
    state.raw = ""; state.error = null; state.running = true; state.stage = 0; state.note = null
    scope.launch {
        val stepper = launch {
            while (isActive && state.stage < stageCount - 1) { delay(750); state.stage++ }
        }
        val items = runCatching {
            ai.generateFromPlan(
                agent, ctx, target, planPrompt, itemPrompt, extract, dedupeKey, ground,
                onProgress = { state.note = it },
            )
        }.getOrElse { emptyList() }
        stepper.cancel()
        state.note = null
        if (items.isEmpty()) state.error = "no valid items generated" else state.raw = wrap(items)
        state.stage = stageCount
        state.running = false
    }
}

/**
 * For agents whose output must stay one coherent whole (an ordered sequence of steps,
 * say) so a "give me the rest" follow-up would break coherence: retry the ENTIRE
 * generation up to [maxRounds] extra times and keep whichever attempt validates best.
 */
fun runAgentBestOf(
    scope: CoroutineScope,
    ai: AiRepository,
    agent: Agent,
    prompt: String,
    ctx: LessonContext,
    stageCount: Int,
    state: AgentRunState,
    target: Int,
    countValid: (String) -> Int,
    ground: Boolean = false,
    maxRounds: Int = 2,
) {
    if (state.running) return
    state.raw = ""; state.error = null; state.running = true; state.stage = 0; state.note = null
    scope.launch {
        val stepper = launch {
            while (isActive && state.stage < stageCount - 1) { delay(750); state.stage++ }
        }
        var best = ""; var bestCount = -1; var lastError: String? = null
        var round = 0
        while (bestCount < target && round <= maxRounds) {
            state.note = if (round == 0) "Generating…" else "Attempt ${round + 1} of ${maxRounds + 1}…"
            val buf = StringBuilder()
            runCatching {
                ai.ask(agent, prompt, ctx, ground).catch { lastError = it.message }.collect { buf.append(it) }
            }.onFailure { lastError = it.message }
            val n = countValid(buf.toString())
            if (n > bestCount) { best = buf.toString(); bestCount = n }
            round++
        }
        stepper.cancel()
        state.note = null
        if (bestCount <= 0) {
            state.error = lastError ?: "no valid output generated"
        } else {
            state.raw = best
        }
        state.stage = stageCount
        state.running = false
    }
}
