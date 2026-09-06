package com.slate.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.slate.app.ui.theme.SigAmber
import com.slate.app.ui.theme.SigBlue
import com.slate.app.ui.theme.SigGreen
import com.slate.app.ui.theme.SigRed

/**
 * The four Google-colour L-brackets that frame the screen — from the
 * Sahayak / TeacherToolkit login look. Purely decorative; passes touches through.
 */
@Composable
fun CornerFrame(modifier: Modifier = Modifier.fillMaxSize()) {
    Canvas(modifier) {
        val arm = 34.dp.toPx()
        val inset = 10.dp.toPx()
        val w = 3.dp.toPx()
        val a = 0.85f

        fun bracket(cx: Float, cy: Float, dx: Int, dy: Int, color: androidx.compose.ui.graphics.Color) {
            drawLine(color, Offset(cx, cy), Offset(cx + arm * dx, cy), w, StrokeCap.Round, alpha = a)
            drawLine(color, Offset(cx, cy), Offset(cx, cy + arm * dy), w, StrokeCap.Round, alpha = a)
        }

        bracket(inset, inset, 1, 1, SigRed)                              // top-left
        bracket(size.width - inset, inset, -1, 1, SigAmber)              // top-right
        bracket(inset, size.height - inset, 1, -1, SigGreen)             // bottom-left
        bracket(size.width - inset, size.height - inset, -1, -1, SigBlue) // bottom-right
    }
}
