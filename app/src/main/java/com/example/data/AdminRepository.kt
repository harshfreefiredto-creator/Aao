package com.example.data

import com.example.model.AssetBundle
import com.example.model.AssetCategory
import com.example.model.LocalFileInfo
import com.example.model.UploadHistoryEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AdminRepository(
    private val db: FirebaseFirestore
) {
    private val auth = Firebase.auth

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("Please sign in with Google first.")

    fun observeCatalog(isAdmin: Boolean): Flow<List<AssetBundle>> {
        val query = if (isAdmin) {
            db.collection("asset_catalog")
        } else {
            // Aligned with firestore.rules: non-admins may only list active bundles
            db.collection("asset_catalog").whereEqualTo("status", "active")
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AssetBundle::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<AssetBundle> { it.status == "active" }
                        .thenByDescending { it.version }
                        .thenByDescending { it.updatedAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "asset_catalog")
                throw error
            }
    }

    fun observeUploadHistory(): Flow<List<UploadHistoryEntry>> =
        db.collection("upload_history")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    UploadHistoryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "upload_history")
                throw error
            }

    suspend fun publishBundleFromLocal(
        fileInfo: LocalFileInfo,
        notes: String
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("asset_catalog").document()
        val cleanNotes = notes.trim().take(300)
        return try {
            val payload = mutableMapOf<String, Any>(
                "category" to fileInfo.category.key,
                "fileName" to fileInfo.fileName.take(180),
                "version" to fileInfo.version.coerceAtLeast(1L),
                "sizeBytes" to fileInfo.sizeBytes.coerceAtLeast(0L),
                "sha256" to fileInfo.sha256.take(128),
                "status" to "active",
                "uploadedBy" to admin.uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNotes.isNotEmpty()) payload["notes"] = cleanNotes
            docRef.set(payload).await()
            writeHistory(
                admin = admin,
                action = "UPLOAD",
                category = fileInfo.category.key,
                targetName = fileInfo.fileName,
                version = fileInfo.version.coerceAtLeast(1L),
                sizeBytes = fileInfo.sizeBytes.coerceAtLeast(0L),
                details = cleanNotes.ifBlank { "Published ${fileInfo.category.displayLabel} bundle v${fileInfo.version}" }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun replaceBundleVersion(
        existing: AssetBundle,
        newFileInfo: LocalFileInfo,
        notes: String
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (existing.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid bundle ID."))
        }
        val nextVersion = (existing.version + 1L).coerceAtMost(100000L)
        val cleanNotes = notes.trim().take(300)
        val docRef = db.collection("asset_catalog").document(existing.id)
        return try {
            val updates = mutableMapOf<String, Any>(
                "fileName" to newFileInfo.fileName.take(180),
                "version" to nextVersion,
                "sizeBytes" to newFileInfo.sizeBytes.coerceAtLeast(0L),
                "sha256" to newFileInfo.sha256.take(128),
                "status" to "active",
                "uploadedBy" to admin.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNotes.isNotEmpty()) updates["notes"] = cleanNotes
            docRef.update(updates).await()
            writeHistory(
                admin = admin,
                action = "REPLACE",
                category = existing.category,
                targetName = newFileInfo.fileName,
                version = nextVersion,
                sizeBytes = newFileInfo.sizeBytes.coerceAtLeast(0L),
                details = cleanNotes.ifBlank { "Replaced v${existing.version} with v$nextVersion" }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleBundleStatus(bundle: AssetBundle): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (bundle.id.isBlank()) return Result.failure(IllegalArgumentException("Invalid bundle ID."))
        val newStatus = if (bundle.status == "active") "archived" else "active"
        val docRef = db.collection("asset_catalog").document(bundle.id)
        return try {
            docRef.update(
                mapOf(
                    "status" to newStatus,
                    "uploadedBy" to admin.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeHistory(
                admin = admin,
                action = "REPLACE",
                category = bundle.category,
                targetName = bundle.fileName,
                version = bundle.version,
                sizeBytes = bundle.sizeBytes,
                details = "Changed bundle status to $newStatus"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteBundle(bundle: AssetBundle): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (bundle.id.isBlank()) return Result.failure(IllegalArgumentException("Invalid bundle ID."))
        val docRef = db.collection("asset_catalog").document(bundle.id)
        return try {
            docRef.delete().await()
            writeHistory(
                admin = admin,
                action = "DELETE",
                category = bundle.category,
                targetName = bundle.fileName,
                version = bundle.version,
                sizeBytes = bundle.sizeBytes,
                details = "Deleted ${AssetCategory.fromKey(bundle.category).displayLabel} bundle v${bundle.version}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun writeHistory(
        admin: FirebaseUser,
        action: String,
        category: String,
        targetName: String,
        version: Long,
        sizeBytes: Long,
        details: String
    ) {
        val histRef = db.collection("upload_history").document()
        try {
            histRef.set(
                mapOf(
                    "action" to action,
                    "category" to category,
                    "targetName" to targetName.take(180),
                    "version" to version.coerceAtLeast(0L),
                    "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                    "actorUid" to admin.uid,
                    "actorEmail" to (admin.email?.take(160)?.takeIf { it.length >= 3 } ?: "admin@example.com"),
                    "details" to details.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, histRef.path)
        }
    }
}
