package com.motionforge.ui.timeline

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.motionforge.domain.model.*
import com.motionforge.domain.usecase.AddLayerUseCase
import com.motionforge.ui.theme.MotionForgeTheme
import kotlin.math.*
import kotlin.math.roundToInt

// Color palette for layer types
val layerTypeColors = mapOf(
    "VIDEO" to Color(0xFF4CAF50),
    "IMAGE" to Color(0xFF2196F3),
    "TEXT" to Color(0xFFFF9800),
    "SHAPE" to Color(0xFF9C27B0),
    "AUDIO" to Color(0xFFE91E63)
)

fun layerColor(layer: Layer): Color = when (layer) {
    is VideoLayer -> layerTypeColors["VIDEO"]!!
    is ImageLayer -> layerTypeColors["IMAGE"]!!
    is TextLayer -> layerTypeColors["TEXT"]!!
    is ShapeLayer -> layerTypeColors["SHAPE"]!!
    is AudioLayer -> layerTypeColors["AUDIO"]!!
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    projectId: String,
    onNavigateToExport: () -> Unit,
    onBack: () -> Unit,
    viewModel: TimelineViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val project = uiState.project

    MotionForgeTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(project?.name ?: "Editor", maxLines = 1)
                            if (uiState.hasUnsavedChanges) {
                                Text(
                                    "Unsaved changes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.undo() }, enabled = uiState.canUndo) {
                            Icon(Icons.Default.Undo, "Undo")
                        }
                        IconButton(onClick = { viewModel.redo() }, enabled = uiState.canRedo) {
                            Icon(Icons.Default.Redo, "Redo")
                        }
                        IconButton(onClick = { viewModel.saveProject() }, enabled = uiState.hasUnsavedChanges) {
                            Icon(Icons.Default.Save, "Save")
                        }
                        IconButton(onClick = onNavigateToExport) {
                            Icon(Icons.Default.Upload, "Export")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (project == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    TimelineBody(
                        project = project,
                        uiState = uiState,
                        viewModel = viewModel,
                        modifier = Modifier.weight(1f)
                    )
                }

                TransportBar(
                    isPlaying = uiState.isPlaying,
                    playheadMs = uiState.playheadMs,
                    durationMs = project?.durationMs() ?: 0L,
                    currentTimeDisplay = uiState.currentTimeDisplay,
                    onPlayPause = { viewModel.togglePlayback() },
                    onSeek = { viewModel.setPlayhead(it) }
                )

                LayerToolbar(
                    onAddLayer = { type -> viewModel.addLayer(type) }
                )
            }
        }
    }
}

