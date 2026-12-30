package dev.colorcc.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UpdateCheckResult(
    val isUpdateAvailable: Boolean,
    val latestTag: String,
    val releaseUrl: String,
    val notes: String,
    val error: String? = null
)

data class LogReport(
    val filePath: String,
    val content: String,
    val lineCount: Int
)

object SystemTools {
    const val CURRENT_VERSION = "1.0.0"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/dhirendrabhatta29-lab/LuminaQS/releases/latest"
    private const val RELEASES_PAGE =
        "https://github.com/dhirendrabhatta29-lab/LuminaQS/releases"

    suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LuminaQS/$CURRENT_VERSION")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult(
                    isUpdateAvailable = false,
                    latestTag = CURRENT_VERSION,
                    releaseUrl = RELEASES_PAGE,
                    notes = "",
                    error = "HTTP $code from GitHub"
                )
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").ifBlank { json.optString("name", CURRENT_VERSION) }
            val htmlUrl = json.optString("html_url", RELEASES_PAGE).ifBlank { RELEASES_PAGE }
            val notes = json.optString("body", "").take(600)
            val isNewer = compareVersions(normalizeVersion(tag), normalizeVersion(CURRENT_VERSION)) > 0
            UpdateCheckResult(
                isUpdateAvailable = isNewer,
                latestTag = tag,
                releaseUrl = htmlUrl,
                notes = notes
            )
        } catch (t: Throwable) {
            UpdateCheckResult(
                isUpdateAvailable = false,
                latestTag = CURRENT_VERSION,
                releaseUrl = RELEASES_PAGE,
                notes = "",
                error = t.message ?: "Network error"
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun normalizeVersion(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return Regex("\\d+").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
    }

    private fun compareVersions(a: List<Int>, b: List<Int>): Int {
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    suspend fun generateDiagnosticLogs(context: Context, store: QsStoreBridge): LogReport =
        withContext(Dispatchers.IO) {
            val sb = StringBuilder()
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            sb.appendLine("=== LuminaQS v$CURRENT_VERSION Diagnostic Report ===")
            sb.appendLine("Generated: $stamp")
            sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            sb.appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            sb.appendLine("Hook Running: ${store.isRunning()}")
            sb.appendLine()
            sb.appendLine("=== Logcat (LuminaQS / ColorCC / AndroidRuntime / FATAL) ===")

            val logLines = captureLogcatLines()
            if (logLines.isEmpty()) {
                sb.appendLine("(No matching logcat lines or root/log permission unavailable)")
            } else {
                logLines.forEach { sb.appendLine(it) }
            }

            val content = sb.toString()
            val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "LuminaQS_v${CURRENT_VERSION}_logs_$fileStamp.txt"
            val targetDir = try {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (dl != null && (dl.exists() || dl.mkdirs()) && dl.canWrite()) dl
                else context.getExternalFilesDir(null) ?: context.filesDir
            } catch (_: Throwable) {
                context.getExternalFilesDir(null) ?: context.filesDir
            }
            val outFile = File(targetDir, fileName)
            outFile.writeText(content)
            LogReport(
                filePath = outFile.absolutePath,
                content = content,
                lineCount = logLines.size
            )
        }

    private fun captureLogcatLines(): List<String> {
        val commands = listOf(
            arrayOf("su", "-c", "logcat -d -t 500 -v time"),
            arrayOf("logcat", "-d", "-t", "500", "-v", "time")
        )
        for (cmd in commands) {
            try {
                val proc = Runtime.getRuntime().exec(cmd)
                val lines = proc.inputStream.bufferedReader().use { it.readLines() }
                proc.waitFor()
                val filtered = lines.filter { line ->
                    line.contains("LuminaQS", ignoreCase = true) ||
                        line.contains("ColorCC", ignoreCase = true) ||
                        line.contains("colorcc", ignoreCase = true) ||
                        line.contains("AndroidRuntime", ignoreCase = true) ||
                        line.contains("FATAL", ignoreCase = true) ||
                        line.contains("luminaqs", ignoreCase = true)
                }
                if (filtered.isNotEmpty()) return filtered.takeLast(250)
                if (lines.isNotEmpty()) return lines.takeLast(120)
            } catch (_: Throwable) {
            }
        }
        return emptyList()
    }

    fun copyToClipboard(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("LuminaQS Logs", text))
        Toast.makeText(context, "Logs copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, report: LogReport) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LuminaQS v$CURRENT_VERSION Logs")
            putExtra(Intent.EXTRA_TEXT, report.content.take(40000))
        }
        context.startActivity(Intent.createChooser(send, "Share LuminaQS Logs"))
    }
}
