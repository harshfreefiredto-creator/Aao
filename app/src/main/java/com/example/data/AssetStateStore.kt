package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AssetCategory
import com.example.model.LocalFileInfo
import com.example.model.OverlayRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class AssetStateStore private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val folderManager = FolderManager(context.applicationContext)
    private val fileManager = FileManager(context.applicationContext, folderManager)

    private val _dateFile = MutableStateFlow(loadFile(AssetCategory.DATE))
    val dateFile: StateFlow<LocalFileInfo?> = _dateFile.asStateFlow()

    private val _yearFile = MutableStateFlow(loadFile(AssetCategory.YEAR))
    val yearFile: StateFlow<LocalFileInfo?> = _yearFile.asStateFlow()

    private val _safTreeUri = MutableStateFlow(prefs.getString(KEY_SAF_TREE_URI, null))
    val safTreeUri: StateFlow<String?> = _safTreeUri.asStateFlow()

    private val _runtimeState = MutableStateFlow(
        OverlayRuntimeState(
            dateEnabled = prefs.getBoolean(KEY_DATE_ENABLED, false),
            yearEnabled = prefs.getBoolean(KEY_YEAR_ENABLED, false),
            dateStatus = statusFor(AssetCategory.DATE, _dateFile.value, prefs.getBoolean(KEY_DATE_ENABLED, false)),
            yearStatus = statusFor(AssetCategory.YEAR, _yearFile.value, prefs.getBoolean(KEY_YEAR_ENABLED, false)),
            overlayRunning = false
        )
    )
    val runtimeState: StateFlow<OverlayRuntimeState> = _runtimeState.asStateFlow()

    fun fileFlow(category: AssetCategory): StateFlow<LocalFileInfo?> = when (category) {
        AssetCategory.DATE -> dateFile
        AssetCategory.YEAR -> yearFile
    }

    fun getFile(category: AssetCategory): LocalFileInfo? = when (category) {
        AssetCategory.DATE -> _dateFile.value
        AssetCategory.YEAR -> _yearFile.value
    }

    fun saveFile(category: AssetCategory, info: LocalFileInfo?) {
        val prefix = category.key
        prefs.edit().apply {
            if (info == null) {
                remove("${prefix}_file_name")
                remove("${prefix}_size_bytes")
                remove("${prefix}_sha256")
                remove("${prefix}_local_path")
                remove("${prefix}_imported_at")
                remove("${prefix}_applied")
                remove("${prefix}_version")
                remove("${prefix}_status_msg")
                putBoolean("${prefix}_enabled", false)
            } else {
                putString("${prefix}_file_name", info.fileName)
                putLong("${prefix}_size_bytes", info.sizeBytes)
                putString("${prefix}_sha256", info.sha256)
                putString("${prefix}_local_path", info.localPath)
                putLong("${prefix}_imported_at", info.importedAtMillis)
                putBoolean("${prefix}_applied", info.isApplied)
                putLong("${prefix}_version", info.version)
                putString("${prefix}_status_msg", info.statusMessage)
            }
        }.apply()

        when (category) {
            AssetCategory.DATE -> _dateFile.value = info
            AssetCategory.YEAR -> _yearFile.value = info
        }
        val enabled = if (info == null) false else prefs.getBoolean("${prefix}_enabled", info.isApplied)
        _runtimeState.update { state ->
            when (category) {
                AssetCategory.DATE -> state.copy(
                    dateEnabled = enabled,
                    dateStatus = statusFor(category, info, enabled)
                )
                AssetCategory.YEAR -> state.copy(
                    yearEnabled = enabled,
                    yearStatus = statusFor(category, info, enabled)
                )
            }
        }
    }

    fun setSwitchEnabled(category: AssetCategory, enabled: Boolean, message: String? = null, isError: Boolean = false) {
        prefs.edit().putBoolean("${category.key}_enabled", enabled).apply()
        val info = getFile(category)
        _runtimeState.update { state ->
            when (category) {
                AssetCategory.DATE -> state.copy(
                    dateEnabled = enabled,
                    dateStatus = message ?: statusFor(category, info, enabled),
                    lastMessage = message,
                    lastError = isError
                )
                AssetCategory.YEAR -> state.copy(
                    yearEnabled = enabled,
                    yearStatus = message ?: statusFor(category, info, enabled),
                    lastMessage = message,
                    lastError = isError
                )
            }
        }
    }

    fun setLoading(category: AssetCategory, loading: Boolean) {
        _runtimeState.update { state ->
            when (category) {
                AssetCategory.DATE -> state.copy(dateLoading = loading)
                AssetCategory.YEAR -> state.copy(yearLoading = loading)
            }
        }
    }

    fun setOverlayRunning(running: Boolean) {
        _runtimeState.update { it.copy(overlayRunning = running) }
    }

    fun setOverlayFeedback(message: String?, isError: Boolean = false) {
        _runtimeState.update { it.copy(lastMessage = message, lastError = isError) }
    }

    fun saveSafTreeUri(uriString: String?) {
        prefs.edit().apply {
            if (uriString.isNullOrBlank()) remove(KEY_SAF_TREE_URI)
            else putString(KEY_SAF_TREE_URI, uriString)
        }.apply()
        _safTreeUri.value = uriString
    }

    fun refreshDiskStatus() {
        val date = _dateFile.value?.let { it.copy(existsOnDisk = fileManager.verifyFileExists(AssetCategory.DATE, it)) }
        val year = _yearFile.value?.let { it.copy(existsOnDisk = fileManager.verifyFileExists(AssetCategory.YEAR, it)) }
        _dateFile.value = date
        _yearFile.value = year
        _runtimeState.update { state ->
            state.copy(
                dateStatus = statusFor(AssetCategory.DATE, date, state.dateEnabled),
                yearStatus = statusFor(AssetCategory.YEAR, year, state.yearEnabled)
            )
        }
    }

    private fun loadFile(category: AssetCategory): LocalFileInfo? {
        val prefix = category.key
        val name = prefs.getString("${prefix}_file_name", null) ?: return null
        val info = LocalFileInfo(
            category = category,
            fileName = name,
            sizeBytes = prefs.getLong("${prefix}_size_bytes", 0L),
            sha256 = prefs.getString("${prefix}_sha256", "").orEmpty(),
            localPath = prefs.getString("${prefix}_local_path", folderManager.relativePathFor(category, name)).orEmpty(),
            importedAtMillis = prefs.getLong("${prefix}_imported_at", 0L),
            existsOnDisk = false,
            isApplied = prefs.getBoolean("${prefix}_applied", false),
            version = prefs.getLong("${prefix}_version", 1L),
            statusMessage = prefs.getString("${prefix}_status_msg", "Ready").orEmpty()
        )
        return info.copy(existsOnDisk = fileManager.verifyFileExists(category, info))
    }

    private fun statusFor(category: AssetCategory, info: LocalFileInfo?, enabled: Boolean): String = when {
        info == null -> "No ${category.displayLabel} file imported"
        !info.existsOnDisk -> "Missing: ${info.fileName}"
        enabled && info.isApplied -> "ON • ${info.fileName}"
        else -> "Ready • ${info.fileName}"
    }

    companion object {
        private const val PREFS_NAME = "asset_injector_state"
        private const val KEY_DATE_ENABLED = "date_enabled"
        private const val KEY_YEAR_ENABLED = "year_enabled"
        private const val KEY_SAF_TREE_URI = "saf_tree_uri"

        @Volatile
        private var instance: AssetStateStore? = null

        fun getInstance(context: Context): AssetStateStore {
            return instance ?: synchronized(this) {
                instance ?: AssetStateStore(context.applicationContext).also { instance = it }
            }
        }
    }
}
