package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.R
import com.example.data.PerformanceSettings
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestoneBorder
import com.example.ui.theme.LimestoneCanvas
import com.example.ui.theme.LimestonePaperLight
import com.example.ui.theme.OchreContainer
import com.example.ui.theme.OchreGold
import com.example.ui.theme.OnOchreContainer
import com.example.ui.theme.PubWallIcons
import com.example.ui.theme.TerracottaPrimary

@Composable
fun PerformanceSettingsCard(
    settings: PerformanceSettings,
    onUpdateSettings: (PerformanceSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LimestoneCanvas,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (settings.isSlowConnectionMode) OchreGold.copy(alpha = 0.7f) else LimestoneBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("performance_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = PubWallIcons.Tune,
                    contentDescription = null,
                    tint = EspressoInk,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.perf_section_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = EspressoInk
                    )
                    Text(
                        text = stringResource(R.string.perf_section_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Master Slow Connection Preset Toggle
            Surface(
                color = if (settings.isSlowConnectionMode) OchreContainer.copy(alpha = 0.75f) else LimestonePaperLight,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (settings.isSlowConnectionMode) OchreGold.copy(alpha = 0.65f) else LimestoneBorder
                )
            ) {
                PerformanceToggleRow(
                    title = stringResource(R.string.perf_slow_mode_title),
                    subtitle = stringResource(R.string.perf_slow_mode_desc),
                    checked = settings.isSlowConnectionMode,
                    onCheckedChange = { enableSlow ->
                        onUpdateSettings(
                            settings.copy(
                                liveWallStream = !enableSlow,
                                liveAdmiresStream = !enableSlow,
                                animationsEnabled = !enableSlow,
                                richSurfaceGrain = !enableSlow,
                                frostedOverlays = !enableSlow
                            )
                        )
                    },
                    accentTitleColor = if (settings.isSlowConnectionMode) OnOchreContainer else EspressoInk,
                    testTag = "toggle_slow_connection_mode",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.8f))

            PerformanceToggleRow(
                title = stringResource(R.string.perf_live_wall_title),
                subtitle = stringResource(R.string.perf_live_wall_desc),
                checked = settings.liveWallStream,
                onCheckedChange = { onUpdateSettings(settings.copy(liveWallStream = it)) },
                testTag = "toggle_live_wall_stream"
            )

            PerformanceToggleRow(
                title = stringResource(R.string.perf_live_admires_title),
                subtitle = stringResource(R.string.perf_live_admires_desc),
                checked = settings.liveAdmiresStream,
                onCheckedChange = { onUpdateSettings(settings.copy(liveAdmiresStream = it)) },
                testTag = "toggle_live_admires_stream"
            )

            PerformanceToggleRow(
                title = stringResource(R.string.perf_animations_title),
                subtitle = stringResource(R.string.perf_animations_desc),
                checked = settings.animationsEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(animationsEnabled = it)) },
                testTag = "toggle_animations_enabled"
            )

            PerformanceToggleRow(
                title = stringResource(R.string.perf_floating_nibs_title),
                subtitle = stringResource(R.string.perf_floating_nibs_desc),
                checked = settings.floatingNibsEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(floatingNibsEnabled = it)) },
                testTag = "toggle_floating_nibs_enabled"
            )

            PerformanceToggleRow(
                title = stringResource(R.string.perf_surface_grain_title),
                subtitle = stringResource(R.string.perf_surface_grain_desc),
                checked = settings.richSurfaceGrain,
                onCheckedChange = { onUpdateSettings(settings.copy(richSurfaceGrain = it)) },
                testTag = "toggle_surface_grain"
            )

            PerformanceToggleRow(
                title = stringResource(R.string.perf_frosted_overlays_title),
                subtitle = stringResource(R.string.perf_frosted_overlays_desc),
                checked = settings.frostedOverlays,
                onCheckedChange = { onUpdateSettings(settings.copy(frostedOverlays = it)) },
                testTag = "toggle_frosted_overlays"
            )

            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.8f))

            PerformanceToggleRow(
                title = stringResource(R.string.perf_frontier_spawn_title),
                subtitle = stringResource(R.string.perf_frontier_spawn_desc),
                checked = settings.frontierSpawnEveryVisit,
                onCheckedChange = { onUpdateSettings(settings.copy(frontierSpawnEveryVisit = it)) },
                testTag = "toggle_frontier_spawn"
            )

            HorizontalDivider(color = LimestoneBorder.copy(alpha = 0.8f))

            PerformanceToggleRow(
                title = stringResource(R.string.perf_studio_sound_title),
                subtitle = stringResource(R.string.perf_studio_sound_desc),
                checked = settings.studioSoundEnabled,
                onCheckedChange = { onUpdateSettings(settings.copy(studioSoundEnabled = it)) },
                testTag = "toggle_studio_sound"
            )

            if (settings.studioSoundEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.perf_studio_sound_volume,
                            (settings.studioSoundVolume * 100f).roundToInt()
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = EspressoInk
                    )
                    Slider(
                        value = settings.studioSoundVolume,
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(studioSoundVolume = v.coerceIn(0f, 1f)))
                        },
                        valueRange = 0.1f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = TerracottaPrimary,
                            activeTrackColor = TerracottaPrimary,
                            inactiveTrackColor = LimestoneBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slider_studio_sound_volume")
                    )
                }
            }
        }
    }
}

@Composable
private fun PerformanceToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    accentTitleColor: androidx.compose.ui.graphics.Color = EspressoInk,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accentTitleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LimestonePaperLight,
                checkedTrackColor = TerracottaPrimary,
                uncheckedThumbColor = EspressoInk.copy(alpha = 0.7f),
                uncheckedTrackColor = LimestoneBorder.copy(alpha = 0.65f)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
