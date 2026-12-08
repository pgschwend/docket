package ch.rhenosys.docket.ui.common

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ch.rhenosys.docket.R
import ch.rhenosys.docket.graph
import ch.rhenosys.docket.media.ImportedImage
import kotlinx.coroutines.launch

class ImageActions(
    val takePhoto: () -> Unit,
    val pickImage: () -> Unit,
)

/**
 * Camera and gallery launchers. Picked or captured images are copied into the app's media
 * directory and handed to [onImported].
 */
@Composable
fun rememberImageActions(onImported: suspend (ImportedImage) -> Unit): ImageActions {
    val context = LocalContext.current
    val media = context.graph.media
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onImported)
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }

    fun handle(uri: Uri) {
        scope.launch {
            val image = media.importImage(uri)
            if (image == null) {
                Toast.makeText(context, R.string.image_load_failed, Toast.LENGTH_SHORT).show()
            } else {
                callback(image)
            }
            media.clearCameraCache()
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val target = pendingCamera
        pendingCamera = null
        if (ok && target != null) handle(Uri.parse(target))
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handle(uri)
    }

    return ImageActions(
        takePhoto = {
            val target = media.newCameraTarget()
            pendingCamera = target.toString()
            try {
                camera.launch(target)
            } catch (_: Exception) {
                Toast.makeText(context, R.string.no_camera_app, Toast.LENGTH_SHORT).show()
            }
        },
        pickImage = {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
    )
}
