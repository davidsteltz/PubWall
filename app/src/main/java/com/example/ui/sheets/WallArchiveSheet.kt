package com.example.ui.sheets

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreGold
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class WallArchiveSnapshot(
    val id: String,
    val capturedAt: String,
    val imagePath: String,
    val thumbPath: String,
    val width: Int,
    val height: Int,
    val strokeCount: Int,
    val artistCount: Int
)

private sealed interface ArchiveLoadState {
    data object Loading : ArchiveLoadState
    data class Ready(val snapshots: List<WallArchiveSnapshot>) : ArchiveLoadState
    data class Error(val message: String) : ArchiveLoadState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallArchiveSheet(
    onDismiss: () -> Unit,
    preloadThumbnails: Boolean = true
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val manifestUrl = stringResource(R.string.archive_manifest_url)
    val baseUrl = stringResource(R.string.archive_base_url)

    var refreshTick by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf<ArchiveLoadState>(ArchiveLoadState.Loading) }

    LaunchedEffect(manifestUrl, refreshTick) {
        loadState = ArchiveLoadState.Loading
        loadState = fetchArchiveManifest(manifestUrl)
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
                .testTag("wall_archive_sheet"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.archive_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = EspressoInk
                        )
                        Text(
                            text = stringResource(R.string.archive_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { refreshTick++ },
                        enabled = loadState !is ArchiveLoadState.Loading,
                        modifier = Modifier.testTag("archive_refresh_button")
                    ) {
                        Icon(
                            imageVector = PubWallIcons.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.archive_refresh))
                    }
                }
            }

            when (val current = loadState) {
                is ArchiveLoadState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = TerracottaPrimary)
                        }
                    }
                }

                is ArchiveLoadState.Error -> {
                    item {
                        Surface(
                            color = LimestoneCanvas,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, LimestoneBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.archive_error_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = EspressoInk
                                )
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is ArchiveLoadState.Ready -> {
                    if (current.snapshots.isEmpty()) {
                        item {
                            Surface(
                                color = LimestoneCanvas,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, LimestoneBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = PubWallIcons.PhotoLibrary,
                                            contentDescription = null,
                                            tint = TerracottaPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.archive_empty_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EspressoInk
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.archive_empty_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "timelapse_theater") {
                            ArchiveTimeLapseCard(
                                snapshotsNewestFirst = current.snapshots,
                                baseUrl = baseUrl,
                                preloadAllFrames = preloadThumbnails
                            )
                        }
                        items(current.snapshots, key = { it.id }) { snap ->
                            ArchiveSnapshotCard(
                                snapshot = snap,
                                baseUrl = baseUrl,
                                onOpenFull4K = { fullUrl ->
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(fullUrl))
                                        )
                                    } catch (_: ActivityNotFoundException) {
                                        // No browser installed
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ArchiveTimeLapseCard(
    snapshotsNewestFirst: List<WallArchiveSnapshot>,
    baseUrl: String,
    preloadAllFrames: Boolean = true
) {
    // Chronological order (oldest -> newest) so time flows naturally forward
    val frames = remember(snapshotsNewestFirst) { snapshotsNewestFirst.reversed() }
    val frameBitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    var currentIndex by remember(frames.size) { mutableIntStateOf((frames.size - 1).coerceAtLeast(0)) }
    var isPlaying by remember { mutableStateOf(false) }
    var speedStep by remember { mutableIntStateOf(0) } // 0 -> 1x (1100ms), 1 -> 2x (550ms), 2 -> 4x (275ms)
    val speedLabel = when (speedStep) {
        1 -> "2×"
        2 -> "4×"
        else -> "1×"
    }
    val frameDelayMs = when (speedStep) {
        1 -> 550L
        2 -> 275L
        else -> 1100L
    }

    // Load active frame on demand, and preload remaining frames only when enabled or actively playing
    LaunchedEffect(frames, baseUrl, currentIndex, preloadAllFrames, isPlaying) {
        val currentSnap = frames.getOrNull(currentIndex)
        if (currentSnap != null && !frameBitmaps.containsKey(currentSnap.id)) {
            val url = baseUrl.trimEnd('/') + "/" + currentSnap.thumbPath.trimStart('/')
            val bmp = fetchThumbnailBitmap(url)
            if (bmp != null) frameBitmaps[currentSnap.id] = bmp
        }
        if (preloadAllFrames || isPlaying) {
            for (snap in frames) {
                if (!frameBitmaps.containsKey(snap.id)) {
                    val url = baseUrl.trimEnd('/') + "/" + snap.thumbPath.trimStart('/')
                    val bmp = fetchThumbnailBitmap(url)
                    if (bmp != null) frameBitmaps[snap.id] = bmp
                }
            }
        }
    }

    // Playback loop
    LaunchedEffect(isPlaying, frameDelayMs, frames.size) {
        if (!isPlaying || frames.size <= 1) return@LaunchedEffect
        while (isPlaying) {
            delay(frameDelayMs)
            currentIndex = (currentIndex + 1) % frames.size
        }
    }

    val activeFrame = frames.getOrNull(currentIndex) ?: return

    Surface(
        color = CharcoalPanel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, OchreGold.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_timelapse_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = PubWallIcons.AutoAwesome,
                        contentDescription = null,
                        tint = OchreGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.archive_timelapse_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LimestonePaperLight
                    )
                }
                Text(
                    text = "Frame ${currentIndex + 1} / ${frames.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OchreGold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LimestoneCanvas),
                contentAlignment = Alignment.Center
            ) {
                val bmp = frameBitmaps[activeFrame.id]
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Time-lapse frame from ${activeFrame.capturedAt}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(
                        color = TerracottaPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Surface(
                    color = EspressoInk.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${formatArchiveIsoTimestamp(activeFrame.capturedAt)} · ${activeFrame.strokeCount} strokes",
                        style = MaterialTheme.typography.labelSmall,
                        color = LimestonePaperLight,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (frames.size > 1) OchreGold else LimestoneBorder.copy(alpha = 0.35f),
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = {
                            if (frames.size > 1) {
                                if (!isPlaying && currentIndex >= frames.lastIndex) {
                                    currentIndex = 0
                                }
                                isPlaying = !isPlaying
                            }
                        },
                        enabled = frames.size > 1,
                        modifier = Modifier.testTag("timelapse_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) PubWallIcons.Pause else PubWallIcons.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.archive_timelapse_pause else R.string.archive_timelapse_play
                            ),
                            tint = EspressoInk
                        )
                    }
                }

                if (frames.size > 1) {
                    Slider(
                        value = currentIndex.toFloat(),
                        onValueChange = { value ->
                            isPlaying = false
                            currentIndex = value.roundToInt().coerceIn(0, frames.lastIndex)
                        },
                        valueRange = 0f..frames.lastIndex.toFloat(),
                        steps = (frames.size - 2).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = OchreGold,
                            activeTrackColor = OchreGold,
                            inactiveTrackColor = LimestonePaperLight.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("timelapse_scrubber")
                    )
                } else {
                    Text(
                        text = "Time-lapse activates automatically once 2+ snapshots are archived.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LimestonePaperLight.copy(alpha = 0.72f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    color = LimestonePaperLight.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("timelapse_speed_button")
                ) {
                    IconButton(
                        onClick = { speedStep = (speedStep + 1) % 3 },
                        enabled = frames.size > 1
                    ) {
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = LimestonePaperLight
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchiveSnapshotCard(
    snapshot: WallArchiveSnapshot,
    baseUrl: String,
    onOpenFull4K: (String) -> Unit
) {
    val thumbUrl = remember(baseUrl, snapshot.thumbPath) {
        baseUrl.trimEnd('/') + "/" + snapshot.thumbPath.trimStart('/')
    }
    val fullImageUrl = remember(baseUrl, snapshot.imagePath) {
        baseUrl.trimEnd('/') + "/" + snapshot.imagePath.trimStart('/')
    }
    var thumbBitmap by remember(thumbUrl) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(thumbUrl) {
        thumbBitmap = fetchThumbnailBitmap(thumbUrl)
    }

    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, LimestoneBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_card_${snapshot.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(LimestonePaperLight)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "PubWall 4K snapshot from ${snapshot.capturedAt}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(
                        color = TerracottaPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Surface(
                    color = EspressoInk.copy(alpha = 0.84f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${snapshot.width}×${snapshot.height}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = LimestonePaperLight,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatArchiveIsoTimestamp(snapshot.capturedAt),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = EspressoInk
                    )
                    val strokeWord = if (snapshot.strokeCount == 1) "stroke" else "strokes"
                    val artistWord = if (snapshot.artistCount == 1) "artist" else "artists"
                    Text(
                        text = "${snapshot.strokeCount} $strokeWord · ${snapshot.artistCount} $artistWord",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { onOpenFull4K(fullImageUrl) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EspressoInk,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("archive_open_4k_${snapshot.id}")
                ) {
                    Icon(
                        imageVector = PubWallIcons.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.archive_open_4k))
                }
            }
        }
    }
}

private suspend fun fetchArchiveManifest(manifestUrl: String): ArchiveLoadState =
    withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val cacheBusted = "$manifestUrl?t=${System.currentTimeMillis()}"
            connection = (URL(cacheBusted).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext ArchiveLoadState.Error("HTTP $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val arr = json.optJSONArray("snapshots")
            val list = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val id = item.optString("id").trim()
                        val imagePath = item.optString("imagePath").trim()
                        val thumbPath = item.optString("thumbPath").trim().ifEmpty { imagePath }
                        if (id.isEmpty() || imagePath.isEmpty()) continue
                        add(
                            WallArchiveSnapshot(
                                id = id,
                                capturedAt = item.optString("capturedAt", ""),
                                imagePath = imagePath,
                                thumbPath = thumbPath,
                                width = item.optInt("width", 3840),
                                height = item.optInt("height", 2160),
                                strokeCount = item.optInt("strokeCount", 0),
                                artistCount = item.optInt("artistCount", 0)
                            )
                        )
                    }
                }
            }
            ArchiveLoadState.Ready(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ArchiveLoadState.Error(e.localizedMessage ?: "Network error")
        } finally {
            connection?.disconnect()
        }
    }

private suspend fun fetchThumbnailBitmap(url: String): ImageBitmap? =
    withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val bytes = connection.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                val maxBytes = 12 * 1024 * 1024
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) return@withContext null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)?.asImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            connection?.disconnect()
        }
    }

private fun formatArchiveIsoTimestamp(iso: String): String {
    if (iso.isBlank()) return "Archived Snapshot"
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (pattern in patterns) {
        try {
            val parser = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(iso)
            if (date != null) {
                val out = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
                return out.format(date)
            }
        } catch (_: Exception) {
            // Try next pattern
        }
    }
    return iso
}
