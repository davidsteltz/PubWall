package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import com.example.ui.theme.PubWallIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ArtistWallEntry
import com.example.data.ReportReason
import com.example.data.WallSectorMath
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaPrimary

@Composable
fun CommunityGuidelinesDialog(
    requireAcceptance: Boolean,
    onAccept: () -> Unit,
    onDismissOrSignOut: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!requireAcceptance) onDismissOrSignOut()
        },
        properties = DialogProperties(
            dismissOnBackPress = !requireAcceptance,
            dismissOnClickOutside = !requireAcceptance
        ),
        containerColor = LimestonePaperLight,
        icon = {
            Icon(
                imageVector = PubWallIcons.Gavel,
                contentDescription = null,
                tint = TerracottaPrimary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.guidelines_title),
                style = MaterialTheme.typography.titleLarge,
                color = EspressoInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.guidelines_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GuidelineBullet(text = stringResource(R.string.guidelines_rule_respect))
                GuidelineBullet(text = stringResource(R.string.guidelines_rule_pace))
                GuidelineBullet(text = stringResource(R.string.guidelines_rule_safety))
            }
        },
        confirmButton = {
            Button(
                onClick = if (requireAcceptance) onAccept else onDismissOrSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                modifier = Modifier.testTag("guidelines_accept_button")
            ) {
                Text(
                    text = if (requireAcceptance) {
                        stringResource(R.string.guidelines_accept)
                    } else {
                        stringResource(R.string.action_close)
                    },
                    color = LimestonePaperLight
                )
            }
        },
        dismissButton = if (requireAcceptance) {
            {
                TextButton(
                    onClick = onDismissOrSignOut,
                    modifier = Modifier.testTag("guidelines_sign_out_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_sign_out),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            null
        }
    )
}

@Composable
private fun GuidelineBullet(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = SageSync,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = EspressoInk
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallSafetySheet(
    artistsOnWall: List<ArtistWallEntry>,
    blockedUserIds: List<String>,
    isSubmittingReport: Boolean,
    onDismiss: () -> Unit,
    onLocateArtist: (ArtistWallEntry) -> Unit,
    onBlockArtist: (userId: String, authorName: String) -> Unit,
    onUnblockArtist: (userId: String) -> Unit,
    onSubmitReport: (
        entry: ArtistWallEntry,
        reason: ReportReason,
        details: String,
        alsoBlock: Boolean
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var reportTarget by remember { mutableStateOf<ArtistWallEntry?>(null) }
    var blockTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = PubWallIcons.Shield,
                        contentDescription = null,
                        tint = TerracottaPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.safety_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                        Text(
                            text = stringResource(R.string.safety_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.safety_artists_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = EspressoInk
                )
            }

            if (artistsOnWall.isEmpty()) {
                item {
                    Surface(
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.safety_no_other_artists),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(artistsOnWall, key = { it.userId }) { entry ->
                    val displayName = entry.authorName.ifBlank { "Wall Artist" }
                    val sectorPair = WallSectorMath.parseSector(entry.latestChunkId)
                    val sectorLabel = if (sectorPair != null) {
                        "Sector (${sectorPair.first}, ${sectorPair.second})"
                    } else {
                        entry.latestChunkId
                    }
                    Surface(
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("safety_artist_${entry.userId}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Live miniature preview of this artist's actual drawings
                                ArtistArtworkThumbnail(
                                    strokes = entry.previewStrokes,
                                    onClick = {
                                        onDismiss()
                                        onLocateArtist(entry)
                                    }
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EspressoInk
                                        )
                                        if (entry.isInCurrentSector) {
                                            Surface(
                                                color = SageContainer,
                                                shape = RoundedCornerShape(50)
                                            ) {
                                                Text(
                                                    text = "NEARBY",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EspressoInk,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${entry.strokeCount} stroke${if (entry.strokeCount == 1) "" else "s"}  •  $sectorLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onLocateArtist(entry)
                                        },
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                                        modifier = Modifier.testTag("locate_artist_${entry.userId}")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.safety_locate_action),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = TerracottaPrimary
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.7f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { reportTarget = entry.copy(authorName = displayName) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("report_artist_${entry.userId}")
                                ) {
                                    Text(
                                        text = stringResource(R.string.safety_report_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "·",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { blockTarget = entry.userId to displayName },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("block_artist_${entry.userId}")
                                ) {
                                    Text(
                                        text = stringResource(R.string.safety_block_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = LimestoneBorder)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${stringResource(R.string.safety_blocked_section)} (${blockedUserIds.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = EspressoInk
                )
            }

            if (blockedUserIds.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.safety_no_blocked_artists),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(blockedUserIds, key = { it }) { blockedId ->
                    Surface(
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hidden Artist (${blockedId.take(8)}…)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EspressoInk
                            )
                            TextButton(
                                onClick = { onUnblockArtist(blockedId) },
                                modifier = Modifier.testTag("unblock_artist_$blockedId")
                            ) {
                                Text(
                                    text = stringResource(R.string.safety_unblock_action),
                                    color = TerracottaPrimary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    reportTarget?.let { target ->
        ReportArtworkDialog(
            entry = target,
            isSubmitting = isSubmittingReport,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details, alsoBlock ->
                onSubmitReport(target, reason, details, alsoBlock)
                reportTarget = null
            }
        )
    }

    blockTarget?.let { (uid, name) ->
        ConfirmBlockArtistDialog(
            artistName = name,
            onDismiss = { blockTarget = null },
            onConfirm = {
                onBlockArtist(uid, name)
                blockTarget = null
            }
        )
    }
}

@Composable
internal fun ConfirmBlockArtistDialog(
    artistName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val safeName = artistName.ifBlank { "Wall Artist" }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LimestonePaperLight,
        title = {
            Text(
                text = stringResource(R.string.safety_block_confirm_title, safeName),
                color = EspressoInk
            )
        },
        text = {
            Text(
                text = stringResource(R.string.safety_block_confirm_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EspressoInk),
                modifier = Modifier.testTag("confirm_block_artist_button")
            ) {
                Text(
                    text = stringResource(R.string.safety_block_confirm_action),
                    color = LimestonePaperLight
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_block_artist_button")
            ) {
                Text(stringResource(R.string.action_cancel), color = EspressoInk)
            }
        }
    )
}

@Composable
private fun ArtistArtworkThumbnail(
    strokes: List<com.example.data.WallStroke>,
    onClick: () -> Unit
) {
    Surface(
        color = LimestonePaperLight,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = Modifier
            .size(72.dp)
            .clickable(onClick = onClick)
    ) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(6.dp)
        ) {
            if (strokes.isEmpty()) return@Canvas
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            for (s in strokes) {
                minX = minOf(minX, s.minX)
                minY = minOf(minY, s.minY)
                maxX = maxOf(maxX, s.maxX)
                maxY = maxOf(maxY, s.maxY)
            }
            val spanW = (maxX - minX).coerceAtLeast(24.0)
            val spanH = (maxY - minY).coerceAtLeast(24.0)
            val scale = minOf(size.width / spanW.toFloat(), size.height / spanH.toFloat())
            val offsetX = (size.width - spanW.toFloat() * scale) * 0.5f
            val offsetY = (size.height - spanH.toFloat() * scale) * 0.5f

            for (s in strokes) {
                val count = minOf(s.pointsX.size, s.pointsY.size)
                if (count == 0) continue
                val strokeColor = com.example.data.AtelierPalette.colorFromArgb(s.colorArgb)
                    .copy(alpha = s.opacity.toFloat().coerceIn(0.45f, 1f))
                val widthPx = (s.strokeWidth.toFloat() * scale).coerceIn(1.6f, 6f)
                if (count == 1) {
                    val px = offsetX + (s.pointsX[0] - minX).toFloat() * scale
                    val py = offsetY + (s.pointsY[0] - minY).toFloat() * scale
                    drawCircle(color = strokeColor, radius = widthPx * 0.6f, center = androidx.compose.ui.geometry.Offset(px, py))
                } else {
                    val path = androidx.compose.ui.graphics.Path()
                    for (i in 0 until count) {
                        val px = offsetX + (s.pointsX[i] - minX).toFloat() * scale
                        val py = offsetY + (s.pointsY[i] - minY).toFloat() * scale
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(
                        path = path,
                        color = strokeColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = widthPx,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReportArtworkDialog(
    entry: ArtistWallEntry,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (reason: ReportReason, details: String, alsoBlock: Boolean) -> Unit
) {
    var selectedReason by remember { mutableStateOf(ReportReason.SPAM_OR_VANDALISM) }
    var details by remember { mutableStateOf("") }
    var alsoBlock by remember { mutableStateOf(true) }
    val displayName = entry.authorName.ifBlank { "Wall Artist" }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = LimestonePaperLight,
        title = {
            Text(
                text = "${stringResource(R.string.safety_report_dialog_title)} · $displayName",
                style = MaterialTheme.typography.titleLarge,
                color = EspressoInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportReason.entries.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReason = reason }
                            .padding(vertical = 2.dp)
                            .testTag("report_reason_${reason.id}")
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            colors = RadioButtonDefaults.colors(selectedColor = TerracottaPrimary)
                        )
                        Text(
                            text = reason.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = EspressoInk
                        )
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 300) details = it },
                    label = { Text(stringResource(R.string.safety_report_details_hint)) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_details_input")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { alsoBlock = !alsoBlock }
                ) {
                    Checkbox(
                        checked = alsoBlock,
                        onCheckedChange = { alsoBlock = it },
                        colors = CheckboxDefaults.colors(checkedColor = TerracottaPrimary)
                    )
                    Text(
                        text = stringResource(R.string.safety_report_also_block),
                        style = MaterialTheme.typography.bodySmall,
                        color = EspressoInk
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details, alsoBlock) },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary),
                modifier = Modifier.testTag("submit_report_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text(
                        text = stringResource(R.string.safety_report_submit),
                        color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text(stringResource(R.string.action_cancel), color = EspressoInk)
            }
        }
    )
}

@Composable
fun DeleteAccountConfirmDialog(
    isDeleting: Boolean,
    requiresPasswordReauth: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirmDelete: (password: String) -> Unit
) {
    var passwordDraft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        containerColor = LimestonePaperLight,
        icon = {
            Icon(
                imageVector = PubWallIcons.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.delete_account_title),
                style = MaterialTheme.typography.titleLarge,
                color = EspressoInk
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.delete_account_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (requiresPasswordReauth) {
                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text(stringResource(R.string.delete_account_password_label)) },
                        placeholder = { Text(stringResource(R.string.delete_account_password_placeholder)) },
                        singleLine = true,
                        enabled = !isDeleting,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_password_input")
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(passwordDraft) },
                enabled = !isDeleting && (!requiresPasswordReauth || passwordDraft.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_delete_account_button")
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text(
                        text = stringResource(R.string.delete_account_confirm),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
                modifier = Modifier.testTag("cancel_delete_account_button")
            ) {
                Text(stringResource(R.string.action_cancel), color = EspressoInk)
            }
        }
    )
}
