@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Subjects

/**
 * Class → Subject → NCERT chapter selector, wired to the real bundled NCERT pack.
 * Subjects and chapters are derived per class from [com.slate.app.knowledge.KnowledgeStore];
 * only when the pack has nothing for that class does it fall back to [Subjects.forGrade].
 *
 * State is hoisted — the screen owns `grade`/`subject`/`chapter` and feeds them into its
 * agent call via `ctxOverride` so the prompt is calibrated to that class + concept.
 * An empty `chapter` means "the whole subject", not a missing selection.
 */
@Composable
fun CurriculumPicker(
    grade: Int,
    onGrade: (Int) -> Unit,
    subject: String,
    onSubject: (String) -> Unit,
    chapter: String = "",
    onChapter: (String) -> Unit = {},
    showChapter: Boolean = true,
) {
    val app = LocalContext.current.applicationContext as SlateApp
    val ks = remember { app.ai.knowledge }

    val subjects = remember(grade) {
        ks.subjectsFor(grade).ifEmpty { Subjects.forGrade(grade) }
    }
    val chapters = remember(grade, subject) {
        ks.chapters(grade, subject).map { it.title }
    }

    // Keep the subject valid when the class changes.
    LaunchedEffect(subjects) {
        if (subject !in subjects) onSubject(subjects.firstOrNull() ?: subject)
    }
    // Drop a stale chapter when class/subject changes.
    LaunchedEffect(chapters) {
        if (chapter.isNotBlank() && chapter !in chapters) onChapter("")
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            FieldLabel("Class")
            Dropdown(
                (1..12).map { "Class $it" },
                "Class $grade",
                { onGrade(it.filter(Char::isDigit).toIntOrNull() ?: grade) },
            )
        }
        Column(Modifier.weight(1f)) {
            FieldLabel("Subject")
            Dropdown(subjects, subject.ifBlank { subjects.firstOrNull() ?: "" }, onSubject)
        }
    }
    if (showChapter && chapters.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        FieldLabel("NCERT chapter")
        Dropdown(
            listOf(WHOLE_SUBJECT) + chapters,
            chapter.ifBlank { WHOLE_SUBJECT },
            { onChapter(if (it == WHOLE_SUBJECT) "" else it) },
        )
    }
}

private const val WHOLE_SUBJECT = "Whole subject"
