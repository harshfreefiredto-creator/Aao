package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.FirebaseManager
import com.example.model.AssetCategory
import com.example.model.UiState
import com.example.service.FloatingService
import com.example.ui.components.OverlayPermissionRationaleDialog
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AssetFileScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FolderManagerScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.collectLatest

private enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("dashboard", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    DATE("date_manager", "Date", Icons.Rounded.DateRange, Icons.Outlined.DateRange),
    YEAR("year_manager", "Year", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    FOLDERS("folders", "Folders", Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen),
    ADMIN("admin", "Admin", Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
}

@Composable
fun AppNavigation() {
    val auth = remember { FirebaseManager.auth() }
    val currentUser by remember(auth) { FirebaseManager.authStateFlow(auth) }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        LoginScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                MainViewModel(
                    appContext = app,
                    db = FirebaseManager.firestore(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val busyAction by vm.busyAction.collectAsStateWithLifecycle()
    val profileState by vm.userProfile.collectAsStateWithLifecycle()
    val overlayState by vm.overlayState.collectAsStateWithLifecycle()
    val dateFile by vm.dateFile.collectAsStateWithLifecycle()
    val yearFile by vm.yearFile.collectAsStateWithLifecycle()
    val folderState by vm.folderState.collectAsStateWithLifecycle()
    val catalogState by vm.catalogBundles.collectAsStateWithLifecycle()
    val adminUsersState by vm.adminUsers.collectAsStateWithLifecycle()
    val historyState by vm.uploadHistory.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showOverlayRationale by remember { mutableStateOf(false) }
    var lastSnackIsError by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val tabs = remember(isAdmin) {
        if (isAdmin) AppTab.entries else AppTab.entries.filter { it != AppTab.ADMIN }
    }

    LaunchedEffect(isAdmin, currentTab) {
        if (!isAdmin && currentTab == AppTab.ADMIN) {
            currentTab = AppTab.HOME
        }
    }

    LaunchedEffect(vm) {
        vm.feedback.collectLatest { banner ->
            lastSnackIsError = banner.isError
            snackbarHostState.showSnackbar(banner.message)
        }
    }

    BackHandler(enabled = currentTab != AppTab.HOME) {
        currentTab = AppTab.HOME
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        if (Settings.canDrawOverlays(context)) {
            FloatingService.start(context)
        }
    }

    val launchOverlayFlow: () -> Unit = {
        if (!Settings.canDrawOverlays(context)) {
            showOverlayRationale = true
        } else {
            val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            if (needsNotifPerm) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                FloatingService.start(context)
            }
        }
    }

    val profile = (profileState as? UiState.Success)?.data

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (lastSnackIsError) CrimsonContainer else EmeraldContainer,
                        contentColor = if (lastSnackIsError) CrimsonError else EmeraldSuccess
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = DeepSlate,
                        contentColor = TextPrimary,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CobaltBright,
                                    selectedTextColor = CobaltBright,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                    indicatorColor = CobaltContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = DeepSlate,
                        contentColor = TextPrimary
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CobaltBright,
                                    selectedTextColor = CobaltBright,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                    indicatorColor = CobaltContainer
                                )
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = currentTab,
                    label = "app_tab_crossfade",
                    modifier = Modifier.weight(1f)
                ) { tab ->
                    when (tab) {
                        AppTab.HOME -> DashboardScreen(
                            userEmail = userEmail,
                            profile = profile,
                            isAdmin = isAdmin,
                            isOnline = isOnline,
                            overlayState = overlayState,
                            dateFile = dateFile,
                            yearFile = yearFile,
                            folderState = folderState,
                            onToggleCategory = { cat, enable -> vm.toggleCategory(cat, enable) },
                            onLaunchOverlay = launchOverlayFlow,
                            onStopOverlay = { FloatingService.stop(context) },
                            onOpenDateManager = { currentTab = AppTab.DATE },
                            onOpenYearManager = { currentTab = AppTab.YEAR },
                            onOpenFolders = { currentTab = AppTab.FOLDERS },
                            onOpenAdmin = { if (isAdmin) currentTab = AppTab.ADMIN },
                            onSignOut = {
                                FloatingService.stop(context)
                                FirebaseManager.signOut(credentialManager, scope)
                            }
                        )
                        AppTab.DATE -> AssetFileScreen(
                            category = AssetCategory.DATE,
                            localFile = dateFile,
                            enabled = overlayState.dateEnabled,
                            loading = overlayState.dateLoading || busyAction,
                            catalogState = catalogState,
                            onImportUri = { uri -> vm.importFile(AssetCategory.DATE, uri) },
                            onToggleApply = { enable -> vm.toggleCategory(AssetCategory.DATE, enable) },
                            onClearFile = { vm.clearFile(AssetCategory.DATE) }
                        )
                        AppTab.YEAR -> AssetFileScreen(
                            category = AssetCategory.YEAR,
                            localFile = yearFile,
                            enabled = overlayState.yearEnabled,
                            loading = overlayState.yearLoading || busyAction,
                            catalogState = catalogState,
                            onImportUri = { uri -> vm.importFile(AssetCategory.YEAR, uri) },
                            onToggleApply = { enable -> vm.toggleCategory(AssetCategory.YEAR, enable) },
                            onClearFile = { vm.clearFile(AssetCategory.YEAR) }
                        )
                        AppTab.FOLDERS -> FolderManagerScreen(
                            folderState = folderState,
                            onCreateMissingFolders = { vm.createMissingFolders() },
                            onRefresh = { vm.refreshConnectivityAndFolders() },
                            onSafFolderLinked = { uri -> vm.saveSafTreeFolder(uri) },
                            onCopyFeedback = { msg -> vm.emitFeedback(msg, false) }
                        )
                        AppTab.ADMIN -> AdminScreen(
                            isAdmin = isAdmin,
                            busy = busyAction,
                            dateFile = dateFile,
                            yearFile = yearFile,
                            catalogState = catalogState,
                            usersState = adminUsersState,
                            historyState = historyState,
                            onPublishBundle = { cat, notes -> vm.publishLocalBundle(cat, notes) },
                            onReplaceBundle = { bundle, notes -> vm.replaceCatalogBundle(bundle, notes) },
                            onToggleBundleStatus = { bundle -> vm.toggleCatalogBundleStatus(bundle) },
                            onDeleteBundle = { bundle -> vm.deleteCatalogBundle(bundle) },
                            onCreateUser = { code, name, email, role -> vm.createManagedUser(code, name, email, role) },
                            onToggleUserActive = { user, active -> vm.toggleUserActive(user, active) }
                        )
                    }
                }
            }
        }
    }

    if (showOverlayRationale) {
        OverlayPermissionRationaleDialog(
            onGrantClick = {
                showOverlayRationale = false
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                runCatching { context.startActivity(intent) }
            },
            onDismiss = { showOverlayRationale = false }
        )
    }
}
