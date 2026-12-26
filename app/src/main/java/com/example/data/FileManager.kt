package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AssetCategory
import com.example.model.LocalFileInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Locale

class FileManager(
    context: Context,
    private val folderManager: FolderManager = FolderManager(context)
) {
    private val appContext = context.applicationContext

    fun sanitizeFileName(rawName: String, fallback: String): String {
        val stripped = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
        val candidate = if (stripped.isBlank() || stripped == "." || stripped == "_") fallback else stripped
        return if (candidate.length <= MAX_FILE_NAME_LENGTH) candidate else {
            val ext = candidate.substringAfterLast('.', "")
            if (ext.isNotEmpty() && ext.length <= 12) {
                val base = candidate.substringBeforeLast('.').take(MAX_FILE_NAME_LENGTH - ext.length - 1)
                "$base.$ext"
            } else {
                candidate.take(MAX_FILE_NAME_LENGTH)
            }
        }
    }

    fun isSupportedFormat(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext.isNotEmpty() && ext in SUPPORTED_EXTENSIONS
    }

    fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    fun queryFileSize(uri: Uri): Long = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
        } ?: -1L
    }.getOrDefault(-1L)

    fun importFromUri(
        uri: Uri,
        category: AssetCategory
    ): Result<LocalFileInfo> = runCatching {
        folderManager.ensureAllFolders().getOrThrow()

        val rawName = queryDisplayName(uri) ?: "${category.folderName}_asset.bundle"
        val safeName = sanitizeFileName(rawName, "${category.folderName}_asset.bundle")
        val reportedSize = queryFileSize(uri)

        if (!isSupportedFormat(safeName)) {
            val ext = safeName.substringAfterLast('.', "none")
            throw IllegalArgumentException(
                "Unsupported file format '.$ext'. Allowed: ${SUPPORTED_EXTENSIONS.joinToString(", ") { ".$it" }}"
            )
        }
        if (reportedSize > MAX_FILE_BYTES) {
            throw IllegalArgumentException(
                "File exceeds the ${formatSize(MAX_FILE_BYTES)} safety limit."
            )
        }

        val targetDir = folderManager.directoryFor(category)
        val destination = resolveSafely(targetDir, safeName)

        // Remove previous non-matching file inside the single category folder before staging new file
        val tempFile = resolveSafely(targetDir, ".importing_${System.currentTimeMillis()}.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L

        try {
            val inputStream = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open selected file. Permission may have been revoked.")
            inputStream.use { rawIn ->
                DigestInputStream(rawIn, digest).use { digestIn ->
                    FileOutputStream(tempFile).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = digestIn.read(buffer)
                            if (read == -1) break
                            totalBytes += read
                            if (totalBytes > MAX_FILE_BYTES) {
                                throw IllegalArgumentException("File exceeds ${formatSize(MAX_FILE_BYTES)} limit.")
                            }
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    }
                }
            }
            if (totalBytes == 0L) {
                throw IllegalArgumentException("Selected file is empty (0 bytes).")
            }
            if (destination.exists()) {
                destination.delete()
            }
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            throw e
        }

        val hashHex = digest.digest().joinToString("") { "%02x".format(it) }
        LocalFileInfo(
            category = category,
            fileName = safeName,
            sizeBytes = totalBytes,
            sha256 = hashHex,
            localPath = folderManager.relativePathFor(category, safeName),
            importedAtMillis = System.currentTimeMillis(),
            existsOnDisk = destination.exists(),
            isApplied = false,
            version = 1L,
            statusMessage = "Imported & verified (${formatSize(totalBytes)})."
        )
    }

    fun applyFile(category: AssetCategory, fileInfo: LocalFileInfo?): Result<LocalFileInfo> = runCatching {
        if (fileInfo == null || fileInfo.fileName.isBlank()) {
            throw IllegalStateException("No ${category.displayLabel} file imported yet. Import one first.")
        }
        if (!isSupportedFormat(fileInfo.fileName)) {
            throw IllegalArgumentException("File format not supported for ${fileInfo.fileName}.")
        }
        folderManager.ensureAllFolders().getOrThrow()
        val categoryDir = folderManager.directoryFor(category)
        val sourceFile = resolveSafely(categoryDir, fileInfo.fileName)
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) {
            throw IllegalStateException("${category.displayLabel} file is missing on disk. Please re-import it.")
        }

        val actualHash = computeSha256(sourceFile)
        val stagedFile = resolveSafely(categoryDir, "active_${fileInfo.fileName}")
        if (sourceFile.canonicalPath != stagedFile.canonicalPath) {
            sourceFile.copyTo(stagedFile, overwrite = true)
        }

        fileInfo.copy(
            sizeBytes = sourceFile.length(),
            sha256 = actualHash,
            existsOnDisk = true,
            isApplied = true,
            statusMessage = "Active in app-owned storage (${category.folderName}/active_${fileInfo.fileName})."
        )
    }

    fun deactivateFile(category: AssetCategory, fileInfo: LocalFileInfo?): Result<LocalFileInfo?> = runCatching {
        if (fileInfo == null) return@runCatching null
        val categoryDir = folderManager.directoryFor(category)
        if (categoryDir.exists()) {
            val stagedFile = resolveSafely(categoryDir, "active_${fileInfo.fileName}")
            if (stagedFile.exists()) {
                stagedFile.delete()
            }
        }
        fileInfo.copy(
            isApplied = false,
            statusMessage = "Deactivated. Original file preserved in app-owned storage."
        )
    }

    fun deleteLocalFile(category: AssetCategory, fileInfo: LocalFileInfo?): Result<Unit> = runCatching {
        val categoryDir = folderManager.directoryFor(category)
        if (fileInfo != null && fileInfo.fileName.isNotBlank() && categoryDir.exists()) {
            val target = resolveSafely(categoryDir, fileInfo.fileName)
            if (target.exists()) target.delete()
            val staged = resolveSafely(categoryDir, "active_${fileInfo.fileName}")
            if (staged.exists()) staged.delete()
        }
    }

    fun verifyFileExists(category: AssetCategory, fileInfo: LocalFileInfo?): Boolean {
        if (fileInfo == null || fileInfo.fileName.isBlank()) return false
        return runCatching {
            val file = resolveSafely(folderManager.directoryFor(category), fileInfo.fileName)
            file.exists() && file.isFile && file.length() > 0L
        }.getOrDefault(false)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun resolveSafely(baseDir: File, fileName: String): File {
        val safe = sanitizeFileName(fileName, "asset.bundle")
        val target = File(baseDir, safe)
        val baseCanonical = baseDir.canonicalPath + File.separator
        if (!target.canonicalPath.startsWith(baseCanonical)) {
            throw SecurityException("Invalid file path outside app-owned directory.")
        }
        return target
    }

    companion object {
        const val MAX_FILE_NAME_LENGTH = 140
        const val MAX_FILE_BYTES = 200L * 1024L * 1024L

        val SUPPORTED_EXTENSIONS = setOf(
            "bundle", "unity3d", "bin", "dat", "asset", "bytes",
            "pak", "json", "txt", "zip", "xml", "cfg"
        )

        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            return when {
                bytes < 1024L -> "$bytes B"
                bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
                else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            }
        }
    }
}
