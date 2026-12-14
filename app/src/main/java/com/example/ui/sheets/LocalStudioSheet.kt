package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.DrawingTool
import com.example.data.LocalDeviceState
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.PerformanceSettings
import com.example.data.QuotaClock
import com.example.ui.canvas.MasterPigmentsStudioCard
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.LimestoneSurface
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalArtistStudioSheet(
    localState: LocalDeviceState,
    selectedTool: DrawingTool,
    currentHourBucket: Long,
    secondsUntilQuotaReset: Int,
    isSigningIn: Boolean,
    performanceSettings: PerformanceSettings,
    onUpdatePerformanceSettings: (PerformanceSettings) -> Unit,
    onDismiss: () -> Unit,
    onSelectTool: (DrawingTool) -> Unit,
    onSaveArtistName: (String) -> Unit,
    onSignInWithGoogle: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenGuidelines: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onRequestClearDeviceData: () -> Unit,
    onOpenShortcuts: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val profile = localState.profile
    var handleDraft by remember(profile.artistName) { mutableStateOf(profile.artistName) }
    val strokesRemaining = profile.remainingStrokesInBucket(currentHourBucket)
    val isQuotaExhausted = strokesRemaining <= 0
    val unpublishedCount = localState.unpublishedStrokes.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("local_studio_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThinEaselEmblem(
                        modifier = Modifier.size(48.dp),
                        strokeColor = EspressoInk,
                        accentColor = TerracottaPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.studio_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = EspressoInk
                            )
                            Text(
                                text = "${profile.artistName} · Cookie #${localState.shortCookieTag}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = OchreContainer,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.PhoneAndroid,
                                    contentDescription = null,
                                    tint = OnOchreContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.studio_device_cookie_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnOchreContainer
                                )
                            }
                        }
                    }
                }
            }

            // Optional Google Sign-In Sync Card
            item {
                Surface(
                    color = EspressoInk,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = PubWallIcons.CloudUpload,
                                contentDescription = null,
                                tint = OchreGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.optional_cloud_sync_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LimestonePaperLight
                            )
                        }
                        Text(
                            text = if (unpublishedCount > 0) {
                                stringResource(R.string.optional_cloud_sync_body_with_count, unpublishedCount)
                            } else {
                                stringResource(R.string.optional_cloud_sync_body)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LimestonePaperLight.copy(alpha = 0.85f)
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onSignInWithGoogle()
                            },
                            enabled = !isSigningIn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LimestonePaperLight,
                                contentColor = EspressoInk
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("local_studio_google_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = EspressoInk,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = if (unpublishedCount > 0) {
                                        stringResource(R.string.optional_cloud_sync_cta_with_count, unpublishedCount)
                                    } else {
                                        stringResource(R.string.optional_cloud_sync_cta)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }

            // Stats Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LocalMetricCard(
                        title = stringResource(R.string.studio_hourly_quota),
                        value = "$strokesRemaining/$MAX_STROKES_PER_HOUR",
                        footnote = "Resets ${QuotaClock.formatCountdown(secondsUntilQuotaReset)}",
                        accent = if (isQuotaExhausted) MaterialTheme.colorScheme.error else TerracottaPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    val visibleStudioToolsCount = DrawingTool.atelierTools.size +
                        (if (profile.isDraftingKitUnlocked) DrawingTool.draftingKitTools.size else 0) +
                        (if (profile.isStreetKitUnlocked) DrawingTool.streetKitTools.size else 0)
                    val toolCountFootnote = when {
                        profile.isStreetKitUnlocked ->
                            "${profile.unlockedTools().size}/${DrawingTool.entries.size} tools · Drafting & Street"
                        profile.isDraftingKitUnlocked ->
                            "${profile.unlockedTools().size}/$visibleStudioToolsCount tools · Drafting Kit"
                        else ->
                            "${profile.unlockedAtelierTools().size}/${DrawingTool.atelierTools.size} tools"
                    }
                    LocalMetricCard(
                        title = stringResource(R.string.studio_total_strokes),
                        value = profile.totalStrokes.toString(),
                        footnote = toolCountFootnote,
                        accent = EspressoInk,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LocalMetricCard(
                        title = stringResource(R.string.studio_daily_streak),
                        value = "${profile.currentStreak}d",
                        footnote = "Best: ${profile.longestStreak}d · ${QuotaClock.dailyResetHint()}",
                        accent = OchreGold,
                        leadingIcon = PubWallIcons.LocalFireDepartment,
                        modifier = Modifier.weight(1f)
                    )
                    LocalMetricCard(
                        title = stringResource(R.string.studio_active_days),
                        value = "${profile.activeDays}",
                        footnote = "Saved on device",
                        accent = SageSync,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Artist Signature Editor
            item {
                Surface(
                    color = LimestoneCanvas,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, LimestoneBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = handleDraft,
                            onValueChange = { if (it.length <= 40) handleDraft = it },
                            label = { Text(stringResource(R.string.studio_artist_handle)) },
                            supportingText = { Text(stringResource(R.string.studio_handle_hint_local)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("local_artist_name_input")
                        )
                        Button(
                            onClick = { onSaveArtistName(handleDraft) },
                            enabled = handleDraft.trim().isNotEmpty() && handleDraft.trim() != profile.artistName,
                            colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("local_save_artist_name_button")
                        ) {
                            Text(stringResource(R.string.studio_save_handle))
                        }
                    }
                }
            }

            // Medium Mastery Roadmap
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.studio_mediums_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = EspressoInk
                    )
                    Text(
                        text = stringResource(R.string.studio_mediums_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val visibleStudioTools = buildList {
                addAll(DrawingTool.atelierTools)
                if (profile.isDraftingKitUnlocked) addAll(DrawingTool.draftingKitTools)
                if (profile.isStreetKitUnlocked) addAll(DrawingTool.streetKitTools)
            }
            items(visibleStudioTools) { tool ->
                val unlocked = tool.isUnlocked(profile.totalStrokes, profile.activeDays)
                val progress = tool.progressFraction(profile.totalStrokes, profile.activeDays)
                val isEquipped = selectedTool == tool

                Surface(
                    color = when {
                        isEquipped -> TerracottaContainer.copy(alpha = 0.55f)
                        unlocked -> LimestoneCanvas
                        else -> LimestoneSurface.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = if (isEquipped) 1.5.dp else 1.dp,
                        color = if (isEquipped) TerracottaPrimary else LimestoneBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = unlocked) {
                            onSelectTool(tool)
                            onDismiss()
                        }
                        .testTag("local_studio_tool_${tool.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = if (unlocked) EspressoInk else LimestoneBorder,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (unlocked) toolIcon(tool) else Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = if (unlocked) LimestonePaperLight else EspressoInk.copy(alpha = 0.5f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tool.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EspressoInk
                                    )
                                    if (isEquipped) {
                                        Surface(
                                            color = TerracottaPrimary,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "EQUIPPED",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = tool.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (unlocked) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Unlocked",
                                    tint = SageSync,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (!unlocked) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = OchreGold,
                                    trackColor = LimestoneBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Unlock: ${tool.unlockRequirementText()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${(progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnOchreContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Master Pigments Milestone Card (unlocks when all 6 mediums are mastered)
            item {
                MasterPigmentsStudioCard(
                    totalStrokes = profile.totalStrokes,
                    activeDays = profile.activeDays
                )
            }

            // Performance & Data Controls (Slow Connection Mode + Granular Toggles)
            item {
                PerformanceSettingsCard(
                    settings = performanceSettings,
                    onUpdateSettings = onUpdatePerformanceSettings
                )
            }

            // Wall & Safety + This Device Grouped Cards (matching Wall Atlas aesthetic)
            item {
                HorizontalDivider(color = LimestoneBorder)
                Spacer(modifier = Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.studio_menu_wall_safety_eyebrow),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                AtlasToolListRow(
                                    icon = PubWallIcons.PhotoLibrary,
                                    title = stringResource(R.string.atlas_archive_title),
                                    subtitle = stringResource(R.string.atlas_archive_sub),
                                    testTag = "local_open_archive_button",
                                    onClick = {
                                        onDismiss()
                                        onOpenArchive()
                                    }
                                )
                                HorizontalDivider(
                                    color = LimestoneBorder.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                AtlasToolListRow(
                                    icon = PubWallIcons.Gavel,
                                    title = stringResource(R.string.guidelines_view_action),
                                    subtitle = stringResource(R.string.studio_guidelines_sub),
                                    testTag = "local_open_guidelines_button",
                                    onClick = {
                                        onDismiss()
                                        onOpenGuidelines()
                                    }
                                )
                                HorizontalDivider(
                                    color = LimestoneBorder.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                AtlasToolListRow(
                                    icon = PubWallIcons.PrivacyTip,
                                    title = stringResource(R.string.privacy_policy_action),
                                    subtitle = stringResource(R.string.studio_privacy_sub),
                                    testTag = "local_open_privacy_policy_button",
                                    onClick = {
                                        onDismiss()
                                        onOpenPrivacyPolicy()
                                    }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.studio_menu_device_eyebrow),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AtlasToolListRow(
                                icon = PubWallIcons.DeleteOutline,
                                iconTint = MaterialTheme.colorScheme.error,
                                iconContainer = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                iconBorderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                                title = stringResource(R.string.clear_device_data_action),
                                titleColor = MaterialTheme.colorScheme.error,
                                subtitle = stringResource(R.string.studio_clear_device_sub),
                                testTag = "clear_local_data_button",
                                onClick = {
                                    onDismiss()
                                    onRequestClearDeviceData()
                                }
                            )
                        }
                    }
                }
                if (onOpenShortcuts != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    KeyboardShortcutsTipBar(
                        onClick = {
                            onDismiss()
                            onOpenShortcuts()
                        },
                        testTag = "local_studio_shortcuts_tip"
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                StudioVersionFooter(
                    syncModeLabel = "On-Device",
                    slowModeEnabled = performanceSettings.isSlowConnectionMode,
                    testTag = "local_studio_version_footer"
                )
            }
        }
    }
}

@Composable
fun ClearLocalDataConfirmDialog(
    onDismiss: () -> Unit,
    onConfirmClear: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LimestonePaperLight,
        icon = {
            Icon(
                imageVector = PubWallIcons.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.clear_device_data_title),
                style = MaterialTheme.typography.titleLarge,
                color = EspressoInk
            )
        },
        text = {
            Text(
                text = stringResource(R.string.clear_device_data_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmClear,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_clear_local_data_button")
            ) {
                Text(text = stringResource(R.string.clear_device_data_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel), color = EspressoInk)
            }
        }
    )
}

@Composable
private fun LocalMetricCard(
    title: String,
    value: String,
    footnote: String,
    accent: Color,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
            Text(
                text = footnote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
