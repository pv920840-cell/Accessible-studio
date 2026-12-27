package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.accessibility.AccessibilityHelper
import com.example.accessibility.accessibleToggleRow
import com.example.audio.AndroidRecordingCapabilityProbe
import com.example.audio.RecordingCapabilityProbe
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState

const val GITHUB_RELEASES_LATEST_URL = "https://github.com/pv920840-cell/Accessible-studio/releases/latest"

/**
 * Direct Recording Settings modal opened from the Home screen "Recording Settings" button.
 */
@Composable
fun RecordingSettingsDialog(
    settings: StudioSettingsState,
    isHighContrast: Boolean,
    capabilityProbe: RecordingCapabilityProbe = AndroidRecordingCapabilityProbe,
    onUpdateSettings: (StudioSettingsState) -> Unit,
    onResetRecordingDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .testTag("dialog_recording_settings"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Recording Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    IconButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed Recording Settings")
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_recording_settings_close")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close Recording Settings"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                RecordingSettingsCard(
                    settings = settings,
                    isHighContrast = isHighContrast,
                    capabilityProbe = capabilityProbe,
                    onUpdateSettings = onUpdateSettings,
                    onResetRecordingDefaults = onResetRecordingDefaults
                )

                Button(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Recording settings saved")
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_recording_settings_done")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Save and close Recording Settings"
                        },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/**
 * Direct About modal opened from Settings "About" button.
 */
@Composable
fun AboutAccessibleStudioDialog(
    isHighContrast: Boolean,
    autoCheckUpdates: Boolean,
    updateCheckState: UpdateCheckState,
    lastUpdateCheckMs: Long,
    githubOwner: String,
    githubRepo: String,
    updateProvider: String = StudioPreferences.UPDATE_PROVIDER_AUTO,
    onSetUpdateProvider: (String) -> Unit = {},
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onShareApkLink: () -> Unit,
    onOpenUserGuide: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenCredits: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val releasesUrl = if (githubOwner.isNotBlank() && githubRepo.isNotBlank()) {
        "https://github.com/${githubOwner.trim()}/${githubRepo.trim()}/releases/latest"
    } else {
        GITHUB_RELEASES_LATEST_URL
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .testTag("dialog_about_accessible_studio"),
            shape = RoundedCornerShape(20.dp),
            color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                if (isHighContrast) 2.dp else 1.dp,
                if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "About Accessible Studio",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} • 100% Offline Studio",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            AccessibilityHelper.announceAction(view, "Closed About dialog")
                            onDismiss()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_about_dialog_close")
                            .semantics {
                                role = Role.Button
                                contentDescription = "Close About dialog"
                            }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Accessible Studio v${BuildConfig.VERSION_NAME} is a 100% free, offline audio and video workstation engineered for TalkBack, low-vision high contrast, and sighted touch creators—featuring 20 Pro Mastering & Vocal DSP processors, 31 video tools, and one-tap exports.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Text(
                    text = "Made by Venus Patel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .semantics { heading() }
                        .testTag("txt_about_made_by")
                )

                // Updates Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF141414) else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = BorderStroke(1.dp, if (isHighContrast) Color.White else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleToggleRow(
                                    label = "Automatic Check for Updates",
                                    checked = autoCheckUpdates,
                                    onToggle = { enabled ->
                                        AccessibilityHelper.announceStateChange(view, "Automatic Check for Updates", enabled)
                                        onToggleAutoCheckUpdates(enabled)
                                    }
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(22.dp))
                                Text("Automatic Check for Updates", fontWeight = FontWeight.Bold)
                            }
                            Switch(
                                checked = autoCheckUpdates,
                                onCheckedChange = { enabled ->
                                    AccessibilityHelper.announceStateChange(view, "Automatic Check for Updates", enabled)
                                    onToggleAutoCheckUpdates(enabled)
                                },
                                modifier = Modifier.testTag("switch_about_dialog_auto_updates"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                                )
                            )
                        }

                        val usingGithubSource =
                            StudioPreferences.normalizeUpdateProvider(updateProvider) ==
                                StudioPreferences.UPDATE_PROVIDER_GITHUB
                        OutlinedButton(
                            onClick = {
                                val next = if (usingGithubSource) {
                                    StudioPreferences.UPDATE_PROVIDER_AUTO
                                } else {
                                    StudioPreferences.UPDATE_PROVIDER_GITHUB
                                }
                                AccessibilityHelper.announceAction(
                                    view,
                                    if (next == StudioPreferences.UPDATE_PROVIDER_GITHUB) {
                                        "Update source set to GitHub. Checks read the GitHub releases page."
                                    } else {
                                        "Update source set back to automatic."
                                    }
                                )
                                onSetUpdateProvider(next)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_about_update_source_github")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = if (usingGithubSource) {
                                        "GitHub Source is active. Activate to go back to the automatic source."
                                    } else {
                                        "Use GitHub Source. Checks for updates on the GitHub releases page."
                                    }
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (usingGithubSource) "GitHub Source (Active)" else "Use GitHub Source",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val isChecking = updateCheckState is UpdateCheckState.Checking
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Checking for updates")
                                onCheckForUpdates()
                            },
                            enabled = !isChecking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_about_dialog_check_updates")
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Check for Updates now"
                                },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Checking for Updates...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Check for Updates", fontWeight = FontWeight.Black)
                            }
                        }

                        val statusMessage = when (updateCheckState) {
                            is UpdateCheckState.Checking -> "Checking GitHub Releases for a newer build..."
                            is UpdateCheckState.UpToDate -> "You are up to date (v${updateCheckState.currentVersion})."
                            is UpdateCheckState.UpdateAvailable -> "Update available: v${updateCheckState.latestVersion}. ${updateCheckState.releaseNotes}"
                            is UpdateCheckState.Error -> updateCheckState.message
                            is UpdateCheckState.Idle -> {
                                val timeStr = AppUpdateChecker.formatCheckedTime(lastUpdateCheckMs)
                                if (timeStr.isNotEmpty()) "Last checked: $timeStr" else "Current build: v${BuildConfig.VERSION_NAME}"
                            }
                        }

                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp)
                                .semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    contentDescription = statusMessage
                                }
                        )

                        if (updateCheckState is UpdateCheckState.UpdateAvailable) {
                            Button(
                                onClick = { onDownloadUpdate(updateCheckState.downloadUrl) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_about_dialog_download_update"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Download Update (v${updateCheckState.latestVersion})", fontWeight = FontWeight.Black)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Opening GitHub Releases download page")
                                    if (!AppUpdateChecker.openUpdateDownload(context, releasesUrl)) {
                                        Toast.makeText(context, "Unable to open browser.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_about_open_releases")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Open GitHub Releases download link"
                                    },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Releases", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    AccessibilityHelper.announceAction(view, "Sharing APK link")
                                    onShareApkLink()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_about_dialog_share_apk")
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Share APK download link and article"
                                    },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share APK", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Community & WhatsApp Group Card
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isHighContrast) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Feedback & Community",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Join our WhatsApp group to share feedback, report bugs, or request new accessible audio & video tools.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                AccessibilityHelper.announceAction(view, "Opening WhatsApp group link")
                                try {
                                    context.startActivity(createWhatsAppGroupInviteIntent())
                                } catch (_: Throwable) {
                                    Toast.makeText(
                                        context,
                                        "Unable to open link. Please install WhatsApp or a web browser.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_about_dialog_whatsapp")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = "Join Our WhatsApp Group to share feedback"
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isHighContrast) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                contentColor = if (isHighContrast) Color.Black else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Join Our WhatsApp Group", fontWeight = FontWeight.Black)
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        AccessibilityHelper.announceAction(view, "Opening credits and licenses")
                        onOpenCredits()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_about_dialog_credits")
                        .semantics {
                            role = Role.Button
                            contentDescription = "Credits and licenses: the AI models, their developers and their licenses"
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Credits & Licenses", fontWeight = FontWeight.Black)
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenUserGuide()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_about_dialog_user_guide"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("User Guide", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenWhatsNew()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_about_dialog_whats_new"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.NewReleases, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("What's New", fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_about_dialog_done"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/**
 * Play-Policy-compliant Storage Access prompt shown on launch (especially after Clear App Data)
 * so Android 10+ (SAF folder grant) and Android <=9 (legacy WRITE_EXTERNAL_STORAGE) users
 * reliably restore folder/media access without requesting prohibited broad media permissions.
 */
@Composable
fun StorageAccessPromptDialog(
    isLegacyStorageApi: Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P,
    onGrantStorageAccess: () -> Unit,
    onContinueWithoutFolderGrant: () -> Unit
) {
    val view = LocalView.current
    AlertDialog(
        onDismissRequest = onContinueWithoutFolderGrant,
        modifier = Modifier.testTag("dialog_storage_access_prompt"),
        icon = {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = if (isLegacyStorageApi) "Allow Storage Access" else "Select Media Folder Access",
                fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isLegacyStorageApi) {
                        "Accessible Studio needs storage permission to load audio/video files and save your exports cleanly after app setup or Clear Data."
                    } else {
                        "Select your Music or Movies folder once so Accessible Studio can quickly list your audio and video files—even right after Clear App Data."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "ایپ کا ڈیٹا صاف کرنے کے بعد آڈیو اور ویڈیو فائلوں تک فوری رسائی کے لیے فولڈر کی اجازت منتخب کریں۔",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Opening folder and storage permission grant")
                    onGrantStorageAccess()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_storage_grant_access")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isLegacyStorageApi) {
                            "Grant storage permission now"
                        } else {
                            "Grant folder access via Android folder picker"
                        }
                    }
            ) {
                Text(
                    text = if (isLegacyStorageApi) "Allow Storage" else "Grant Folder Access",
                    fontWeight = FontWeight.Black
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    AccessibilityHelper.announceAction(view, "Continuing with standard file picker")
                    onContinueWithoutFolderGrant()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_storage_use_picker_only")
                    .semantics {
                        role = Role.Button
                        contentDescription = "Use system file picker only"
                    }
            ) {
                Text("Use Picker Only", fontWeight = FontWeight.Bold)
            }
        }
    )
}
