@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.data.SkillStore
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.OutlineButton
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.theme.SigAmber
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import com.slate.app.ui.theme.SigRed

/**
 * The student's adaptive learning path — deterministic. Skills are ranked by mastery
 * (weakest first); the weakest is "next up" with a one-tap practice hand-off to the
 * quiz. Updates itself after every quiz.
 */
@Composable
fun LearningPathScreen(onBack: () -> Unit, onPractice: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ctx by app.lessonContext.state.collectAsState()
    val skills = remember { SkillStore(context).forSubject(ctx.subject) }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Learning path") },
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
            Text(
                "${ctx.subject} · Grade ${ctx.grade}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (skills.isEmpty()) {
                SectionCard("Your path", SigBlue) {
                    EmptyState("Take a quiz and your learning path builds itself — weakest topics first.")
                    Spacer(Modifier.height(12.dp))
                    PrimaryAction("Take a quiz", onPractice, SigBlue)
                }
                return@Column
            }

            val next = skills.first()
            GlassCard(accent = SigAmber) {
                Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(next.topic, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "You're at ${(next.mastery * 100).toInt()}% here — a few more questions will move the needle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryAction("Practice ${next.topic}", {
                    app.lessonContext.requestPractice(next.topic)
                    onPractice()
                }, SigAmber)
            }

            val groups = listOf(
                Triple("Focus next", SigRed, skills.filter { it.mastery < 0.5f }),
                Triple("Getting there", SigAmber, skills.filter { it.mastery in 0.5f..0.8f }),
                Triple("Strong", SigGreen, skills.filter { it.mastery > 0.8f }),
            )
            groups.forEach { (label, color, items) ->
                if (items.isEmpty()) return@forEach
                SectionCard(label, color) {
                    items.forEachIndexed { i, s ->
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.topic, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                "${(s.mastery * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = color,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { s.mastery },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = color,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlineButton("Practice", color, {
                                app.lessonContext.requestPractice(s.topic)
                                onPractice()
                            })
                            Text(
                                "${s.attempts} attempt${if (s.attempts == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
