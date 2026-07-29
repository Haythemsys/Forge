package com.motionforge.ui.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.motionforge.domain.model.*
import com.motionforge.domain.usecase.UpdateLayerPropertyUseCase

/**
 * Layer Inspector panel — shows and edits properties of the selected layer.
 * M4: Layer System
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerInspectorScreen(
    selectedLayer: Layer?,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(280.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Inspector",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1
            )
            if (selectedLayer != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Delete, "Delete layer", modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))

        if (selectedLayer == null) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Select a layer to edit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // Layer type badge
            val (icon, label, color) = when (selectedLayer) {
                is VideoLayer -> Triple(Icons.Default.VideoLibrary, "Video", Color(0xFF4CAF50))
                is ImageLayer -> Triple(Icons.Default.Image, "Image", Color(0xFF2196F3))
                is TextLayer -> Triple(Icons.Default.TextFields, "Text", Color(0xFFFF9800))
                is ShapeLayer -> Triple(Icons.Default.Category, "Shape", Color(0xFF9C27B0))
                is AudioLayer -> Triple(Icons.Default.MusicNote, "Audio", Color(0xFFE91E63))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(color.copy(alpha = 0.2f), MaterialTheme.shapes.small),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, modifier = Modifier.size(18.dp), tint = color)
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedLayer.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Common properties
            SectionTitle("Common")
            PropertyRow("Name", selectedLayer.name) { _ -> }
            PropertyToggle("Visible", selectedLayer.visible) { newValue ->
                onPropertyChange(UpdateLayerPropertyUseCase.Property.VISIBLE, newValue)
            }
            PropertyToggle("Locked", selectedLayer.locked) { newValue ->
                onPropertyChange(UpdateLayerPropertyUseCase.Property.LOCKED, newValue)
            }
            PropertySlider("Start (ms)", selectedLayer.startMs.toFloat(), 0f..300000f, formatMs = true) { newValue ->
                onPropertyChange(UpdateLayerPropertyUseCase.Property.START_MS, newValue.toLong())
            }
            PropertySlider("Duration (ms)", selectedLayer.durationMs.toFloat(), 100f..300000f, formatMs = true) { newValue ->
                onPropertyChange(UpdateLayerPropertyUseCase.Property.DURATION_MS, newValue.toLong())
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            // Type-specific properties
            when (selectedLayer) {
                is VideoLayer -> VideoLayerInspector(selectedLayer, onPropertyChange)
                is ImageLayer -> ImageLayerInspector(selectedLayer, onPropertyChange)
                is TextLayer -> TextLayerInspector(selectedLayer, onPropertyChange)
                is ShapeLayer -> ShapeLayerInspector(selectedLayer, onPropertyChange)
                is AudioLayer -> AudioLayerInspector(selectedLayer, onPropertyChange)
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun PropertyRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1.5f).height(40.dp),
            textStyle = MaterialTheme.typography.bodySmall,
            singleLine = true
        )
    }
}

@Composable
private fun PropertyToggle(
    label: String,
    value: Boolean,
    onValueChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = value, onCheckedChange = onValueChange, modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PropertySlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    formatMs: Boolean = false,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                if (formatMs) "${value.toLong()}ms" else String.format("%.1f", value),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.height(24.dp)
        )
    }
}

@Composable
private fun VideoLayerInspector(
    layer: VideoLayer,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit
) {
    SectionTitle("Video")
    PropertyRow("Source", layer.sourceUri.ifBlank { "(none)" }, {})
}

@Composable
private fun ImageLayerInspector(
    layer: ImageLayer,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit
) {
    SectionTitle("Image")
    PropertySlider("Opacity", layer.opacity, 0f..1f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.IMAGE_OPACITY, newValue)
    }
    PropertySlider("Scale", layer.scale, 0.1f..5f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.IMAGE_SCALE, newValue)
    }
    PropertySlider("Rotation", layer.rotation, -180f..180f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.IMAGE_ROTATION, newValue)
    }
    PropertyRow("Source", layer.sourceUri.ifBlank { "(none)" }, {})
}

@Composable
private fun TextLayerInspector(
    layer: TextLayer,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit
) {
    SectionTitle("Text")
    PropertyRow("Content", layer.content) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.TEXT_CONTENT, newValue)
    }
    PropertySlider("Font Size", layer.fontSize, 8f..200f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.TEXT_FONT_SIZE, newValue)
    }
    PropertySlider("Opacity", layer.opacity, 0f..1f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.TEXT_OPACITY, newValue)
    }
    ColorRow("Color", layer.textColor) { newColor ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.TEXT_COLOR, newColor)
    }
}

@Composable
private fun ShapeLayerInspector(
    layer: ShapeLayer,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit
) {
    SectionTitle("Shape")
    PropertySlider("Opacity", layer.opacity, 0f..1f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_OPACITY, newValue)
    }
    PropertySlider("Rotation", layer.rotation, -180f..180f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_ROTATION, newValue)
    }
    ColorRow("Fill Color", layer.fillColor) { newColor ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_FILL_COLOR, newColor)
    }
    ColorRow("Stroke Color", layer.strokeColor) { newColor ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_STROKE_COLOR, newColor)
    }
    PropertySlider("Stroke Width", layer.strokeWidth, 0f..50f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_STROKE_WIDTH, newValue)
    }
    if (layer.shapeType == ShapeType.RECTANGLE) {
        PropertySlider("Corner Radius", layer.cornerRadius, 0f..100f) { newValue ->
            onPropertyChange(UpdateLayerPropertyUseCase.Property.SHAPE_CORNER_RADIUS, newValue)
        }
    }
}

@Composable
private fun AudioLayerInspector(
    layer: AudioLayer,
    onPropertyChange: (UpdateLayerPropertyUseCase.Property, Any) -> Unit
) {
    SectionTitle("Audio")
    PropertySlider("Volume", layer.volume, 0f..1f) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.AUDIO_VOLUME, newValue)
    }
    PropertyToggle("Loop", layer.loop) { newValue ->
        onPropertyChange(UpdateLayerPropertyUseCase.Property.AUDIO_LOOP, newValue)
    }
    PropertyRow("Source", layer.sourceUri.ifBlank { "(none)" }, {})
}

@Composable
private fun ColorRow(
    label: String,
    color: Int,
    onColorChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(Color(color), MaterialTheme.shapes.extraSmall)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                String.format("#%08X", color),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
