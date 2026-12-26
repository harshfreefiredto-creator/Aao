package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminRepository
import com.example.data.AssetStateStore
import com.example.data.DateManager
import com.example.data.FirebaseManager
import com.example.data.FolderManager
import com.example.data.UserManager
import com.example.data.YearManager
import com.example.data.friendlyFirebaseError
import com.example.model.AssetBundle
import com.example.model.AssetCategory
import com.example.model.FolderSnapshot
import com.example.model.LocalFileInfo
import com.example.model.OverlayRuntimeState
import com.example.model.UiState
import com.example.model.UploadHistoryEntry
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FeedbackBanner(
    val message: String,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val currentUserId: String
) : ViewModel() {

    private val folderManager = FolderManager(appContext)
    private val stateStore = AssetStateStore.getInstance(appContext)
    private val dateManager = DateManager(appContext, db = db, folderManager = folderManager, stateStore = stateStore)
    private val yearManager = YearManager(appContext, db = db, folderManager = folderManager, stateStore = stateStore)
    private val userManager = UserManager(db)
    private val adminRepository = AdminRepository(db)

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isOnline = MutableStateFlow(FirebaseManager.isNetworkAvailable(appContext))
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _folderState = MutableStateFlow(
        folderManager.inspectFolders(safTreeUri = stateStore.safTreeUri.value)
    )
    val folderState: StateFlow<FolderSnapshot> = _folderState.asStateFlow()

    private val _feedback = MutableSharedFlow<FeedbackBanner>(extraBufferCapacity = 4)
    val feedback: SharedFlow<FeedbackBanner> = _feedback.asSharedFlow()

    val dateFile: StateFlow<LocalFileInfo?> = dateManager.fileState
    val yearFile: StateFlow<LocalFileInfo?> = yearManager.fileState
    val overlayState: StateFlow<OverlayRuntimeState> = stateStore.runtimeState

    val userProfile: StateFlow<UiState<UserProfile?>> = userManager.observeOwnProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = unwrapFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyFirebaseError(fsError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val catalogBundles: StateFlow<UiState<List<AssetBundle>>> = _isAdmin
        .flatMapLatest { admin ->
            adminRepository.observeCatalog(isAdmin = admin)
                .map<List<AssetBundle>, UiState<List<AssetBundle>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error(friendlyFirebaseError(fsError ?: error)))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val adminUsers: StateFlow<UiState<List<UserProfile>>> = _isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf<UiState<List<UserProfile>>>(UiState.Success(emptyList()))
            else userManager.observeAllUsers()
                .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error(friendlyFirebaseError(fsError ?: error)))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val uploadHistory: StateFlow<UiState<List<UploadHistoryEntry>>> = _isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf<UiState<List<UploadHistoryEntry>>>(UiState.Success(emptyList()))
            else adminRepository.observeUploadHistory()
                .map<List<UploadHistoryEntry>, UiState<List<UploadHistoryEntry>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error(friendlyFirebaseError(fsError ?: error)))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    init {
        initializeSession()
    }

    private fun initializeSession() {
        viewModelScope.launch {
            _isOnline.value = FirebaseManager.isNetworkAvailable(appContext)
            stateStore.refreshDiskStatus()
            folderManager.ensureAllFolders()
                .onSuccess { _folderState.value = it.copy(safTreeUri = stateStore.safTreeUri.value) }
                .onFailure { err -> emitFeedback(err.localizedMessage ?: "Folder initialization failed.", true) }

            val user: FirebaseUser? = FirebaseManager.auth().currentUser
            if (user != null) {
                val adminAccess = userManager.checkAdminAccess(user)
                _isAdmin.value = adminAccess
                userManager.ensureCurrentUserProfile()
                    .onFailure { err ->
                        Log.w(TAG, "Profile sync warning: ${err.message}")
                    }
            }
        }
    }

    fun refreshConnectivityAndFolders() {
        _isOnline.value = FirebaseManager.isNetworkAvailable(appContext)
        stateStore.refreshDiskStatus()
        _folderState.value = folderManager.inspectFolders(safTreeUri = stateStore.safTreeUri.value)
    }

    fun createMissingFolders() {
        viewModelScope.launch {
            folderManager.ensureAllFolders()
                .onSuccess { snapshot ->
                    _folderState.value = snapshot.copy(safTreeUri = stateStore.safTreeUri.value)
                    emitFeedback(snapshot.statusMessage, false)
                }
                .onFailure { err ->
                    emitFeedback(err.localizedMessage ?: "Could not create app folders.", true)
                }
        }
    }

    fun saveSafTreeFolder(uri: Uri) {
        stateStore.saveSafTreeUri(uri.toString())
        _folderState.value = folderManager.inspectFolders(
            statusOverride = "Authorized SAF export folder linked.",
            safTreeUri = uri.toString()
        )
        emitFeedback("Linked user-selected SAF directory.", false)
    }

    fun importFile(category: AssetCategory, uri: Uri) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = when (category) {
                AssetCategory.DATE -> dateManager.importDateFile(uri)
                AssetCategory.YEAR -> yearManager.importYearFile(uri)
            }
            _busyAction.value = false
            result.onSuccess { info ->
                _folderState.value = folderManager.inspectFolders(safTreeUri = stateStore.safTreeUri.value)
                emitFeedback("${category.displayLabel} file imported: ${info.fileName}", false)
            }.onFailure { err ->
                emitFeedback(err.localizedMessage ?: "Import failed.", true)
            }
        }
    }

    fun toggleCategory(category: AssetCategory, enabled: Boolean) {
        viewModelScope.launch {
            val result = when (category) {
                AssetCategory.DATE -> dateManager.setDateEnabled(enabled)
                AssetCategory.YEAR -> yearManager.setYearEnabled(enabled)
            }
            result.onSuccess {
                _folderState.value = folderManager.inspectFolders(safTreeUri = stateStore.safTreeUri.value)
                val label = if (enabled) "ON" else "OFF"
                emitFeedback("${category.displayLabel} turned $label safely in app storage.", false)
            }.onFailure { err ->
                emitFeedback(err.localizedMessage ?: "Toggle operation failed.", true)
            }
        }
    }

    fun clearFile(category: AssetCategory) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = when (category) {
                AssetCategory.DATE -> dateManager.clearDateFile()
                AssetCategory.YEAR -> yearManager.clearYearFile()
            }
            _busyAction.value = false
            result.onSuccess {
                _folderState.value = folderManager.inspectFolders(safTreeUri = stateStore.safTreeUri.value)
                emitFeedback("${category.displayLabel} file cleared.", false)
            }.onFailure { err ->
                emitFeedback(err.localizedMessage ?: "Failed to remove file.", true)
            }
        }
    }

    fun publishLocalBundle(category: AssetCategory, notes: String) {
        val localInfo = when (category) {
            AssetCategory.DATE -> dateFile.value
            AssetCategory.YEAR -> yearFile.value
        }
        if (localInfo == null) {
            emitFeedback("Import a ${category.displayLabel} file first before publishing to catalog.", true)
            return
        }
        if (!FirebaseManager.isNetworkAvailable(appContext)) {
            emitFeedback("No internet connection. Cannot publish bundle.", true)
            return
        }
        viewModelScope.launch {
            _busyAction.value = true
            val result = adminRepository.publishBundleFromLocal(localInfo, notes)
            _busyAction.value = false
            result.onSuccess {
                emitFeedback("Published ${localInfo.fileName} to catalog.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun replaceCatalogBundle(existing: AssetBundle, notes: String) {
        val category = AssetCategory.fromKey(existing.category)
        val localInfo = when (category) {
            AssetCategory.DATE -> dateFile.value
            AssetCategory.YEAR -> yearFile.value
        }
        if (localInfo == null) {
            emitFeedback("Import a new ${category.displayLabel} file locally first to replace v${existing.version}.", true)
            return
        }
        viewModelScope.launch {
            _busyAction.value = true
            val result = adminRepository.replaceBundleVersion(existing, localInfo, notes)
            _busyAction.value = false
            result.onSuccess {
                emitFeedback("Replaced ${existing.fileName} with v${existing.version + 1}.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun toggleCatalogBundleStatus(bundle: AssetBundle) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = adminRepository.toggleBundleStatus(bundle)
            _busyAction.value = false
            result.onSuccess {
                val next = if (bundle.status == "active") "archived" else "active"
                emitFeedback("Marked ${bundle.fileName} as $next.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun deleteCatalogBundle(bundle: AssetBundle) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = adminRepository.deleteBundle(bundle)
            _busyAction.value = false
            result.onSuccess {
                emitFeedback("Deleted ${bundle.fileName} from catalog.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun createManagedUser(accountCode: String, displayName: String, email: String, role: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = userManager.createManagedUser(accountCode, displayName, email, role)
            _busyAction.value = false
            result.onSuccess {
                emitFeedback("Created user record for $displayName.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun toggleUserActive(profile: UserProfile, active: Boolean) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = userManager.toggleUserActive(profile, active)
            _busyAction.value = false
            result.onSuccess {
                val label = if (active) "activated" else "deactivated"
                emitFeedback("${profile.displayName} $label.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun updateUserDetails(profile: UserProfile, displayName: String, role: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val result = userManager.updateUserDetails(profile, displayName, role)
            _busyAction.value = false
            result.onSuccess {
                emitFeedback("Updated account for $displayName.", false)
            }.onFailure { err ->
                emitFeedback(friendlyFirebaseError(err), true)
            }
        }
    }

    fun emitFeedback(message: String, isError: Boolean) {
        _feedback.tryEmit(FeedbackBanner(message, isError))
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
