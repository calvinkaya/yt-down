package com.example.ytdownloader.download

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import com.example.ytdownloader.data.Mp3Entry
import com.example.ytdownloader.data.Store
import com.example.ytdownloader.log.AppLog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Export MP3s to a folder I choose" (Settings). The library keeps the master
 * copy in app-specific storage; when the user picks an export folder (SAF tree
 * URI in `settings.mp3ExportUri`), completed MP3 downloads are copied there so
 * they live in a normal, visible folder (e.g. Music) and are picked up by
 * music players. Copies are named "<videoId>.mp3" and re-exporting overwrites
 * the same file (idempotent).
 */
object Mp3Exporter {

    data class ExportSummary(val exported: Int, val errors: List<String>)

    /**
     * Copy one freshly downloaded MP3 if an export folder is configured.
     * Returns an error string or null (null = nothing to do or success).
     */
    fun exportIfConfigured(context: Context, entry: Mp3Entry): String? {
        val uriStr = Store.getSettings().mp3ExportUri
        if (uriStr.isBlank()) return null // no export folder chosen
        val dir = DocumentFile.fromTreeUri(context, Uri.parse(uriStr))
        if (dir == null) return "MP3 export folder is no longer accessible."
        val err = writeCopy(context, dir, entry)
        if (err == null) {
            AppLog.i("Export", "exported ${entry.videoId}.mp3 to export folder")
        } else {
            AppLog.e("Export", "export failed ${entry.videoId}: $err")
        }
        return err
    }

    /** Copy every library MP3 into the configured folder. Runs on IO. */
    suspend fun exportAll(context: Context, entries: List<Mp3Entry>): ExportSummary =
        withContext(Dispatchers.IO) {
            val uriStr = Store.getSettings().mp3ExportUri
            if (uriStr.isBlank()) return@withContext ExportSummary(0, listOf("No export folder chosen."))
            val dir = DocumentFile.fromTreeUri(context, Uri.parse(uriStr))
            if (dir == null) return@withContext ExportSummary(0, listOf("Export folder is no longer accessible."))

            var exported = 0
            val errors = mutableListOf<String>()
            for (entry in entries) {
                val err = writeCopy(context, dir, entry)
                if (err == null) {
                    exported++
                } else {
                    errors.add("${entry.title.ifBlank { entry.videoId }}: $err")
                }
            }
            AppLog.i("Export", "exportAll finished: $exported ok, ${errors.size} failed")
            ExportSummary(exported, errors)
        }

    // ------------------------------------------------------------- internal

    private fun writeCopy(context: Context, dir: DocumentFile, entry: Mp3Entry): String? {
        val src = File(entry.filePath)
        if (!src.exists() || !src.isFile) return "source file is missing on disk"
        val name = "${entry.videoId}.mp3"

        var target = dir.findFile(name)
        if (target == null) {
            target = dir.createFile("audio/mpeg", name)
            if (target == null) return "could not create $name in the export folder"
        }

        try {
            val out = context.contentResolver.openOutputStream(target.uri, "w")
                ?: return "could not open $name for writing"
            out.use { o -> src.inputStream().use { ins -> ins.copyTo(o) } }
        } catch (t: Exception) {
            return "write failed: ${t.message ?: t.javaClass.simpleName}"
        }

        scanIfPossible(context, target.uri)
        return null
    }

    /** Ask MediaStore to scan the file so music apps see it right away (only works for the primary storage DocumentsProvider). */
    private fun scanIfPossible(context: Context, uri: Uri) {
        val real = realPathOnPrimary(uri) ?: return
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(real), arrayOf("audio/mpeg"), null)
        }
    }

    private fun realPathOnPrimary(uri: Uri): String? {
        if (uri.host != "com.android.externalstorage.documents") return null
        val seg = uri.lastPathSegment ?: return null
        if (!seg.startsWith("primary:")) return null
        val rel = Uri.decode(seg.removePrefix("primary:"))
        return File(Environment.getExternalStorageDirectory(), rel).absolutePath
    }
}
