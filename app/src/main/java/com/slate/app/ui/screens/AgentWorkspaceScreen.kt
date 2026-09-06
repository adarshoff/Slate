@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ai.EngineState
import com.slate.app.ui.components.ContextBar
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun AgentWorkspaceScreen(agent: Agent, onBack: () -> Unit) {
    val spec = remember(agent) { AgentCatalog.of(agent) }
    val app = LocalContext.current.applicationContext as SlateApp
    val ai = remember { app.ai }
    val store = remember { app.lessonContext }
    val ctx by store.state.collectAsState()
    val engine by ai.engineState.collectAsState()
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var stage by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

    fun run() {
        val q = input.trim()
        if (q.isEmpty() || busy) return
        input = ""; query = q; output = ""; busy = true; stage = 0
        scope.launch {
            val stepper = launch {
                while (isActive && stage < spec.lastStage) {
                    delay(850); stage++
                }
            }
            ai.ask(spec.agent, q, ctx)
                .catch { output = "— generation error: ${it.message}" }
                .collect { output += it }
            stepper.cancel()
            stage = spec.stages.size
            busy = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(spec.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (ai.usingOnDeviceModel) "on-device · ${engine.word()}" else "demo engine",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(spec.prompt, maxLines = 2) },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { run() }),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = ::run, enabled = !busy && input.isNotBlank()) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run",
                        tint = spec.accent,
                    )
                }
            }
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(2.dp))
            ContextBar(ctx, store::setGrade, store::setSubject, store::setLanguage)

            GlassCard(accent = spec.accent) {
                Text(
                    "PIPELINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                PipelineRail(spec.stages, stage, spec.accent)
            }

            GlassCard(accent = if (output.isEmpty()) null else spec.accent) {
                if (query.isNotEmpty()) {
                    Text(
                        query,
                        style = MaterialTheme.typography.labelMedium,
                        color = spec.accent,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutputText(output.ifEmpty { spec.tagline + "\n\nType a request below to run this agent." }, busy)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OutputText(text: String, busy: Boolean) {
    val blink by rememberInfiniteTransition(label = "c").animateFloat(
        0f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "cb",
    )
    Text(
        buildString {
            append(text)
            if (busy) append(if (blink > 0.5f) " ▋" else "  ")
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

private fun EngineState.word(): String = when (this) {
    EngineState.Ready -> "ready"
    EngineState.Loading -> "loading"
    is EngineState.Failed -> "error"
    else -> "idle"
}
