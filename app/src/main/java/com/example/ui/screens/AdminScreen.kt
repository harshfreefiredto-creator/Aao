package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FileManager
import com.example.model.AssetBundle
import com.example.model.AssetCategory
import com.example.model.LocalFileInfo
import com.example.model.UiState
import com.example.model.UploadHistoryEntry
import com.example.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StatusTone
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.StrokeSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminScreen(
    isAdmin: Boolean,
    busy: Boolean,
    dateFile: LocalFileInfo?,
    yearFile: LocalFileInfo?,
    catalogState: UiState<List<AssetBundle>>,
    usersState: UiState<List<UserProfile>>,
    historyState: UiState<List<UploadHistoryEntry>>,
    onPublishBundle: (AssetCategory, String) -> Unit,
    onReplaceBundle: (AssetBundle, String) -> Unit,
    onToggleBundleStatus: (AssetBundle) -> Unit,
    onDeleteBundle: (AssetBundle) -> Unit,
    onCreateUser: (String, String, String, String) -> Unit,
    onToggleUserActive: (UserProfile, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isAdmin) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyStateCard(
                icon = Icons.Rounded.Lock,
                title = "Admin Authorization Required",
                message = "Admin access is verified server-side by Cloud Firestore rules and cannot be unlocked client-side."
            )
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateUserDialog by remember { mutableStateOf(false) }
    var publishNotes by remember { mutableStateOf("") }
    var selectedPublishCategory by remember { mutableStateOf(AssetCategory.DATE) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            SectionHeader(
                title = "Admin Control Panel",
                subtitle = "Server-verified RBAC • Version control & audit log",
                trailing = {
                    StatusPill(label = "VERIFIED", tone = StatusTone.SUCCESS)
                }
            )
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CardSlate,
            contentColor = CobaltBright,
            indicator = { positions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                    color = CobaltPrimary
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("admin_tab_bundles"),
                text = { Text("Bundles", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("admin_tab_users"),
                text = { Text("Users", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier.testTag("admin_tab_history"),
                text = { Text("History", fontWeight = FontWeight.SemiBold) }
            )
        }

        when (selectedTab) {
            0 -> BundlesTab(
                busy = busy,
                selectedCategory = selectedPublishCategory,
                onSelectCategory = { selectedPublishCategory = it },
                notes = publishNotes,
                onNotesChange = { publishNotes = it },
                dateFile = dateFile,
                yearFile = yearFile,
                catalogState = catalogState,
                onPublishBundle = {
                    onPublishBundle(selectedPublishCategory, publishNotes)
                    publishNotes = ""
                },
                onReplaceBundle = { bundle ->
                    onReplaceBundle(bundle, publishNotes.ifBlank { "Updated bundle revision" })
                    publishNotes = ""
                },
                onToggleBundleStatus = onToggleBundleStatus,
                onDeleteBundle = onDeleteBundle
            )
            1 -> UsersTab(
                busy = busy,
                usersState = usersState,
                onOpenCreateUser = { showCreateUserDialog = true },
                onToggleUserActive = onToggleUserActive
            )
            2 -> HistoryTab(historyState = historyState)
        }
    }

    if (showCreateUserDialog) {
        CreateUserDialog(
            onDismiss = { showCreateUserDialog = false },
            onCreate = { code, name, email, role ->
                showCreateUserDialog = false
                onCreateUser(code, name, email, role)
            }
        )
    }
}

@Composable
private fun BundlesTab(
    busy: Boolean,
    selectedCategory: AssetCategory,
    onSelectCategory: (AssetCategory) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    dateFile: LocalFileInfo?,
    yearFile: LocalFileInfo?,
    catalogState: UiState<List<AssetBundle>>,
    onPublishBundle: () -> Unit,
    onReplaceBundle: (AssetBundle) -> Unit,
    onToggleBundleStatus: (AssetBundle) -> Unit,
    onDeleteBundle: (AssetBundle) -> Unit
) {
    val activeLocal = if (selectedCategory == AssetCategory.DATE) dateFile else yearFile

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Text("Publish Local Bundle to Catalog", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Publishes validated filename, size, version, and SHA-256 checksum to Cloud Firestore for all users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.displayLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CobaltContainer,
                                selectedLabelColor = CobaltBright
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (activeLocal != null) {
                        "Staged: ${activeLocal.fileName} (${FileManager.formatSize(activeLocal.sizeBytes)})"
                    } else {
                        "No local ${selectedCategory.displayLabel} file imported yet."
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activeLocal != null) EmeraldSuccess else TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { onNotesChange(it.take(300)) },
                    label = { Text("Release Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_bundle_notes_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onPublishBundle,
                    enabled = !busy && activeLocal != null,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_publish_bundle_button")
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Publish ${selectedCategory.displayLabel} Version", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        when (catalogState) {
            is UiState.Loading -> item { LoadingRow("Loading catalog versions...") }
            is UiState.Error -> item { NoticeBanner(catalogState.message, StatusTone.ERROR) }
            is UiState.Success -> {
                if (catalogState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.CloudUpload,
                            title = "Catalog is empty",
                            message = "Import a Date or Year file locally, then publish it here to start version tracking."
                        )
                    }
                } else {
                    items(catalogState.data, key = { it.id }) { bundle ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bundle.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${bundle.category.uppercase(Locale.US)} • v${bundle.version} • ${FileManager.formatSize(bundle.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                StatusPill(
                                    label = bundle.status.uppercase(Locale.US),
                                    tone = if (bundle.status == "active") StatusTone.SUCCESS else StatusTone.WARNING
                                )
                            }
                            if (bundle.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(bundle.notes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onReplaceBundle(bundle) },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("v${bundle.version + 1}")
                                }
                                IconButton(onClick = { onToggleBundleStatus(bundle) }, enabled = !busy) {
                                    Icon(
                                        imageVector = if (bundle.status == "active") Icons.Rounded.Archive else Icons.Rounded.Unarchive,
                                        contentDescription = "Toggle archive status",
                                        tint = CobaltBright
                                    )
                                }
                                IconButton(onClick = { onDeleteBundle(bundle) }, enabled = !busy) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete bundle",
                                        tint = CrimsonError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsersTab(
    busy: Boolean,
    usersState: UiState<List<UserProfile>>,
    onOpenCreateUser: () -> Unit,
    onToggleUserActive: (UserProfile, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenCreateUser,
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_create_user_button")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create User Record", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            NoticeBanner(
                text = "Password management uses Google Sign-In in this environment. To reset passwords or add Email/Password Auth accounts, use Firebase Console > Authentication.",
                tone = StatusTone.INFO
            )
        }

        when (usersState) {
            is UiState.Loading -> item { LoadingRow("Loading accounts...") }
            is UiState.Error -> item { NoticeBanner(usersState.message, StatusTone.ERROR) }
            is UiState.Success -> {
                if (usersState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.PersonAdd,
                            title = "No users found",
                            message = "Authenticated users and admin-created records will appear here."
                        )
                    }
                } else {
                    items(usersState.data, key = { it.id.ifBlank { it.userId } }) { user ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        StatusPill(
                                            label = user.role.uppercase(Locale.US),
                                            tone = if (user.isAdminRole) StatusTone.INFO else StatusTone.NEUTRAL
                                        )
                                    }
                                    Text(
                                        text = user.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.accountCode.isNotBlank()) {
                                        Text(
                                            text = "ID: ${user.accountCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CobaltBright
                                        )
                                    }
                                }
                                Switch(
                                    checked = user.active,
                                    onCheckedChange = { onToggleUserActive(user, it) },
                                    enabled = !busy,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = EmeraldSuccess,
                                        uncheckedTrackColor = ElevatedSlate,
                                        uncheckedBorderColor = StrokeSlate
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(historyState: UiState<List<UploadHistoryEntry>>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (historyState) {
            is UiState.Loading -> item { LoadingRow("Loading audit history...") }
            is UiState.Error -> item { NoticeBanner(historyState.message, StatusTone.ERROR) }
            is UiState.Success -> {
                if (historyState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "No history recorded",
                            message = "Bundle uploads, version replacements, deletions, and user changes are logged immutably here."
                        )
                    }
                } else {
                    items(historyState.data, key = { it.id }) { entry ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatusPill(
                                    label = entry.action,
                                    tone = when (entry.action) {
                                        "DELETE" -> StatusTone.ERROR
                                        "UPLOAD" -> StatusTone.SUCCESS
                                        else -> StatusTone.INFO
                                    }
                                )
                                Text(
                                    text = entry.createdAt?.toDate()?.let {
                                        SimpleDateFormat("MMM d • HH:mm", Locale.US).format(it)
                                    } ?: "Pending...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = entry.targetName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = entry.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "By ${entry.actorEmail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CobaltBright
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateUserDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("user") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSlate,
        title = { Text("Create Managed User", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(40) },
                    label = { Text("User ID (e.g. USR-102)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_code_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_name_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.take(160) },
                    label = { Text("Google Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_user_email_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("user", "admin").forEach { option ->
                        FilterChip(
                            selected = role == option,
                            onClick = { role = option },
                            label = { Text(option.uppercase(Locale.US)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(code, name, email, role) },
                enabled = name.isNotBlank() && email.contains("@"),
                colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary),
                modifier = Modifier.testTag("create_user_confirm_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun LoadingRow(label: String) {
    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), color = CobaltPrimary, strokeWidth = 2.dp)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
