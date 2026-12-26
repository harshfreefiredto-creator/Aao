package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AssetCategory
import com.example.model.FolderSnapshot
import com.example.model.LocalFileInfo
import com.example.model.OverlayRuntimeState
import com.example.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StatusTone
import com.example.ui.components.ToggleControlCard
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.StrokeSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    userEmail: String,
    profile: UserProfile?,
    isAdmin: Boolean,
    isOnline: Boolean,
    overlayState: OverlayRuntimeState,
    dateFile: LocalFileInfo?,
    yearFile: LocalFileInfo?,
    folderState: FolderSnapshot,
    onToggleCategory: (AssetCategory, Boolean) -> Unit,
    onLaunchOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onOpenDateManager: () -> Unit,
    onOpenYearManager: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Account Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ASSET INJECTOR",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = profile?.accountCode?.takeIf { it.isNotBlank() } ?: userEmail,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(
                            label = if (isAdmin) "ADMIN" else "USER",
                            tone = if (isAdmin) StatusTone.INFO else StatusTone.NEUTRAL
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("dashboard_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = "Sign out",
                        tint = TextSecondary
                    )
                }
            }
        }

        if (!isOnline) {
            item {
                NoticeBanner(
                    text = "Offline mode active. Local Date/Year files still work; Firestore sync resumes when online.",
                    tone = StatusTone.WARNING
                )
            }
        }

        if (profile != null && !profile.active) {
            item {
                NoticeBanner(
                    text = "This account is currently deactivated by an administrator. Contact your admin to re-enable access.",
                    tone = StatusTone.ERROR
                )
            }
        }

        // Hero Overlay Controller Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        if (overlayState.overlayRunning) EmeraldSuccess.copy(alpha = 0.5f) else StrokeSlate,
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.hero_asset_banner_1798320166556),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ObsidianBlack.copy(alpha = 0.92f),
                                    CardSlate.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
                Column(modifier = Modifier.padding(18.dp)) {
                    StatusPill(
                        label = if (overlayState.overlayRunning) "FLOATING WINDOW ACTIVE" else "OVERLAY STANDBY",
                        tone = if (overlayState.overlayRunning) StatusTone.SUCCESS else StatusTone.INFO
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Floating Control Bar",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Draggable overlay with independent DATE & YEAR switches, minimize pill, and live apply status.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (overlayState.overlayRunning) {
                            OutlinedButton(
                                onClick = onStopOverlay,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dashboard_stop_overlay_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = CrimsonError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Close Overlay", color = TextPrimary)
                            }
                        } else {
                            Button(
                                onClick = onLaunchOverlay,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CobaltPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("dashboard_launch_overlay_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Start Floating Window", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Independent Date & Year Toggles
        item {
            SectionHeader(
                title = "Bundle Switches",
                subtitle = "State stays synced with the floating window"
            )
        }

        item {
            ToggleControlCard(
                title = "DATE",
                fileName = dateFile?.fileName,
                statusText = overlayState.dateStatus,
                checked = overlayState.dateEnabled,
                loading = overlayState.dateLoading,
                accentIcon = Icons.Rounded.DateRange,
                testTag = "dashboard_date_switch",
                onCheckedChange = { onToggleCategory(AssetCategory.DATE, it) },
                onManageClick = onOpenDateManager
            )
        }

        item {
            ToggleControlCard(
                title = "YEAR",
                fileName = yearFile?.fileName,
                statusText = overlayState.yearStatus,
                checked = overlayState.yearEnabled,
                loading = overlayState.yearLoading,
                accentIcon = Icons.Rounded.CalendarMonth,
                testTag = "dashboard_year_switch",
                onCheckedChange = { onToggleCategory(AssetCategory.YEAR, it) },
                onManageClick = onOpenYearManager
            )
        }

        // Quick Action Row: Folders & Admin
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickSummaryTile(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Folders",
                    subtitle = if (folderState.allReady) "5/5 ready" else "Needs setup",
                    tone = if (folderState.allReady) StatusTone.SUCCESS else StatusTone.WARNING,
                    onClick = onOpenFolders,
                    testTag = "dashboard_folders_tile",
                    modifier = Modifier.weight(1f)
                )
                if (isAdmin) {
                    QuickSummaryTile(
                        icon = Icons.Rounded.AdminPanelSettings,
                        title = "Admin Panel",
                        subtitle = "Users & versions",
                        tone = StatusTone.INFO,
                        onClick = onOpenAdmin,
                        testTag = "dashboard_admin_tile",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Safe Storage Notice
        item {
            NoticeBanner(
                text = stringResource(R.string.safe_storage_notice),
                tone = StatusTone.INFO
            )
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun QuickSummaryTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tone: StatusTone,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val (bg, tint) = when (tone) {
        StatusTone.SUCCESS -> EmeraldContainer to EmeraldSuccess
        StatusTone.INFO -> CobaltContainer to CobaltBright
        else -> ElevatedSlate to TextSecondary
    }
    GlassCard(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}
