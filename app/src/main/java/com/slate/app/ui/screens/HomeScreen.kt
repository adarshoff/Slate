@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ai.AgentSpec
import com.slate.app.ai.EngineState
import com.slate.app.ai.Mode
import com.slate.app.ui.components.CornerFrame
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.theme.SigAmber
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import com.slate.app.ui.theme.SigRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpen: (Agent) -> Unit,
    onSettings: () -> Unit = {},
    onProgress: () -> Unit = {},
    onPath: () -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as SlateApp
    val ai = remember { app.ai }
    val engine by ai.engineState.collectAsState()
    val profile = remember { app.session.profile() }
    // Role is fixed at sign-in — a teacher sees only teacher agents, a student only student agents.
    val mode = profile.role
    val specs = remember(mode) { AgentCatalog.forMode(mode) }
    val progress = remember { com.slate.app.data.ProgressStore(app).get() }

    Scaffold { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Box {
                Hero(
                    onDevice = ai.usingOnDeviceModel, engine = engine, backend = ai.backend,
                    greeting = buildString {
                        append(if (profile.name.isNotBlank()) "Hi ${profile.name}" else "Welcome")
                        if (profile.role == Mode.STUDENT) append("  ·  Class ${profile.studentClass}")
                    },
                )
                CornerFrame(Modifier.matchParentSize())
                androidx.compose.material3.TextButton(
                    onClick = onSettings,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                ) { Text("⚙", style = MaterialTheme.typography.titleMedium) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mode == Mode.STUDENT) {
                    item(span = { GridItemSpan(2) }) {
                        ProgressBanner(progress, onProgress)
                    }
                    item(span = { GridItemSpan(2) }) {
                        LinkRow("🧭  My learning path", "The next topic to work on, chosen for you", onPath)
                    }
                }
                items(specs, span = { GridItemSpan(1) }) { spec ->
                    AgentCard(spec) { onOpen(spec.agent) }
                }
            }
        }
    }
}

/* ---------- hero ---------- */

@Composable
private fun Hero(onDevice: Boolean, engine: EngineState, backend: String?, greeting: String) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Slate", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.size(10.dp))
            CornerDots()
        }
        Text(
            greeting,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        StatusPill(onDevice, engine, backend)
    }
}

@Composable
private fun CornerDots() {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(SigBlue, SigGreen, SigAmber, SigRed).forEach {
            Box(Modifier.size(7.dp).clip(CircleShape).background(it))
        }
    }
}

@Composable
private fun StatusPill(onDevice: Boolean, engine: EngineState, backend: String?) {
    val (dot, label) = when {
        !onDevice -> SigAmber to "DEMO ENGINE · NO MODEL LOADED"
        engine is EngineState.Ready -> SigGreen to "ON-DEVICE · ${backend ?: "NPU"} · READY"
        engine is EngineState.Loading -> SigAmber to "ON-DEVICE · LOADING…"
        engine is EngineState.Failed -> SigRed to "ON-DEVICE · LOAD FAILED"
        else -> SigAmber to "ON-DEVICE MODEL FOUND"
    }
    val blink by rememberInfiniteTransition(label = "s").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "b",
    )
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).alpha(blink).clip(CircleShape).background(dot))
        Spacer(Modifier.size(8.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/* ---------- student progress banner ---------- */

@Composable
private fun ProgressBanner(p: com.slate.app.data.ProgressStore.Progress, onClick: () -> Unit) {
    GlassCard(accent = SigBlue, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(SigBlue.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${p.level}", color = SigBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text("Level ${p.level}  ·  ${p.points} pts", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (p.streakDays > 0) "🔥 ${p.streakDays}-day streak  ·  tap to see badges" else "Tap to see your badges and streak",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(accent = SigGreen, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/* ---------- agent card ---------- */

@Composable
private fun AgentCard(spec: AgentSpec, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.height(172.dp),
        accent = spec.accent,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(spec.accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(spec.glyph, style = MaterialTheme.typography.titleMedium, color = spec.accent)
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            spec.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            spec.tagline,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
        Spacer(Modifier.weight(1f))
        MiniPipeline(spec.stages.size, spec.accent)
    }
}

@Composable
private fun MiniPipeline(count: Int, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.4f)),
            )
            if (i != count - 1) {
                Box(
                    Modifier
                        .height(1.dp)
                        .size(width = 10.dp, height = 1.dp)
                        .background(MaterialTheme.colorScheme.outline),
                )
            }
        }
    }
}
