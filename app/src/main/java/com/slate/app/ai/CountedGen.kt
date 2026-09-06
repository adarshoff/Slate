package com.slate.app.ai

import com.slate.app.util.ModelText
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect

/**
 * Generate exactly [target] valid items.
 *
 * A small on-device model is unreliable at emitting a long JSON array in one shot —
 * it drifts, repeats, or stops short. It is far more reliable at producing ONE
 * well-formed item at a time. So this asks for a single item per call, tells the
 * model what's already written (via [describe]) so it doesn't repeat itself, and
 * loops until [target] distinct valid items exist or the attempt budget
 * ([target] + [slack]) runs out. Items are deduped by [dedupeKey].
 *
 * [buildPrompt] receives the 1-based index of the item being requested and the
 * items collected so far, and must return a prompt asking for exactly one item.
 */
suspend fun <T> AiRepository.generateEachItem(
    agent: Agent,
    ctx: LessonContext,
    target: Int,
    buildPrompt: (index: Int, existing: List<T>) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    describe: (T) -> String,
    ground: Boolean = false,
    slack: Int = 3,
    onProgress: (String) -> Unit = {},
): List<T> {
    val have = LinkedHashMap<String, T>()
    var attempt = 0
    val budget = target + slack
    while (have.size < target && attempt < budget) {
        attempt++
        onProgress("Question ${have.size + 1} of $target…")
        val prompt = buildString {
            append(buildPrompt(have.size + 1, have.values.toList()))
            if (have.isNotEmpty()) {
                append("\n\nAlready written — make this one DIFFERENT:\n")
                append(have.values.joinToString("\n") { "- ${describe(it)}" })
            }
        }
        val buf = StringBuilder()
        runCatching { ask(agent, prompt, ctx, ground).catch { }.collect { buf.append(it) } }
        extract(ModelText.humanize(buf.toString())).forEach { item ->
            val k = dedupeKey(item)
            if (k.isNotBlank() && have.size < target) have.putIfAbsent(k, item)
        }
    }
    return have.values.toList()
}

/**
 * Two-stage generation for a small model that won't vary its output on its own:
 * first ask [planPrompt] for [target] short distinct seed strings (sub-topics,
 * angles), then generate one item per seed with [itemPrompt]. Baking a concrete
 * seed into each item prompt gets a 1-2B model to actually produce different items.
 */
suspend fun <T> AiRepository.generateFromPlan(
    agent: Agent,
    ctx: LessonContext,
    target: Int,
    planPrompt: String,
    itemPrompt: (seed: String, index: Int) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    ground: Boolean = false,
    onProgress: (String) -> Unit = {},
): List<T> {
    onProgress("Planning $target questions…")
    val planBuf = StringBuilder()
    runCatching { ask(agent, planPrompt, ctx, false).catch { }.collect { planBuf.append(it) } }
    val seeds = ModelText.humanize(planBuf.toString())
        .lines()
        .map { it.trim().removePrefix("-").removePrefix("*").trim().replace(Regex("^\\d+[.)]\\s*"), "") }
        .filter { it.length in 3..80 }
        .distinct()
        .toMutableList()
    while (seeds.size < target) seeds.add("another important aspect of the topic")
    val have = LinkedHashMap<String, T>()
    for (i in 0 until target) {
        onProgress("Question ${i + 1} of $target…")
        val buf = StringBuilder()
        runCatching { ask(agent, itemPrompt(seeds[i], i + 1), ctx, ground).catch { }.collect { buf.append(it) } }
        extract(ModelText.humanize(buf.toString())).forEach { item ->
            val k = dedupeKey(item)
            if (k.isNotBlank() && have.size < target) have.putIfAbsent(k, item)
        }
    }
    // If dupes collapsed the count, one more pass asking for anything still missing.
    var guard = 0
    while (have.size < target && guard++ < target) {
        val buf = StringBuilder()
        runCatching {
            ask(agent, itemPrompt("a different aspect not yet covered", have.size + 1), ctx, ground)
                .catch { }.collect { buf.append(it) }
        }
        extract(ModelText.humanize(buf.toString())).forEach { item ->
            val k = dedupeKey(item)
            if (k.isNotBlank() && have.size < target) have.putIfAbsent(k, item)
        }
    }
    return have.values.toList()
}

/**
 * Batch variant — asks for the whole shortfall at once, retrying [maxRounds] times.
 * Kept for callers where per-item calls would be wasteful (short items, or a model
 * that handles the array fine). Prefer [generateEachItem] for a small model.
 */
suspend fun <T> AiRepository.generateCounted(
    agent: Agent,
    ctx: LessonContext,
    target: Int,
    /** builds the prompt for "write [n] items, given these [existing]". */
    buildPrompt: (n: Int, existing: List<T>) -> String,
    extract: (String) -> List<T>,
    dedupeKey: (T) -> String,
    ground: Boolean = false,
    perCall: Int = 5,
    maxRounds: Int = 6,
    onProgress: (String) -> Unit = {},
): List<T> {
    val have = LinkedHashMap<String, T>()
    var round = 0
    while (have.size < target && round < maxRounds) {
        round++
        val n = minOf(perCall, target - have.size)
        onProgress(if (have.isEmpty()) "Generating $target…" else "${have.size}/$target — ${target - have.size} to go…")
        val buf = StringBuilder()
        runCatching {
            ask(agent, buildPrompt(n, have.values.toList()), ctx, ground).catch { }.collect { buf.append(it) }
        }
        val before = have.size
        val cleaned = ModelText.humanize(buf.toString())
        val parsed = extract(cleaned)
        android.util.Log.d(
            "SlateCount",
            "round=$round asked=$n rawChars=${cleaned.length} parsed=${parsed.size} have=${have.size}/$target",
        )
        parsed.forEach { item ->
            val k = dedupeKey(item)
            if (k.isNotBlank() && have.size < target) have.putIfAbsent(k, item)
        }
        if (have.size == before && round >= 2) break // model is stuck, stop wasting time
    }
    return have.values.toList()
}
