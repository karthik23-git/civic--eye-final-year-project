package com.civiceye.app.utils

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.civiceye.app.data.models.ReportFormat
import java.io.File

/**
 * Manages private report downloads inside app-specific `filesDir/reports/`.
 * Requires NO broad storage permissions and deletes files cleanly on report delete or logout.
 */
object ReportFileHelper {
    private const val REPORTS_DIR = "reports"

    fun reportsDir(context: Context): File {
        val dir = File(context.filesDir, REPORTS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun reportFile(context: Context, reportId: String, format: ReportFormat): File {
        val safeId = reportId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(reportsDir(context), "civiceye_${safeId}.${format.extension}")
    }

    fun deleteReportFile(context: Context, reportId: String, format: ReportFormat) {
        runCatching {
            val file = reportFile(context, reportId, format)
            if (file.exists()) file.delete()
        }
    }

    fun clearAllReportFiles(context: Context) {
        runCatching {
            val dir = File(context.filesDir, REPORTS_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    fun contentUri(context: Context, file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Returns false if no external PDF/Excel viewer app is installed. */
    fun openWithExternalApp(context: Context, file: File, format: ReportFormat): Boolean {
        if (!file.exists()) return false
        val uri = contentUri(context, file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /** Shares the report file via the Android system share sheet. */
    fun shareReport(context: Context, file: File, format: ReportFormat, title: String) {
        if (!file.exists()) return
        val uri = contentUri(context, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
