package dev.purpose.serenade.media.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * Opens a downloaded file via the system viewer using `content://` (MediaStore) or
 * `FileProvider` for legacy `file://` URIs.
 */
object DownloadOpener {

    fun open(
        context: Context,
        localUri: String?,
        mimeType: String? = null,
        fileName: String? = null,
    ): Boolean {
        if (localUri.isNullOrBlank()) return false
        val resolvedUri = resolveUri(context, localUri) ?: return false
        val effectiveMime = resolveMimeType(context, resolvedUri, mimeType, fileName)

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(resolvedUri, effectiveMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (started) return true

        // Fallback to wildcard MIME if a specific viewer isn't registered for the guessed type.
        if (effectiveMime != "*/*") {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(resolvedUri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                val chooser = Intent.createChooser(fallback, fileName ?: "open").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
        return false
    }

    private fun resolveUri(context: Context, raw: String): Uri? {
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        return if (parsed.scheme.equals("file", ignoreCase = true)) {
            val path = parsed.path ?: return null
            val file = File(path)
            if (!file.exists()) return null
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull()
        } else {
            parsed
        }
    }

    private fun resolveMimeType(
        context: Context,
        uri: Uri,
        declaredMime: String?,
        fileName: String?,
    ): String {
        val cleaned = declaredMime?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cleaned.isNotBlank() && cleaned != "application/octet-stream") {
            return cleaned
        }
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (fromResolver.isNotBlank() && fromResolver != "application/octet-stream") {
            return fromResolver
        }
        val ext = fileName?.substringAfterLast('.', "")
            ?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (ext.isNotBlank()) {
            val guessed = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!guessed.isNullOrBlank()) return guessed
        }
        return "*/*"
    }
}
