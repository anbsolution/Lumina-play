package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.EqPreset
import com.example.model.EqualizerConfig
import com.example.model.EqualizerHardwareInfo
import com.example.ui.components.formatFrequencyHz

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    config: EqualizerConfig,
    hardwareInfo: EqualizerHardwareInfo,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (bandIndex: Int, levelMb: Int) -> Unit,
    onUpdateAudioFx: (bassBoost: Int, virtualizer: Int, loudnessMb: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val bandCount = hardwareInfo.bandCount.coerceAtLeast(5)
    val minMb = hardwareInfo.minLevelMb.toFloat()
    val maxMb = hardwareInfo.maxLevelMb.toFloat()
    val levels = (0 until bandCount).map { idx -> config.bandLevelsMb.getOrElse(idx) { 0 } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.eq_title), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = stringResource(R.string.eq_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }
        }

        // Live Frequency Response Curve Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (config.enabled) "Active Curve: ${config.preset.displayName}" else "Equalizer Bypassed",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${(minMb / 100).toInt()}dB .. +${(maxMb / 100).toInt()}dB",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val primaryColor = if (config.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val secondaryColor = if (config.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        val midY = size.height / 2f
                        drawLine(gridColor, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 2f)
                        drawLine(gridColor, Offset(0f, size.height * 0.25f), Offset(size.width, size.height * 0.25f), strokeWidth = 1f)
                        drawLine(gridColor, Offset(0f, size.height * 0.75f), Offset(size.width, size.height * 0.75f), strokeWidth = 1f)

                        val span = (maxMb - minMb).coerceAtLeast(1f)
                        val points = levels.mapIndexed { idx, mb ->
                            val x = if (levels.size <= 1) size.width / 2f else {
                                (idx.toFloat() / (levels.size - 1)) * (size.width - 32f) + 16f
                            }
                            val norm = ((mb - minMb) / span).coerceIn(0f, 1f)
                            val y = size.height - 14f - norm * (size.height - 28f)
                            Offset(x, y)
                        }

                        if (points.size >= 2) {
                            val path = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 0 until points.lastIndex) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }
                            drawPath(
                                path = path,
                                brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
                                style = Stroke(width = 6f, cap = StrokeCap.Round)
                            )
                        }

                        points.forEach { pt ->
                            drawCircle(color = primaryColor, radius = 9f, center = pt)
                            drawCircle(color = Color.White, radius = 4f, center = pt)
                        }
                    }
                }
            }
        }

        // Preset Chips
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                    FilterChip(
                        selected = config.preset == preset && config.enabled,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                    )
                }
            }
        }

        // Multi-Band Sliders
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    levels.forEachIndexed { idx, mb ->
                        val freqHz = hardwareInfo.centerFreqsHz.getOrElse(idx) { 1000 }
                        val db = mb / 100
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${if (db > 0) "+" else ""}${db}dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (config.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(150.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Slider(
                                    value = mb.toFloat(),
                                    onValueChange = { onUpdateBand(idx, it.toInt()) },
                                    valueRange = minMb..maxMb,
                                    enabled = config.enabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .width(140.dp)
                                        .rotate(-90f)
                                        .testTag("eq_band_slider_$idx")
                                )
                            }
                            Text(
                                text = "${formatFrequencyHz(freqHz)}Hz",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Bass Boost, 3D Surround Virtualizer, Loudness Enhancer
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FxSliderRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.eq_bass_boost),
                        valueLabel = "${config.bassBoostStrength / 10}%",
                        value = config.bassBoostStrength.toFloat(),
                        range = 0f..1000f,
                        enabled = config.enabled,
                        testTag = "eq_bass_slider",
                        onChange = { onUpdateAudioFx(it.toInt(), config.virtualizerStrength, config.loudnessGainMb) }
                    )
                    FxSliderRow(
                        icon = Icons.Rounded.SurroundSound,
                        title = stringResource(R.string.eq_virtualizer),
                        valueLabel = "${config.virtualizerStrength / 10}%",
                        value = config.virtualizerStrength.toFloat(),
                        range = 0f..1000f,
                        enabled = config.enabled,
                        testTag = "eq_virtualizer_slider",
                        onChange = { onUpdateAudioFx(config.bassBoostStrength, it.toInt(), config.loudnessGainMb) }
                    )
                    FxSliderRow(
                        icon = Icons.Rounded.VolumeUp,
                        title = stringResource(R.string.eq_loudness),
                        valueLabel = "+${config.loudnessGainMb / 100} dB",
                        value = config.loudnessGainMb.toFloat(),
                        range = 0f..1500f,
                        enabled = config.enabled,
                        testTag = "eq_loudness_slider",
                        onChange = { onUpdateAudioFx(config.bassBoostStrength, config.virtualizerStrength, it.toInt()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FxSliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    testTag: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