@Composable
private fun TimelineBody(
    project: Project,
    uiState: TimelineUiState,
    viewModel: TimelineViewModel,
    modifier: Modifier = Modifier
) {
    var timelineWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxSize()) {
        // Zoom controls row
        ZoomControlsRow(
            zoomLevel = uiState.zoomLevel,
            onZoomIn = { viewModel.zoomIn() },
            onZoomOut = { viewModel.zoomOut() },
            onZoomSet = { viewModel.setZoom(it) }
        )

        // Time ruler + tracks
        Box(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Track headers (fixed left column)
                TrackHeadersColumn(
                    project = project,
                    selectedTrackIndex = uiState.selectedTrackIndex,
                    selectedLayerId = uiState.selectedLayerId,
                    onTrackSelect = { viewModel.selectTrack(it) },
                    onTrackMute = { viewModel.toggleTrackMute(it) },
                    onTrackLock = { viewModel.toggleTrackLock(it) },
                    modifier = Modifier.width(80.dp)
                )

                // Scrollable timeline content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(rememberScrollState())
                        .onSizeChanged { timelineWidthPx = it.width }
                ) {
                    Column {
                        // Time ruler
                        TimeRuler(
                            durationMs = project.durationMs(),
                            zoomLevel = uiState.zoomLevel,
                            playheadMs = uiState.playheadMs,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                        )

                        // Track rows
                        LazyColumn {
                            itemsIndexed(project.tracks, key = { _, t -> t.id }) { trackIndex, track ->
                                TrackRow(
                                    track = track,
                                    trackIndex = trackIndex,
                                    isSelected = trackIndex == uiState.selectedTrackIndex,
                                    selectedLayerId = uiState.selectedLayerId,
                                    playheadMs = uiState.playheadMs,
                                    zoomLevel = uiState.zoomLevel,
                                    projectFps = project.fps,
                                    durationMs = project.durationMs(),
                                    trackWidthPx = timelineWidthPx,
                                    onTrackSelect = { viewModel.selectTrack(trackIndex) },
                                    onLayerSelect = { viewModel.selectLayer(it) },
                                    onLayerDelete = { viewModel.deleteLayer(it) },
                                    onPlayheadChange = { viewModel.setPlayhead(it) },
                                    onClipMove = { clipId, toTrack, toStartMs ->
                                        viewModel.moveClip(clipId, toTrack, toStartMs)
                                    },
                                    onClipSplit = { clipId, splitAtMs ->
                                        viewModel.splitClip(clipId, splitAtMs)
                                    }
                                )
                            }

                            // Add track button
                            item {
                                TextButton(
                                    onClick = { viewModel.addTrack() },
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Track")
                                }
                            }
                        }
                    }
                }

                // Playhead line (drawn on top of everything)
                PlayheadLine(
                    playheadMs = uiState.playheadMs,
                    durationMs = project.durationMs(),
                    zoomLevel = uiState.zoomLevel,
                    trackHeadersWidth = 80.dp,
                    totalHeight = with(density) { timelineWidthPx * 9 / 16 }.dp,
                    onPlayheadChange = { viewModel.setPlayhead(it) }
                )
            }

            // Markers overlay
            if (project.markers.isNotEmpty()) {
                MarkersOverlay(
                    markers = project.markers,
                    playheadMs = uiState.playheadMs,
                    durationMs = project.durationMs(),
                    zoomLevel = uiState.zoomLevel,
                    onMarkerClick = { viewModel.setPlayhead(it.timestampMs) },
                    onMarkerDelete = { viewModel.removeMarker(it.id) },
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}

@Composable
private fun ZoomControlsRow(
    zoomLevel: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomSet: (Float) -> Unit
) {
    val zoomLevels = listOf(1f, 2f, 4f, 8f, 16f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Timeline",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onZoomOut, enabled = zoomLevel > 0.1f) {
                Icon(Icons.Default.ZoomOut, "Zoom out")
            }

            // Zoom level dropdown
            var expanded by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { expanded = true }) {
                    Text("${(zoomLevel * 100).toInt()}%")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    zoomLevels.forEach { level ->
                        DropdownMenuItem(
                            text = { Text("${(level * 100).toInt()}%") },
                            onClick = {
                                onZoomSet(level)
                                expanded = false
                            },
                            leadingIcon = if (abs(zoomLevel - level) < 0.01f) {
                                { Icon(Icons.Default.Check, null) }
                            } else null
                        )
                    }
                }
            }

            IconButton(onClick = onZoomIn, enabled = zoomLevel < 16f) {
                Icon(Icons.Default.ZoomIn, "Zoom in")
            }
        }
    }
}

@Composable
private fun TimeRuler(
    durationMs: Long,
    zoomLevel: Float,
    playheadMs: Long,
    modifier: Modifier = Modifier
) {
    val msPerPixel = (durationMs.coerceAtLeast(1L).toFloat() / 1000f) / zoomLevel
    val totalWidthPx = if (durationMs <= 0) 200 else (durationMs.toFloat() / msPerPixel).roundToInt().coerceAtLeast(200)

    Box(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Canvas(modifier = Modifier.width(totalWidthPx.dp).height(28.dp)) {
            val step = when {
                zoomLevel < 0.5f -> 10000L
                zoomLevel < 1f -> 5000L
                zoomLevel < 2f -> 2000L
                zoomLevel < 4f -> 1000L
                else -> 500L
            }

            var time = 0L
            while (time <= durationMs) {
                val x = (time.toFloat() / msPerPixel)
                drawLine(
                    color = Color.Gray,
                    start = Offset(x, 14.dp.toPx()),
                    end = Offset(x, 28.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                time += step
            }
        }
    }
}

@Composable
private fun TrackHeadersColumn(
    project: Project,
    selectedTrackIndex: Int,
    selectedLayerId: String?,
    onTrackSelect: (Int) -> Unit,
    onTrackMute: (String) -> Unit,
    onTrackLock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))) {
        Spacer(modifier = Modifier.height(28.dp)) // ruler height
        project.tracks.forEachIndexed { idx, track ->
            TrackHeader(
                track = track,
                isSelected = idx == selectedTrackIndex,
                onSelect = { onTrackSelect(idx) },
                onMute = { onTrackMute(track.id) },
                onLock = { onTrackLock(track.id) },
                modifier = Modifier.height(track.heightDp.dp)
            )
        }
    }
}

