package com.example.pinpoint.media

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** Creates and cleans up the temporary files the camera writes a photo into. */
object CameraCaptureHelper {
    private const val DIR_NAME = "camera_captures"

    fun captureDirectory(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { check(exists() || mkdirs()) { "Could not prepare camera storage." } }

    fun createCaptureTarget(context: Context): Pair<File, Uri> {
        val file = File(captureDirectory(context), "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun isManagedCaptureFile(context: Context, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val dir = File(context.filesDir, DIR_NAME).canonicalFile
        val target = File(path).canonicalFile
        return target.parentFile == dir
    }

    fun deleteCaptureFile(context: Context, path: String?) {
        if (isManagedCaptureFile(context, path)) {
            File(requireNotNull(path)).takeIf { it.isFile }?.delete()
        }
    }

    fun deleteCaptureUri(context: Context, uri: Uri?) {
        if (uri == null || uri.authority != "${context.packageName}.fileprovider") return
        val name = uri.lastPathSegment ?: return
        if (!name.startsWith("capture_") || !name.endsWith(".jpg")) return
        val candidate = File(File(context.filesDir, DIR_NAME), name)
        if (isManagedCaptureFile(context, candidate.absolutePath)) {
            candidate.takeIf { it.isFile }?.delete()
        }
    }

    fun purgeStaleCaptures(context: Context, maxAgeMillis: Long = 24L * 60 * 60 * 1000) {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.isDirectory) return
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }
}
