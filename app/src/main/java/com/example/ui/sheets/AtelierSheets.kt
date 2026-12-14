package com.example.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import android.net.Uri
import com.example.BuildConfig
import com.example.R
import com.example.auth.isCurrentUserEmailPasswordAccount
import com.example.auth.isCurrentUserGoogleAccount
import com.example.auth.linkEmailPasswordToCurrentAccount
import com.example.auth.linkGoogleToCurrentAccount
import com.example.auth.resendCurrentUserEmailVerification
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.data.DrawingTool
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.PerformanceSettings
import com.example.data.QuotaClock
import com.example.data.RecentMarkSpot
import com.example.data.SavedCorner
import com.example.data.SectorSummary
import com.example.data.WallSectorMath
import kotlin.math.hypot
import com.example.ui.canvas.MasterPigmentsStudioCard
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.LimestoneSurface
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.OnSageContainer
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.WallUiState

fun toolIcon(tool: DrawingTool): ImageVector = when (tool) {
    DrawingTool.STONE_SCRATCH -> PubWallIcons.CarvingKnife
    DrawingTool.GRAPHITE_PENCIL -> Icons.Filled.Edit
    DrawingTool.VINE_CHARCOAL -> PubWallIcons.Gesture
    DrawingTool.FELT_MARKER -> PubWallIcons.Draw
    DrawingTool.SUMI_BRUSH -> PubWallIcons.Brush
    DrawingTool.GOUACHE_PAINT -> PubWallIcons.FormatPaint
    DrawingTool.TECHNICAL_PEN -> PubWallIcons.TechnicalPen
    DrawingTool.BLUEPRINT_CHALK -> PubWallIcons.BlueprintChalk
    DrawingTool.SPRAY_FINE, DrawingTool.SPRAY_MIST, DrawingTool.SPRAY_FAT -> PubWallIcons.SprayCan
}

@Composable
fun ThinEaselEmblem(
    modifier: Modifier = Modifier.size(46.dp),
    strokeColor: Color = EspressoInk,
    accentColor: Color = TerracottaPrimary
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val thin = (w * 0.036f).coerceIn(1.2f, 2.2f)
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        val join = androidx.compose.ui.graphics.StrokeJoin.Round

        // Top mast finial
        drawLine(
            color = strokeColor,
            start = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.08f),
            end = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.21f),
            strokeWidth = thin,
            cap = cap
        )
        // Framed artist canvas
        drawRoundRect(
            color = strokeColor,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.19f, h * 0.21f),
            size = androidx.compose.ui.geometry.Size(w * 0.62f, h * 0.41f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.04f, w * 0.04f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = thin, join = join)
        )
        // Subtle terracotta sketch horizon inside canvas
        val artPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.27f, h * 0.51f)
            lineTo(w * 0.42f, h * 0.37f)
            lineTo(w * 0.54f, h * 0.47f)
            lineTo(w * 0.63f, h * 0.40f)
            lineTo(w * 0.73f, h * 0.51f)
        }
        drawPath(
            path = artPath,
            color = accentColor.copy(alpha = 0.85f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = thin * 0.9f, cap = cap, join = join)
        )
        // Horizontal paint ledge
        drawLine(
            color = strokeColor,
            start = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.62f),
            end = androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.62f),
            strokeWidth = thin,
            cap = cap
        )
        // Three slender tripod legs
        drawLine(
            color = strokeColor,
            start = androidx.compose.ui.geometry.Offset(w * 0.35f, h * 0.62f),
            end = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.92f),
            strokeWidth = thin,
            cap = cap
        )
        drawLine(
            color = strokeColor,
            start = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.62f),
            end = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.87f),
            strokeWidth = thin,
            cap = cap
        )
        drawLine(
            color = strokeColor,
            start = androidx.compose.ui.geometry.Offset(w * 0.65f, h * 0.62f),
            end = androidx.compose.ui.geometry.Offset(w * 0.76f, h * 0.92f),
            strokeWidth = thin,
            cap = cap
        )
    }
}

