@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slate.app.R
import com.slate.app.SlateApp
import com.slate.app.ai.Mode
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * First-run setup. Not credentialed auth — Slate is offline with no backend — just a
 * role, a name and (for a student) a class, kept on the device so the app opens straight
 * to the right dashboard and every agent defaults to that class.
 *
 * The app mark leads; a live Teacher/Student switch recolours the whole screen; each
 * block eases in on load.
 */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as SlateApp

    var role by remember { mutableStateOf(Mode.STUDENT) }
    var name by remember { mutableStateOf("") }
    var klass by remember { mutableStateOf("Class 5") }

    val accent by animateColorAsState(if (role == Mode.TEACHER) SigBlue else SigGreen, tween(500), label = "accent")

    val amb = rememberInfiniteTransition(label = "amb")
    val drift by amb.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val glowPulse by amb.animateFloat(0.10f, 0.24f, infiniteRepeatable(tween(3800), RepeatMode.Reverse), label = "glow")
    val bob by amb.animateFloat(0f, 6.28f, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "bob")

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0E1424), Color(0xFF0A1020), Color(0xFF080B15)),
                    start = Offset(0f, 400f * drift),
                    end = Offset(900f, 2400f - 400f * drift),
                ),
            ),
    ) {
        // Role-coloured glow that sits on the selected side.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val cx = if (role == Mode.TEACHER) size.width * 0.16f else size.width * 0.86f
                    drawRect(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = glowPulse), Color.Transparent),
                            center = Offset(cx, size.height * 0.20f),
                            radius = size.width * 0.95f,
                        ),
                    )
                },
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(56.dp))

            // ---- app mark ----
            Box(
                Modifier
                    .stagger(0)
                    .size(112.dp)
                    .graphicsLayer { translationY = sin(bob) * 5f }
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF1A2033)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "Slate",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = 1.35f; scaleY = 1.35f },
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "Slate",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFE7ECF7),
                modifier = Modifier.stagger(1),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "The classroom that runs on a slate, not a signal.\nChoose who you are — everything adapts, fully offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF9AA7C4),
                textAlign = TextAlign.Center,
                modifier = Modifier.stagger(2),
            )

            Spacer(Modifier.height(34.dp))
            Box(Modifier.stagger(3)) { RoleSwitch(role, { role = it }, accent) }

            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .stagger(4)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF161E33))
                    .drawBehind {
                        drawRect(
                            Brush.verticalGradient(
                                0f to accent.copy(alpha = 0.12f),
                                0.45f to Color.Transparent,
                            ),
                        )
                    }
                    .padding(20.dp),
            ) {
                Column {
                    AnimatedContent(
                        targetState = role,
                        transitionSpec = { fadeIn(tween(320)).togetherWith(fadeOut(tween(180))) },
                        label = "blurb",
                    ) { r ->
                        Text(
                            if (r == Mode.TEACHER)
                                "Plan lessons, build differentiated worksheets, grade a class and spot misconceptions."
                            else
                                "Practise with quizzes, ask the tutor in your language, check your reading and follow your path.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9AA7C4),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    FieldLabel("Your name (optional)")
                    SingleField(name, { name = it }, if (role == Mode.TEACHER) "e.g. Mrs. Rao" else "e.g. Aarav")

                    AnimatedContent(
                        targetState = role == Mode.STUDENT,
                        transitionSpec = { fadeIn(tween(260)).togetherWith(fadeOut(tween(140))) },
                        label = "classpick",
                    ) { isStudent ->
                        if (isStudent) {
                            Column {
                                Spacer(Modifier.height(16.dp))
                                FieldLabel("Which class are you in?")
                                Dropdown((1..12).map { "Class $it" }, klass, { klass = it })
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Everything you practise will be pitched at this class.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9AA7C4),
                                )
                            }
                        } else {
                            Spacer(Modifier.height(0.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Box(Modifier.stagger(5)) {
                EnterButton(accent) {
                    val g = klass.filter(Char::isDigit).toIntOrNull() ?: 5
                    app.session.signIn(role, name, g)
                    if (role == Mode.STUDENT) app.lessonContext.setGrade(g)
                    onDone()
                }
            }
            Spacer(Modifier.height(44.dp))
        }
    }
}

/* ---------- staggered ease-in ---------- */

private fun Modifier.stagger(index: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(90L * index)
        p.animateTo(1f, tween(520))
    }
    graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * 26.dp.toPx()
    }
}

/* ---------- animated Teacher / Student switch ---------- */

@Composable
private fun RoleSwitch(role: Mode, onChange: (Mode) -> Unit, accent: Color) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(Color(0xFF12192B)),
    ) {
        val half = maxWidth / 2
        val slide by animateDpAsState(
            if (role == Mode.TEACHER) 4.dp else half + 4.dp,
            tween(380),
            label = "slide",
        )
        Box(
            Modifier
                .offset(x = slide)
                .padding(vertical = 4.dp)
                .width(half - 8.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.72f))))
                .drawBehind { drawRect(Color.White.copy(alpha = 0.06f)) },
        )
        Row(Modifier.fillMaxSize()) {
            SwitchLabel("Teacher", role == Mode.TEACHER, Modifier.width(half)) { onChange(Mode.TEACHER) }
            SwitchLabel("Student", role == Mode.STUDENT, Modifier.width(half)) { onChange(Mode.STUDENT) }
        }
    }
}

@Composable
private fun SwitchLabel(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color by animateColorAsState(
        if (selected) Color.White else Color(0xFF9AA7C4), tween(300), label = "lc",
    )
    Box(
        modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

/* ---------- CTA with a shimmering glow ---------- */

@Composable
private fun EnterButton(accent: Color, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "cta")
    val glow by t.animateFloat(0.35f, 0.72f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "g")
    val sweep by t.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "s")
    Box(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.radialGradient(listOf(accent.copy(alpha = glow), accent), radius = 1000f))
            .drawBehind {
                val x = size.width * sweep
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                        startX = x - size.width * 0.25f,
                        endX = x + size.width * 0.25f,
                    ),
                )
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Enter Slate", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Text("›", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
