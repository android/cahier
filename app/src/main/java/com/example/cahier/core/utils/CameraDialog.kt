package com.example.cahier.core.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.example.cahier.R
import com.example.cahier.core.ui.theme.GreenLight
import com.example.cahier.core.ui.theme.White
import java.io.File
import java.util.UUID


private val BUTTON_BACKGROUND_COLOR = White
private val BUTTON_ICON_COLOR = GreenLight

private const val BUTTON_SIZE_MEDIUM = 70
private const val ICON_SIZE_MEDIUM = 40

private const val BUTTON_SIZE_SMALL = 35
private const val ICON_SIZE_SMALL = 24

private const val CAMERA_DIALOG_TAG = "CameraDialogTag"



@Composable
fun CameraDialog(
    onImageCaptured: (Uri) -> Unit,
    onDismissRequest: (List<Uri>) -> Unit
) {
    val mustDeleteImageUris = mutableListOf<Uri>() // to delete discarded images from cache dir
    Dialog(
        onDismissRequest = {
            onDismissRequest(mustDeleteImageUris)
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            usePlatformDefaultWidth = false
        ),
    ) {
        CameraDialogContent(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.DarkGray),
            closeIconClicked = {
                onDismissRequest(mustDeleteImageUris)
            },
            onImageDiscard = { imgUri ->
                mustDeleteImageUris.add(imgUri)
            },
            onImageCaptured = { imgUri ->
                onImageCaptured(imgUri)
                onDismissRequest(mustDeleteImageUris)
            }
        )
    }
}


@Composable
private fun CameraDialogContent(
    modifier: Modifier,
    closeIconClicked: () -> Unit,
    onImageCaptured: (Uri) -> Unit,
    onImageDiscard: (Uri) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission)
            permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        NoPermissionBox(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.DarkGray),
            onBtnClicked = {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        )
        return
    }


    var lastCapturedImage by remember { mutableStateOf<Uri?>(null) }
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember { ImageCapture.Builder().build() }

    LaunchedEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    Box(modifier = modifier) {

        if (lastCapturedImage != null) {
            AsyncImage(
                modifier = Modifier.fillMaxSize(),
                model = lastCapturedImage,
                contentDescription = "captured-image-${lastCapturedImage.toString()}"
            )

            Row(
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .align(Alignment.BottomCenter)
            ) {
                CircleButtonWithIcon(
                    buttonSize = BUTTON_SIZE_MEDIUM,
                    iconSize = ICON_SIZE_MEDIUM,
                    icon = Icons.Default.Check,
                    onClicked = {
                        lastCapturedImage?.let { imageUri ->
                            onImageCaptured(imageUri)
                        }
                    }
                )

                Spacer(Modifier.width(32.dp))

                CircleButtonWithIcon(
                    buttonSize = BUTTON_SIZE_MEDIUM,
                    iconSize = ICON_SIZE_MEDIUM,
                    icon = Icons.Default.Refresh,
                    onClicked = {
                        lastCapturedImage?.let { imageUri ->
                            onImageDiscard(imageUri)
                        }
                        lastCapturedImage = null
                    }
                )
            }

        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .padding(24.dp)
                    .align(Alignment.TopEnd)
            ) {
                CircleButtonWithIcon(
                    buttonSize = BUTTON_SIZE_SMALL,
                    iconSize = ICON_SIZE_SMALL,
                    icon = Icons.Default.Close,
                    onClicked = closeIconClicked
                )
            }

            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                CircleButtonWithIcon(
                    buttonSize = BUTTON_SIZE_MEDIUM,
                    iconSize = ICON_SIZE_MEDIUM,
                    icon = Icons.Default.CameraAlt,
                    onClicked = {
                        capturePhoto(
                            context = context,
                            imageCapture = imageCapture,
                            onSaved = {
                                lastCapturedImage = it
                            }
                        )
                    }
                )
            }

        }

    }
}


private fun capturePhoto(
    context: Context,
    imageCapture: ImageCapture,
    onSaved: (Uri) -> Unit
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
            }
        }
    )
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
        Button(
            onClick = onBtnClicked
        ) {
            Text(stringResource(R.string.grant_camera_permission))
        }
        Text(
            stringResource(R.string.need_camera_permission),
            modifier = Modifier.padding(top = 32.dp, end = 40.dp, start = 40.dp),
            color = Color.LightGray
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
private fun NoPermissionBoxPreview() {
    NoPermissionBox(Modifier.padding(24.dp)) { }
}



@Composable
private fun CircleButtonWithIcon(
    buttonSize: Int,
    iconSize: Int,
    icon: ImageVector,
    onClicked: () -> Unit
) {
    IconButton(
        modifier = Modifier
            .padding(bottom = 40.dp)
            .size(buttonSize.dp)
            .clip(shape = CircleShape)
            .background(BUTTON_BACKGROUND_COLOR),
        onClick = onClicked
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "icon",
            modifier = Modifier.size(iconSize.dp),
            tint = BUTTON_ICON_COLOR
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview
@Composable
private fun CircleButtonWithIconPreview() {
    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircleButtonWithIcon(
            buttonSize = BUTTON_SIZE_MEDIUM,
            iconSize = ICON_SIZE_MEDIUM,
            icon = Icons.Default.CameraAlt,
            onClicked = {}
        )
        Spacer(Modifier.width(24.dp))
        CircleButtonWithIcon(
            buttonSize = BUTTON_SIZE_SMALL,
            iconSize = ICON_SIZE_SMALL,
            icon = Icons.Default.Close,
            onClicked = {}
        )
    }
}



@androidx.compose.ui.tooling.preview.Preview
@Composable
private fun CameraDialogContentPreview() {
    CameraDialogContent(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.DarkGray),
        closeIconClicked = {},
        onImageCaptured = {},
        onImageDiscard = {}
    )
}
