package com.example.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.WallRepository
import com.example.data.WallSectorMath
import com.example.data.WallStroke
import com.example.ui.components.FrostedSurfaceStyle
import com.example.ui.components.LocalFrostedOverlaysEnabled
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary

data class SelectedAreaArtistGroup(
    val userId: String,
    val authorName: String,
    val strokes: List<WallStroke>
)

data class SelectedWallArea(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val strokes: List<WallStroke>
) {
    val worldBoundsArray: FloatArray
        get() = floatArrayOf(minX, minY, maxX, maxY)

    val strokeIds: Set<String> = strokes.map { it.id }.toSet()

    val artistGroups: List<SelectedAreaArtistGroup> = strokes
        .groupBy { it.userId.ifBlank { "unknown" } }
        .map { (uid, list) ->
            SelectedAreaArtistGroup(
                userId = uid,
                authorName = WallRepository.sanitizeArtistName(list.last().authorName),
                strokes = list
            )
        }
        .sortedByDescending { it.strokes.size }
}

@Composable
fun SelectedAreaInspectorCard(
    area: SelectedWallArea,
    deletableStrokes: List<WallStroke>,
    canModerate: Boolean,
    onDismiss: () -> Unit,
    onSelectArtistGroup: (SelectedAreaArtistGroup) -> Unit,
    onZoomToArea: () -> Unit,
    onExportSvg: (() -> Unit)? = null,
    onRequestDelete: (List<WallStroke>) -> Unit,
    modifier: Modifier = Modifier
) {
    val cx = (area.minX + area.maxX) * 0.5f
    val cy = (area.minY + area.maxY) * 0.5f
    val sx = WallSectorMath.sectorCoord(cx)
    val sy = WallSectorMath.sectorCoord(cy)
    val subtitle = stringResource(
        R.string.selected_area_subtitle,
        area.strokes.size,
        area.artistGroups.size,
        sx,
        sy
    )

    val frosted = LocalFrostedOverlaysEnabled.current
    Surface(
        color = FrostedSurfaceStyle.lightContainer(frosted),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, OchreGold),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .testTag("selected_area_inspector_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.selected_area_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_selected_area_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.inspector_close_desc),
                        tint = EspressoInk
                    )
                }
            }

            if (area.artistGroups.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    area.artistGroups.forEach { group ->
                        Surface(
                            onClick = { onSelectArtistGroup(group) },
                            shape = RoundedCornerShape(50),
                            color = LimestonePaperLight,
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.testTag("selected_area_artist_chip_${group.userId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = group.authorName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = EspressoInk
                                )
                                Text(
                                    text = group.strokes.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            val hasExportAndDelete = onExportSvg != null && deletableStrokes.isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onZoomToArea,
                    border = BorderStroke(1.dp, LimestoneBorder),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("selected_area_zoom_button")
                ) {
                    Icon(
                        imageVector = PubWallIcons.ZoomIn,
                        contentDescription = null,
                        tint = EspressoInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.selected_area_zoom_action),
                        color = EspressoInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onExportSvg != null) {
                    OutlinedButton(
                        onClick = onExportSvg,
                        border = BorderStroke(1.dp, LimestoneBorder),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("selected_area_export_svg_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Share,
                            contentDescription = null,
                            tint = EspressoInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.selection_export_svg),
                            color = EspressoInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (deletableStrokes.isNotEmpty() && !hasExportAndDelete) {
                    Button(
                        onClick = { onRequestDelete(deletableStrokes) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = LimestonePaperLight
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("selected_area_delete_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (canModerate) {
                                stringResource(R.string.selected_area_delete_all, deletableStrokes.size)
                            } else {
                                stringResource(R.string.selected_area_delete_mine, deletableStrokes.size)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hasExportAndDelete) {
                Button(
                    onClick = { onRequestDelete(deletableStrokes) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TerracottaPrimary,
                        contentColor = LimestonePaperLight
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selected_area_delete_button")
                ) {
                    Icon(
                        imageVector = PubWallIcons.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (canModerate) {
                            stringResource(R.string.selected_area_delete_all, deletableStrokes.size)
                        } else {
                            stringResource(R.string.selected_area_delete_mine, deletableStrokes.size)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteSelectedStrokesDialog(
    count: Int,
    description: String,
    isLiveWall: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.selected_area_confirm_delete_title, count),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Text(
                text = if (isLiveWall) {
                    stringResource(R.string.selected_area_confirm_delete_cloud, description)
                } else {
                    stringResource(R.string.selected_area_confirm_delete_local, description)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerracottaPrimary,
                    contentColor = LimestonePaperLight
                ),
                modifier = Modifier.testTag("confirm_delete_selected_strokes_button")
            ) {
                Text(stringResource(R.string.selected_area_confirm_delete_action, count))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
