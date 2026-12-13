package com.example.ui.sheets

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.StudioSurfaceTone
import com.example.data.WallStroke
import com.example.ui.canvas.PostcardExporter
import com.example.ui.canvas.PostcardFrameStyle
import com.example.ui.canvas.PostcardOptions
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.TerracottaPrimary
import com.example.viewmodel.CameraState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostcardStudioSheet(
    strokes: List<WallStroke>,
    camera: CameraState,
    viewportSizePx: IntSize,
    surfaceTone: StudioSurfaceTone = StudioSurfaceTone.LIMESTONE,
    studioTitle: String? = null,
    onDismiss: () -> Unit,
    onExportPostcard: (PostcardOptions) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences("pubwall_postcard_prefs", Context.MODE_PRIVATE)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var options by remember(prefs) {
        val savedFrameId = prefs.getString("frame_style", PostcardFrameStyle.ARCHIVAL.id)
        val savedFrame = PostcardFrameStyle.entries.firstOrNull { it.id == savedFrameId }
            ?: PostcardFrameStyle.ARCHIVAL
        mutableStateOf(
            PostcardOptions(
                frameStyle = savedFrame,
                showBrand = prefs.getBoolean("show_brand", true),
                showCoords = prefs.getBoolean("show_coords", true),
                showDate = prefs.getBoolean("show_date", true),
                showArtists = prefs.getBoolean("show_artists", false)
            )
        )
    }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(options) {
        prefs.edit()
            .putString("frame_style", options.frameStyle.id)
            .putBoolean("show_brand", options.showBrand)
            .putBoolean("show_coords", options.showCoords)
            .putBoolean("show_date", options.showDate)
            .putBoolean("show_artists", options.showArtists)
            .apply()
    }

    val strokesKey = strokes.size to strokes.lastOrNull()?.id
    LaunchedEffect(options, strokesKey, camera, viewportSizePx, surfaceTone, studioTitle) {
        val rendered = withContext(Dispatchers.Default) {
            runCatching {
                PostcardExporter.renderPreviewBitmap(
                    strokes = strokes,
                    camera = camera,
                    viewportSizePx = viewportSizePx,
                    surfaceTone = surfaceTone,
                    studioTitle = studioTitle,
                    options = options
                )
            }.getOrNull()
        }
        if (rendered != null) {
            previewBitmap = rendered
        }
    }

    val isFullPreset = options.showBrand && options.showCoords && options.showDate && options.showArtists
    val isMinimalPreset = options.showBrand && options.showCoords && !options.showDate && !options.showArtists
    val isCleanPreset = !options.hasAnyMetadata

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LimestonePaperLight
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("postcard_studio_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.postcard_studio_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk
                    )
                    Text(
                        text = stringResource(R.string.postcard_studio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = EspressoInk.copy(alpha = 0.72f)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("postcard_studio_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = EspressoInk
                    )
                }
            }

            // Live 4:3 Postcard Preview
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f),
                shape = RoundedCornerShape(14.dp),
                color = LimestoneCanvas,
                border = BorderStroke(1.dp, LimestoneBorder),
                shadowElevation = 4.dp
            ) {
                val bm = previewBitmap
                if (bm != null && !bm.isRecycled) {
                    Image(
                        bitmap = bm.asImageBitmap(),
                        contentDescription = stringResource(R.string.postcard_studio_preview_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Rendering preview…",
                            style = MaterialTheme.typography.labelMedium,
                            color = EspressoInk.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            // Frame Style Picker
            Text(
                text = stringResource(R.string.postcard_frame_section),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = EspressoInk.copy(alpha = 0.62f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PostcardFrameStyle.entries.forEach { frame ->
                    val selected = options.frameStyle == frame
                    val swatchBrush = when (frame) {
                        PostcardFrameStyle.ARCHIVAL -> Brush.linearGradient(
                            listOf(Color(0xFFFAF6EE), Color(0xFFEDE3D4))
                        )
                        PostcardFrameStyle.GALLERY_DARK -> Brush.linearGradient(
                            listOf(Color(0xFF241E1A), Color(0xFF171310))
                        )
                        PostcardFrameStyle.STUDIO_POLAROID -> Brush.linearGradient(
                            listOf(Color.White, Color(0xFFF7F5F2))
                        )
                        PostcardFrameStyle.BORDERLESS -> Brush.linearGradient(
                            listOf(Color(0xFFD8CBB8), Color(0xFFC9B79D))
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { options = options.copy(frameStyle = frame) }
                            .testTag("postcard_frame_${frame.id}"),
                        color = if (selected) TerracottaPrimary.copy(alpha = 0.14f) else LimestoneCanvas,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = if (selected) 3.dp else 0.dp,
                        border = BorderStroke(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) TerracottaPrimary else LimestoneBorder
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 24.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(swatchBrush)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) TerracottaPrimary else EspressoInk.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(5.dp)
                                        )
                                )
                                Text(
                                    text = frame.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        lineHeight = 13.sp
                                    ),
                                    color = if (selected) TerracottaPrimary else EspressoInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(17.dp)
                                        .clip(CircleShape)
                                        .background(TerracottaPrimary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected frame",
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Metadata Presets & Toggles
            Text(
                text = stringResource(R.string.postcard_metadata_section),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = EspressoInk.copy(alpha = 0.62f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isFullPreset,
                    onClick = {
                        options = options.copy(
                            showBrand = true,
                            showCoords = true,
                            showDate = true,
                            showArtists = true
                        )
                    },
                    label = { Text("Full Archival") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EspressoInk,
                        selectedLabelColor = LimestonePaperLight
                    )
                )
                FilterChip(
                    selected = isMinimalPreset,
                    onClick = {
                        options = options.copy(
                            showBrand = true,
                            showCoords = true,
                            showDate = false,
                            showArtists = false
                        )
                    },
                    label = { Text("Minimal") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EspressoInk,
                        selectedLabelColor = LimestonePaperLight
                    )
                )
                FilterChip(
                    selected = isCleanPreset,
                    onClick = {
                        options = options.copy(
                            showBrand = false,
                            showCoords = false,
                            showDate = false,
                            showArtists = false
                        )
                    },
                    label = { Text("Art Only") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EspressoInk,
                        selectedLabelColor = LimestonePaperLight
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PostcardMetaCheckboxTile(
                        label = "Title & Stamp",
                        checked = options.showBrand,
                        onCheckedChange = { options = options.copy(showBrand = it) },
                        modifier = Modifier.weight(1f)
                    )
                    PostcardMetaCheckboxTile(
                        label = "Sector & Coords",
                        checked = options.showCoords,
                        onCheckedChange = { options = options.copy(showCoords = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PostcardMetaCheckboxTile(
                        label = "Date",
                        checked = options.showDate,
                        onCheckedChange = { options = options.copy(showDate = it) },
                        modifier = Modifier.weight(1f)
                    )
                    PostcardMetaCheckboxTile(
                        label = "Artists in View",
                        checked = options.showArtists,
                        onCheckedChange = { options = options.copy(showArtists = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    val chosen = options
                    onDismiss()
                    onExportPostcard(chosen)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerracottaPrimary,
                    contentColor = LimestonePaperLight
                ),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("postcard_export_confirm_button")
            ) {
                Text(
                    text = stringResource(R.string.postcard_studio_export_cta),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun PostcardMetaCheckboxTile(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .clickable { onCheckedChange(!checked) },
        color = if (checked) TerracottaPrimary.copy(alpha = 0.09f) else LimestoneCanvas,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(
            width = if (checked) 1.5.dp else 1.dp,
            color = if (checked) TerracottaPrimary.copy(alpha = 0.65f) else LimestoneBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = TerracottaPrimary),
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = EspressoInk,
                maxLines = 1
            )
        }
    }
}
