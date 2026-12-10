package com.example.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ActiveWallSpace
import com.example.data.PrivateStudio
import com.example.data.StudioRole
import com.example.data.StudioSurfaceTone
import com.example.data.WallRepository
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.OnSageContainer
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSync
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.WallUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PrivateStudiosSheet(
    uiState: WallUiState,
    currentUserId: String,
    initialInviteCode: String = "",
    onDismiss: () -> Unit,
    onSelectPublicWall: () -> Unit,
    onSelectStudio: (String) -> Unit,
    onCreateStudio: (name: String, tone: StudioSurfaceTone) -> Unit,
    onJoinByInviteCode: (code: String) -> Unit,
    onUpdateStudioSettings: (
        studio: PrivateStudio,
        newName: String,
        newTone: StudioSurfaceTone,
        inviteEnabled: Boolean,
        inviteDefaultRole: StudioRole,
        regenerateCode: Boolean
    ) -> Unit,
    onUpdateMemberRole: (PrivateStudio, String, StudioRole) -> Unit,
    onRemoveMember: (PrivateStudio, String) -> Unit,
    onLeaveStudio: (PrivateStudio) -> Unit,
    onDeleteStudio: (PrivateStudio) -> Unit,
    onExportActivePng: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var managingStudioId by remember { mutableStateOf<String?>(null) }
    var newStudioName by remember { mutableStateOf("") }
    var newStudioTone by remember { mutableStateOf(StudioSurfaceTone.LIMESTONE) }
    var inviteCodeInput by remember(initialInviteCode) { mutableStateOf(initialInviteCode) }
    var confirmDeleteStudio by remember { mutableStateOf<PrivateStudio?>(null) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    val managingStudio = remember(managingStudioId, uiState.myStudios) {
        managingStudioId?.let { id -> uiState.myStudios.firstOrNull { it.id == id } }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        if (managingStudio != null) {
            StudioSettingsContent(
                studio = managingStudio,
                currentUserId = currentUserId,
                isActiveSpace = (uiState.activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.studioId == managingStudio.id,
                isBusy = uiState.isStudioActionBusy,
                copiedNotice = copiedNotice,
                onBack = { managingStudioId = null },
                onCopyInvite = { text, label ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
                    copiedNotice = "$label copied!"
                },
                onShareInvite = { studio ->
                    val link = "https://pubwall.art/?studioInvite=${studio.inviteCode}"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Join my PubWall Private Studio: ${studio.name}")
                        putExtra(Intent.EXTRA_TEXT, "Come draw in my PubWall Private Studio \"${studio.name}\".\nInvite code: ${studio.inviteCode}\n$link")
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Share Studio Invite")) }
                },
                onSaveSettings = { name, tone, enabled, role, regen ->
                    onUpdateStudioSettings(managingStudio, name, tone, enabled, role, regen)
                },
                onUpdateMemberRole = { uid, role -> onUpdateMemberRole(managingStudio, uid, role) },
                onRemoveMember = { uid -> onRemoveMember(managingStudio, uid) },
                onLeaveStudio = {
                    onLeaveStudio(managingStudio)
                    managingStudioId = null
                },
                onRequestDelete = { confirmDeleteStudio = managingStudio },
                onExportPng = {
                    val isAlreadyActive = (uiState.activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.studioId == managingStudio.id
                    if (!isAlreadyActive) {
                        onSelectStudio(managingStudio.id)
                        onDismiss()
                    } else {
                        onDismiss()
                        onExportActivePng()
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .testTag("private_studios_sheet"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Editorial Hero Card
                item {
                    Surface(
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.private_studios_eyebrow),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.8.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = TerracottaPrimary
                            )
                            Text(
                                text = stringResource(R.string.private_studios_headline),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = EspressoInk
                            )
                            Text(
                                text = stringResource(R.string.private_studios_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = EspressoInk.copy(alpha = 0.84f)
                            )
                            Text(
                                text = stringResource(R.string.private_studios_subline),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = EspressoInk
                            )
                            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.85f))
                            Text(
                                text = stringResource(R.string.private_studios_footer),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.private_studios_sustainability_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = OnSageContainer
                            )
                        }
                    }
                }

                // Active Spaces List
                item {
                    Text(
                        text = "Your Wall Spaces",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk
                    )
                }

                // Public Wall Row
                item {
                    val isPublicActive = uiState.activeSpace is ActiveWallSpace.PublicWall
                    Surface(
                        color = if (isPublicActive) TerracottaContainer.copy(alpha = 0.48f) else LimestoneCanvas,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(if (isPublicActive) 1.5.dp else 1.dp, if (isPublicActive) TerracottaPrimary else LimestoneBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) {
                                onSelectPublicWall()
                                onDismiss()
                            }
                            .semantics { selected = isPublicActive }
                            .testTag("space_option_public_wall")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(LimestonePaperLight)
                                    .border(1.dp, LimestoneBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Explore,
                                    contentDescription = null,
                                    tint = TerracottaPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.space_public_wall),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EspressoInk
                                )
                                Text(
                                    text = "Shared infinite limestone canvas · ${uiState.maxStrokesPerHour} strokes/hr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isPublicActive) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Active space",
                                    tint = TerracottaPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // Private Studios List
                items(uiState.myStudios, key = { it.id }) { studio ->
                    val isSelected = (uiState.activeSpace as? ActiveWallSpace.PrivateStudioSpace)?.studioId == studio.id
                    val role = studio.roleFor(currentUserId)
                    val tone = studio.tone
                    Surface(
                        color = if (isSelected) OchreContainer.copy(alpha = 0.42f) else LimestoneCanvas,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) OchreGold else LimestoneBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) {
                                onSelectStudio(studio.id)
                                onDismiss()
                            }
                            .semantics { selected = isSelected }
                            .testTag("space_option_studio_${studio.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(tone.backgroundArgb))
                                    .border(1.5.dp, if (tone.isDark) OchreGold else EspressoInk.copy(alpha = 0.3f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = if (tone.isDark) LimestonePaperLight else EspressoInk,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = studio.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = EspressoInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StudioBadge(
                                        text = role.label.uppercase(),
                                        container = if (role == StudioRole.OWNER) EspressoInk else SageContainer,
                                        content = if (role == StudioRole.OWNER) OchreContainer else OnSageContainer
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(tone.displayName)
                                        append(" · ${studio.memberIds.size} member${if (studio.memberIds.size == 1) "" else "s"}")
                                        if (studio.isGracePeriod) {
                                            append(" · Grace (${studio.graceDaysRemaining() ?: 90}d left)")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (studio.isGracePeriod) TerracottaPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Active studio",
                                    tint = OchreGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    copiedNotice = null
                                    managingStudioId = studio.id
                                },
                                modifier = Modifier.testTag("manage_studio_${studio.id}")
                            ) {
                                Icon(
                                    imageVector = PubWallIcons.Tune,
                                    contentDescription = "Studio settings for ${studio.name}",
                                    tint = EspressoInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Create New Studio OR Early-Access Lease Request Card
                item {
                    if (uiState.canCreateNewStudio) {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.private_studios_create_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = EspressoInk
                                    )
                                    StudioBadge(
                                        text = if (uiState.staffRole.isAdmin) "ADMIN ACCESS" else "${uiState.remainingLeaseSlots} SLOT${if (uiState.remainingLeaseSlots == 1) "" else "S"}",
                                        container = OchreContainer,
                                        content = OnOchreContainer
                                    )
                                }
                                OutlinedTextField(
                                    value = newStudioName,
                                    onValueChange = { if (it.length <= 40) newStudioName = it },
                                    label = { Text(stringResource(R.string.private_studios_name_hint)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("create_studio_name_input")
                                )
                                Text(
                                    text = stringResource(R.string.private_studios_surface_label),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = EspressoInk
                                )
                                SurfaceTonePickerRow(
                                    selected = newStudioTone,
                                    onSelect = { newStudioTone = it }
                                )
                                Button(
                                    onClick = {
                                        val finalName = newStudioName.trim().ifEmpty { "My Studio" }
                                        onCreateStudio(finalName, newStudioTone)
                                        newStudioName = ""
                                        onDismiss()
                                    },
                                    enabled = !uiState.isStudioActionBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary, contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("create_studio_submit_button")
                                ) {
                                    if (uiState.isStudioActionBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.private_studios_create_action))
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.private_studios_request_lease_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EspressoInk
                                )
                                Text(
                                    text = stringResource(R.string.private_studios_request_lease_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val mailto = Intent(
                                            Intent.ACTION_SENDTO,
                                            Uri.parse("mailto:${WallRepository.PUBLIC_CONTACT_EMAIL}?subject=PubWall%20Private%20Studio")
                                        )
                                        runCatching { context.startActivity(mailto) }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = TerracottaContainer,
                                        contentColor = EspressoInk
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("request_studio_lease_button")
                                ) {
                                    Text(stringResource(R.string.private_studios_request_lease_action))
                                }
                            }
                        }
                    }
                }

                // Join by Invite Code Card
                item {
                    Surface(
                        color = LimestoneCanvas,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, LimestoneBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.private_studios_join_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = EspressoInk
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = inviteCodeInput,
                                    onValueChange = { if (it.length <= 16) inviteCodeInput = it.uppercase() },
                                    label = { Text(stringResource(R.string.private_studios_join_hint)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("join_studio_code_input")
                                )
                                Button(
                                    onClick = {
                                        if (inviteCodeInput.trim().length >= 6) {
                                            onJoinByInviteCode(inviteCodeInput.trim())
                                            inviteCodeInput = ""
                                            onDismiss()
                                        }
                                    },
                                    enabled = !uiState.isStudioActionBusy && inviteCodeInput.trim().length >= 6,
                                    colors = ButtonDefaults.buttonColors(containerColor = EspressoInk, contentColor = LimestonePaperLight),
                                    modifier = Modifier.testTag("join_studio_submit_button")
                                ) {
                                    Text(stringResource(R.string.private_studios_join_action))
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    confirmDeleteStudio?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteStudio = null },
            containerColor = LimestonePaperLight,
            title = { Text("Delete \"${target.name}\"?", color = EspressoInk) },
            text = {
                Text(
                    text = "This permanently removes this Private Studio, its invite code, and your access. Export a PNG postcard first if you want to keep a copy.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStudio(target)
                        confirmDeleteStudio = null
                        managingStudioId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_delete_studio_button")
                ) {
                    Text("Delete Studio")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteStudio = null }) {
                    Text(stringResource(R.string.action_cancel), color = EspressoInk)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioSettingsContent(
    studio: PrivateStudio,
    currentUserId: String,
    isActiveSpace: Boolean,
    isBusy: Boolean,
    copiedNotice: String?,
    onBack: () -> Unit,
    onCopyInvite: (text: String, label: String) -> Unit,
    onShareInvite: (PrivateStudio) -> Unit,
    onSaveSettings: (String, StudioSurfaceTone, Boolean, StudioRole, Boolean) -> Unit,
    onUpdateMemberRole: (String, StudioRole) -> Unit,
    onRemoveMember: (String) -> Unit,
    onLeaveStudio: () -> Unit,
    onRequestDelete: () -> Unit,
    onExportPng: () -> Unit
) {
    val isOwner = studio.isOwner(currentUserId)
    var editName by remember(studio.id, studio.name) { mutableStateOf(studio.name) }
    var editTone by remember(studio.id, studio.surfaceTone) { mutableStateOf(studio.tone) }
    var inviteEnabled by remember(studio.id, studio.inviteEnabled) { mutableStateOf(studio.inviteEnabled) }
    var inviteRole by remember(studio.id, studio.inviteDefaultRole) { mutableStateOf(studio.defaultInviteRole) }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("studio_settings_panel"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack, modifier = Modifier.testTag("studio_settings_back_button")) {
                    Text("← All Spaces", color = TerracottaPrimary)
                }
                StudioBadge(
                    text = if (studio.isGracePeriod) "90D GRACE" else studio.roleFor(currentUserId).label.uppercase(),
                    container = if (studio.isGracePeriod) TerracottaContainer else OchreContainer,
                    content = EspressoInk
                )
            }
            Text(
                text = studio.name,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif),
                color = EspressoInk
            )
            if (copiedNotice != null) {
                Text(text = copiedNotice, style = MaterialTheme.typography.labelSmall, color = SageSync)
            }
        }

        // Export PNG Card (always available, especially during 90-day grace!)
        item {
            FilledTonalButton(
                onClick = onExportPng,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = OchreContainer, contentColor = EspressoInk),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_export_png_button")
            ) {
                Icon(PubWallIcons.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isActiveSpace) "Export Studio Artwork (PNG)" else "Enter Studio to Export PNG")
            }
        }

        if (isOwner) {
            val isEditable = !studio.isGracePeriod
            item {
                Surface(
                    color = LimestoneCanvas,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, LimestoneBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Studio Name & Surface", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = EspressoInk)
                        if (studio.isGracePeriod) {
                            Text(
                                text = "Read-only 90-day grace period (${studio.graceDaysRemaining() ?: 90}d left). Export artwork or reactivate your lease to edit settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TerracottaPrimary
                            )
                        }
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { if (it.length <= 40) editName = it },
                            label = { Text("Studio name") },
                            singleLine = true,
                            enabled = isEditable && !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("studio_edit_name_input")
                        )
                        SurfaceTonePickerRow(
                            selected = editTone,
                            enabled = isEditable && !isBusy,
                            onSelect = { editTone = it }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Invite Link & Code", style = MaterialTheme.typography.titleSmall, color = EspressoInk)
                                Text("Let invited artists join with your secret code.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = inviteEnabled,
                                onCheckedChange = { inviteEnabled = it },
                                enabled = isEditable && !isBusy,
                                modifier = Modifier
                                    .semantics { contentDescription = "Enable studio invite link and code" }
                                    .testTag("studio_invite_enabled_switch")
                            )
                        }
                        if (inviteEnabled) {
                            Surface(
                                color = LimestonePaperLight,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = studio.inviteCode.ifBlank { "Saving…" },
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = EspressoInk
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { onCopyInvite(studio.inviteCode, "Invite code") },
                                            modifier = Modifier.testTag("studio_copy_code_button")
                                        ) { Text("Copy", color = TerracottaPrimary) }
                                        IconButton(
                                            onClick = { onShareInvite(studio) },
                                            modifier = Modifier.testTag("studio_share_invite_button")
                                        ) {
                                            Icon(PubWallIcons.Share, contentDescription = "Share invite link", tint = EspressoInk, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { onSaveSettings(editName, editTone, true, inviteRole, true) },
                                            enabled = isEditable && !isBusy,
                                            modifier = Modifier.testTag("studio_regen_code_button")
                                        ) {
                                            Icon(PubWallIcons.Sync, contentDescription = "Regenerate code", tint = EspressoInk, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(StudioRole.COLLABORATOR, StudioRole.VISITOR).forEach { r ->
                                    val sel = inviteRole == r
                                    Surface(
                                        onClick = { inviteRole = r },
                                        enabled = isEditable && !isBusy,
                                        shape = RoundedCornerShape(50),
                                        color = if (sel) EspressoInk else LimestonePaperLight,
                                        border = BorderStroke(1.dp, if (sel) EspressoInk else LimestoneBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .semantics {
                                                role = Role.RadioButton
                                                selected = sel
                                            }
                                            .testTag("studio_default_role_${r.id}")
                                    ) {
                                        Text(
                                            text = if (r == StudioRole.COLLABORATOR) "Join as Collaborator" else "Join as Visitor",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (sel) LimestonePaperLight else EspressoInk,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { onSaveSettings(editName, editTone, inviteEnabled, inviteRole, false) },
                            enabled = isEditable && !isBusy && editName.trim().isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("studio_save_settings_button")
                        ) {
                            Text("Save Studio Settings")
                        }
                    }
                }
            }
        }

        // Members list
        item {
            Text(
                text = "Members (${studio.memberIds.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = EspressoInk
            )
        }
        items(studio.memberIds, key = { it }) { uid ->
            val role = studio.roleFor(uid)
            val displayName = studio.memberNames[uid]?.ifBlank { null }
                ?: if (uid == studio.ownerId) studio.ownerName else "Studio Artist"
            Surface(
                color = LimestoneCanvas,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LimestoneBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleSmall, color = EspressoInk)
                        Text(role.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (isOwner && uid != studio.ownerId) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val nextRole = if (role == StudioRole.COLLABORATOR) StudioRole.VISITOR else StudioRole.COLLABORATOR
                            TextButton(
                                onClick = { onUpdateMemberRole(uid, nextRole) },
                                enabled = !studio.isGracePeriod && !isBusy
                            ) {
                                Text(if (nextRole == StudioRole.COLLABORATOR) "Make Editor" else "Make Visitor", color = EspressoInk)
                            }
                            TextButton(
                                onClick = { onRemoveMember(uid) },
                                enabled = !isBusy
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            if (isOwner) {
                OutlinedButton(
                    onClick = onRequestDelete,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().testTag("studio_delete_button")
                ) {
                    Icon(PubWallIcons.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Private Studio", color = MaterialTheme.colorScheme.error)
                }
            } else {
                OutlinedButton(
                    onClick = onLeaveStudio,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().testTag("studio_leave_button")
                ) {
                    Text("Leave Studio", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SurfaceTonePickerRow(
    selected: StudioSurfaceTone,
    onSelect: (StudioSurfaceTone) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioSurfaceTone.entries.forEach { tone ->
            val isSelected = selected == tone
            Surface(
                onClick = { onSelect(tone) },
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                color = Color(tone.backgroundArgb),
                border = BorderStroke(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) TerracottaPrimary else LimestoneBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .semantics {
                        role = Role.RadioButton
                        this.selected = isSelected
                        contentDescription = "${tone.displayName} surface tone"
                    }
                    .testTag("studio_tone_${tone.id}")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                    Text(
                        text = tone.displayName.substringAfterLast(" "),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (tone.isDark) LimestonePaperLight else EspressoInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioBadge(text: String, container: Color, content: Color) {
    Surface(color = container, shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
