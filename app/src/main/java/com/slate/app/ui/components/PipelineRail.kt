package com.slate.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Vertical stage rail for an agent. [active] is the index currently running:
 *  -1 = idle, 0..last = running that stage, stages.size = finished.
 */
@Composable
fun PipelineRail(
    stages: List<String>,
    active: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    Column(modifier) {
        stages.forEachIndexed { i, name ->
            val done = active > i || active == stages.size
            val running = active == i
            val dotColor by animateColorAsState(
                if (done || running) accent else MaterialTheme.colorScheme.outline,
                label = "dot",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    if (running) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .scale(1f + pulse * 0.35f)
                                .alpha(pulse * 0.5f)
                                .background(accent, CircleShape),
                        )
                    }
                    Box(
                        Modifier
                            .size(12.dp)
                            .background(
                                if (done || running) dotColor else Color.Transparent,
                                CircleShape,
                            )
                            .border(1.5.dp, dotColor, CircleShape),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        running -> MaterialTheme.colorScheme.onSurface
                        done -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.outline
                    },
                )
            }
            if (i != stages.lastIndex) {
                Box(
                    Modifier
                        .padding(start = 5.5.dp)
                        .width(1.dp)
                        .height(14.dp)
                        .background(
                            if (active > i) accent else MaterialTheme.colorScheme.outline,
                        ),
                )
            }
        }
    }
}
