@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.kit.BulletBlock
import com.slate.app.ui.kit.CurriculumPicker
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.SimpleAgentScreen
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.theme.SigAmber
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import com.slate.app.util.Json
import com.slate.app.util.Json.flexStrings

@Composable
fun ResourceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as SlateApp }
    val lc = remember { app.lessonContext.state.value }

    var topic by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(lc.grade) }
    var subject by remember { mutableStateOf(lc.subject) }
    var chapter by remember { mutableStateOf("") }
    val mastery = remember(subject, topic) {
        com.slate.app.data.SkillStore(context).masteryOf(subject, topic.ifBlank { chapter.ifBlank { subject } })
    }

    SimpleAgentScreen(
        agent = Agent.RESOURCES, onBack = onBack,
        configTitle = "Find resources", outputTitle = "Curated for this class",
        emptyHint = "Pick a topic — get a short watch / read / practise list matched to the class.",
        actionLabel = "Get resources",
        buildInput = {
            val t = topic.ifBlank { chapter }
            if (t.isBlank()) null
            else "Class $grade $subject — topic \"$t\"" +
                (if (chapter.isNotBlank() && chapter != t) " (NCERT chapter \"$chapter\")" else "") + "."
        },
        config = {
            CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
            Spacer(Modifier.height(14.dp))
            FieldLabel("Topic")
            SingleField(topic, { topic = it }, "e.g. Fractions, Photosynthesis")
        },
        renderOutput = { raw -> ResourceView(raw) },
        ground = true,
        ctxOverride = { it.copy(grade = grade, subject = subject, chapter = chapter, mastery = mastery) },
    )
}

@Composable
private fun ResourceView(raw: String) {
    val o = Json.obj(raw)
    if (o == null) {
        Text(raw, style = MaterialTheme.typography.bodyMedium)
        return
    }
    val groups = listOf(
        Triple("▶  Watch", "watch", SigAmber),
        Triple("📖  Read", "read", SigBlue),
        Triple("✎  Practise", "practice", SigGreen),
        Triple("🧪  Try it", "activities", SigAmber),
        Triple("For the teacher", "forTeacher", SigBlue),
    )
    var shown = 0
    groups.forEach { (label, key, color) ->
        val items = o.flexStrings(key)
        if (items.isNotEmpty()) {
            if (shown > 0) Spacer(Modifier.height(14.dp))
            GlassCard(accent = color) { BulletBlock(label, items, color) }
            shown++
        }
    }
    if (shown == 0) Text(raw, style = MaterialTheme.typography.bodyMedium)
}
