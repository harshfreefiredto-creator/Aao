package com.example.data

import android.content.Context
import com.example.model.AssetCategory
import com.example.model.FolderEntry
import com.example.model.FolderSnapshot
import java.io.File

class FolderManager(context: Context) {
    private val appContext = context.applicationContext

    private val baseStorageDir: File
        get() = appContext.getExternalFilesDir(null) ?: appContext.filesDir

    val rootDir: File
        get() = File(baseStorageDir, ROOT_NAME)

    val gameAssetBundlesDir: File
        get() = File(rootDir, "gameassetbundles")

    val avatarDir: File
        get() = File(gameAssetBundlesDir, "avatar")

    val dateDir: File
        get() = File(avatarDir, "date")

    val yearDir: File
        get() = File(avatarDir, "year")

    fun directoryFor(category: AssetCategory): File = when (category) {
        AssetCategory.DATE -> dateDir
        AssetCategory.YEAR -> yearDir
    }

    fun relativePathFor(category: AssetCategory, fileName: String? = null): String {
        val base = "$ROOT_NAME/gameassetbundles/avatar/${category.folderName}"
        return if (fileName.isNullOrBlank()) "$base/" else "$base/$fileName"
    }

    fun ensureAllFolders(): Result<FolderSnapshot> = runCatching {
        val orderedDirs = listOf(
            "AssetInjector" to rootDir,
            "gameassetbundles" to gameAssetBundlesDir,
            "avatar" to avatarDir,
            "date" to dateDir,
            "year" to yearDir
        )
        var createdCount = 0
        for ((label, dir) in orderedDirs) {
            if (!dir.exists()) {
                if (!dir.mkdirs() && !dir.exists()) {
                    throw IllegalStateException("Failed to create folder: $label (${dir.absolutePath})")
                }
                createdCount++
            }
            if (!dir.isDirectory) {
                throw IllegalStateException("Path exists but is not a directory: ${dir.absolutePath}")
            }
        }
        val statusMsg = if (createdCount > 0) {
            "Created $createdCount missing folder(s). All directories ready."
        } else {
            "All required app-owned folders already exist and are ready."
        }
        inspectFolders(statusMsg)
    }

    fun inspectFolders(
        statusOverride: String? = null,
        safTreeUri: String? = null
    ): FolderSnapshot {
        val specs = listOf(
            Triple("AssetInjector", "$ROOT_NAME/", rootDir),
            Triple("gameassetbundles", "$ROOT_NAME/gameassetbundles/", gameAssetBundlesDir),
            Triple("avatar", "$ROOT_NAME/gameassetbundles/avatar/", avatarDir),
            Triple("date", "$ROOT_NAME/gameassetbundles/avatar/date/", dateDir),
            Triple("year", "$ROOT_NAME/gameassetbundles/avatar/year/", yearDir)
        )
        val entries = specs.map { (label, rel, dir) ->
            val exists = dir.exists() && dir.isDirectory
            val directFiles = if (exists) dir.listFiles()?.filter { it.isFile }.orEmpty() else emptyList()
            FolderEntry(
                label = label,
                relativePath = rel,
                absolutePath = dir.absolutePath,
                exists = exists,
                writable = exists && dir.canWrite(),
                fileCount = directFiles.size,
                totalBytes = directFiles.sumOf { it.length() }
            )
        }
        val allReady = entries.all { it.exists && it.writable }
        val message = statusOverride ?: if (allReady) {
            "All 5 app-owned folders verified and writable."
        } else {
            val missing = entries.count { !it.exists }
            "$missing folder(s) missing. Tap Auto-Create Folders to initialize."
        }
        return FolderSnapshot(
            rootPath = rootDir.absolutePath,
            entries = entries,
            allReady = allReady,
            statusMessage = message,
            lastCheckedMillis = System.currentTimeMillis(),
            safTreeUri = safTreeUri
        )
    }

    companion object {
        const val ROOT_NAME = "AssetInjector"
    }
}
