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

class YearManager(
    context: Context,
    private val db: FirebaseFirestore = FirebaseManager.firestore(context),
    private val folderManager: FolderManager = FolderManager(context),
    private val fileManager: FileManager = FileManager(context, folderManager),
    private val stateStore: AssetStateStore = AssetStateStore.getInstance(context)
) {
    val fileState: StateFlow<LocalFileInfo?> = stateStore.yearFile

    suspend fun importYearFile(uri: Uri): Result<LocalFileInfo> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.YEAR, true)
        try {
            val imported = fileManager.importFromUri(uri, AssetCategory.YEAR).getOrThrow()
            stateStore.saveFile(AssetCategory.YEAR, imported)
            stateStore.setSwitchEnabled(AssetCategory.YEAR, false, "Imported ${imported.fileName}")
            syncToFirestore(imported)
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Failed to import Year file."
            stateStore.setOverlayFeedback(msg, isError = true)
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.YEAR, false)
        }
    }

    suspend fun setYearEnabled(enabled: Boolean): Result<LocalFileInfo?> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.YEAR, true)
        try {
            val current = stateStore.getFile(AssetCategory.YEAR)
            if (enabled) {
                val applied = fileManager.applyFile(AssetCategory.YEAR, current).getOrThrow()
                stateStore.saveFile(AssetCategory.YEAR, applied)
                stateStore.setSwitchEnabled(
                    AssetCategory.YEAR,
                    true,
                    "YEAR ON • Staged in app storage (${applied.fileName})",
                    isError = false
                )
                syncToFirestore(applied)
                Result.success(applied)
            } else {
                val deactivated = fileManager.deactivateFile(AssetCategory.YEAR, current).getOrThrow()
                if (deactivated != null) {
                    stateStore.saveFile(AssetCategory.YEAR, deactivated)
                    syncToFirestore(deactivated)
                }
                stateStore.setSwitchEnabled(
                    AssetCategory.YEAR,
                    false,
                    "YEAR OFF • File preserved safely",
                    isError = false
                )
                Result.success(deactivated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Failed to update Year state."
            stateStore.setSwitchEnabled(AssetCategory.YEAR, false, msg, isError = true)
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.YEAR, false)
        }
    }

    suspend fun clearYearFile(): Result<Unit> = withContext(Dispatchers.IO) {
        stateStore.setLoading(AssetCategory.YEAR, true)
        try {
            val current = stateStore.getFile(AssetCategory.YEAR)
            fileManager.deleteLocalFile(AssetCategory.YEAR, current).getOrThrow()
            stateStore.saveFile(AssetCategory.YEAR, null)
            stateStore.setSwitchEnabled(AssetCategory.YEAR, false, "Year file removed.")
            deleteFromFirestore()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            stateStore.setLoading(AssetCategory.YEAR, false)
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
                        "category" to AssetCategory.YEAR.key,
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
        const val DOC_ID = "year_primary"
    }
}
