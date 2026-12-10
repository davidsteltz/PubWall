package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ArtistAlertStatus
import com.example.data.MAX_EXTRA_HOURLY_QUOTA
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.MAX_STUDIO_LEASE_SLOTS
import com.example.data.PrivateStudio
import com.example.data.StaffMember
import com.example.data.StaffRole
import com.example.data.StudioLeaseStatus
import com.example.data.UserProfile
import com.example.data.WallReportItem
import com.example.data.WallRepository
import com.example.data.WallSectorMath
import com.example.data.WallStroke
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

private enum class AdminConsoleTab {
    REPORTS,
    ARTISTS,
    STAFF
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardSheet(
    currentUserId: String,
    staffRole: StaffRole,
    currentHourBucket: Long,
    reports: List<WallReportItem>,
    artists: List<UserProfile>,
    staffMembers: List<StaffMember>,
    allStrokes: List<WallStroke>,
    artistAlertStatus: ArtistAlertStatus?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onJumpToReport: (WallReportItem) -> Unit,
    onResolveReport: (report: WallReportItem, alsoDeleteStroke: Boolean) -> Unit,
    onLocateArtist: (userId: String) -> Unit,
    onPurgeArtistStrokes: (userId: String, artistName: String) -> Unit,
    onAdjustUserExtraQuota: (userId: String, newExtraQuota: Long, artistName: String) -> Unit,
    onRefillUserHour: (userId: String, artistName: String) -> Unit,
    onSetUserStaffRole: (userId: String, artistName: String, role: StaffRole) -> Unit,
    onRefreshAlertStatus: () -> Unit,
    privateStudios: List<PrivateStudio> = emptyList(),
    onSetUserLeaseSlots: (userId: String, newSlots: Long, artistName: String) -> Unit = { _, _, _ -> },
    onSetStudioLeaseStatus: (PrivateStudio, StudioLeaseStatus) -> Unit = { _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableStateOf(if (reports.isNotEmpty()) AdminConsoleTab.REPORTS else AdminConsoleTab.ARTISTS) }
    var artistSearch by remember { mutableStateOf("") }
    var purgeTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val staffByUid = remember(staffMembers) {
        staffMembers.associateBy { it.userId.ifBlank { it.id } }
    }
    val strokesByUser = remember(allStrokes) {
        allStrokes.groupBy { it.userId }
    }
    val filteredArtists = remember(artists, artistSearch) {
        val q = artistSearch.trim().lowercase()
        if (q.isEmpty()) artists
        else artists.filter { p ->
            p.artistName.lowercase().contains(q) || p.userId.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("admin_dashboard_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.admin_console_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                        Text(
                            text = stringResource(R.string.admin_console_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = if (staffRole.isAdmin) EspressoInk else TerracottaPrimary,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = stringResource(
                                if (staffRole.isAdmin) R.string.admin_role_super else R.string.admin_role_mod
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (staffRole.isAdmin) OchreContainer else LimestonePaperLight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Summary Stat Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminStatTile(
                        label = "REPORTS",
                        value = reports.size.toString(),
                        accent = if (reports.isNotEmpty()) TerracottaPrimary else SageSync,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatTile(
                        label = "ARTISTS",
                        value = artists.size.toString(),
                        accent = EspressoInk,
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatTile(
                        label = "STAFF",
                        value = (staffMembers.size + 1).toString(),
                        accent = OchreGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Tab Switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminTabPill(
                        label = "Reports (${reports.size})",
                        selected = activeTab == AdminConsoleTab.REPORTS,
                        testTag = "admin_tab_reports",
                        onClick = { activeTab = AdminConsoleTab.REPORTS },
                        modifier = Modifier.weight(1f)
                    )
                    AdminTabPill(
                        label = "Quotas (${artists.size})",
                        selected = activeTab == AdminConsoleTab.ARTISTS,
                        testTag = "admin_tab_artists",
                        onClick = { activeTab = AdminConsoleTab.ARTISTS },
                        modifier = Modifier.weight(1f)
                    )
                    AdminTabPill(
                        label = "Studios & Staff",
                        selected = activeTab == AdminConsoleTab.STAFF,
                        testTag = "admin_tab_staff",
                        onClick = {
                            activeTab = AdminConsoleTab.STAFF
                            if (staffRole.isAdmin) onRefreshAlertStatus()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (activeTab) {
                AdminConsoleTab.REPORTS -> {
                    if (reports.isEmpty()) {
                        item {
                            Surface(
                                color = SageContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, SageSync.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = SageSync,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "All clear — no open community reports right now.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnSageContainer
                                    )
                                }
                            }
                        }
                    } else {
                        items(reports, key = { it.id }) { report ->
                            val sectorPair = WallSectorMath.parseSector(report.chunkId)
                            val sectorLabel = if (sectorPair != null) {
                                "Sector (${sectorPair.first}, ${sectorPair.second})"
                            } else {
                                report.chunkId
                            }
                            Surface(
                                color = LimestoneCanvas,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, TerracottaPrimary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_report_${report.id}")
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
                                        Surface(
                                            color = TerracottaContainer,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = report.reportReason.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = EspressoInk,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = sectorLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Text(
                                        text = "Artist: ${report.reportedAuthorName.ifBlank { "Wall Artist" }}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = EspressoInk
                                    )
                                    if (report.details.isNotBlank()) {
                                        Text(
                                            text = "\"${report.details}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Stroke ${report.strokeId.take(12)}… · UID ${report.reportedUserId.take(8)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.7f))

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onDismiss()
                                                onJumpToReport(report)
                                            },
                                            border = BorderStroke(1.dp, LimestoneBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("admin_jump_report_${report.id}")
                                        ) {
                                            Text("Jump to Spot", style = MaterialTheme.typography.labelMedium, color = EspressoInk)
                                        }
                                        Button(
                                            onClick = { onResolveReport(report, true) },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("admin_delete_resolve_${report.id}")
                                        ) {
                                            Text("Delete Stroke & Resolve", style = MaterialTheme.typography.labelMedium)
                                        }
                                        TextButton(
                                            onClick = { onResolveReport(report, false) },
                                            enabled = !isBusy,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("admin_dismiss_report_${report.id}")
                                        ) {
                                            Text("Dismiss", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminConsoleTab.ARTISTS -> {
                    item {
                        OutlinedTextField(
                            value = artistSearch,
                            onValueChange = { if (it.length <= 60) artistSearch = it },
                            label = { Text(stringResource(R.string.admin_search_artists_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_artist_search_input")
                        )
                    }

                    if (filteredArtists.isEmpty()) {
                        item {
                            Text(
                                text = "No matching artists found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(filteredArtists, key = { it.userId.ifBlank { it.id } }) { artist ->
                            val uid = artist.userId.ifBlank { artist.id }
                            val isSelf = uid == currentUserId
                            val delegatedRole = staffByUid[uid]?.staffRole ?: StaffRole.NONE
                            val used = artist.effectiveStrokesInBucket(currentHourBucket)
                            val maxHr = artist.maxStrokesPerHour
                            val bonus = artist.extraHourlyQuota.coerceIn(0L, MAX_EXTRA_HOURLY_QUOTA.toLong())
                            val liveCount = strokesByUser[uid]?.size ?: 0

                            Surface(
                                color = if (isSelf) OchreContainer.copy(alpha = 0.25f) else LimestoneCanvas,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    width = if (isSelf) 1.5.dp else 1.dp,
                                    color = if (isSelf) OchreGold else LimestoneBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_artist_card_$uid")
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = artist.artistName.ifBlank { "Wall Artist" },
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = EspressoInk
                                            )
                                            if (isSelf) {
                                                RoleChip(text = "YOU", container = OchreContainer, content = OnOchreContainer)
                                            }
                                            if (delegatedRole == StaffRole.ADMIN) {
                                                RoleChip(text = "ADMIN", container = EspressoInk, content = OchreContainer)
                                            } else if (delegatedRole == StaffRole.MODERATOR) {
                                                RoleChip(text = "MOD", container = TerracottaPrimary, content = LimestonePaperLight)
                                            }
                                        }
                                        Text(
                                            text = "$used/$maxHr hr",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (bonus > 0L) TerracottaPrimary else EspressoInk
                                        )
                                    }

                                    Text(
                                        text = buildString {
                                            append("${artist.totalStrokes} total strokes")
                                            if (bonus > 0L) append("  •  +$bonus/hr bonus")
                                            append("  •  UID ${uid.take(8)}…")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    // Admin-Only Quota Boost & Refill Controls (works for self & any artist!)
                                    if (staffRole.isAdmin) {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            QuotaStepButton(
                                                label = "+15",
                                                testTag = "admin_quota_plus15_$uid",
                                                onClick = { onAdjustUserExtraQuota(uid, bonus + 15L, artist.artistName) }
                                            )
                                            QuotaStepButton(
                                                label = "+30",
                                                testTag = "admin_quota_plus30_$uid",
                                                onClick = { onAdjustUserExtraQuota(uid, bonus + 30L, artist.artistName) }
                                            )
                                            QuotaStepButton(
                                                label = "+100",
                                                testTag = "admin_quota_plus100_$uid",
                                                onClick = { onAdjustUserExtraQuota(uid, bonus + 100L, artist.artistName) }
                                            )
                                            if (bonus > 0L) {
                                                QuotaStepButton(
                                                    label = "Base ($MAX_STROKES_PER_HOUR)",
                                                    testTag = "admin_quota_reset_$uid",
                                                    onClick = { onAdjustUserExtraQuota(uid, 0L, artist.artistName) }
                                                )
                                            }
                                            if (used > 0) {
                                                FilledTonalButton(
                                                    onClick = { onRefillUserHour(uid, artist.artistName) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 40.dp)
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("admin_quota_refill_$uid")
                                                ) {
                                                    Text("Refill Hr", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                        val leaseSlots = artist.studioLeaseSlots.coerceIn(0L, MAX_STUDIO_LEASE_SLOTS.toLong())
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            RoleChip(
                                                text = "STUDIOS: $leaseSlots",
                                                container = if (leaseSlots > 0L) SageContainer else LimestonePaperLight,
                                                content = if (leaseSlots > 0L) OnSageContainer else EspressoInk
                                            )
                                            if (leaseSlots > 0L) {
                                                QuotaStepButton(
                                                    label = "-1 Lease",
                                                    testTag = "admin_lease_minus_$uid",
                                                    onClick = { onSetUserLeaseSlots(uid, leaseSlots - 1L, artist.artistName) }
                                                )
                                            }
                                            QuotaStepButton(
                                                label = "+1 Lease",
                                                testTag = "admin_lease_plus1_$uid",
                                                onClick = { onSetUserLeaseSlots(uid, leaseSlots + 1L, artist.artistName) }
                                            )
                                            QuotaStepButton(
                                                label = "+3 Leases",
                                                testTag = "admin_lease_plus3_$uid",
                                                onClick = { onSetUserLeaseSlots(uid, leaseSlots + 3L, artist.artistName) }
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.65f))

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (liveCount > 0) {
                                            TextButton(
                                                onClick = {
                                                    onDismiss()
                                                    onLocateArtist(uid)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("admin_locate_artist_$uid")
                                            ) {
                                                Text("Locate ($liveCount)", style = MaterialTheme.typography.labelMedium, color = TerracottaPrimary)
                                            }
                                        }
                                        TextButton(
                                            onClick = { purgeTarget = uid to artist.artistName },
                                            enabled = !isBusy,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("admin_purge_artist_$uid")
                                        ) {
                                            Text(
                                                "Delete Strokes",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        if (staffRole.isAdmin && !isSelf) {
                                            when (delegatedRole) {
                                                StaffRole.NONE -> {
                                                    TextButton(
                                                        onClick = { onSetUserStaffRole(uid, artist.artistName, StaffRole.MODERATOR) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("admin_make_mod_$uid")
                                                    ) {
                                                        Text("Make Mod", style = MaterialTheme.typography.labelMedium, color = EspressoInk)
                                                    }
                                                }
                                                StaffRole.MODERATOR -> {
                                                    TextButton(
                                                        onClick = { onSetUserStaffRole(uid, artist.artistName, StaffRole.ADMIN) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("admin_make_admin_$uid")
                                                    ) {
                                                        Text("Promote Admin", style = MaterialTheme.typography.labelMedium, color = EspressoInk)
                                                    }
                                                    TextButton(
                                                        onClick = { onSetUserStaffRole(uid, artist.artistName, StaffRole.NONE) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("admin_revoke_staff_$uid")
                                                    ) {
                                                        Text("Revoke Mod", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                                StaffRole.ADMIN -> {
                                                    TextButton(
                                                        onClick = { onSetUserStaffRole(uid, artist.artistName, StaffRole.NONE) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("admin_revoke_staff_$uid")
                                                    ) {
                                                        Text("Revoke Admin", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AdminConsoleTab.STAFF -> {
                    if (staffRole.isAdmin) {
                        item {
                            Text(
                                text = "Private Studios (${privateStudios.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = EspressoInk
                            )
                        }
                        if (privateStudios.isEmpty()) {
                            item {
                                Text(
                                    text = "No Private Studios created yet. Grant lease slots in the Quotas tab or open one from the Space Switcher.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(privateStudios, key = { "admin_studio_${it.id}" }) { studio ->
                                Surface(
                                    color = LimestoneCanvas,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (studio.isGracePeriod) TerracottaPrimary.copy(alpha = 0.55f) else LimestoneBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_private_studio_${studio.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = studio.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = EspressoInk
                                                )
                                                RoleChip(
                                                    text = if (studio.isGracePeriod) "90D GRACE" else "ACTIVE",
                                                    container = if (studio.isGracePeriod) TerracottaContainer else SageContainer,
                                                    content = if (studio.isGracePeriod) EspressoInk else OnSageContainer
                                                )
                                            }
                                            Text(
                                                text = "Owner: ${studio.ownerName} · ${studio.memberIds.size} member(s) · ${studio.tone.displayName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val next = if (studio.isGracePeriod) StudioLeaseStatus.ACTIVE else StudioLeaseStatus.GRACE
                                                onSetStudioLeaseStatus(studio, next)
                                            },
                                            modifier = Modifier.testTag("admin_toggle_lease_${studio.id}")
                                        ) {
                                            Text(
                                                text = if (studio.isGracePeriod) "Reactivate" else "Start Grace",
                                                color = if (studio.isGracePeriod) SageSync else TerracottaPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item { HorizontalDivider(color = LimestoneBorder) }
                    }
                    item {
                        Text(
                            text = "Staff Roster",
                            style = MaterialTheme.typography.titleMedium,
                            color = EspressoInk
                        )
                    }
                    item {
                        Surface(
                            color = EspressoInk,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = WallRepository.PUBLIC_CONTACT_EMAIL,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = LimestonePaperLight
                                    )
                                    Text(
                                        text = "Primary Owner · Permanent Super Admin",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LimestonePaperLight.copy(alpha = 0.78f)
                                    )
                                }
                                RoleChip(text = "OWNER", container = OchreContainer, content = OnOchreContainer)
                            }
                        }
                    }

                    if (staffMembers.isEmpty()) {
                        item {
                            Text(
                                text = "No delegated moderators or co-admins yet. Use the Quotas tab to appoint any artist as a Moderator or Admin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(staffMembers, key = { it.userId.ifBlank { it.id } }) { member ->
                            val uid = member.userId.ifBlank { member.id }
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = member.artistName.ifBlank { "Staff Member" },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = EspressoInk
                                            )
                                            RoleChip(
                                                text = member.staffRole.label.uppercase(),
                                                container = if (member.staffRole.isAdmin) EspressoInk else TerracottaPrimary,
                                                content = LimestonePaperLight
                                            )
                                        }
                                        Text(
                                            text = "UID ${uid.take(10)}…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (staffRole.isAdmin && uid != currentUserId) {
                                        TextButton(
                                            onClick = { onSetUserStaffRole(uid, member.artistName, StaffRole.NONE) }
                                        ) {
                                            Text("Revoke", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (staffRole.isAdmin) {
                        item {
                            HorizontalDivider(color = LimestoneBorder)
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = LimestoneCanvas,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "New-Artist Email Alerts",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = EspressoInk
                                        )
                                        TextButton(
                                            onClick = onRefreshAlertStatus,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Refresh", color = TerracottaPrimary)
                                        }
                                    }
                                    val recipient = artistAlertStatus?.alertRecipient ?: WallRepository.PUBLIC_CONTACT_EMAIL
                                    val trackedCount = artistAlertStatus?.notifiedUserIds?.size ?: 0
                                    Text(
                                        text = "Recipient: $recipient",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EspressoInk
                                    )
                                    Text(
                                        text = if (artistAlertStatus != null) {
                                            "Tracked artists: $trackedCount · Last check: ${artistAlertStatus.lastCheckedAt.ifBlank { "Pending" }}"
                                        } else {
                                            "Runs automatically every 15 minutes via GitHub Actions once RESEND_API_KEY (or SMTP_USER + SMTP_PASS) is added to your repository Secrets."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!artistAlertStatus?.lastNotifiedArtistName.isNullOrBlank()) {
                                        Text(
                                            text = "Latest alerted artist: ${artistAlertStatus?.lastNotifiedArtistName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SageSync
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    purgeTarget?.let { (uid, name) ->
        val safeName = name.ifBlank { "Wall Artist" }
        AlertDialog(
            onDismissRequest = { purgeTarget = null },
            containerColor = LimestonePaperLight,
            title = {
                Text(
                    text = stringResource(R.string.admin_purge_strokes_title, safeName),
                    color = EspressoInk
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.admin_purge_strokes_message, safeName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPurgeArtistStrokes(uid, safeName)
                        purgeTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_purge_artist_strokes_button")
                ) {
                    Text(stringResource(R.string.admin_purge_strokes_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { purgeTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = EspressoInk)
                }
            }
        )
    }
}

@Composable
fun ConfirmModDeleteStrokeDialog(
    authorName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val safeName = authorName.ifBlank { "Wall Artist" }
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = LimestonePaperLight,
        icon = {
            Icon(
                imageVector = PubWallIcons.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(26.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.admin_delete_stroke_title),
                color = EspressoInk
            )
        },
        text = {
            Text(
                text = stringResource(R.string.admin_delete_stroke_message, safeName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_mod_delete_stroke_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text(stringResource(R.string.admin_delete_stroke_confirm))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text(stringResource(R.string.action_cancel), color = EspressoInk)
            }
        }
    )
}

@Composable
private fun AdminStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun AdminTabPill(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) EspressoInk else LimestoneCanvas,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, if (selected) EspressoInk else LimestoneBorder),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Tab, onClick = onClick)
            .minimumInteractiveComponentSize()
            .semantics { this.selected = selected }
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) LimestonePaperLight else EspressoInk,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RoleChip(
    text: String,
    container: Color,
    content: Color
) {
    Surface(
        color = container,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = content,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun QuotaStepButton(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, EspressoInk.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = EspressoInk
        )
    }
}
