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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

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
    onDismiss: () -> Unit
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
            connection.inputStream.use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        } catch (_: Exception) {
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
