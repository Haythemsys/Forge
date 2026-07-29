package com.motionforge.ui.export

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.motionforge.domain.model.ExportSettings
import com.motionforge.domain.model.ExportState

/**
 * Main export screen composable.
 * M6: Hardware Export
 */
@Composable
fun ExportScreen(
    state: ExportState,
    settings: ExportSettings,
    validationResult: com.motionforge.infrastructure.export.ExportValidator.ValidationResult?,
    onSettingsChanged: (ExportSettings) -> Unit,
    onExport: () -> Unit,
    onCancel: () -> Unit,
    onDismissValidation: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Export Video",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Show settings UI when idle
        if (state is ExportState.Idle) {
            ExportSettingsContent(
                settings = settings,
                onSettingsChanged = onSettingsChanged,
                onExport = onExport,
                onBack = onBack
            )
        }

        // Show progress when exporting
        if (state is ExportState.InProgress) {
            ExportProgressContent(
                state = state,
                onCancel = onCancel
            )
        }

        // Show success
        if (state is ExportState.Success) {
            ExportSuccessContent(
                state = state,
                onBack = onBack
            )
        }

        // Show error
        if (state is ExportState.Error) {
            ExportErrorContent(
                state = state,
                onRetry = onRetry,
                onBack = onBack
            )
        }

        // Show cancelled
        if (state is ExportState.Cancelled) {
            ExportCancelledContent(
                onBack = onBack
            )
        }
    }
}

@Composable
private fun ExportSettingsContent(
    settings: ExportSettings,
    onSettingsChanged: (ExportSettings) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Resolution", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportSettings.Resolution.entries.forEach { res ->
                FilterChip(
                    selected = settings.resolution == res,
                    onClick = { onSettingsChanged(settings.copy(resolution = res)) },
                    label = { Text(res.label) }
                )
            }
        }

        Text("Frame Rate", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportSettings.FrameRate.entries.forEach { fps ->
                FilterChip(
                    selected = settings.frameRate == fps,
                    onClick = { onSettingsChanged(settings.copy(frameRate = fps)) },
                    label = { Text(fps.label) }
                )
            }
        }

        Text("Codec", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportSettings.VideoCodec.entries.forEach { codec ->
                FilterChip(
                    selected = settings.codec == codec,
                    onClick = { onSettingsChanged(settings.copy(codec = codec)) },
                    label = { Text(codec.label) }
                )
            }
        }

        Text("Quality", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportSettings.Bitrate.entries.forEach { bit ->
                FilterChip(
                    selected = settings.bitrate == bit,
                    onClick = { onSettingsChanged(settings.copy(bitrate = bit)) },
                    label = { Text(bit.label) }
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = onExport,
                modifier = Modifier.weight(1f)
            ) {
                Text("Export")
            }
        }
    }
}

@Composable
private fun ExportProgressContent(
    state: ExportState.InProgress,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(32.dp))

        CircularProgressIndicator(
            progress = { state.progress },
            modifier = Modifier.size(96.dp),
            strokeWidth = 8.dp
        )

        Text(
            text = "${state.progressPercent}%",
            style = MaterialTheme.typography.headlineLarge
        )

        Text(
            text = "Encoding...",
            style = MaterialTheme.typography.titleMedium
        )

        HorizontalDivider()

        // Stats grid
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatRow("Frame", "${state.currentFrame} / ${state.totalFrames}")
            StatRow("Elapsed", formatDuration(state.elapsedSeconds))
            StatRow("Remaining", formatDuration(state.etaSeconds))
            StatRow("Encoding Speed", "%.1f fps".format(state.currentFps))
            StatRow("File Size", "%.1f MB".format(state.fileSizeMb))
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onCancel,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cancel Export")
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ExportSuccessContent(
    state: ExportState.Success,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "✅ Export Complete",
            style = MaterialTheme.typography.headlineSmall
        )

        HorizontalDivider()

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatRow("File Size", "%.1f MB".format(state.fileSizeBytes / (1024f * 1024f)))
            StatRow("Duration", formatDuration(state.durationMs / 1000))
            StatRow("Frames", state.totalFrames.toString())
            StatRow("Avg Speed", "%.1f fps".format(state.averageFps))
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Done")
        }
    }
}

@Composable
private fun ExportErrorContent(
    state: ExportState.Error,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "❌ Export Failed",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = state.message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.error
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f)
            ) {
                Text("Discard")
            }
            Button(
                onClick = onRetry,
                modifier = Modifier.weight(1f)
            ) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun ExportCancelledContent(onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Export Cancelled",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = "The partial file has been deleted.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Back")
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "${m}m ${s}s" else "${s}s"
}
