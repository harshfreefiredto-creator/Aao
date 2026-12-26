package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StatusTone
import com.example.ui.theme.CobaltBright
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.StrokeSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AssetFileScreen(
    category: AssetCategory,
    localFile: LocalFileInfo?,
    enabled: Boolean,
    loading: Boolean,
    catalogState: UiState<List<AssetBundle>>,
    onImportUri: (android.net.Uri) -> Unit,
    onToggleApply: (Boolean) -> Unit,
    onClearFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    val icon = if (category == AssetCategory.DATE) Icons.Rounded.DateRange else Icons.Rounded.CalendarMonth
    val tagPrefix = category.key

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "${category.displayLabel} File Manager",
                subtitle = "Import via Storage Access Framework into app-owned storage"
            )
        }

        // Import Action Card
        item {
            GlassCard(
                borderColor = if (enabled) EmeraldSuccess.copy(alpha = 0.5f) else StrokeSlate
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(CobaltContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = category.displayLabel,
                            tint = CobaltBright,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select ${category.displayLabel} Bundle",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Preserves original filename • Validates format & SHA-256",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    enabled = !loading,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CobaltPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("${tagPrefix}_import_button")
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Processing...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.FileOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (localFile == null) "Pick ${category.displayLabel} File" else "Replace ${category.displayLabel} File",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Supported: ${FileManager.SUPPORTED_EXTENSIONS.joinToString(", ") { ".$it" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // Current Imported File Card
        item {
            if (localFile == null) {
                EmptyStateCard(
                    icon = Icons.Rounded.InsertDriveFile,
                    title = "No ${category.displayLabel} file imported",
                    message = "Use the button above to select and validate a ${category.displayLabel.lowercase()} file using Android's Storage Access Framework."
                )
            } else {
                GlassCard(
                    borderColor = when {
                        !localFile.existsOnDisk -> CrimsonError.copy(alpha = 0.5f)
                        enabled && localFile.isApplied -> EmeraldSuccess.copy(alpha = 0.5f)
                        else -> StrokeSlate
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = localFile.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusPill(
                            label = when {
                                !localFile.existsOnDisk -> "MISSING"
                                enabled && localFile.isApplied -> "APPLIED"
                                else -> "READY"
                            },
                            tone = when {
                                !localFile.existsOnDisk -> StatusTone.ERROR
                                enabled && localFile.isApplied -> StatusTone.SUCCESS
                                else -> StatusTone.INFO
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = StrokeSlate)
                    Spacer(modifier = Modifier.height(12.dp))

                    MetadataRow("File Size", FileManager.formatSize(localFile.sizeBytes))
                    MetadataRow("Folder Path", localFile.localPath)
                    MetadataRow("SHA-256", localFile.sha256.take(20) + if (localFile.sha256.length > 20) "..." else "")
                    MetadataRow("Imported", formatMillis(localFile.importedAtMillis))
                    MetadataRow("Status", localFile.statusMessage.ifBlank { "Validated" })

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onToggleApply(!enabled) },
                            enabled = !loading && localFile.existsOnDisk,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (enabled) ElevatedSlate else EmeraldSuccess,
                                contentColor = if (enabled) TextPrimary else Color(0xFF070A10)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("${tagPrefix}_apply_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (enabled) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (enabled) "Turn OFF" else "Apply (ON)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        OutlinedButton(
                            onClick = onClearFile,
                            enabled = !loading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("${tagPrefix}_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove file",
                                tint = CrimsonError,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Synced Admin Catalog Section
        item {
            SectionHeader(
                title = "Synced ${category.displayLabel} Catalog",
                subtitle = "Active bundle metadata published via Cloud Firestore"
            )
        }

        when (catalogState) {
            is UiState.Loading -> {
                item {
                    GlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = CobaltPrimary,
                                strokeWidth = 2.dp
                            )
                            Text("Syncing catalog...", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
            is UiState.Error -> {
                item {
                    NoticeBanner(text = catalogState.message, tone = StatusTone.ERROR)
                }
            }
            is UiState.Success -> {
                val filtered = catalogState.data.filter { it.category.equals(category.key, ignoreCase = true) }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.CloudDone,
                            title = "No published ${category.displayLabel} bundles yet",
                            message = "When an admin publishes a ${category.displayLabel.lowercase()} bundle version, its integrity metadata appears here automatically."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { bundle ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(EmeraldContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bundle.fileName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "v${bundle.version} • ${FileManager.formatSize(bundle.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                StatusPill(
                                    label = bundle.status.uppercase(Locale.US),
                                    tone = if (bundle.status == "active") StatusTone.SUCCESS else StatusTone.WARNING
                                )
                            }
                            if (bundle.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = bundle.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "SHA-256: ${bundle.sha256.take(24)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = CobaltBright
                            )
                        }
                    }
                }
            }
        }

        item {
            NoticeBanner(
                text = "Safe apply stages files strictly inside AssetInjector/gameassetbundles/avatar/${category.folderName}/ within app-owned storage. It never modifies other apps.",
                tone = StatusTone.INFO
            )
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatMillis(millis: Long): String {
    if (millis <= 0L) return "Unknown"
    return SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US).format(Date(millis))
}
