package ch.rhenosys.docket.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.rhenosys.docket.R
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.graph
import coil3.compose.AsyncImage

/** Rendered preview of a sketch, loaded from the media directory. */
@Composable
fun SketchPreview(sketch: Sketch, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val media = LocalContext.current.graph.media
    AsyncImage(
        model = sketch.previewFile?.let { media.file(it) },
        contentDescription = stringResource(R.string.image),
        contentScale = contentScale,
        modifier = modifier,
    )
}

/** Buttons to add a photo, a gallery image or an empty drawing. */
@Composable
fun AddMediaButtons(
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onDraw: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = onCamera, label = { Text(stringResource(R.string.photo)) },
            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp)) })
        AssistChip(onClick = onGallery, label = { Text(stringResource(R.string.image)) },
            leadingIcon = { Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)) })
        AssistChip(onClick = onDraw, label = { Text(stringResource(R.string.sketch)) },
            leadingIcon = { Icon(Icons.Outlined.Draw, null, Modifier.size(18.dp)) })
    }
}

/** Horizontal strip of thumbnails. Tap opens, long press asks to delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttachmentStrip(
    sketches: List<Sketch>,
    onOpen: (Sketch) -> Unit,
    onDelete: (Sketch) -> Unit,
    thumbSize: Dp = 96.dp,
) {
    var confirm by remember { mutableStateOf<Sketch?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(sketches, key = { it.id }) { s ->
            SketchPreview(
                s,
                Modifier
                    .size(thumbSize)
                    .clip(MaterialTheme.shapes.small)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .combinedClickable(onClick = { onOpen(s) }, onLongClick = { confirm = s }),
            )
        }
    }
    confirm?.let { s ->
        ConfirmDeleteImage(onConfirm = { confirm = null; onDelete(s) }, onDismiss = { confirm = null })
    }
}

@Composable
fun ConfirmDeleteImage(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_image_title)) },
        text = { Text(stringResource(R.string.delete_image_text)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Suppress("unused")
private val spacer = @Composable { Spacer(Modifier.width(0.dp)) }
