package com.example.cahier.core.utils


import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as ComposePreview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.example.cahier.R
import com.example.cahier.core.ui.theme.GreenLight
import com.example.cahier.core.ui.theme.White
import kotlinx.coroutines.awaitCancellation
import java.io.File
import java.util.UUID


private val BUTTON_BACKGROUND_COLOR = White
private val BUTTON_ICON_TINT_COLOR = GreenLight
private val CAMERA_BACKGROUND_COLOR = Color.DarkGray

private val BUTTON_SIZE_MEDIUM = 70.dp
private val ICON_SIZE_MEDIUM = 40.dp
private val BUTTON_SIZE_SMALL = 35.dp
private val ICON_SIZE_SMALL = 24.dp

private val SCREEN_EDGE_PADDING = 24.dp
private val BOTTOM_CONTROLS_PADDING = 40.dp
private val CONTROLS_SPACING = 32.dp

private const val CAMERA_DIALOG_TAG = "CameraDialogTag"


// Uri isn't a primitive, so the discard list is stored as strings to survive process death.
private val UriListSaver = listSaver<MutableList<Uri>, String>(
    save = { list -> list.map { it.toString() } },
    restore = { saved -> saved.map { Uri.parse(it) }.toMutableList() }
)


@Composable
fun CameraDialog(
    onImageCaptured: (Uri) -> Unit,
    onDismissRequest: (List<Uri>) -> Unit
) {
    // Cache files the caller must delete. Saveable so a rotation can't orphan them.
    val discardedUris = rememberSaveable(saver = UriListSaver) { mutableListOf<Uri>() }

    // Photo on the review screen that hasn't been accepted or retaken yet.
    var pendingUri by rememberSaveable { mutableStateOf<Uri?>(null) }


    Dialog(
        onDismissRequest = {
            onDismissRequest(discardedUris + listOfNotNull(pendingUri))
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            usePlatformDefaultWidth = false
        )
    ) {
        CameraDialogContent(
            modifier = Modifier
                .fillMaxSize()
                .background(CAMERA_BACKGROUND_COLOR),
            capturedUri = pendingUri,
            onPhotoTaken = { pendingUri = it },
            onAccept = { uri ->
                pendingUri = null // accepted, so it must not be deleted
                onImageCaptured(uri)
                onDismissRequest(discardedUris.toList())
            },
            onRetake = {
                pendingUri?.let { discardedUris.add(it) }
                pendingUri = null
            },
            onClose = {
                onDismissRequest(discardedUris + listOfNotNull(pendingUri))
            }
        )
    }
}


