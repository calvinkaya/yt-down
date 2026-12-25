package com.example.ytdownloader.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.example.ytdownloader.data.AppState
import com.example.ytdownloader.data.Settings
import com.example.ytdownloader.data.Store
import com.example.ytdownloader.download.Mp3Exporter
import com.example.ytdownloader.log.AppLog
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mp3Entries by AppState.mp3Lib.collectAsState()

    var settings by remember { mutableStateOf(Store.getSettings()) }
    var saved by remember { mutableStateOf(false) }

    var exportResult by remember { mutableStateOf<String?>(null) }
    var showLog by remember { mutableStateOf(false) }
    var logText by remember { mutableStateOf("") }

    // Folder picker for MP3 export (SAF tree grant).
    val pickExportFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            // Persist immediately (not only on Save) so auto-export / "Export
            // all" always see the current folder, even if the user forgets Save.
            settings = Store.setSettings(settings.copy(mp3ExportUri = uri.toString()))
            saved = true
            exportResult = null
        }
    }

    // Human-readable name of the chosen export folder.
    val exportFolderName = remember(settings.mp3ExportUri) {
        if (settings.mp3ExportUri.isBlank()) {
            ""
        } else {
            val uri = runCatching { Uri.parse(settings.mp3ExportUri) }.getOrNull()
            if (uri == null) {
                ""
            } else {
                runCatching {
                    DocumentFile.fromTreeUri(context, uri)?.name
                        ?: uri.lastPathSegment.orEmpty()
                }.getOrDefault(settings.mp3ExportUri)
            }
        }
    }

    val qualityOptions = listOf("best") + Store.ALLOWED_HEIGHTS.map { it.toString() }
    val bitrateOptions = listOf(320, 192, 128)
    val actionOptions = listOf("ask", "video", "mp3")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))

        DropdownSelector(
            label = "Preferred quality",
            selected = settings.preferredHeight,
            options = qualityOptions,
            optionLabel = { if (it == "best") "Best available (no cap)" else "${it}p" },
            onSelect = { settings = settings.copy(preferredHeight = it); saved = false },
        )

        DropdownSelector(
            label = "Tap behavior",
            selected = settings.defaultAction,
            options = actionOptions,
            optionLabel = { actionLabel(it) },
            onSelect = { settings = settings.copy(defaultAction = it); saved = false },
        )

        DropdownSelector(
            label = "MP3 bitrate",
            selected = settings.mp3BitrateKbps,
            options = bitrateOptions,
            optionLabel = { "$it kbps" },
            onSelect = { settings = settings.copy(mp3BitrateKbps = it); saved = false },
        )

        Text("Storage", style = MaterialTheme.typography.titleSmall)
        Text(
            "Videos: ${settings.downloadDir}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Music: ${settings.mp3Dir}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "(App-specific storage — no permissions needed. MediaStore export is a later phase.)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // ------------------------------------------------- MP3 export folder
        Text("MP3 export", style = MaterialTheme.typography.titleSmall)
        Text(
            "Copy MP3s into a folder you pick (e.g. Music) so they appear in your music player. " +
                "New downloads are exported automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (settings.mp3ExportUri.isBlank()) {
            OutlinedButton(onClick = { pickExportFolder.launch(null) }) {
                Text("Choose export folder")
            }
        } else {
            Text(
                "Folder: $exportFolderName",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row {
                OutlinedButton(onClick = { pickExportFolder.launch(null) }) {
                    Text("Change")
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    runCatching {
                        val uri = Uri.parse(settings.mp3ExportUri)
                        context.contentResolver.releasePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                    }
                    settings = Store.setSettings(settings.copy(mp3ExportUri = ""))
                    saved = true
                    exportResult = null
                }) {
                    Text("Remove")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = mp3Entries.isNotEmpty(),
                onClick = {
                    exportResult = null
                    scope.launch {
                        val summary = Mp3Exporter.exportAll(context, mp3Entries)
                        exportResult = if (summary.errors.isEmpty()) {
                            if (summary.exported == 0) "Nothing to export."
                            else "Exported ${summary.exported} MP3(s)."
                        } else {
                            "Exported ${summary.exported}, ${summary.errors.size} failed: ${summary.errors.first()}"
                        }
                    }
                },
            ) {
                Text("Export all MP3s now (${mp3Entries.size} in library)")
            }
        }
        exportResult?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(16.dp))

        ToggleRow(
            title = "Auto-delete after watching",
            subtitle = "Deletes the file and library entry when playback ends.",
            checked = settings.autoDeleteAfterWatch,
            onCheckedChange = { settings = settings.copy(autoDeleteAfterWatch = it); saved = false },
        )
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Picture-in-picture",
            subtitle = "Float the video while you use other apps.",
            checked = settings.pictureInPicture,
            onCheckedChange = { settings = settings.copy(pictureInPicture = it); saved = false },
        )
        Spacer(Modifier.height(16.dp))

        // ------------------------------------------------------ Diagnostics
        Text("Diagnostics", style = MaterialTheme.typography.titleSmall)
        Text(
            "The console log records downloads, WebView activity and errors. Share it when reporting a problem.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            logText = AppLog.readAll().ifBlank { "(log is empty)" }
            showLog = true
        }) {
            Text("Console log")
        }
        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                settings = Store.setSettings(settings)
                saved = true
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Save")
        }
        if (saved) {
            Spacer(Modifier.height(8.dp))
            Text("Settings saved.", color = MaterialTheme.colorScheme.primary)
        }
    }

    if (showLog) {
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("Console log") },
            text = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        logText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        shareLog(context, AppLog.readAll())
                    }) { Text("Share") }
                    TextButton(onClick = {
                        AppLog.clear()
                        logText = "(log cleared)"
                    }) { Text("Clear") }
                    TextButton(onClick = { showLog = false }) { Text("Close") }
                }
            },
        )
    }
}

private fun shareLog(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share console log")) }
}

private fun actionLabel(a: String): String = when (a) {
    "video" -> "Always download video"
    "mp3" -> "Always download MP3"
    else -> "Ask every time"
}

@Composable
private fun <T> DropdownSelector(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(4.dp))
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text(optionLabel(selected)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(optionLabel(o)) },
                    onClick = { onSelect(o); expanded = false },
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
