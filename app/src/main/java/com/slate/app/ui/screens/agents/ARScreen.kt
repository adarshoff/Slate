@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.data.Secrets
import com.slate.app.sketchfab.SketchfabApi
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.kit.runAgent
import kotlinx.coroutines.launch

@Composable
fun ARScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.AR) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val secrets = remember { Secrets(context) }
    val run = remember { AgentRunState() }

    var concept by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<SketchfabApi.Model>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchErr by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

    fun go() {
        if (concept.isBlank()) return
        runAgent(scope, ai, Agent.AR, concept, ctx, spec.stages.size, run)
        if (secrets.hasSketchfab) {
            searching = true; searchErr = null; models = emptyList()
            scope.launch {
                runCatching { SketchfabApi.search(secrets.sketchfabToken, concept) }
                    .onSuccess { models = it }
                    .onFailure { searchErr = it.message }
                searching = false
            }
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

            SectionCard("Find a 3D model", spec.accent) {
                FieldLabel("Concept")
                SingleField(concept, { concept = it }, "e.g. Human heart, Solar system, DNA")
                if (!secrets.hasSketchfab) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Add a Sketchfab token in Settings to search real 3D models. Without it you still get the teaching guide.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    if (secrets.hasSketchfab) "Search models" else "Get teaching guide",
                    ::go, spec.accent, enabled = concept.isNotBlank(), loading = run.running || searching,
                )
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            searchErr?.let {
                Text("— $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            fun viewInApp(m: SketchfabApi.Model) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(context, com.slate.app.ui.SketchfabViewerActivity::class.java)
                            .putExtra(com.slate.app.ui.SketchfabViewerActivity.EXTRA_UID, m.uid),
                    )
                }
            }
            fun openBrowser(m: SketchfabApi.Model) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(m.viewerUrl)),
                    )
                }
            }
            models.forEach { m ->
                GlassCard(accent = spec.accent, onClick = { viewInApp(m) }) {
                    if (m.thumbnail.isNotBlank()) {
                        AsyncImage(
                            model = m.thumbnail,
                            contentDescription = m.name,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.6f),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(m.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "by ${m.author}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        com.slate.app.ui.kit.OutlineButton("View in 3D", spec.accent, { viewInApp(m) })
                        com.slate.app.ui.kit.OutlineButton("AR in browser", MaterialTheme.colorScheme.outline, { openBrowser(m) })
                    }
                }
            }

            if (run.hasResult) {
                SectionCard("How to use it in class", spec.accent) {
                    Text(run.raw, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

}
