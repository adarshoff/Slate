@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ai.INDIAN_LANGUAGES
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.BadgeRow
import com.slate.app.ui.kit.ChipMultiSelect
import com.slate.app.ui.kit.DownloadRow
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.MetaFooter
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SuccessBanner
import com.slate.app.ui.kit.TextArea
import com.slate.app.ui.theme.SigGreen
import com.slate.app.util.PdfExport
import com.slate.app.util.Templates
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
fun HyperLocalScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.CONTENT) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()

    var topic by remember { mutableStateOf("") }
    val grades = remember { mutableStateListOf<Int>() }
    val langs = remember { mutableStateListOf<String>() }
    var subject by remember { mutableStateOf(ctx.subject) }
    var chapter by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("NCERT Textbooks (Recommended)") }
    // Lesson length IS the cost on-device: a 12-section lesson per language is minutes
    // of 100% CPU and a hot phone. Default to the short one.
    var depth by remember { mutableStateOf("Quick") }

    // per-language results
    val results = remember { mutableStateMapOf<String, String>() }
    var running by remember { mutableStateOf(false) }
    var stage by remember { mutableIntStateOf(-1) }
    var doneLangs by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var stageNote by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf("") }

    LaunchedEffect(ctx.grade) { if (grades.isEmpty()) grades.add(ctx.grade) }
    LaunchedEffect(ctx.language) { if (langs.isEmpty()) langs.add(ctx.language) }
    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

    fun generate() {
        if (running || grades.isEmpty()) return
        val targetLangs = langs.toList().ifEmpty { listOf("English") }
        results.clear(); error = null; running = true; stage = 0; doneLangs = 0; stageNote = null
        tab = targetLangs.first()
        val sortedGrades = grades.sorted()
        val g = sortedGrades.joinToString(", ")
        // Calibrate the lesson to the middle of the selected grade range (and the chosen subject/chapter).
        val lessonCtx = ctx.copy(
            grade = sortedGrades.getOrElse(sortedGrades.size / 2) { ctx.grade },
            subject = subject,
            chapter = topic.ifBlank { chapter },
        )
        scope.launch {
            // 1) Build the full lesson ONCE, in the first language (with NCERT grounding).
            val primaryLang = targetLangs.first()
            val primaryInput = "Topic: ${topic.ifBlank { "a key concept for this class" }}. " +
                "Target grades: $g. Source: $source.\n" +
                "Write exactly these sections, in this order:\n" +
                sectionsFor(depth).joinToString("\n") { "## $it" } + "\n" +
                "Every heading and every sentence in $primaryLang only, no English " +
                "(unless $primaryLang is English)."
            val primaryBuf = StringBuilder()
            stage = 0
            ai.ask(Agent.CONTENT, primaryInput, lessonCtx, ground = true)
                .catch { error = it.message }
                .collect { primaryBuf.append(it) }
            val primaryText = com.slate.app.util.ModelText.humanize(primaryBuf.toString())
            if (primaryText.isBlank()) {
                if (error == null) error = "The model returned nothing — try again."
                running = false
                return@launch
            }
            results[primaryLang] = primaryText
            doneLangs = 1

            // 2) Every other language is a TRANSLATION of that lesson, section by section.
            //    One giant call used to blow the context window and return nothing; small
            //    per-section calls are reliable and let the tab fill in as it goes.
            val rest = targetLangs.drop(1)
            val sections = splitSections(primaryText)
            for ((i, lang) in rest.withIndex()) {
                stage = ((i + 1) * spec.stages.size / targetLangs.size).coerceAtMost(spec.stages.size - 1)
                val out = StringBuilder()
                for ((si, section) in sections.withIndex()) {
                    doneLangs = i + 1
                    stageNote = "$lang — section ${si + 1} of ${sections.size}"
                    val buf = StringBuilder()
                    ai.ask(
                        Agent.TRANSLATE,
                        "Translate into $lang. Keep the markdown headings and the order exactly.\n\n$section",
                        lessonCtx,
                        ground = false,
                    ).catch { error = it.message }.collect { buf.append(it) }
                    val piece = com.slate.app.util.ModelText.humanize(buf.toString()).trim()
                    if (piece.isNotBlank()) {
                        if (out.isNotEmpty()) out.append("\n\n")
                        out.append(piece)
                        results[lang] = out.toString()   // show it filling in
                    }
                }
                if (results[lang].isNullOrBlank()) results.remove(lang)
                doneLangs = i + 2
            }
            stageNote = null
            stage = spec.stages.size
            running = false
            if (results.isNotEmpty()) {
                com.slate.app.data.ProgressStore(context).record(com.slate.app.data.ProgressStore.Event.LESSON_READ)
            }
        }
    }

    // Show each language the moment it lands — don't wait for the whole batch.
    val hasResult = results.isNotEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(spec.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AgentHeader(spec.glyph, spec.title, spec.tagline, spec.accent)

            SectionCard("Content configuration", spec.accent) {
                // Class -> Subject -> Chapter -> Topic: pick the curriculum first, then what to teach.
                FieldLabel("Target class")
                com.slate.app.ui.kit.GradePills(grades.toSet(), { g -> if (g in grades) grades.remove(g) else grades.add(g) })
                val refGrade = grades.minOrNull() ?: ctx.grade
                val subjectsForRange = remember(refGrade) {
                    ai.knowledge.subjectsFor(refGrade).ifEmpty { com.slate.app.ai.Subjects.forGrade(refGrade) }
                }
                // Keep subject + chapter valid when the class changes.
                LaunchedEffect(subjectsForRange) {
                    if (subject !in subjectsForRange) subject = subjectsForRange.firstOrNull().orEmpty()
                }
                val chaptersForSubject = remember(refGrade, subject) {
                    ai.knowledge.chapters(refGrade, subject).map { c -> c.title }
                }
                LaunchedEffect(chaptersForSubject) {
                    if (chapter.isNotBlank() && chapter !in chaptersForSubject) chapter = ""
                }

                Spacer(Modifier.height(14.dp))
                FieldLabel("Subject")
                Dropdown(subjectsForRange, subject.ifBlank { subjectsForRange.firstOrNull() ?: "" }, { subject = it })

                if (chaptersForSubject.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FieldLabel("NCERT chapter (optional)")
                    Dropdown(
                        listOf(ANY_CHAPTER) + chaptersForSubject,
                        chapter.ifBlank { ANY_CHAPTER },
                        { chapter = if (it == ANY_CHAPTER) "" else it },
                    )
                }

                Spacer(Modifier.height(14.dp))
                FieldLabel("Topic or learning objective")
                TextArea(topic, { topic = it }, "e.g. Explain animal and plant cell")

                Spacer(Modifier.height(14.dp))
                FieldLabel("Languages (${langs.size})")
                ChipMultiSelect(
                    INDIAN_LANGUAGES,
                    langs.toSet(),
                    { l -> if (l in langs) langs.remove(l) else langs.add(l) },
                    colorOf = { spec.accent },
                )
                Spacer(Modifier.height(14.dp))
                FieldLabel("Content source")
                Dropdown(
                    listOf("NCERT Textbooks (Recommended)", "External sources"),
                    source, { source = it },
                )
                Spacer(Modifier.height(14.dp))
                FieldLabel("Lesson depth")
                com.slate.app.ui.kit.TileGroup(
                    listOf("Quick", "Standard", "Full"), depth, { depth = it }, spec.accent, 3,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${sectionsFor(depth).size} sections" +
                        (if (langs.size > 1) " x ${langs.size} languages" else "") +
                        " — longer lessons take minutes on-device and warm the phone.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    if (running) "Generating ${doneLangs + 1}/${langs.size.coerceAtLeast(1)}…"
                    else "Generate educational content",
                    ::generate,
                    spec.accent,
                    enabled = grades.isNotEmpty(),
                    loading = running,
                )
                if (running) {
                    Spacer(Modifier.height(12.dp))
                    IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp))
                    PipelineRail(spec.stages, stage, spec.accent)
                    stageNote?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = spec.accent)
                    }
                }
            }

            SectionCard("Generated content", spec.accent) {
                when {
                    error != null && results.isEmpty() ->
                        Text("— $error", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)

                    !hasResult && !running ->
                        EmptyState("Pick a topic and one or more languages, then generate.")

                    !hasResult && running ->
                        Text("Writing the lesson in ${langs.firstOrNull() ?: "English"}…", style = MaterialTheme.typography.bodyMedium)

                    else -> {
                        if (running) {
                            Text(
                                "Translating… ${doneLangs}/${langs.size.coerceAtLeast(1)} language(s) ready",
                                style = MaterialTheme.typography.bodyMedium, color = spec.accent,
                            )
                            Spacer(Modifier.height(10.dp))
                        } else {
                            SuccessBanner("Content generated in ${results.size} language(s)")
                        }
                        Spacer(Modifier.height(12.dp))
                        BadgeRow("Culturally relevant" to SigGreen, "NCERT aligned" to SigGreen)
                        Spacer(Modifier.height(12.dp))
                        DownloadRow(
                            onPdf = {
                                PdfExport.printHtml(
                                    context, "slate-content",
                                    Templates.content(
                                        topic, grades.sorted().joinToString(", "),
                                        source.removeSuffix(" (Recommended)"),
                                        ai.modelLabel,
                                        results.entries.map { it.key to it.value },
                                    ),
                                )
                            },
                            onHtml = {
                                com.slate.app.util.Export.shareHtml(
                                    context, "slate-content", topic.ifBlank { "Educational content" },
                                    results.entries.joinToString("\n\n") { "[${it.key}]\n${it.value}" },
                                )
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        if (results.size > 1) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                results.keys.forEach { l ->
                                    FilterChip(selected = tab == l, onClick = { tab = l }, label = { Text(l) })
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(results[tab] ?: results.values.first(), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(16.dp))
                        MetaFooter(
                            listOf(
                                "Grades" to grades.sorted().joinToString(", "),
                                "Languages" to results.keys.joinToString(", "),
                                "Source" to source.removeSuffix(" (Recommended)"),
                                "Model" to ai.modelLabel,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val ANY_CHAPTER = "Any / from the topic below"

/** Split a markdown lesson at its headings into chunks small enough to translate in one call. */
private fun splitSections(text: String, maxChars: Int = 900): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    fun flush() {
        if (cur.isNotBlank()) out += cur.toString().trim()
        cur.setLength(0)
    }
    for (line in text.lines()) {
        val isHeading = line.trimStart().startsWith("#")
        if ((isHeading || cur.length + line.length > maxChars) && cur.isNotBlank()) flush()
        cur.append(line).append('\n')
    }
    flush()
    return out.ifEmpty { listOf(text) }
}

/** Sections to ask for. Length is the main on-device cost, so this is a real dial, not cosmetic. */
private fun sectionsFor(depth: String): List<String> = when (depth) {
    "Full" -> listOf(
        "Learning objectives", "Introduction", "Explanation", "Key terms", "Worked examples",
        "Common mistakes", "Classroom activity", "Practice questions", "Assessment questions",
        "Summary", "Key takeaways",
    )
    "Standard" -> listOf(
        "Learning objectives", "Explanation", "Key terms", "Worked examples",
        "Practice questions", "Key takeaways",
    )
    else -> listOf("Learning objectives", "Explanation", "Worked example", "Key takeaways")
}
