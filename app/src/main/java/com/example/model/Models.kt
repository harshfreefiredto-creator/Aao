package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AssetCategory(val key: String, val displayLabel: String, val folderName: String) {
    DATE("date", "Date", "date"),
    YEAR("year", "Year", "year");

    companion object {
        fun fromKey(raw: String?): AssetCategory =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DATE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val accountCode: String = "",
    val role: String = "user",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isAdminRole: Boolean
        get() = role.equals("admin", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class UserAssetFile(
    @DocumentId val id: String = "",
    val category: String = "date",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val localPath: String = "",
    val applied: Boolean = false,
    val version: Long = 1L,
    val source: String = "local",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssetBundle(
    @DocumentId val id: String = "",
    val category: String = "date",
    val fileName: String = "",
    val version: Long = 1L,
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val status: String = "active",
    val notes: String = "",
    val uploadedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UploadHistoryEntry(
    @DocumentId val id: String = "",
    val action: String = "UPLOAD",
    val category: String = "date",
    val targetName: String = "",
    val version: Long = 0L,
    val sizeBytes: Long = 0L,
    val actorUid: String = "",
    val actorEmail: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LocalFileInfo(
    val category: AssetCategory,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val localPath: String,
    val importedAtMillis: Long,
    val existsOnDisk: Boolean,
    val isApplied: Boolean,
    val version: Long = 1L,
    val statusMessage: String = ""
)

data class FolderEntry(
    val label: String,
    val relativePath: String,
    val absolutePath: String,
    val exists: Boolean,
    val writable: Boolean,
    val fileCount: Int,
    val totalBytes: Long
)

data class FolderSnapshot(
    val rootPath: String,
    val entries: List<FolderEntry>,
    val allReady: Boolean,
    val statusMessage: String,
    val lastCheckedMillis: Long = System.currentTimeMillis(),
    val safTreeUri: String? = null
)

data class OverlayRuntimeState(
    val dateEnabled: Boolean = false,
    val yearEnabled: Boolean = false,
    val dateLoading: Boolean = false,
    val yearLoading: Boolean = false,
    val dateStatus: String = "No Date file imported",
    val yearStatus: String = "No Year file imported",
    val overlayRunning: Boolean = false,
    val lastMessage: String? = null,
    val lastError: Boolean = false
)
