package ch.rhenosys.docket.ui.drawing

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowRightAlt
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.rhenosys.docket.R
import ch.rhenosys.docket.drawing.PaperColor
import ch.rhenosys.docket.drawing.Tool
import ch.rhenosys.docket.drawing.buildPath
import ch.rhenosys.docket.drawing.drawSketchContent
import ch.rhenosys.docket.drawing.drawStrokePath
import ch.rhenosys.docket.graph

/** Simple eraser glyph (a tilted block) since the icon set has none. */
private val EraserIcon: ImageVector by lazy {
    ImageVector.Builder("Eraser", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f) {
            moveTo(15.5f, 4.5f)
            lineTo(20f, 9f)
            lineTo(10f, 19f)
            lineTo(5.5f, 19f)
            lineTo(3.5f, 17f)
            lineTo(3.5f, 15f)
            close()
            moveTo(9f, 10.5f)
            lineTo(14f, 15.5f)
            moveTo(10f, 19f)
            lineTo(20f, 19f)
        }
    }.build()
}

private fun toolIcon(t: Tool): ImageVector = when (t) {
    Tool.PEN -> Icons.Outlined.Edit
    Tool.MARKER -> Icons.Outlined.BorderColor
    Tool.ERASER -> EraserIcon
    Tool.LINE -> Icons.Outlined.HorizontalRule
    Tool.ARROW -> Icons.AutoMirrored.Filled.ArrowRightAlt
    Tool.RECT -> Icons.Outlined.CropSquare
    Tool.ELLIPSE -> Icons.Outlined.RadioButtonUnchecked
}