@Composable
private fun TrackHeader(
    track: Track,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onMute: () -> Unit,
    onLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else Color.Transparent
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row {
                Icon(
                    if (track.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    null,
                    modifier = Modifier.size(10.dp),
                    tint = if (track.visible) Color(0xFF4CAF50) else MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    if (track.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                    null,
                    modifier = Modifier.size(10.dp),
                    tint = if (track.locked) Color(0xFFF44336) else MaterialTheme.colorScheme.outline
                )
            }
        }

        Column {
            IconButton(
                onClick = onMute,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    if (track.visible) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    "Mute",
                    modifier = Modifier.size(12.dp)
                )
            }
            IconButton(
                onClick = onLock,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    if (track.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                    "Lock",
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    trackIndex: Int,
    isSelected: Boolean,
    selectedLayerId: String?,
    playheadMs: Long,
    zoomLevel: Float,
    projectFps: Int,
    durationMs: Long,
    trackWidthPx: Int,
    onTrackSelect: () -> Unit,
    onLayerSelect: (String?) -> Unit,
    onLayerDelete: (String) -> Unit,
    onPlayheadChange: (Long) -> Unit,
    onClipMove: (String, Int, Long) -> Unit,
    onClipSplit: (String, Long) -> Unit
) {
    val msPerPixel = if (durationMs <= 0) 1f else (durationMs.toFloat() / trackWidthPx.coerceAtLeast(1))
    val totalWidthPx = if (durationMs <= 0) 200 else (durationMs / msPerPixel).roundToInt().coerceAtLeast(200)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(track.heightDp.dp)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.1f)
                else Color.Transparent
            )
    ) {
        // Clips area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val tappedMs = (offset.x * msPerPixel).toLong().coerceIn(0, durationMs)
                        onPlayheadChange(tappedMs)
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .width(totalWidthPx.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
            ) {
                track.layers.forEach { layer ->
                    DraggableClipItem(
                        layer = layer,
                        trackIndex = trackIndex,
                        trackHeightDp = track.heightDp,
                        msPerPixel = msPerPixel,
                        zoomLevel = zoomLevel,
                        durationMs = durationMs,
                        isSelected = layer.id == selectedLayerId,
                        trackLocked = track.locked,
                        onSelect = { onLayerSelect(layer.id) },
                        onDelete = { onLayerDelete(layer.id) },
                        onMove = { toTrack, toStartMs -> onClipMove(layer.id, toTrack, toStartMs) },
                        onSplit = { splitAtMs -> onClipSplit(layer.id, splitAtMs) },
                        onPlayheadChange = onPlayheadChange
                    )
                }
            }
        }
    }
}

