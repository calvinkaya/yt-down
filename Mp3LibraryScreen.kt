package com.example.ytdownloader.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.ytdownloader.data.AppState
import com.example.ytdownloader.data.DownloadKind
import com.example.ytdownloader.data.Mp3Entry
import com.example.ytdownloader.download.DownloadManager
import com.example.ytdownloader.media.MusicPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun Mp3LibraryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by AppState.mp3Lib.collectAsState()
    val nowPlaying by AppState.nowPlayingMp3.collectAsState()
    val isPlaying by MusicPlayer.isPlaying.collectAsState()

    val sorted = entries.sortedByDescending { it.downloadedAt }

    var positionMs by remember { mutableStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    // Start/stop the shared MusicPlayer when the "now playing" target changes.
    LaunchedEffect(nowPlaying?.filePath) {
        if (nowPlaying != null) {
            MusicPlayer.playFile(context, nowPlaying!!.filePath)
        } else {
            MusicPlayer.stopAndClear()
        }
    }

    // Position ticker for the seek bar (skipped while the user drags, and while
    // paused — position updates then come from the seek itself).
    LaunchedEffect(Unit) {
        while (true) {
            if (!dragging && MusicPlayer.isPlaying.value) {
                positionMs = MusicPlayer.positionMs()
            }
            delay(500)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Music", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))

        nowPlaying?.let { np ->
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Now playing", style = MaterialTheme.typography.labelMedium)
                    Text(np.title.ifBlank { np.videoId }, style = MaterialTheme.typography.titleMedium)
                    Text(np.artist, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))

                    // Seek bar (issue B). Duration comes from the player once the
                    // track is prepared; fall back to the entry's metadata.
                    val durationMs = MusicPlayer.durationMs()
                        .takeIf { it > 0 }
                        ?: (np.durationSec * 1000L).takeIf { it > 0 }
                        ?: 0L
                    if (durationMs > 0) {
                        Slider(
                            value = if (dragging) dragValue else positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                            onValueChange = { dragging = true; dragValue = it },
                            onValueChangeFinished = {
                                MusicPlayer.seekTo(dragValue.toLong())
                                positionMs = dragValue.toLong()
                                dragging = false
                            },
                            valueRange = 0f..durationMs.toFloat(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.fillMaxWidth()) {
                            Text(
                                formatMs(positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                formatMs(durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }

                    Row {
                        IconButton(onClick = { MusicPlayer.toggle(context) }) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                            )
                        }
                        IconButton(onClick = {
                            MusicPlayer.stopAndClear()
                            AppState.nowPlayingMp3.value = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Stop")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (sorted.isEmpty()) {
            Text(
                "No MP3s yet. Choose \"Download as MP3\" when tapping a video.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sorted, key = { it.videoId }) { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                entry.title.ifBlank { entry.videoId },
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                buildString {
                                    append(entry.artist)
                                    if (entry.bitrateKbps > 0) append(" · ${entry.bitrateKbps} kbps")
                                    append(" · ${formatDate(entry.downloadedAt)}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row {
                                Button(onClick = {
                                    // Dedup → cached play (or re-download if the file is gone).
                                    DownloadManager.request(entry.videoId, DownloadKind.MP3)
                                }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play")
                                }
                                Spacer(Modifier.width(8.dp))
                                IconButton(onClick = { shareMp3(context, entry) }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share")
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        DownloadManager.deleteMp3(entry.videoId)
                                        if (AppState.nowPlayingMp3.value?.videoId == entry.videoId) {
                                            AppState.nowPlayingMp3.value = null
                                            MusicPlayer.stopAndClear()
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shareMp3(context: Context, entry: Mp3Entry) {
    val file = File(entry.filePath)
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/mpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share MP3")) }
}
