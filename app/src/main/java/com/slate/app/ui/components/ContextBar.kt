package com.slate.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.slate.app.ai.INDIAN_LANGUAGES
import com.slate.app.ai.LessonContext
import com.slate.app.ai.Subjects

/**
 * Compact, horizontally scrollable selector for grade (1-12), subject and
 * reply language. Backed by the shared LessonContextStore.
 */
@Composable
fun ContextBar(
    ctx: LessonContext,
    onGrade: (Int) -> Unit,
    onSubject: (String) -> Unit,
    onLanguage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(
                onClick = { onGrade(ctx.grade - 1) },
                enabled = ctx.grade > 1,
                modifier = Modifier.size(36.dp),
            ) { Icon(Icons.Filled.Remove, contentDescription = "Lower grade") }

            Text(
                "Grade ${ctx.grade}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
            )

            IconButton(
                onClick = { onGrade(ctx.grade + 1) },
                enabled = ctx.grade < 12,
                modifier = Modifier.size(36.dp),
            ) { Icon(Icons.Filled.Add, contentDescription = "Higher grade") }

            PickerChip(ctx.subject, Subjects.forGrade(ctx.grade), onSubject)
            PickerChip(ctx.language, INDIAN_LANGUAGES, onLanguage)
        }
    }
}

@Composable
private fun PickerChip(label: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { open = true },
        label = {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        options.forEach { opt ->
            DropdownMenuItem(
                text = { Text(opt) },
                onClick = {
                    onPick(opt)
                    open = false
                },
            )
        }
    }
}
