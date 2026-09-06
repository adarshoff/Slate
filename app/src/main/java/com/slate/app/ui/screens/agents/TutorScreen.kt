@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.slate.app.speech.SpeechToText
import com.slate.app.speech.Tts
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.TextArea
import com.slate.app.ui.kit.runAgent

@Composable
fun TutorScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.TUTOR) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val run = remember { AgentRunState() }
    val stt = remember { SpeechToText(context) }
    val tts = remember { Tts(context) }

    var question by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(ctx.language) }
    var grade by remember { mutableStateOf(ctx.grade) }
    var subject by remember { mutableStateOf(ctx.subject) }
    var chapter by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var micError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }
    DisposableEffect(Unit) { onDispose { stt.stop(); tts.shutdown() } }
    tts.onDone = { speaking = false }

    fun startListening() {
        micError = null; listening = true
        stt.start(
            language,
            onPartial = { question = it },
            onDone = { question = it; listening = false },
            onError = { micError = it; listening = false },
        )
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else micError = "Microphone permission is needed to speak your question"
    }

    fun ask() {
        if (question.isBlank()) return
        tts.stop(); speaking = false
        val mastery = com.slate.app.data.SkillStore(context).masteryOf(subject, chapter.ifBlank { subject })
        runAgent(
            scope, ai, Agent.TUTOR,
            "Question: $question\nClass $grade $subject" +
                (if (chapter.isNotBlank()) " — chapter \"$chapter\"" else "") +
                ". Explain simply in $language, in short spoken sentences a student can follow.",
            ctx.copy(grade = grade, subject = subject, chapter = chapter, language = language, mastery = mastery),
            spec.stages.size, run, ground = true,
        )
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

            SectionCard("Ask the tutor", spec.accent) {
                com.slate.app.ui.kit.CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
                Spacer(Modifier.height(14.dp))
                FieldLabel("Language")
                Dropdown(INDIAN_LANGUAGES, language, { language = it })
                Spacer(Modifier.height(14.dp))
                FieldLabel(if (listening) "Listening — speak your question now" else "What do you want explained?")
                TextArea(question, { question = it }, "e.g. Why do we need a common denominator to add fractions?", minLines = 3)
                Spacer(Modifier.height(10.dp))
                PrimaryAction(
                    if (listening) "Stop listening" else "Speak the question",
                    onClick = {
                        if (listening) { stt.stop(); listening = false }
                        else askMic.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    accent = MaterialTheme.colorScheme.outline,
                )
                micError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryAction("Explain this", ::ask, spec.accent, enabled = question.isNotBlank(), loading = run.running)
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            SectionCard("Explanation", spec.accent) {
                when {
                    run.error != null -> Text("— ${run.error}", color = MaterialTheme.colorScheme.error)
                    !run.hasResult -> EmptyState("Ask about any concept you find hard — by voice or text.")
                    else -> {
                        PrimaryAction(
                            if (speaking) "Stop" else "Read aloud",
                            onClick = {
                                if (speaking) { tts.stop(); speaking = false }
                                else {
                                    tts.setLanguage(language)
                                    tts.speak(run.raw.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() })
                                    speaking = true
                                }
                            },
                            accent = spec.accent,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(run.raw, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
