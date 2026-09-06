@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.components

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.slate.app.ocr.TextScanner
import kotlinx.coroutines.launch
import java.io.File

/**
 * Reusable "scan with camera or upload a file → on-device OCR → editable text"
 * input. Used by Snap-to-grade, Check-my-mistakes and Differentiated materials.
 */
@Composable
fun ScanOrPick(
    text: String,
    onText: (String) -> Unit,
    accent: Color,
    placeholder: String = "Scan or upload — the recognised text appears here, edit if needed",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }

    val photoFile = remember {
        File(context.cacheDir, "images/scan-${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
    }
    val photoUri = remember {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
    }

    fun ocr(uri: Uri) {
        status = "Reading on-device…"
        scope.launch {
            runCatching { TextScanner.recognize(context, uri) }
                .onSuccess {
                    if (it.isNotBlank()) onText(it)
                    status = if (it.isBlank()) "No text found — try a sharper photo"
                    else "Recognised ${it.length} characters"
                }
                .onFailure { status = "Couldn't read that: ${it.message}" }
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) ocr(photoUri) else status = null
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePicture.launch(photoUri) else status = "Camera permission needed to scan"
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ocr(uri)
    }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            IconOutlineButton("Scan", Icons.Filled.PhotoCamera, accent, Modifier.weight(1f)) {
                askCamera.launch(Manifest.permission.CAMERA)
            }
            IconOutlineButton("Upload", Icons.Filled.UploadFile, accent, Modifier.weight(1f)) {
                pickFile.launch(arrayOf("image/*", "application/pdf"))
            }
        }
        status?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            minLines = 3,
            maxLines = 10,
        )
    }
}

@Composable
private fun IconOutlineButton(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, color), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.height(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}
