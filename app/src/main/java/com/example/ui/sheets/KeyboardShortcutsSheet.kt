package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary

private data class ShortcutItem(
    val keys: List<String>,
    val descriptionRes: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardShortcutsSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val holdSpaceLabel = stringResource(R.string.shortcuts_key_hold_space)
    val undoKeyLabel = stringResource(R.string.shortcuts_key_undo)
    val redoKeyLabel = stringResource(R.string.shortcuts_key_redo)

    val modeShortcuts = listOf(
        ShortcutItem(listOf("D"), R.string.shortcuts_draw_mode),
        ShortcutItem(listOf("H"), R.string.shortcuts_pan_mode),
        ShortcutItem(listOf(holdSpaceLabel), R.string.shortcuts_temp_pan),
        ShortcutItem(listOf("S", "V"), R.string.shortcuts_select_mode),
        ShortcutItem(listOf("Z"), R.string.shortcuts_zoom_box),
        ShortcutItem(listOf("G"), R.string.shortcuts_wall_gazer),
        ShortcutItem(listOf("H", "Esc"), R.string.shortcuts_hide_gazer_hud)
    )

    val scrollKeyLabel = stringResource(R.string.shortcuts_key_scroll)
    val shiftScrollKeyLabel = stringResource(R.string.shortcuts_key_shift_scroll)
    val spaceScrollKeyLabel = stringResource(R.string.shortcuts_key_space_scroll)
    val pinchKeyLabel = stringResource(R.string.shortcuts_key_pinch)
    val twoFingerKeyLabel = stringResource(R.string.shortcuts_key_two_finger)

    val canvasShortcuts = listOf(
        ShortcutItem(listOf("B"), R.string.shortcuts_pigment_drawer),
        ShortcutItem(listOf(undoKeyLabel), R.string.shortcuts_undo_stroke),
        ShortcutItem(listOf(redoKeyLabel), R.string.shortcuts_redo_stroke),
        ShortcutItem(listOf("Esc"), R.string.shortcuts_close_dismiss),
        ShortcutItem(listOf("?"), R.string.shortcuts_toggle_guide)
    )

    val wheelShortcuts = listOf(
        ShortcutItem(listOf(scrollKeyLabel), R.string.shortcuts_wheel_brush_size),
        ShortcutItem(listOf(shiftScrollKeyLabel), R.string.shortcuts_wheel_brush_opacity),
        ShortcutItem(listOf(scrollKeyLabel), R.string.shortcuts_wheel_zoom),
        ShortcutItem(listOf(shiftScrollKeyLabel), R.string.shortcuts_wheel_pan),
        ShortcutItem(listOf(spaceScrollKeyLabel), R.string.shortcuts_wheel_space),
        ShortcutItem(listOf(pinchKeyLabel, twoFingerKeyLabel), R.string.shortcuts_wheel_trackpad)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        event.key == Key.Slash &&
                        event.isShiftPressed &&
                        !event.isCtrlPressed &&
                        !event.isMetaPressed &&
                        !event.isAltPressed
                    ) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                .testTag("keyboard_shortcuts_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(LimestoneCanvas)
                                .border(1.dp, LimestoneBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PubWallIcons.Keyboard,
                                contentDescription = null,
                                tint = TerracottaPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.shortcuts_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                    }
                    Text(
                        text = stringResource(R.string.shortcuts_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                ShortcutGroupCard(
                    eyebrow = stringResource(R.string.shortcuts_group_modes),
                    items = modeShortcuts
                )
            }

            item {
                ShortcutGroupCard(
                    eyebrow = stringResource(R.string.shortcuts_group_canvas),
                    items = canvasShortcuts
                )
            }

            item {
                ShortcutGroupCard(
                    eyebrow = stringResource(R.string.shortcuts_group_wheel),
                    items = wheelShortcuts
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ShortcutGroupCard(
    eyebrow: String,
    items: List<ShortcutItem>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = eyebrow,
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
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = LimestoneBorder.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(item.descriptionRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = EspressoInk,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item.keys.forEachIndexed { keyIndex, keyText ->
                                if (keyIndex > 0) {
                                    Text(
                                        text = "/",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                KeyCapChip(label = keyText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun KeyCapChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LimestonePaperLight,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        shadowElevation = 1.dp,
        modifier = modifier.widthIn(min = 26.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp
                ),
                color = EspressoInk,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun KeyboardShortcutsTipBar(
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = LimestoneCanvas.copy(alpha = 0.75f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = PubWallIcons.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.shortcuts_tip_bar),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            KeyCapChip(label = "?")
        }
    }
}