@Composable
fun ThinCompassEmblem(
    modifier: Modifier = Modifier.size(28.dp),
    strokeColor: Color = EspressoInk,
    accentColor: Color = TerracottaPrimary
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.42f
        val thin = (w * 0.055f).coerceIn(1.3f, 2.0f)
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        val join = androidx.compose.ui.graphics.StrokeJoin.Round

        // Outer compass bezel
        drawCircle(
            color = strokeColor,
            radius = r,
            center = androidx.compose.ui.geometry.Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = thin)
        )
        // Cardinal ticks
        val tickOuter = r * 0.98f
        val tickInner = r * 0.78f
        drawLine(strokeColor, androidx.compose.ui.geometry.Offset(cx, cy - tickOuter), androidx.compose.ui.geometry.Offset(cx, cy - tickInner), thin * 0.85f, cap)
        drawLine(strokeColor, androidx.compose.ui.geometry.Offset(cx, cy + tickInner), androidx.compose.ui.geometry.Offset(cx, cy + tickOuter), thin * 0.85f, cap)
        drawLine(strokeColor, androidx.compose.ui.geometry.Offset(cx - tickOuter, cy), androidx.compose.ui.geometry.Offset(cx - tickInner, cy), thin * 0.85f, cap)
        drawLine(strokeColor, androidx.compose.ui.geometry.Offset(cx + tickInner, cy), androidx.compose.ui.geometry.Offset(cx + tickOuter, cy), thin * 0.85f, cap)

        // Compass needle diamond pointing NE/SW
        val needle = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx + r * 0.52f, cy - r * 0.52f)
            lineTo(cx + r * 0.14f, cy + r * 0.14f)
            lineTo(cx - r * 0.52f, cy + r * 0.52f)
            lineTo(cx - r * 0.14f, cy - r * 0.14f)
            close()
        }
        drawPath(
            path = needle,
            color = accentColor,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = thin, join = join)
        )
        drawCircle(
            color = strokeColor,
            radius = w * 0.045f,
            center = androidx.compose.ui.geometry.Offset(cx, cy)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistStudioSheet(
    uiState: WallUiState,
    onDismiss: () -> Unit,
    onSelectTool: (DrawingTool) -> Unit,
    onSaveArtistName: (String) -> Unit,
    onUpdatePerformanceSettings: (PerformanceSettings) -> Unit,
    onOpenSafety: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenAdminDashboard: (() -> Unit)? = null,
    onOpenGuidelines: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onRequestDeleteAccount: () -> Unit,
    onSignOut: () -> Unit,
    onOpenShortcuts: (() -> Unit)? = null,
    credentialManager: CredentialManager? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val studioContext = LocalContext.current
    val resolvedCredentialManager = remember(credentialManager, studioContext) {
        credentialManager ?: CredentialManager.create(studioContext)
    }
    val studioScope = rememberCoroutineScope()
    var authProviderVersion by remember { mutableStateOf(0) }
    val currentAuthUser = remember(authProviderVersion) { Firebase.auth.currentUser }
    val hasGoogleLinked = remember(authProviderVersion, currentAuthUser?.uid) {
        isCurrentUserGoogleAccount()
    }
    val hasPasswordLinked = remember(authProviderVersion, currentAuthUser?.uid) {
        isCurrentUserEmailPasswordAccount()
    }
    val showEmailVerifyCard = remember(authProviderVersion, currentAuthUser?.uid, currentAuthUser?.isEmailVerified) {
        hasPasswordLinked &&
            currentAuthUser != null &&
            !currentAuthUser.isEmailVerified &&
            !currentAuthUser.email.isNullOrBlank()
    }
    var verifyBusy by remember { mutableStateOf(false) }
    var verifyStatusMessage by remember { mutableStateOf<String?>(null) }
    var verifyIsError by remember { mutableStateOf(false) }
    var linkPwExpanded by remember { mutableStateOf(false) }
    var linkEmailDraft by remember(currentAuthUser?.email) {
        mutableStateOf(currentAuthUser?.email.orEmpty())
    }
    var linkPwDraft by remember { mutableStateOf("") }
    var linkPwConfirmDraft by remember { mutableStateOf("") }
    var linkBusy by remember { mutableStateOf(false) }
    var linkStatusMessage by remember { mutableStateOf<String?>(null) }
    var linkIsError by remember { mutableStateOf(false) }
    var handleDraft by remember(uiState.profile.artistName) {
        mutableStateOf(uiState.profile.artistName)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.profile.artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (uiState.totalAdmiresReceived > 0) {
                                    Surface(
                                        color = TerracottaContainer.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = PubWallIcons.Favorite,
                                                contentDescription = null,
                                                tint = TerracottaPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.studio_admires_received_badge,
                                                    uiState.totalAdmiresReceived
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EspressoInk
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Surface(
                            color = SageContainer,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, SageSync.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.CloudDone,
                                    contentDescription = null,
                                    tint = SageSync,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.studio_sync_active),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnSageContainer
                                )
                            }
                        }
                    }
                }
            }

            if (showEmailVerifyCard && currentAuthUser?.email != null) {
                item {
                    val sentText = stringResource(R.string.studio_verify_email_sent)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_verify_email_card"),
                        color = OchreContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.studio_verify_email_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.studio_verify_email_body,
                                            currentAuthUser.email.orEmpty()
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnOchreContainer
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        if (verifyBusy) return@OutlinedButton
                                        verifyBusy = true
                                        verifyStatusMessage = null
                                        verifyIsError = false
                                        studioScope.launch {
                                            val result = resendCurrentUserEmailVerification()
                                            verifyBusy = false
                                            result.onSuccess {
                                                verifyIsError = false
                                                verifyStatusMessage = sentText
                                            }.onFailure { err ->
                                                verifyIsError = true
                                                verifyStatusMessage = err.message ?: "Could not resend link right now."
                                            }
                                        }
                                    },
                                    enabled = !verifyBusy,
                                    modifier = Modifier.testTag("studio_verify_email_resend_button"),
                                    border = BorderStroke(1.dp, EspressoInk.copy(alpha = 0.35f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.studio_verify_email_resend),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EspressoInk
                                    )
                                }
                            }
                            if (verifyStatusMessage != null) {
                                Text(
                                    text = verifyStatusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (verifyIsError) MaterialTheme.colorScheme.error else SageSync
                                )
                            }
                        }
                    }
                }
            }

            // Stats Strip (Quota, Total Strokes, Daily Streak, Active Days)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val bonusFootnote = if (uiState.profile.extraHourlyQuota > 0L) {
                        "+${uiState.profile.extraHourlyQuota} boost · ${QuotaClock.formatCountdown(uiState.secondsUntilQuotaReset)}"
                    } else {
                        "Resets ${QuotaClock.formatCountdown(uiState.secondsUntilQuotaReset)}"
                    }
                    StudioMetricCard(
                        title = stringResource(R.string.studio_hourly_quota),
                        value = "${uiState.strokesRemainingThisHour}/${uiState.maxStrokesPerHour}",
                        footnote = bonusFootnote,
                        accent = if (uiState.isQuotaExhausted) MaterialTheme.colorScheme.error else TerracottaPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    val visibleStudioToolsCount = DrawingTool.atelierTools.size +
                        (if (uiState.profile.isDraftingKitUnlocked) DrawingTool.draftingKitTools.size else 0) +
                        (if (uiState.profile.isStreetKitUnlocked) DrawingTool.streetKitTools.size else 0)
                    val toolCountFootnote = when {
                        uiState.profile.isStreetKitUnlocked ->
                            "${uiState.profile.unlockedTools().size}/${DrawingTool.entries.size} tools · Drafting & Street"
                        uiState.profile.isDraftingKitUnlocked ->
                            "${uiState.profile.unlockedTools().size}/$visibleStudioToolsCount tools · Drafting Kit"
                        else ->
                            "${uiState.profile.unlockedAtelierTools().size}/${DrawingTool.atelierTools.size} tools"
                    }
                    StudioMetricCard(
                        title = stringResource(R.string.studio_total_strokes),
                        value = uiState.profile.totalStrokes.toString(),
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
                    StudioMetricCard(
                        title = stringResource(R.string.studio_daily_streak),
                        value = "${uiState.profile.currentStreak}d",
                        footnote = "Best: ${uiState.profile.longestStreak}d · ${QuotaClock.dailyResetHint()}",
                        accent = OchreGold,
                        leadingIcon = PubWallIcons.LocalFireDepartment,
                        modifier = Modifier.weight(1f)
                    )
                    StudioMetricCard(
                        title = stringResource(R.string.studio_active_days),
                        value = "${uiState.profile.activeDays}",
                        footnote = "Daily practice",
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
                            supportingText = { Text(stringResource(R.string.studio_handle_hint_cloud)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("artist_name_input")
                        )
                        Button(
                            onClick = { onSaveArtistName(handleDraft) },
                            enabled = handleDraft.trim().isNotEmpty() && handleDraft.trim() != uiState.profile.artistName,
                            colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("save_artist_name_button")
                        ) {
                            Text(stringResource(R.string.studio_save_handle))
                        }
                    }
                }
            }

            // Sign-In Methods (Account Linking)
            if (currentAuthUser != null) {
                item {
                    val linkedGoogleMsg = stringResource(R.string.studio_link_google_success)
                    val linkedPwMsg = stringResource(R.string.studio_link_password_success)
                    val accountEmail = currentAuthUser.email.orEmpty().trim()
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_signin_methods_card"),
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, LimestoneBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_signin_methods_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EspressoInk
                                )
                                if (hasGoogleLinked && hasPasswordLinked) {
                                    Surface(
                                        color = SageContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.studio_signin_both_linked),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnSageContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.6f))

                            // Google provider row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Google",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = if (hasGoogleLinked && accountEmail.isNotBlank()) {
                                            accountEmail
                                        } else {
                                            stringResource(R.string.studio_link_google_sub)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                if (hasGoogleLinked) {
                                    Surface(
                                        color = SageContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.studio_signin_connected),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnSageContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            if (linkBusy) return@OutlinedButton
                                            linkBusy = true
                                            linkStatusMessage = null
                                            linkIsError = false
                                            studioScope.launch {
                                                val res = linkGoogleToCurrentAccount(studioContext, resolvedCredentialManager)
                                                linkBusy = false
                                                res.onSuccess {
                                                    authProviderVersion += 1
                                                    linkIsError = false
                                                    linkStatusMessage = linkedGoogleMsg
                                                }.onFailure { err ->
                                                    val msg = err.message.orEmpty()
                                                    if (msg.isNotBlank()) {
                                                        linkIsError = true
                                                        linkStatusMessage = msg
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !linkBusy,
                                        modifier = Modifier.testTag("studio_link_google_button"),
                                        border = BorderStroke(1.dp, LimestoneBorder),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.studio_link_google_cta),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EspressoInk
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.6f))

                            // PubWall Password provider row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PubWall Password",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = if (hasPasswordLinked && accountEmail.isNotBlank()) {
                                            accountEmail
                                        } else {
                                            stringResource(R.string.studio_link_password_sub)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                if (hasPasswordLinked) {
                                    Surface(
                                        color = SageContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.studio_signin_connected),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnSageContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            linkPwExpanded = !linkPwExpanded
                                            linkStatusMessage = null
                                            linkIsError = false
                                        },
                                        enabled = !linkBusy,
                                        modifier = Modifier.testTag("studio_link_password_toggle_button"),
                                        border = BorderStroke(1.dp, LimestoneBorder),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (linkPwExpanded) "Cancel" else stringResource(R.string.studio_link_password_cta),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EspressoInk
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = !hasPasswordLinked && linkPwExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = linkEmailDraft,
                                        onValueChange = { if (accountEmail.isBlank()) linkEmailDraft = it },
                                        readOnly = accountEmail.isNotBlank(),
                                        label = { Text(stringResource(R.string.auth_email_label)) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = linkPwDraft,
                                        onValueChange = { linkPwDraft = it },
                                        label = { Text("Create password (6+ chars)") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = linkPwConfirmDraft,
                                        onValueChange = { linkPwConfirmDraft = it },
                                        label = { Text("Confirm password") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (linkBusy) return@Button
                                            if (linkPwDraft.length < 6) {
                                                linkIsError = true
                                                linkStatusMessage = "Please choose a password with at least 6 characters."
                                                return@Button
                                            }
                                            if (linkPwDraft != linkPwConfirmDraft) {
                                                linkIsError = true
                                                linkStatusMessage = "Passwords don't match yet — please double-check both fields."
                                                return@Button
                                            }
                                            linkBusy = true
                                            linkStatusMessage = null
                                            linkIsError = false
                                            studioScope.launch {
                                                val res = linkEmailPasswordToCurrentAccount(linkEmailDraft, linkPwDraft)
                                                linkBusy = false
                                                res.onSuccess {
                                                    linkPwDraft = ""
                                                    linkPwConfirmDraft = ""
                                                    linkPwExpanded = false
                                                    authProviderVersion += 1
                                                    linkIsError = false
                                                    linkStatusMessage = linkedPwMsg
                                                }.onFailure { err ->
                                                    linkIsError = true
                                                    linkStatusMessage = err.message ?: "Unable to add password right now."
                                                }
                                            }
                                        },
                                        enabled = !linkBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("studio_link_password_submit_button")
                                    ) {
                                        Text(stringResource(R.string.studio_link_password_save))
                                    }
                                }
                            }

                            if (!linkStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = linkStatusMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (linkIsError) MaterialTheme.colorScheme.error else SageSync
                                )
                            }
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
                if (uiState.profile.isDraftingKitUnlocked) addAll(DrawingTool.draftingKitTools)
                if (uiState.profile.isStreetKitUnlocked) addAll(DrawingTool.streetKitTools)
            }
            items(visibleStudioTools) { tool ->
                val unlocked = tool.isUnlocked(uiState.profile.totalStrokes, uiState.profile.activeDays)
                val progress = tool.progressFraction(uiState.profile.totalStrokes, uiState.profile.activeDays)
                val isEquipped = uiState.selectedTool == tool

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
                        .testTag("studio_tool_${tool.id}")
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
                    totalStrokes = uiState.profile.totalStrokes,
                    activeDays = uiState.profile.activeDays
                )
            }

            // Performance & Data Controls (Slow Connection Mode + Granular Toggles)
            item {
                PerformanceSettingsCard(
                    settings = uiState.performanceSettings,
                    onUpdateSettings = onUpdatePerformanceSettings
                )
            }

            // Community Safety, Guidelines, Sign Out & Delete Account Footer
            item {
                HorizontalDivider(color = LimestoneBorder)
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenArchive()
                        },
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_archive_from_studio_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.PhotoLibrary,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.archive_action),
                            color = EspressoInk
                        )
                    }

                    if (uiState.staffRole.canModerate && onOpenAdminDashboard != null) {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenAdminDashboard()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EspressoInk,
                                contentColor = LimestonePaperLight
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("open_admin_from_studio_button")
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Gavel,
                                contentDescription = null,
                                tint = OchreContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val reportCount = uiState.adminReports.size
                            Text(
                                text = if (reportCount > 0) {
                                    "${stringResource(R.string.admin_console_action)} ($reportCount)"
                                } else {
                                    stringResource(R.string.admin_console_action)
                                },
                                color = LimestonePaperLight
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenSafety()
                        },
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_safety_from_studio_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Shield,
                            contentDescription = null,
                            tint = TerracottaPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val hiddenCount = uiState.profile.blockedUserIds.size
                        Text(
                            text = if (hiddenCount > 0) {
                                "${stringResource(R.string.safety_open_action)} ($hiddenCount hidden)"
                            } else {
                                stringResource(R.string.safety_open_action)
                            },
                            color = EspressoInk
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenGuidelines()
                        },
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_guidelines_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Gavel,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.guidelines_view_action),
                            color = EspressoInk
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenPrivacyPolicy()
                        },
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_privacy_policy_from_studio_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.PrivacyTip,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.privacy_policy_action),
                            color = EspressoInk
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Logout,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_sign_out),
                            color = EspressoInk
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onRequestDeleteAccount()
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("delete_account_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.delete_account_action),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (onOpenShortcuts != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    KeyboardShortcutsTipBar(
                        onClick = {
                            onDismiss()
                            onOpenShortcuts()
                        },
                        testTag = "studio_shortcuts_tip"
                    )
                }
                if (onOpenShortcuts != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    KeyboardShortcutsTipBar(
                        onClick = {
                            onDismiss()
                            onOpenShortcuts()
                        },
                        testTag = "studio_shortcuts_tip"
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                StudioVersionFooter(
                    syncModeLabel = "Cloud",
                    slowModeEnabled = uiState.performanceSettings.isSlowConnectionMode,
                    testTag = "studio_version_footer"
                )
            }
        }
    }
}

