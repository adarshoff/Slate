@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ai.generateCounted
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.ScanOrPick
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.CurriculumPicker
import com.slate.app.ui.kit.DownloadRow
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.MetaFooter
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SuccessBanner
import com.slate.app.util.Export
import com.slate.app.util.PdfExport
import com.slate.app.util.Templates
import kotlinx.coroutines.launch

private data class DiffQ(val q: String, val options: List<String>, val answer: String, val type: String)

@Composable
private fun TierToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = on, onCheckedChange = onChange)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private val DIFF_Q_OBJ = Regex("""\{[^{}]*?"q"\s*:\s*"[^"]{6,}?"[^{}]*?[}\)]""")
private val STR = { k: String -> Regex(""""$k"\s*:\s*"((?:[^"\\]|\\.)*)"""") }
private val ARR = Regex(""""options"\s*:\s*\[([^\]]*)\]""")

/** Field-by-field — tolerant of the malformed JSON a 1-2B model emits. */
private fun salvageDiffQ(fragment: String): DiffQ? {
    val q = STR("q").find(fragment)?.groupValues?.get(1)
        ?: STR("question").find(fragment)?.groupValues?.get(1) ?: return null
    if (q.length < 6) return null
    val opts = ARR.find(fragment)?.groupValues?.get(1)?.let { raw ->
        Regex(""""((?:[^"\\]|\\.)*)"""").findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
    } ?: emptyList()
    val answer = STR("answer").find(fragment)?.groupValues?.get(1).orEmpty()
    if (answer.isBlank() && opts.isEmpty()) return null
    return DiffQ(q.trim(), opts, answer.trim(), "")
}

private fun parseDiffQs(raw: String): List<DiffQ> {
    val fromObjs = DIFF_Q_OBJ.findAll(raw).mapNotNull { salvageDiffQ(it.value) }.toList()
    if (fromObjs.isNotEmpty()) return fromObjs.distinctBy { it.q.trim().lowercase() }
    return listOfNotNull(salvageDiffQ(raw))
}

/** Numbered worksheet + separate answer key, in the markdown Templates.doc() already understands. */
private fun worksheetMarkdown(grade: Int, qs: List<DiffQ>): String = buildString {
    append("## Grade $grade\n\n")
    qs.forEachIndexed { i, dq ->
        append("${i + 1}. ${dq.q}\n")
        dq.options.forEachIndexed { oi, o -> append("   ${('A' + oi)}. $o\n") }
        append("\n")
    }
    append("### Answer key — Grade $grade\n\n")
    qs.forEachIndexed { i, dq -> append("- ${i + 1}. ${dq.answer.ifBlank { "(see explanation)" }}\n") }
}

@Composable
fun DifferentiatedScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.DIFFERENTIATION) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()

    var content by remember { mutableStateOf("") }
    var baseGrade by remember { mutableStateOf(ctx.grade) }
    var subject by remember { mutableStateOf(ctx.subject) }
    var chapter by remember { mutableStateOf("") }
    var tierBelow by remember { mutableStateOf(true) }
    var tierAt by remember { mutableStateOf(true) }
    var tierAbove by remember { mutableStateOf(true) }
    var qType by remember { mutableStateOf("Multiple choice questions") }
    var countLabel by remember { mutableStateOf("10 Questions") }

    // One below / at grade / one above — all anchored to the SAME base class and topic.
    val tiers: List<Pair<String, Int>> = buildList {
        if (tierBelow) add("One below" to (baseGrade - 1).coerceAtLeast(1))
        if (tierAt) add("At grade" to baseGrade)
        if (tierAbove) add("One above" to (baseGrade + 1).coerceAtMost(12))
    }.distinctBy { it.second }

    var running by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val byGrade = remember { mutableStateMapOf<Int, List<DiffQ>>() }
    val hasResult = byGrade.isNotEmpty() && !running

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

    fun generate() {
        if (content.isBlank() || tiers.isEmpty() || running) return
        val target = countLabel.substringBefore(" ").toIntOrNull() ?: 10
        byGrade.clear(); error = null; running = true
        val tierList = tiers
        scope.launch {
            val mcq = qType.startsWith("Multiple")
            val src = content.take(1400)
            val shape = if (mcq) {
                "{\"q\":\"question text\",\"options\":[\"first choice\",\"second choice\",\"third choice\",\"fourth choice\"],\"answer\":\"exact text of the correct choice\"}"
            } else {
                "{\"q\":\"question (use ____ for the blank if it is fill-in-the-blank)\",\"options\":[],\"answer\":\"the correct answer\"}"
            }
            for ((tierName, grade) in tierList.sortedBy { it.second }) {
                note = "$tierName (Grade $grade)…"
                val qs = runCatching {
                    ai.generateCounted(
                        Agent.DIFFERENTIATION,
                        ctx.copy(grade = grade, subject = subject, chapter = chapter),
                        target,
                        buildPrompt = { n, existing ->
                            "Same topic for every version: \"${chapter.ifBlank { content.take(80) }}\".\n" +
                                "Textbook content:\n$src\n\n" +
                                "Write $n ${qType.lowercase()} for the \"$tierName\" version = GRADE $grade — vocabulary, " +
                                "reasoning depth and difficulty matched to Grade $grade, each answerable from the content " +
                                "above and on the SAME topic. Return ONLY a JSON array, no prose:\n" +
                                "[$shape, …]\n" +
                                if (existing.isEmpty()) "" else
                                    "Do NOT repeat these already-written questions:\n" +
                                        existing.joinToString("\n") { "- ${it.q}" }
                        },
                        extract = ::parseDiffQs,
                        dedupeKey = { it.q.trim().lowercase().take(60) },
                        ground = false, // the source textbook content is already in the prompt
                        perCall = 5,
                        onProgress = { p -> note = "$tierName (Grade $grade) — $p" },
                    )
                }.getOrElse { error = it.message; emptyList() }
                if (qs.isNotEmpty()) byGrade[grade] = qs
            }
            note = null
            running = false
            if (byGrade.isEmpty() && error == null) error = "no valid questions generated"
        }
    }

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
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AgentHeader(spec.glyph, spec.title, spec.tagline, spec.accent)

            SectionCard("Material configuration", spec.accent) {
                FieldLabel("Textbook page — scan, upload or type")
                ScanOrPick(content, { content = it }, spec.accent, "Photograph the textbook page, upload an image/PDF, or type a topic")
                Spacer(Modifier.height(14.dp))
                CurriculumPicker(baseGrade, { baseGrade = it }, subject, { subject = it }, chapter, { chapter = it })
                Spacer(Modifier.height(14.dp))
                FieldLabel("Versions — all on the same topic")
                TierToggle("One below  ·  Grade ${(baseGrade - 1).coerceAtLeast(1)}", tierBelow) { tierBelow = it }
                TierToggle("At grade  ·  Grade $baseGrade", tierAt) { tierAt = it }
                TierToggle("One above  ·  Grade ${(baseGrade + 1).coerceAtMost(12)}", tierAbove) { tierAbove = it }
                Spacer(Modifier.height(14.dp))
                FieldLabel("Question type")
                Dropdown(
                    listOf("Multiple choice questions", "Short answer questions", "Fill in the blanks"),
                    qType, { qType = it },
                )
                Spacer(Modifier.height(14.dp))
                FieldLabel("Number of questions")
                Dropdown(listOf("10 Questions", "20 Questions", "30 Questions"), countLabel, { countLabel = it })
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    "Generate differentiated worksheets", ::generate, spec.accent,
                    enabled = content.isNotBlank() && tiers.isNotEmpty(), loading = running,
                )
                if (running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    note?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = spec.accent)
                    }
                }
            }

            SectionCard("Generated materials", spec.accent) {
                when {
                    error != null && byGrade.isEmpty() -> Text("— $error", color = MaterialTheme.colorScheme.error)
                    !hasResult -> EmptyState("Enter a textbook page or topic, then generate differentiated worksheets.")
                    else -> {
                        val totalQ = byGrade.values.sumOf { it.size }
                        SuccessBanner("$totalQ questions generated across ${byGrade.size} grade(s)")
                        Spacer(Modifier.height(12.dp))
                        val md = byGrade.entries.sortedBy { it.key }
                            .joinToString("\n\n") { (g, qs) -> worksheetMarkdown(g, qs) }
                        val topicLabel = chapter.ifBlank { content.take(60).trim() }
                        val deepLink = "slate://agent/DIFFERENTIATION"
                        val qrUri = remember(topicLabel) { com.slate.app.util.Qr.dataUri(deepLink) }
                        DownloadRow(
                            onPdf = {
                                PdfExport.printHtml(
                                    context, "slate-worksheet",
                                    Templates.doc(
                                        "Differentiated worksheet",
                                        listOf(
                                            "Topic" to topicLabel,
                                            "Grades" to byGrade.keys.sorted().joinToString(", "),
                                            "Type" to qType.removeSuffix(" questions"),
                                            "Count/grade" to countLabel.substringBefore(" "),
                                        ),
                                        md,
                                        qr = qrUri,
                                        qrCaption = "Scan with Slate to open this tool",
                                    ),
                                )
                            },
                            onHtml = { Export.shareHtml(context, "slate-worksheet", "Differentiated worksheet", md) },
                        )
                        Spacer(Modifier.height(14.dp))
                        com.slate.app.util.Qr.bitmap(deepLink, 240)?.let { qrBmp ->
                            GlassCard(accent = spec.accent) {
                                Text(
                                    "WORKSHEET QR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    androidx.compose.foundation.Image(
                                        bitmap = qrBmp.asImageBitmap(),
                                        contentDescription = "Worksheet QR code",
                                        modifier = Modifier.size(96.dp)
                                            .background(androidx.compose.ui.graphics.Color.White)
                                            .padding(4.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "Printed on the PDF. Scan it with another Slate phone to open the " +
                                            "differentiated-materials tool for \"$topicLabel\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                        byGrade.entries.sortedBy { it.key }.forEach { (g, qs) ->
                            GlassCard(accent = spec.accent) {
                                Text(
                                    "GRADE $g · ${qs.size} QUESTIONS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                qs.forEachIndexed { i, dq ->
                                    Text(
                                        "${i + 1}. ${dq.q}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    dq.options.forEachIndexed { oi, o ->
                                        Text(
                                            "   ${('A' + oi)}. $o",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        MetaFooter(
                            listOf(
                                "Grades" to byGrade.keys.sorted().joinToString(", "),
                                "Type" to qType.removeSuffix(" questions"),
                                "Count/grade" to countLabel.substringBefore(" "),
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
