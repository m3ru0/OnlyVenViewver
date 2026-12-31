package io.onlyhavenviewer.app.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import io.onlyhavenviewer.app.data.util.UrlAndDateUtils
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

data class SafWriteTarget(
    val uri: Uri,
    val displayName: String,
    val relativePath: String
)

class SafStorageManager(private val context: Context) {

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    fun hasTreePermission(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        val target = Uri.parse(treeUriString)
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isWritePermission
        }
    }

    fun createTarget(
        treeUriString: String?,
        profileName: String,
        originalFileName: String,
        mimeType: String,
        useSubfolderPerProfile: Boolean,
        useProfilePrefix: Boolean
    ): SafWriteTarget {
        val safeName = if (useProfilePrefix) {
            UrlAndDateUtils.buildPrefixedFileName(profileName, originalFileName)
        } else {
            sanitizeName(originalFileName)
        }
        val safeProfile = sanitizeName(profileName).ifBlank { "General" }

        if (!treeUriString.isNullOrBlank() && hasTreePermission(treeUriString)) {
            val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString))
            if (root != null && root.canWrite()) {
                val parentDir = if (useSubfolderPerProfile) {
                    root.findFile(safeProfile)?.takeIf { it.isDirectory }
                        ?: root.createDirectory(safeProfile)
                        ?: root
                } else {
                    root
                }

                parentDir.findFile(safeName)?.delete()
                val doc = parentDir.createFile(mimeType, safeName)
                if (doc != null) {
                    val rel = if (useSubfolderPerProfile) "$safeProfile/$safeName" else safeName
                    return SafWriteTarget(uri = doc.uri, displayName = safeName, relativePath = rel)
                }
            }
        }

        // Fallback a MediaStore (Downloads/OnlyHavenViewer)
        val subPath = if (useSubfolderPerProfile) {
            "${Environment.DIRECTORY_DOWNLOADS}/OnlyHavenViewer/$safeProfile"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/OnlyHavenViewer"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, subPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("No se pudo crear el archivo en MediaStore: $safeName")
            return SafWriteTarget(uri = uri, displayName = safeName, relativePath = "$subPath/$safeName")
        }

        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            if (useSubfolderPerProfile) "OnlyHavenViewer/$safeProfile" else "OnlyHavenViewer"
        )
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, safeName)
        return SafWriteTarget(uri = Uri.fromFile(outFile), displayName = safeName, relativePath = outFile.absolutePath)
    }

    fun openOutputStream(target: SafWriteTarget): OutputStream {
        return context.contentResolver.openOutputStream(target.uri, "w")
            ?: error("No se pudo abrir OutputStream para ${target.displayName}")
    }

    fun writeFileToTarget(sourceFile: File, target: SafWriteTarget) {
        FileInputStream(sourceFile).use { input ->
            openOutputStream(target).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
                output.flush()
            }
        }
        finalizeMediaStoreIfNeeded(target)
    }

    fun finalizeMediaStoreIfNeeded(target: SafWriteTarget) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            target.uri.toString().startsWith(MediaStore.Downloads.EXTERNAL_CONTENT_URI.toString())
        ) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            runCatching {
                context.contentResolver.update(target.uri, values, null, null)
            }
        }
    }

    fun deleteTarget(target: SafWriteTarget) {
        runCatching {
            if (target.uri.scheme == "file") {
                target.uri.path?.let { File(it).delete() }
            } else {
                DocumentFile.fromSingleUri(context, target.uri)?.delete()
                    ?: context.contentResolver.delete(target.uri, null, null)
            }
        }
    }

    private fun sanitizeName(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
    }
}