@Composable
internal fun StudioVersionFooter(
    syncModeLabel: String,
    slowModeEnabled: Boolean,
    testTag: String
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2400L)
            copied = false
        }
    }

    val versionLabel = stringResource(
        R.string.studio_version_footer,
        BuildConfig.VERSION_NAME,
        BuildConfig.VERSION_CODE
    )
    val hintLabel = stringResource(
        if (copied) R.string.studio_version_copied else R.string.studio_version_tap_hint
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                val deviceModel = listOfNotNull(
                    Build.MANUFACTURER?.takeIf { it.isNotBlank() },
                    Build.MODEL?.takeIf { it.isNotBlank() }
                ).joinToString(" ").ifBlank { "Android" }
                val slowLabel = if (slowModeEnabled) "On" else "Off"
                val diagnostics =
                    "PubWall Android v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
                        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | " +
                        "$deviceModel | Sync: $syncModeLabel | SlowMode: $slowLabel"
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("PubWall Support Info", diagnostics))
                copied = true
            }
            .padding(vertical = 8.dp, horizontal = 12.dp)
            .testTag(testTag)
    ) {
        Text(
            text = versionLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = hintLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StudioMetricCard(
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

private enum class AtlasPlaceTab { RECENT, PINNED, SECTORS }

private fun formatRelativeMarkTime(updatedAtMs: Long, justNowLabel: String): String {
    if (updatedAtMs <= 0L) return justNowLabel
    val diffSec = ((System.currentTimeMillis() - updatedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> justNowLabel
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86400L}d ago"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallAtlasSheet(
    currentSector: Pair<Int, Int>,
    cameraX: Float,
    cameraY: Float,
    zoomPercent: Int,
    totalWallStrokes: Int,
    loadedSectorCount: Int = 0,
    sectors: List<SectorSummary>,
    savedCorners: List<SavedCorner> = emptyList(),
    recentMarks: List<RecentMarkSpot> = emptyList(),
    onDismiss: () -> Unit,
    onJumpOrigin: () -> Unit,
    onCenterArtwork: () -> Unit,
    onRandomArtwork: () -> Unit,
    onWarpToPoint: ((Float, Float) -> Unit)? = null,
    onJumpSector: (Int, Int) -> Unit,
    onJumpRecentMark: ((RecentMarkSpot) -> Unit)? = null,
    onPinRecentMark: ((RecentMarkSpot) -> Unit)? = null,
    onPinCurrentCorner: ((String) -> Unit)? = null,
    onJumpCorner: ((SavedCorner) -> Unit)? = null,
    onDeleteCorner: ((String) -> Unit)? = null,
    onShareSpot: (() -> Unit)? = null,
    onExportPostcard: (() -> Unit)? = null,
    onOpenArchive: (() -> Unit)? = null,
    onOpenShortcuts: (() -> Unit)? = null,
    onOpenSafety: (() -> Unit)? = null,
    openReportCount: Int = 0,
    onOpenAdminDashboard: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPinComposer by remember { mutableStateOf(false) }
    var pinLabelDraft by remember(currentSector) {
        mutableStateOf("Sector (${currentSector.first}, ${currentSector.second})")
    }
    var showWarpComposer by remember { mutableStateOf(false) }
    var warpXDraft by remember { mutableStateOf("") }
    var warpYDraft by remember { mutableStateOf("") }
    var warpError by remember { mutableStateOf<String?>(null) }
    val warpXFocusRequester = remember { FocusRequester() }
    val warpYFocusRequester = remember { FocusRequester() }
    val warpErrorInvalid = stringResource(R.string.atlas_warp_error)

    LaunchedEffect(showWarpComposer) {
        if (showWarpComposer) {
            delay(60L)
            runCatching { warpXFocusRequester.requestFocus() }
        }
    }

    val toggleWarpComposer = {
        showWarpComposer = !showWarpComposer
        warpError = null
        if (showWarpComposer && warpXDraft.isBlank() && warpYDraft.isBlank()) {
            warpXDraft = cameraX.roundToInt().toString()
            warpYDraft = cameraY.roundToInt().toString()
        }
    }

    val applyWarpPairIfPresent: (String) -> Boolean = { raw ->
        val pair = parseWarpInputPair(raw)
        if (pair != null) {
            warpXDraft = pair.first.toString()
            warpYDraft = pair.second.toString()
            warpError = null
            true
        } else {
            false
        }
    }

    val submitWarp = {
        val pairFromX = parseWarpInputPair(warpXDraft)
        val pairFromY = parseWarpInputPair(warpYDraft)
        if (pairFromX != null) {
            warpXDraft = pairFromX.first.toString()
            warpYDraft = pairFromX.second.toString()
        } else if (pairFromY != null) {
            warpXDraft = pairFromY.first.toString()
            warpYDraft = pairFromY.second.toString()
        }
        val parsedX = parseWarpCoordinateInt(warpXDraft)
        val parsedY = parseWarpCoordinateInt(warpYDraft)
        if (parsedX == null || parsedY == null) {
            warpError = warpErrorInvalid
        } else {
            warpError = null
            showWarpComposer = false
            onWarpToPoint?.invoke(parsedX.toFloat(), parsedY.toFloat())
            onDismiss()
        }
    }

    val canShowRecentTab = onJumpRecentMark != null || recentMarks.isNotEmpty()
    val canShowPinnedTab = onPinCurrentCorner != null || savedCorners.isNotEmpty()
    var activeTab by remember {
        mutableStateOf(
            when {
                recentMarks.isNotEmpty() -> AtlasPlaceTab.RECENT
                savedCorners.isNotEmpty() -> AtlasPlaceTab.PINNED
                else -> AtlasPlaceTab.SECTORS
            }
        )
    }
    val latestMark = recentMarks.firstOrNull()
    val showReturnToLastSketch = latestMark != null &&
        onJumpRecentMark != null &&
        hypot((latestMark.x - cameraX).toDouble(), (latestMark.y - cameraY).toDouble()) > 600.0
    val justNowLabel = stringResource(R.string.atlas_recent_just_now)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("wall_atlas_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Clean Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThinCompassEmblem(
                        modifier = Modifier.size(26.dp),
                        strokeColor = EspressoInk,
                        accentColor = TerracottaPrimary
                    )
                    Text(
                        text = stringResource(R.string.explorer_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = EspressoInk
                    )
                }
            }

            // 1. Unified Dark Espresso Telemetry + Quick Jump Hero
            item {
                Surface(
                    color = EspressoInk,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "SECTOR (${currentSector.first}, ${currentSector.second})",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp
                                    ),
                                    color = OchreContainer
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (onWarpToPoint != null) {
                                                Modifier.clickable(
                                                    onClickLabel = stringResource(R.string.atlas_coords_tap_hint),
                                                    onClick = toggleWarpComposer
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(vertical = 2.dp)
                                        .testTag("atlas_coords_warp_toggle")
                                ) {
                                    Text(
                                        text = "X ${cameraX.toInt()}  •  Y ${cameraY.toInt()}  •  $zoomPercent%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LimestonePaperLight.copy(alpha = 0.84f)
                                    )
                                    if (onWarpToPoint != null) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.atlas_coords_tap_hint),
                                            tint = OchreContainer.copy(alpha = 0.9f),
                                            modifier = Modifier
                                                .size(15.dp)
                                                .rotate(if (showWarpComposer) 180f else 0f)
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.11f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "$totalWallStrokes strokes",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = LimestonePaperLight
                                    )
                                    if (loadedSectorCount > 0) {
                                        Text(
                                            text = "$loadedSectorCount sectors loaded",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OchreContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AtlasHeroJumpButton(
                                icon = PubWallIcons.FilterCenterFocus,
                                label = stringResource(R.string.minimap_origin),
                                testTag = "atlas_jump_origin",
                                onClick = {
                                    onJumpOrigin()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                            AtlasHeroJumpButton(
                                icon = PubWallIcons.MyLocation,
                                label = stringResource(R.string.minimap_center),
                                testTag = "atlas_center_artwork",
                                onClick = {
                                    onCenterArtwork()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = 0.12f))
                            )
                            AtlasHeroJumpButton(
                                icon = PubWallIcons.Shuffle,
                                label = stringResource(R.string.minimap_random),
                                testTag = "atlas_random_artwork",
                                onClick = {
                                    onRandomArtwork()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (onWarpToPoint != null) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(Color.White.copy(alpha = 0.12f))
                                )
                                AtlasHeroJumpButton(
                                    icon = PubWallIcons.Explore,
                                    label = stringResource(R.string.atlas_warp_toggle),
                                    testTag = "atlas_warp_toggle",
                                    onClick = toggleWarpComposer,
                                    modifier = Modifier
                                        .weight(0.92f)
                                        .then(
                                            if (showWarpComposer) {
                                                Modifier.background(Color.White.copy(alpha = 0.1f))
                                            } else {
                                                Modifier
                                            }
                                        )
                                )
                            }
                        }

                        if (onWarpToPoint != null) {
                            AnimatedVisibility(visible = showWarpComposer) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.18f))
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = warpXDraft,
                                            onValueChange = { raw ->
                                                if (!applyWarpPairIfPresent(raw)) {
                                                    warpXDraft = raw
                                                    warpError = null
                                                }
                                            },
                                            prefix = {
                                                Text(
                                                    text = "X",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = OchreContainer
                                                )
                                            },
                                            singleLine = true,
                                            isError = warpError != null,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Text,
                                                imeAction = ImeAction.Next
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onNext = { runCatching { warpYFocusRequester.requestFocus() } }
                                            ),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = LimestonePaperLight,
                                                unfocusedTextColor = LimestonePaperLight,
                                                cursorColor = OchreGold,
                                                focusedBorderColor = OchreGold,
                                                unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                                                errorBorderColor = TerracottaPrimary
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(warpXFocusRequester)
                                                .testTag("atlas_warp_x_input")
                                        )
                                        OutlinedTextField(
                                            value = warpYDraft,
                                            onValueChange = { raw ->
                                                if (!applyWarpPairIfPresent(raw)) {
                                                    warpYDraft = raw
                                                    warpError = null
                                                }
                                            },
                                            prefix = {
                                                Text(
                                                    text = "Y",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = OchreContainer
                                                )
                                            },
                                            singleLine = true,
                                            isError = warpError != null,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Text,
                                                imeAction = ImeAction.Go
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onGo = { submitWarp() }
                                            ),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = LimestonePaperLight,
                                                unfocusedTextColor = LimestonePaperLight,
                                                cursorColor = OchreGold,
                                                focusedBorderColor = OchreGold,
                                                unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                                                errorBorderColor = TerracottaPrimary
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(warpYFocusRequester)
                                                .testTag("atlas_warp_y_input")
                                        )
                                        Button(
                                            onClick = submitWarp,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TerracottaPrimary,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("atlas_warp_submit_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.atlas_warp_submit),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                        }
                                    }
                                    Text(
                                        text = warpError ?: stringResource(R.string.atlas_warp_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (warpError != null) Color(0xFFF3A294) else LimestonePaperLight.copy(alpha = 0.68f)
                                    )
                                }
                            }
                        }

                        if (showReturnToLastSketch && latestMark != null && onJumpRecentMark != null) {
                            val latestSec = WallSectorMath.parseSector(latestMark.chunkId)
                            val latestSecText = if (latestSec != null) {
                                "Sector (${latestSec.first}, ${latestSec.second})"
                            } else {
                                "Last spot"
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(OchreGold.copy(alpha = 0.22f))
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        onJumpRecentMark(latestMark)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 11.dp)
                                    .testTag("atlas_return_last_sketch"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.Brush,
                                        contentDescription = null,
                                        tint = OchreContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.atlas_return_last_sketch),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = OchreContainer
                                    )
                                }
                                Text(
                                    text = "$latestSecText · ${formatRelativeMarkTime(latestMark.updatedAtMs, justNowLabel)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LimestonePaperLight.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 2. Segmented Places Header (My Marks | Pinned | Sectors) + Inline Pin Button
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canShowPinnedTab || canShowRecentTab) {
                            Surface(
                                color = LimestoneCanvas,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LimestoneBorder),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (canShowRecentTab) {
                                        AtlasSegmentTab(
                                            label = "${stringResource(R.string.atlas_tab_recent)} (${recentMarks.size})",
                                            selected = activeTab == AtlasPlaceTab.RECENT,
                                            testTag = "atlas_tab_recent",
                                            onClick = { activeTab = AtlasPlaceTab.RECENT }
                                        )
                                    }
                                    if (canShowPinnedTab) {
                                        AtlasSegmentTab(
                                            label = "${stringResource(R.string.atlas_tab_pinned)} (${savedCorners.size})",
                                            selected = activeTab == AtlasPlaceTab.PINNED,
                                            testTag = "atlas_tab_pinned",
                                            onClick = { activeTab = AtlasPlaceTab.PINNED }
                                        )
                                    }
                                    AtlasSegmentTab(
                                        label = "${stringResource(R.string.atlas_tab_sectors)} (${sectors.size})",
                                        selected = activeTab == AtlasPlaceTab.SECTORS,
                                        testTag = "atlas_tab_sectors",
                                        onClick = { activeTab = AtlasPlaceTab.SECTORS }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "${stringResource(R.string.explorer_active_sectors)} (${sectors.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = EspressoInk,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (onPinCurrentCorner != null) {
                            Surface(
                                color = if (showPinComposer) EspressoInk else LimestoneCanvas,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (showPinComposer) EspressoInk else OchreGold.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showPinComposer = !showPinComposer
                                        if (showPinComposer) {
                                            activeTab = AtlasPlaceTab.PINNED
                                        }
                                    }
                                    .testTag("atlas_pin_spot_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.BookmarkAdd,
                                        contentDescription = null,
                                        tint = if (showPinComposer) OchreContainer else OchreGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.atlas_pin_spot_short),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (showPinComposer) LimestonePaperLight else EspressoInk,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (showPinComposer && onPinCurrentCorner != null) {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = pinLabelDraft,
                                    onValueChange = { if (it.length <= 32) pinLabelDraft = it },
                                    placeholder = { Text(stringResource(R.string.atlas_pin_label_hint)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("atlas_pin_label_input")
                                )
                                Button(
                                    onClick = {
                                        onPinCurrentCorner(pinLabelDraft)
                                        showPinComposer = false
                                        activeTab = AtlasPlaceTab.PINNED
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("atlas_pin_save_button")
                                ) {
                                    Text(stringResource(R.string.atlas_pin_save))
                                }
                            }
                        }
                    }
                }
            }

            // Tab Content: My Marks OR Pinned Corners OR Active Sectors
            if (canShowRecentTab && activeTab == AtlasPlaceTab.RECENT) {
                if (recentMarks.isEmpty()) {
                    item {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.atlas_recent_marks_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(recentMarks, key = { it.id }) { mark ->
                        val sec = WallSectorMath.parseSector(mark.chunkId)
                        val title = if (sec != null) {
                            "Sector (${sec.first}, ${sec.second})"
                        } else {
                            "X ${mark.x.toInt()}, Y ${mark.y.toInt()}"
                        }
                        val tool = DrawingTool.fromId(mark.toolId)
                        val relTime = formatRelativeMarkTime(mark.updatedAtMs, justNowLabel)
                        val strokeLabel = if (mark.strokeCount == 1) "1 stroke" else "${mark.strokeCount} strokes"
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onJumpRecentMark?.invoke(mark)
                                    onDismiss()
                                }
                                .testTag("atlas_recent_mark_${mark.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TerracottaContainer.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = toolIcon(tool),
                                        contentDescription = null,
                                        tint = TerracottaPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EspressoInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$relTime · $strokeLabel · ${tool.shortName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (onPinRecentMark != null) {
                                    Surface(
                                        color = LimestonePaperLight,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                contentDescription = "Pin $title to saved corners"
                                            }
                                            .clickable { onPinRecentMark(mark) }
                                            .testTag("atlas_pin_recent_${mark.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = PubWallIcons.BookmarkAdd,
                                                contentDescription = null,
                                                tint = OchreGold,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.atlas_recent_pin_action),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = EspressoInk
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (canShowPinnedTab && activeTab == AtlasPlaceTab.PINNED) {
                if (savedCorners.isEmpty()) {
                    item {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.atlas_saved_corners_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(savedCorners, key = { it.id }) { corner ->
                        val sec = WallSectorMath.parseSector(corner.chunkId)
                        val sectorText = if (sec != null) {
                            "Sector (${sec.first}, ${sec.second})"
                        } else {
                            "X ${corner.x.toInt()}, Y ${corner.y.toInt()}"
                        }
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onJumpCorner?.invoke(corner)
                                    onDismiss()
                                }
                                .testTag("atlas_saved_corner_${corner.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OchreContainer.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PubWallIcons.Bookmark,
                                        contentDescription = null,
                                        tint = OnOchreContainer,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = corner.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EspressoInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$sectorText  •  ${(corner.zoom * 100).toInt()}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (onDeleteCorner != null) {
                                    IconButton(
                                        onClick = { onDeleteCorner(corner.id) },
                                        modifier = Modifier.testTag("atlas_delete_corner_${corner.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.atlas_remove_corner_desc),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (sectors.isEmpty()) {
                    item {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Explore,
                                    contentDescription = null,
                                    tint = TerracottaPrimary
                                )
                                Text(
                                    text = stringResource(R.string.explorer_empty_sectors),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(sectors, key = { it.chunkId }) { sector ->
                        val isCurrent = sector.cx == currentSector.first && sector.cy == currentSector.second
                        Surface(
                            color = if (isCurrent) TerracottaContainer.copy(alpha = 0.28f) else LimestoneCanvas,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) TerracottaPrimary.copy(alpha = 0.55f) else LimestoneBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onJumpSector(sector.cx, sector.cy)
                                    onDismiss()
                                }
                                .testTag("atlas_sector_${sector.chunkId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Sector (${sector.cx}, ${sector.cy})",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = "${sector.strokeCount} strokes  •  ${sector.artistCount} artist${if (sector.artistCount == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCurrent) {
                                    Surface(
                                        color = TerracottaPrimary,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.atlas_here_badge),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = LimestonePaperLight,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(R.string.atlas_warp_action),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TerracottaPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Grouped Capture & Tools Card
            val hasTools = onShareSpot != null ||
                onExportPostcard != null ||
                onOpenArchive != null ||
                onOpenShortcuts != null ||
                onOpenSafety != null ||
                onOpenAdminDashboard != null

            if (hasTools) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.atlas_tools_eyebrow),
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
                                var needsDivider = false

                                if (onShareSpot != null) {
                                    AtlasToolListRow(
                                        icon = PubWallIcons.Share,
                                        title = stringResource(R.string.atlas_share_spot_title),
                                        subtitle = stringResource(R.string.atlas_share_spot_sub),
                                        testTag = "atlas_share_spot_button",
                                        onClick = {
                                            onDismiss()
                                            onShareSpot()
                                        }
                                    )
                                    needsDivider = true
                                }

                                if (onExportPostcard != null) {
                                    if (needsDivider) {
                                        HorizontalDivider(
                                            color = LimestoneBorder.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    AtlasToolListRow(
                                        icon = PubWallIcons.PhotoCamera,
                                        iconTint = OnOchreContainer,
                                        iconContainer = OchreContainer.copy(alpha = 0.55f),
                                        title = stringResource(R.string.atlas_postcard_title),
                                        subtitle = stringResource(R.string.atlas_postcard_sub),
                                        testTag = "atlas_postcard_button",
                                        onClick = {
                                            onDismiss()
                                            onExportPostcard()
                                        }
                                    )
                                    needsDivider = true
                                }

                                if (onOpenArchive != null) {
                                    if (needsDivider) {
                                        HorizontalDivider(
                                            color = LimestoneBorder.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    AtlasToolListRow(
                                        icon = PubWallIcons.PhotoLibrary,
                                        title = stringResource(R.string.atlas_archive_title),
                                        subtitle = stringResource(R.string.atlas_archive_sub),
                                        testTag = "atlas_open_archive_button",
                                        onClick = {
                                            onDismiss()
                                            onOpenArchive()
                                        }
                                    )
                                    needsDivider = true
                                }

                                if (onOpenShortcuts != null) {
                                    if (needsDivider) {
                                        HorizontalDivider(
                                            color = LimestoneBorder.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    AtlasToolListRow(
                                        icon = PubWallIcons.Keyboard,
                                        title = stringResource(R.string.atlas_shortcuts_title),
                                        subtitle = stringResource(R.string.atlas_shortcuts_sub),
                                        trailingContent = { KeyCapChip(label = "?") },
                                        testTag = "atlas_shortcuts_button",
                                        onClick = {
                                            onDismiss()
                                            onOpenShortcuts()
                                        }
                                    )
                                    needsDivider = true
                                }

                                if (onOpenSafety != null) {
                                    if (needsDivider) {
                                        HorizontalDivider(
                                            color = LimestoneBorder.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    AtlasToolListRow(
                                        icon = PubWallIcons.Shield,
                                        iconTint = TerracottaPrimary,
                                        iconContainer = TerracottaContainer.copy(alpha = 0.45f),
                                        title = stringResource(R.string.safety_open_action),
                                        subtitle = stringResource(R.string.atlas_safety_sub),
                                        testTag = "atlas_open_safety_button",
                                        onClick = {
                                            onDismiss()
                                            onOpenSafety()
                                        }
                                    )
                                    needsDivider = true
                                }

                                if (onOpenAdminDashboard != null) {
                                    if (needsDivider) {
                                        HorizontalDivider(
                                            color = LimestoneBorder.copy(alpha = 0.75f),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                    AtlasToolListRow(
                                        icon = PubWallIcons.Gavel,
                                        iconTint = OchreContainer,
                                        iconContainer = EspressoInk,
                                        title = stringResource(R.string.admin_console_action),
                                        subtitle = stringResource(R.string.atlas_admin_sub),
                                        trailingContent = if (openReportCount > 0) {
                                            {
                                                Surface(
                                                    color = TerracottaPrimary,
                                                    shape = CircleShape
                                                ) {
                                                    Text(
                                                        text = openReportCount.toString(),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = LimestonePaperLight,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        testTag = "atlas_open_admin_button",
                                        onClick = {
                                            onDismiss()
                                            onOpenAdminDashboard()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun AtlasHeroJumpButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OchreContainer,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = LimestonePaperLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AtlasSegmentTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) EspressoInk else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) LimestonePaperLight else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun AtlasToolListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    iconTint: Color = EspressoInk,
    iconContainer: Color = LimestonePaperLight,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconContainer)
                .border(1.dp, LimestoneBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = EspressoInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailingContent != null) {
            trailingContent()
        } else {
            Icon(
                imageVector = PubWallIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private const val ATLAS_WARP_WORLD_LIMIT = 950_000

private fun clampWarpCoord(value: Double): Int =
    value.roundToInt().coerceIn(-ATLAS_WARP_WORLD_LIMIT, ATLAS_WARP_WORLD_LIMIT)

private fun parseWarpCoordinateInt(raw: String): Int? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val cleaned = trimmed
        .removePrefix("x:")
        .removePrefix("X:")
        .removePrefix("y:")
        .removePrefix("Y:")
        .trim()
    val parsed = cleaned.toDoubleOrNull() ?: return null
    if (!parsed.isFinite()) return null
    return clampWarpCoord(parsed)
}

private val WARP_PAIR_REGEX = Regex(
    "^\\s*(?:x\\s*[:=]?\\s*)?([-+]?\\d+(?:\\.\\d+)?)\\s*[,;•\\s]+\\s*(?:y\\s*[:=]?\\s*)?([-+]?\\d+(?:\\.\\d+)?)\\s*$",
    RegexOption.IGNORE_CASE
)

private fun parseWarpInputPair(raw: String): Pair<Int, Int>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.contains("x=", ignoreCase = true) && trimmed.contains("y=", ignoreCase = true)) {
        val uriCandidate = if ("://" in trimmed) {
            trimmed
        } else if (trimmed.startsWith("?")) {
            "https://pubwall.art/$trimmed"
        } else if (trimmed.contains("?")) {
            "https://$trimmed"
        } else {
            "https://pubwall.art/?$trimmed"
        }
        val uri = runCatching { Uri.parse(uriCandidate) }.getOrNull()
        val xParam = uri?.getQueryParameter("x")?.toDoubleOrNull()
        val yParam = uri?.getQueryParameter("y")?.toDoubleOrNull()
        if (xParam != null && xParam.isFinite() && yParam != null && yParam.isFinite()) {
            return clampWarpCoord(xParam) to clampWarpCoord(yParam)
        }
    }

    val match = WARP_PAIR_REGEX.matchEntire(trimmed) ?: return null
    val xVal = match.groupValues[1].toDoubleOrNull() ?: return null
    val yVal = match.groupValues[2].toDoubleOrNull() ?: return null
    if (!xVal.isFinite() || !yVal.isFinite()) return null
    return clampWarpCoord(xVal) to clampWarpCoord(yVal)
}


