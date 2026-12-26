package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.AssetCategory
import com.example.model.LocalFileInfo
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class DateManager(
    context: Context,
    private val db: FirebaseFirestore = FirebaseManager.firestore(context),
    private val folderManager: FolderManager = FolderManager(context),
    private val fileManager: FileManager = FileManager(context, folderManager),
    private val stateStore: AssetStateStore = AssetStateStore.getInstance(context)
) {
    val fileState: StateFlow<LocalFileInfo?> = stateStore.dateFile

    suspend fun importDateFile(uri: Uri): Result<LocalFileInfo> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.DATE, true)
        try {
            val imported = fileManager.importFromUri(uri, AssetCategory.DATE).getOrThrow()
            stateStore.saveFile(AssetCategory.DATE, imported)
            stateStore.setSwitchEnabled(AssetCategory.DATE, false, "Imported ${imported.fileName}")
            syncToFirestore(imported)
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Failed to import Date file."
            stateStore.setOverlayFeedback(msg, isError = true)
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.DATE, false)
        }
    }

    suspend fun setDateEnabled(enabled: Boolean): Result<LocalFileInfo?> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.DATE, true)
        try {
            val current = stateStore.getFile(AssetCategory.DATE)
            if (enabled) {
                val applied = fileManager.applyFile(AssetCategory.DATE, current).getOrThrow()
                stateStore.saveFile(AssetCategory.DATE, applied)
                stateStore.setSwitchEnabled(
                    AssetCategory.DATE,
                    true,
                    "DATE ON • Staged in app storage (${applied.fileName})",
                    isError = false
                )
                syncToFirestore(applied)
                Result.success(applied)
            } else {
                val deactivated = fileManager.deactivateFile(AssetCategory.DATE, current).getOrThrow()
                if (deactivated != null) {
                    stateStore.saveFile(AssetCategory.DATE, deactivated)
                    syncToFirestore(deactivated)
                }
                stateStore.setSwitchEnabled(
                    AssetCategory.DATE,
                    false,
                    "DATE OFF • File preserved safely",
                    isError = false
                )
                Result.success(deactivated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Failed to update Date state."
            stateStore.setSwitchEnabled(AssetCategory.DATE, false, msg, isError = true)
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.DATE, false)
        }
    }

    suspend fun clearDateFile(): Result<Unit> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.DATE, true)
        try {
            val current = stateStore.getFile(AssetCategory.DATE)
            fileManager.deleteLocalFile(AssetCategory.DATE, current).getOrThrow()
            stateStore.saveFile(AssetCategory.DATE, null)
            stateStore.setSwitchEnabled(AssetCategory.DATE, false, "Date file removed.")
            deleteFromFirestore()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.DATE, false)
        }
    }

    private suspend fun syncToFirestore(info: LocalFileInfo) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val docRef = db.collection("users").document(uid)
            .collection("files").document(DOC_ID)
        try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "fileName" to info.fileName.take(180),
                        "sizeBytes" to info.sizeBytes.coerceAtLeast(0L),
                        "sha256" to info.sha256.take(128),
                        "localPath" to info.localPath.take(400),
                        "applied" to info.isApplied,
                        "version" to info.version.coerceAtLeast(1L),
                        "source" to "local",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "category" to AssetCategory.DATE.key,
                        "fileName" to info.fileName.take(180),
                        "sizeBytes" to info.sizeBytes.coerceAtLeast(0L),
                        "sha256" to info.sha256.take(128),
                        "localPath" to info.localPath.take(400),
                        "applied" to info.isApplied,
                        "version" to info.version.coerceAtLeast(1L),
                        "source" to "local",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
    }

    private suspend fun deleteFromFirestore() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val docRef = db.collection("users").document(uid)
            .collection("files").document(DOC_ID)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
    }

    companion object {
        const val DOC_ID = "date_primary"
    }
}
