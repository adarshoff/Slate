@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.ModelManager
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.kit.OutlineButton
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.theme.SigAmber
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit, onSignOut: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val scope = rememberCoroutineScope()
    val profile = remember { app.session.profile() }

    var models by remember { mutableStateOf(ai.models.list()) }
    var importing by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var downloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun startDownload(d: ModelManager.Downloadable) {
        note = null; downloading = d.name; progress = 0f
        downloadJob = scope.launch {
            runCatching { ai.models.downloadFromUrl(d.url, d.fileName) { p -> progress = p } }
                .onSuccess { models = ai.models.list(); note = "Downloaded $it — restart Slate to load it." }
                .onFailure {
                    if (it !is kotlinx.coroutines.CancellationException) note = "Download failed: ${it.message}"
                }
            downloading = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true; note = null
        scope.launch {
            val name = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && i >= 0) c.getString(i) else null
            }
            runCatching { withContext(Dispatchers.IO) { ai.models.import(uri, name) } }
                .onSuccess { models = ai.models.list(); note = "Imported $it — restart Slate to load it." }
                .onFailure { note = "Import failed: ${it.message}" }
            importing = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Settings") },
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
            SectionCard(if (profile.role == com.slate.app.ai.Mode.TEACHER) "Teacher" else "Student", SigGreen) {
                Text(
                    profile.name.ifBlank { if (profile.role == com.slate.app.ai.Mode.TEACHER) "Teacher" else "Student" },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                if (profile.role == com.slate.app.ai.Mode.STUDENT) {
                    Text(
                        "Class ${profile.studentClass} — agents are pitched at this level",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlineButton("Log out", SigAmber, onSignOut)
            }

            SectionCard("On-device AI", SigBlue) {
                val (dot, line) = when {
                    !ai.usingOnDeviceModel -> SigAmber to "Demo engine — no model installed"
                    ai.backend != null -> SigGreen to "Running on ${ai.backend}"
                    else -> SigAmber to "Model installed — loads on first use"
                }
                StatLine(dot, line)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Gemma 3 1B (int4) is fast; Qwen 2.5 1.5B gives better Hindi; Gemma 3 4B is highest " +
                        "quality but slower. On a Snapdragon phone the QNN NPU delegate is fastest of all.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard("Models", SigBlue) {
                if (models.isEmpty()) {
                    Text(
                        "No model installed. Download a MediaPipe .task model (e.g. Gemma 3 1B from " +
                            "litert-community on Hugging Face) and import it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    models.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${m.sizeMb} MB" + if (m.active) " · active" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (m.active) SigGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!m.active) {
                                OutlineButton("Use", SigBlue, {
                                    ai.models.setActive(m.name); models = ai.models.list()
                                    note = "Active model set — restart Slate to load it."
                                })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "DOWNLOAD OVER WI-FI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                ModelManager.CATALOG.forEach { d ->
                    val installed = models.any { it.name == d.fileName }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(d.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        when {
                            downloading == d.name ->
                                OutlineButton("Cancel", SigAmber, { downloadJob?.cancel() })
                            installed ->
                                Text("installed", style = MaterialTheme.typography.labelSmall, color = SigGreen)
                            downloading == null ->
                                OutlineButton("Get", SigBlue, { startDownload(d) })
                        }
                    }
                }
                downloading?.let {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = SigBlue,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Downloading $it — ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(12.dp))
                PrimaryAction(
                    if (importing) "Importing…" else "Import a .task model",
                    onClick = { picker.launch(arrayOf("*/*")) },
                    accent = SigBlue,
                    loading = importing,
                )
                note?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = SigAmber)
                }
            }

            SectionCard("NCERT knowledge pack", SigGreen) {
                val ok = ai.knowledge.available()
                StatLine(
                    if (ok) SigGreen else SigAmber,
                    if (ok) "Bundled pack loaded — ${ai.knowledge.stats()}" else "No pack",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Textbook passages are searched on-device to ground Knowledge base, Content, " +
                        "Differentiated materials, Lesson planner and Tutor. More class/subject packs " +
                        "can be downloaded over Wi-Fi later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val secrets = remember { com.slate.app.data.Secrets(context) }
            var sketchfab by remember { mutableStateOf(secrets.sketchfabToken) }
            var gemini by remember { mutableStateOf(secrets.geminiKey) }
            SectionCard("Connections (optional)", SigAmber) {
                Text(
                    "Everything works offline. These add capability when you have a connection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text("SKETCHFAB TOKEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = sketchfab, onValueChange = { sketchfab = it; secrets.sketchfabToken = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("enables 3D-model search for AR") },
                )
                Spacer(Modifier.height(12.dp))
                Text("GEMINI API KEY — CONNECTED MODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = gemini, onValueChange = { gemini = it; secrets.geminiKey = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("photo-math, handwriting grading, image generation") },
                )
            }
        }
    }
}

@Composable
private fun StatLine(dot: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(end = 9.dp).size(9.dp).clip(CircleShape).background(dot))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
