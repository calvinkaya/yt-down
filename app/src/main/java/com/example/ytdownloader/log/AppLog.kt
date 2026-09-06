package com.example.ytdownloader.log

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * In-app console log ("Console log" in Settings). Every line is also printed to
 * Logcat, and appended to filesDir/app_log.txt so it survives restarts and can
 * be shared when something goes wrong. The file is capped at [MAX_BYTES]; on
 * overflow only the newest lines are kept.
 */
object AppLog {

    private const val TAG = "YTDownloader"
    private const val MAX_BYTES = 400_000L
    private const val MAX_LINES = 2500

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    @Volatile
    private var file: File? = null

    /** Call once from Application.onCreate. Writes a session header. */
    fun init(context: Context) {
        file = File(context.filesDir, "app_log.txt")
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrDefault("?")
        header(
            "App started",
            "v$version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        )
    }

    fun i(tag: String, msg: String) = append('I', tag, msg)

    fun w(tag: String, msg: String) = append('W', tag, msg)

    fun e(tag: String, msg: String) = append('E', tag, msg)

    fun e(tag: String, throwable: Throwable) = append('E', tag, Log.getStackTraceString(throwable))

    /**
     * Synchronous crash write for the default uncaught-exception handler: the
     * process dies right after, so the normal async append would be lost.
     */
    fun crash(tag: String, throwable: Throwable) {
        Log.e(TAG, "[$tag] CRASH", throwable)
        val f = file ?: return
        val text = "\n${now()} E [$tag] CRASH\n" + Log.getStackTraceString(throwable) + "\n"
        runCatching { f.appendText(text) }
    }

    /** Full log text (newest lines last). */
    fun readAll(): String = runCatching { file?.readText() ?: "" }.getOrDefault("")

    fun clear() {
        io.launch {
            mutex.withLock {
                runCatching {
                    file?.let { f ->
                        f.delete()
                        f.writeText("${now()} C [AppLog] log cleared\n")
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------- internal

    private fun header(msg: String, detail: String) {
        Log.i(TAG, "$msg $detail")
        write("${now()} H $msg · $detail")
    }

    private fun append(level: Char, tag: String, msg: String) {
        val androidLevel = when (level) {
            'E' -> Log.ERROR
            'W' -> Log.WARN
            else -> Log.INFO
        }
        Log.println(androidLevel, TAG, "[$tag] $msg")
        write("${now()} $level [$tag] $msg")
    }

    private fun now(): String = timeFmt.format(LocalDateTime.now())

    private fun write(line: String) {
        val f = file ?: return
        io.launch {
            mutex.withLock {
                runCatching {
                    f.appendText(line + "\n")
                    if (f.length() > MAX_BYTES) trim(f)
                }
            }
        }
    }

    private fun trim(f: File) {
        val lines = f.readText().split('\n')
        if (lines.size <= MAX_LINES) return
        f.writeText(lines.takeLast(MAX_LINES).joinToString("\n") + "\n")
    }
}