@StringRes
private fun toolLabel(t: Tool): Int = when (t) {
    Tool.PEN -> R.string.tool_pen
    Tool.MARKER -> R.string.tool_marker
    Tool.ERASER -> R.string.tool_eraser
    Tool.LINE -> R.string.tool_line
    Tool.ARROW -> R.string.tool_arrow
    Tool.RECT -> R.string.tool_rect
    Tool.ELLIPSE -> R.string.tool_ellipse
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingScreen(sketchId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val graph = context.graph
    val vm: DrawingViewModel = viewModel { DrawingViewModel(graph, sketchId) }
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val density = LocalDensity.current

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(0f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var overflow by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val sketch = vm.sketch
    val canvasW = sketch?.width ?: 1
    val canvasH = vm.canvasHeight.coerceAtLeast(1)
    val fitScale = if (viewSize.width > 0) viewSize.width / canvasW.toFloat() else 1f

    fun resetView() {
        if (viewSize.width == 0 || sketch == null) return
        val s = minOf(viewSize.width / canvasW.toFloat(), viewSize.height / canvasH.toFloat()).let {
            // Prefer filling the width for tall pages; small pages are shown whole.
            if (canvasH * (viewSize.width / canvasW.toFloat()) > viewSize.height) viewSize.width / canvasW.toFloat() else it
        }
        scale = s
        offsetX = (viewSize.width - canvasW * s) / 2f
        offsetY = if (canvasH * s < viewSize.height) (viewSize.height - canvasH * s) / 2f else 0f
    }

    fun clampOffsets() {
        val cw = canvasW * scale; val ch = canvasH * scale
        val margin = with(density) { 48.dp.toPx() }
        offsetX = if (cw <= viewSize.width) (viewSize.width - cw) / 2f
        else offsetX.coerceIn(viewSize.width - cw - margin, margin)
        offsetY = if (ch <= viewSize.height) offsetY.coerceIn(0f, viewSize.height - ch)
        else offsetY.coerceIn(viewSize.height - ch - margin, margin)
    }

    LaunchedEffect(viewSize, sketch?.id) {
        if (scale == 0f) resetView()
    }

    fun leave() {
        vm.save()
        onBack()
    }
    BackHandler { leave() }

    val stylusOnly by rememberUpdatedState(settings.stylusOnly)
    val eraseRadiusPx = with(density) { 14.dp.toPx() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.draw_title)) },
                navigationIcon = {
                    IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                },
                actions = {
                    IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.action_undo))
                    }
                    IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.redo))
                    }
                    Box {
                        IconButton(onClick = { overflow = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(expanded = overflow, onDismissRequest = { overflow = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.extend_page)) }, onClick = {
                                overflow = false; vm.extendPage()
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.reset_view)) }, onClick = {
                                overflow = false; resetView()
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.clear_all_menu)) }, onClick = {
                                overflow = false; confirmClear = true
                            })
                        }
                    }
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.Default.Check, stringResource(R.string.action_done), tint = MaterialTheme.colorScheme.primary)
                    }
                },
            )
        },
        bottomBar = { DrawingToolbar(vm) },
    ) { padding ->
        val background = vm.background
        val strokes = vm.strokes
        val currentTool = vm.currentTool
        val currentPoints = vm.currentPoints
        val surround = MaterialTheme.colorScheme.surfaceContainerHighest
        Canvas(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .clipToBounds()
                .background(surround)
                .onSizeChanged { viewSize = it }
                .pointerInput(sketch?.id, canvasH, viewSize, fitScale) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val isPen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        var drawing = vm.sketch != null && (!stylusOnly || isPen)
                        var transforming = !drawing
                        fun toCanvas(p: Offset) = Offset((p.x - offsetX) / scale, (p.y - offsetY) / scale)
                        val radius = eraseRadiusPx / scale
                        if (drawing) vm.onDown(toCanvas(down.position), down.type == PointerType.Eraser, radius)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (drawing && pressed > 1) {
                                // Two fingers: switch from drawing to zoom/pan.
                                vm.onCancel()
                                drawing = false
                                transforming = true
                            }
                            if (drawing) {
                                val c = event.changes.firstOrNull { it.id == down.id }
                                if (c != null && c.pressed) {
                                    c.historical.forEach { vm.onMove(toCanvas(it.position), radius) }
                                    vm.onMove(toCanvas(c.position), radius)
                                    c.consume()
                                }
                            } else if (transforming) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (centroid != Offset.Unspecified && scale > 0f) {
                                    val minScale = fitScale * 0.5f
                                    val maxScale = fitScale * 8f
                                    val newScale = (scale * zoom).coerceIn(minScale, maxScale)
                                    val z = newScale / scale
                                    offsetX = centroid.x - (centroid.x - offsetX) * z + pan.x
                                    offsetY = centroid.y - (centroid.y - offsetY) * z + pan.y
                                    scale = newScale
                                    clampOffsets()
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (drawing) vm.onUp()
                    }
                },
        ) {
            if (sketch == null || scale == 0f) return@Canvas
            translate(offsetX, offsetY) {
                scale(scale, scale, pivot = Offset.Zero) {
                    // Soft shadow around the page.
                    drawRect(Color.Black.copy(alpha = 0.08f), topLeft = Offset(4f / scale, 6f / scale), size = Size(canvasW.toFloat(), canvasH.toFloat()))
                    drawSketchContent(canvasW, canvasH, background, strokes)
                    if (currentTool != null && currentTool != Tool.ERASER && currentPoints.isNotEmpty()) {
                        val pts = currentPoints.toList()
                        drawStrokePath(currentTool, vm.color, vm.strokeWidth(currentTool), buildPath(currentTool, pts))
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_all_title)) },
            text = { Text(stringResource(R.string.clear_all_text)) },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearAll() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun DrawingToolbar(vm: DrawingViewModel) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tool.entries.forEach { t ->
                    FilledIconToggleButton(
                        checked = vm.tool == t,
                        onCheckedChange = { vm.selectTool(t) },
                        colors = IconButtonDefaults.filledIconToggleButtonColors(
                            containerColor = Color.Transparent,
                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    ) {
                        Icon(
                            toolIcon(t), stringResource(toolLabel(t)),
                            modifier = if (t == Tool.LINE) Modifier.rotate(-45f) else Modifier,
                        )
                    }
                }
                SizePicker(vm)
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PenColors.forEach { c ->
                    val selected = vm.color == c && vm.tool != Tool.ERASER
                    Box(
                        Modifier
                            .size(30.dp)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            )
                            .padding(if (selected) 5.dp else 2.dp)
                            .background(Color(c), CircleShape)
                            .clickable { vm.selectColor(c) },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/** Dot whose size reflects the stroke width. */
@Composable
private fun SizeDot(index: Int, color: Color) {
    Box(Modifier.size((4 + index * 4).dp).background(color, CircleShape))
}

/** One button showing the current stroke size; opens a menu with all sizes. */
@Composable
private fun SizePicker(vm: DrawingViewModel) {
    var open by remember { mutableStateOf(false) }
    val dotColor = MaterialTheme.colorScheme.onSurface
    Box {
        Box(
            Modifier
                .size(40.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { open = true },
            contentAlignment = Alignment.Center,
        ) { SizeDot(vm.sizeIndex, dotColor) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PenSizes.indices.forEach { i ->
                DropdownMenuItem(
                    text = {
                        Box(Modifier.width(56.dp).height(24.dp), contentAlignment = Alignment.Center) {
                            SizeDot(i, if (vm.sizeIndex == i) MaterialTheme.colorScheme.primary else dotColor)
                        }
                    },
                    onClick = { open = false; vm.selectSize(i) },
                )
            }
        }
    }
}

@Suppress("unused")
private val paper = PaperColor
