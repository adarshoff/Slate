@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ui.components.PipelineRail

/**
 * Common shell for a config-form → generate → output agent screen.
 * [buildInput] returns the prompt input, or null when the form is incomplete.
 */
@Composable
fun SimpleAgentScreen(
    agent: Agent,
    onBack: () -> Unit,
    configTitle: String,
    outputTitle: String,
    emptyHint: String,
    actionLabel: String,
    buildInput: () -> String?,
    config: @Composable ColumnScope.() -> Unit,
    renderOutput: @Composable ColumnScope.(raw: String) -> Unit,
    ground: Boolean = false,
    /** Adjust the classroom context for this run — inject the screen's selected class,
     *  subject, NCERT chapter and (for students) mastery so the prompt is grade-calibrated. */
    ctxOverride: (com.slate.app.ai.LessonContext) -> com.slate.app.ai.LessonContext = { it },
) {
    val spec = remember(agent) { AgentCatalog.of(agent) }
    val app = LocalContext.current.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx = app.lessonContext
    val scope = rememberCoroutineScope()
    val run = remember { AgentRunState() }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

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

            SectionCard(configTitle, spec.accent) {
                config()
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    actionLabel,
                    onClick = {
                        val input = buildInput()
                        if (input != null) {
                            runAgent(scope, ai, agent, input, ctxOverride(ctx.state.value), spec.stages.size, run, ground)
                        }
                    },
                    accent = spec.accent,
                    enabled = buildInput() != null,
                    loading = run.running,
                )
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            SectionCard(outputTitle, spec.accent) {
                when {
                    run.error != null -> Text("— ${run.error}", color = MaterialTheme.colorScheme.error)
                    !run.hasResult -> EmptyState(emptyHint)
                    else -> {
                        SuccessBanner("Done")
                        Spacer(Modifier.height(12.dp))
                        renderOutput(run.raw)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
