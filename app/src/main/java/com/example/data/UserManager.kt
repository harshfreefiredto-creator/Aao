package com.example.data

import com.example.model.UserProfile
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

class UserManager(
    private val db: FirebaseFirestore
) {
    private val auth = Firebase.auth

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("Please sign in with Google first.")

    fun isBootstrappedAdmin(user: FirebaseUser?): Boolean {
        return user != null &&
            user.isEmailVerified &&
            user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
    }

    suspend fun checkAdminAccess(user: FirebaseUser): Boolean {
        if (isBootstrappedAdmin(user)) return true
        return try {
            val doc = db.collection("admins").document(user.uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            false
        }
    }

    suspend fun ensureCurrentUserProfile(): Result<UserProfile> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(user.uid)
        return try {
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val profile = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(
                    id = user.uid,
                    userId = user.uid,
                    displayName = safeDisplayName(user),
                    email = user.email.orEmpty(),
                    role = "user",
                    active = true
                )
                Result.success(profile)
            } else {
                val code = "USR-${user.uid.take(6).uppercase()}"
                val displayName = safeDisplayName(user)
                val email = user.email?.take(160)?.takeIf { it.length >= 3 } ?: "user@example.com"
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to displayName,
                    "email" to email,
                    "accountCode" to code,
                    "role" to "user",
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(
                    id = user.uid,
                    userId = user.uid,
                    displayName = displayName,
                    email = email,
                    accountCode = code,
                    role = "user",
                    active = true
                )
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeOwnProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "users")
                throw error
            }

    suspend fun createManagedUser(
        accountCode: String,
        displayName: String,
        email: String,
        role: String
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = displayName.trim().take(80)
        val cleanEmail = email.trim().take(160)
        val cleanCode = accountCode.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(40)
        val safeRole = if (role.equals("admin", ignoreCase = true)) "admin" else "user"

        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Display name is required."))
        if (cleanEmail.length < 3 || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        val docId = (cleanCode.ifBlank { "usr_${System.currentTimeMillis()}" }).take(128)
        val docRef = db.collection("users").document(docId)

        return try {
            val payload = mapOf(
                "userId" to docId,
                "displayName" to cleanName,
                "email" to cleanEmail,
                "accountCode" to (cleanCode.ifBlank { docId.take(12).uppercase() }),
                "role" to safeRole,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAudit(
                admin = admin,
                action = "USER_CREATED",
                targetName = cleanCode.ifBlank { cleanEmail },
                details = "Created $safeRole account record for $cleanEmail"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleUserActive(profile: UserProfile, active: Boolean): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val targetId = profile.id.ifBlank { profile.userId }
        if (targetId.isBlank()) return Result.failure(IllegalArgumentException("Invalid user ID."))
        val docRef = db.collection("users").document(targetId)
        return try {
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(
                admin = admin,
                action = "USER_STATUS",
                targetName = profile.accountCode.ifBlank { profile.displayName },
                details = if (active) "Activated user account" else "Deactivated user account"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateUserDetails(
        profile: UserProfile,
        displayName: String,
        role: String
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val targetId = profile.id.ifBlank { profile.userId }
        val cleanName = displayName.trim().take(80)
        if (targetId.isBlank() || cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Name and user ID are required."))
        }
        val safeRole = if (role.equals("admin", ignoreCase = true)) "admin" else "user"
        val docRef = db.collection("users").document(targetId)
        return try {
            docRef.update(
                mapOf(
                    "displayName" to cleanName,
                    "role" to safeRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(
                admin = admin,
                action = "USER_UPDATED",
                targetName = profile.accountCode.ifBlank { cleanName },
                details = "Updated name/role to $safeRole"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun logAudit(
        admin: FirebaseUser,
        action: String,
        targetName: String,
        details: String
    ) {
        val histRef = db.collection("upload_history").document()
        try {
            histRef.set(
                mapOf(
                    "action" to action,
                    "category" to "user",
                    "targetName" to targetName.take(180).ifBlank { "user" },
                    "version" to 0L,
                    "sizeBytes" to 0L,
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

    private fun safeDisplayName(user: FirebaseUser): String {
        val raw = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "Operator"
        return raw.take(80)
    }

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "harshtiwaripalamu2010@gmail.com"
    }
}