@Composable
private fun DraggableClipItem(
    layer: Layer,
    trackIndex: Int,
    trackHeightDp: Int,
    msPerPixel: Float,
    zoomLevel: Float,
    durationMs: Long,
    isSelected: Boolean,
    trackLocked: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int, Long) -> Unit,
    onSplit: (Long) -> Unit,
    onPlayheadChange: (Long) -> Unit
) {
    val color = layerColor(layer)
    val startPx = (layer.startMs / msPerPixel).roundToInt()
    val widthPx = (layer.durationMs / msPerPixel).roundToInt().coerceAtLeast(40)

    var isDragging by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .offset { IntOffset(startPx + dragOffsetPx.roundToInt(), 0) }
            .width(widthPx.dp)
            .fillMaxHeight()
            .padding(horizontal = 1.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) color.copy(alpha = 0.9f) else color.copy(alpha = 0.7f))
            .then(
                if (isSelected) Modifier.border(2.dp, Color.White, RoundedCornerShape(4.dp))
                else Modifier
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSelect() },
                    onLongPress = {
                        if (!trackLocked) {
                            // Long press to split at midpoint
                            val splitAt = layer.startMs + layer.durationMs / 2
                            onSplit(splitAt)
                        }
                    }
                )
            }
            .then(
                if (!trackLocked) {
                    Modifier.draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            dragOffsetPx = (dragOffsetPx + delta).coerceIn(
                                -(startPx).toFloat(),
                                (durationMs / msPerPixel - startPx - widthPx).coerceAtLeast(0f)
                            )
                        },
                        onDragStopped = {
                            val newStartMs = ((startPx + dragOffsetPx) * msPerPixel).toLong().coerceAtLeast(0)
                            if (abs(dragOffsetPx) > 5) {
                                onMove(trackIndex, newStartMs)
                            }
                            dragOffsetPx = 0f
                        }
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                layer.name,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(18.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        "Delete",
                        modifier = Modifier.size(12.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayheadLine(
    playheadMs: Long,
    durationMs: Long,
    zoomLevel: Float,
    trackHeadersWidth: Dp,
    totalHeight: Dp,
    onPlayheadChange: (Long) -> Unit
) {
    if (durationMs <= 0) return

    val totalWidthPx = 2000 // approximate
    val msPerPixel = durationMs.toFloat() / totalWidthPx
    val playheadX = (playheadMs / msPerPixel).dp

    Box(
        modifier = Modifier
            .offset(x = playheadX)
            .width(2.dp)
            .height(totalHeight)
    ) {
        // Draggable handle at top
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(12.dp)
                .offset(x = (-5).dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.Red)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val newX = (playheadMs / msPerPixel + dragAmount.x).coerceIn(0f, totalWidthPx.toFloat())
                        onPlayheadChange((newX * msPerPixel).toLong().coerceIn(0, durationMs))
                    }
                }
        )
        // Vertical line
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.Red.copy(alpha = 0.7f))
        )
    }
}

@Composable
private fun MarkersOverlay(
    markers: List<Marker>,
    playheadMs: Long,
    durationMs: Long,
    zoomLevel: Float,
    onMarkerClick: (Marker) -> Unit,
    onMarkerDelete: (Marker) -> Unit,
    modifier: Modifier = Modifier
) {
    if (durationMs <= 0 || markers.isEmpty()) return

    val msPerPixel = durationMs.toFloat() / 1000f
    val totalWidthPx = (durationMs / msPerPixel).roundToInt().coerceAtLeast(200)

    Box(
        modifier = modifier
            .width(totalWidthPx.dp)
            .height(24.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        markers.forEach { marker ->
            val x = (marker.timestampMs / msPerPixel).dp
            Box(
                modifier = Modifier
                    .offset(x = x)
                    .width(8.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(marker.color))
                    .clickable { onMarkerClick(marker) }
            )
        }
    }
}

@Composable
private fun TransportBar(
    isPlaying: Boolean,
    playheadMs: Long,
    durationMs: Long,
    currentTimeDisplay: String,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Time display
            Text(
                "$currentTimeDisplay / ${formatDuration(durationMs)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Transport buttons
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSeek(0L) }) {
                    Icon(Icons.Default.SkipPrevious, "Go to start")
                }
                IconButton(onClick = { onSeek((playheadMs - 10000).coerceAtLeast(0)) }) {
                    Icon(Icons.Default.FastRewind, "Rewind 10s")
                }
                FilledIconButton(
                    onClick = onPlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(onClick = { onSeek((playheadMs + 10000).coerceAtMost(durationMs)) }) {
                    Icon(Icons.Default.FastForward, "Forward 10s")
                }
                // Add marker button
                IconButton(onClick = { /* marker at current position */ }) {
                    Icon(Icons.Default.Flag, "Add marker")
                }
            }

            // Playback indicator
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (isPlaying) Color(0xFF22C55E) else MaterialTheme.colorScheme.outline)
            )
        }
    }
}

@Composable
private fun LayerToolbar(
    onAddLayer: (AddLayerUseCase.LayerTypeInput) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(Icons.Default.VideoLibrary, "Video", AddLayerUseCase.LayerTypeInput.VIDEO),
                Triple(Icons.Default.Image, "Image", AddLayerUseCase.LayerTypeInput.IMAGE),
                Triple(Icons.Default.TextFields, "Text", AddLayerUseCase.LayerTypeInput.TEXT),
                Triple(Icons.Default.Category, "Shape", AddLayerUseCase.LayerTypeInput.SHAPE)
            ).forEach { (icon, label, type) ->
                LayerToolButton(icon = icon, label = label) { onAddLayer(type) }
            }
        }
    }
}

@Composable
private fun LayerToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Icon(icon, label, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