@Composable
private fun CameraDialogContent(
    modifier: Modifier,
    capturedUri: Uri?,
    onPhotoTaken: (Uri) -> Unit,
    onAccept: (Uri) -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current

    // Lives here rather than in CaptureContent, so the chosen camera survives a retake.
    var useFrontCamera by rememberSaveable { mutableStateOf(false) }

    var hasPermission by remember { mutableStateOf(context.hasCameraPermission()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    // The user may grant the permission in system Settings and come back to the dialog.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPermission = context.hasCameraPermission()
    }

    LaunchedEffect(Unit) {
        if (!hasPermission)
            permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // Review screen: back retakes the photo. Everywhere else: back closes the dialog.
    BackHandler {
        if (capturedUri != null)
            onRetake()
        else
            onClose()
    }

    when {
        !hasPermission -> NoPermissionBox(
            modifier = modifier,
            onBtnClicked = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        )

        capturedUri != null -> ReviewContent(
            modifier = modifier,
            uri = capturedUri,
            onAccept = {
                onAccept(capturedUri)
            },
            onRetake = onRetake
        )

        else -> CaptureContent(
            modifier = modifier,
            useFrontCamera = useFrontCamera,
            onSwitchCamera = { useFrontCamera = !useFrontCamera },
            onPhotoTaken = onPhotoTaken,
            onClose = onClose
        )
    }
}

// ── Screens ─────────────────────────────────────────────────────────────────

@Composable
private fun CaptureContent(
    modifier: Modifier,
    useFrontCamera: Boolean,
    onSwitchCamera: () -> Unit,
    onPhotoTaken: (Uri) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current

    val isInspecting = LocalInspectionMode.current

    val cameraSelector = if (useFrontCamera) {
        CameraSelector.DEFAULT_FRONT_CAMERA
    } else {
        CameraSelector.DEFAULT_BACK_CAMERA
    }

    val hasFrontCamera by produceState(initialValue = false) {
        if (!isInspecting) {
            val provider = ProcessCameraProvider.awaitInstance(context)
            value = runCatching {
                provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            }.getOrDefault(false)
        }
    }

    val imageCapture = remember {
        ImageCapture
            .Builder()
            .build()
    }
    var isCapturing by remember { mutableStateOf(false) }

    Box(modifier) {
        if (isInspecting) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        } else {
            LiveCameraPreview(
                imageCapture = imageCapture,
                cameraSelector = cameraSelector,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (hasFrontCamera) {
            CircleButtonWithIcon(
                icon = Icons.Default.FlipCameraAndroid,
                contentDescription = stringResource(R.string.camera_switch),
                buttonSize = BUTTON_SIZE_SMALL,
                iconSize = ICON_SIZE_SMALL,
                onClick = {
                    if (!isCapturing)
                        onSwitchCamera()
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(SCREEN_EDGE_PADDING)
            )
        }

        CircleButtonWithIcon(
            icon = Icons.Default.Close,
            contentDescription = stringResource(R.string.camera_close),
            buttonSize = BUTTON_SIZE_SMALL,
            iconSize = ICON_SIZE_SMALL,
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(SCREEN_EDGE_PADDING)
        )

        CircleButtonWithIcon(
            icon = Icons.Default.CameraAlt,
            contentDescription = stringResource(R.string.camera_take_photo),
            buttonSize = BUTTON_SIZE_MEDIUM,
            iconSize = ICON_SIZE_MEDIUM,
            onClick = {
                if (!isCapturing) {
                    isCapturing = true
                    takePhoto(
                        context = context,
                        imageCapture = imageCapture,
                        onSaved = { uri ->
                            isCapturing = false
                            onPhotoTaken(uri)
                        },
                        onFailure = { isCapturing = false }
                    )
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BOTTOM_CONTROLS_PADDING)
        )
    }
}

@Composable
private fun ReviewContent(
    modifier: Modifier,
    uri: Uri,
    onAccept: () -> Unit,
    onRetake: () -> Unit
) {
    Box(modifier) {
        AsyncImage(
            model = uri,
            contentDescription = stringResource(R.string.camera_captured_image_description),
            modifier = Modifier.fillMaxSize()
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(CONTROLS_SPACING),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BOTTOM_CONTROLS_PADDING)
        ) {
            CircleButtonWithIcon(
                icon = Icons.Default.Check,
                contentDescription = stringResource(R.string.camera_accept),
                buttonSize = BUTTON_SIZE_MEDIUM,
                iconSize = ICON_SIZE_MEDIUM,
                onClick = onAccept
            )
            CircleButtonWithIcon(
                icon = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.camera_retake),
                buttonSize = BUTTON_SIZE_MEDIUM,
                iconSize = ICON_SIZE_MEDIUM,
                onClick = onRetake
            )
        }
    }
}

@Composable
private fun NoPermissionBox(
    modifier: Modifier,
    onBtnClicked: () -> Unit
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Button(onClick = onBtnClicked) {
            Text(stringResource(R.string.grant_camera_permission))
        }
        Text(
            text = stringResource(R.string.need_camera_permission),
            modifier = Modifier.padding(start = 40.dp, top = 32.dp, end = 40.dp),
            color = Color.LightGray,
            textAlign = TextAlign.Center
        )
    }
}

// ── Camera ──────────────────────────────────────────────────────────────────

@Composable
private fun LiveCameraPreview(
    imageCapture: ImageCapture,
    cameraSelector: CameraSelector,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    // Restarts when the selector changes. The previous run unbinds in `finally`,
    // then the new camera is bound. Leaving composition also unbinds the camera.
    LaunchedEffect(lifecycleOwner, imageCapture, cameraSelector) {
        val cameraProvider = ProcessCameraProvider.awaitInstance(context)
        val preview = Preview.Builder().build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
        try {
            cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageCapture)
            awaitCancellation()
        } finally {
            cameraProvider.unbind(preview, imageCapture)
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

private fun takePhoto(
    context: Context,
    imageCapture: ImageCapture,
    onSaved: (Uri) -> Unit,
    onFailure: () -> Unit
) {
    val photoFile = File(context.cacheDir, "img_${UUID.randomUUID()}.jpg")
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onSaved(output.savedUri ?: Uri.fromFile(photoFile))
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(CAMERA_DIALOG_TAG, "Failed to capture image", exception)
                photoFile.deleteOnExit()
                onFailure()
            }
        }
    )
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

// ── Shared components ───────────────────────────────────────────────────────

@Composable
private fun CircleButtonWithIcon(
    icon: ImageVector,
    contentDescription: String,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(buttonSize)
            .clip(CircleShape)
            .background(BUTTON_BACKGROUND_COLOR)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = BUTTON_ICON_TINT_COLOR
        )
    }
}

// ── Previews ────────────────────────────────────────────────────────────────

@ComposePreview
@Composable
private fun CircleButtonWithIconPreview() {
    Row(
        modifier = Modifier
            .background(CAMERA_BACKGROUND_COLOR)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        CircleButtonWithIcon(
            icon = Icons.Default.CameraAlt,
            contentDescription = stringResource(R.string.camera_take_photo),
            buttonSize = BUTTON_SIZE_MEDIUM,
            iconSize = ICON_SIZE_MEDIUM,
            onClick = {}
        )
        CircleButtonWithIcon(
            icon = Icons.Default.Close,
            contentDescription = stringResource(R.string.camera_close),
            buttonSize = BUTTON_SIZE_SMALL,
            iconSize = ICON_SIZE_SMALL,
            onClick = {}
        )
    }
}

@ComposePreview
@Composable
private fun NoPermissionBoxPreview() {
    NoPermissionBox(
        modifier = Modifier
            .fillMaxSize()
            .background(CAMERA_BACKGROUND_COLOR),
        onBtnClicked = {}
    )
}


@ComposePreview
@Composable
private fun CaptureContentPreview() {
    CaptureContent(
        modifier = Modifier
            .fillMaxSize()
            .background(CAMERA_BACKGROUND_COLOR),
        useFrontCamera = false,
        onSwitchCamera = {},
        onPhotoTaken = {},
        onClose = {}
    )
}

@ComposePreview
@Composable
private fun ReviewContentPreview() {
    ReviewContent(
        modifier = Modifier
            .fillMaxSize()
            .background(CAMERA_BACKGROUND_COLOR),
        uri = Uri.EMPTY,
        onAccept = {},
        onRetake = {}
    )
}

