/*
 * Copyright 2025 Google LLC. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.cahier.features.text

import android.content.ClipData
import android.content.ClipDescription
import android.net.Uri
import android.view.DragAndDropPermissions
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.cahier.R
import com.example.cahier.core.data.Note
import com.example.cahier.core.ui.CahierUiState
import com.example.cahier.core.ui.FocusedFieldEnum
import com.example.cahier.core.ui.theme.CahierAppTheme
import com.example.cahier.core.utils.CameraDialog
import com.example.cahier.core.utils.createDropTarget
import com.example.cahier.features.home.NotePreviewParameterProvider
import com.example.cahier.features.text.viewmodel.CanvasScreenViewModel

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun TextNoteCanvasScreen(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    canvasScreenViewModel: CanvasScreenViewModel = hiltViewModel(),
) {
    val uiState by canvasScreenViewModel.uiState.collectAsStateWithLifecycle()

    var titleState by
    rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(uiState.note.title))
    }

    var bodyState by
    rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(uiState.note.text ?: ""))
    }

    LaunchedEffect(uiState.note.id) {
        if (titleState.text != uiState.note.title) {
            titleState = TextFieldValue(uiState.note.title)
        }
        if (bodyState.text != (uiState.note.text ?: "")) {
            bodyState = TextFieldValue(uiState.note.text ?: "")
        }
    }

    val imagePickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            uri?.let { canvasScreenViewModel.handlePickedImageUri(it) }
        }

    NoteCanvasContent(
        uiState = uiState,
        titleState = titleState,
        onTitleChange = {
            titleState = it
            canvasScreenViewModel.updateNoteTitle(it.text)
        },
        bodyState = bodyState,
        onBodyChange = {
            bodyState = it
            canvasScreenViewModel.updateNoteText(it.text)
        },
        onExit = onExit,
        imagePickerLauncher = imagePickerLauncher,
        onImageCaptured = { imageUri -> canvasScreenViewModel.handlePickedImageUri(imageUri) },
        onDiscardImages = { imageList ->
            canvasScreenViewModel.deleteImageFiles(imageList)
        },
        onToggleFavorite = { canvasScreenViewModel.toggleFavorite() },
        onDroppedUri = { uri, permissions ->
            canvasScreenViewModel.handleDroppedUri(
                uri,
                permissions
            )
        },
        onCreateShareableUri = { uriString -> canvasScreenViewModel.createShareableUri(uriString) },
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCanvasContent(
    uiState: CahierUiState,
    titleState: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    bodyState: TextFieldValue,
    onBodyChange: (TextFieldValue) -> Unit,
    onExit: () -> Unit,
    imagePickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
    onImageCaptured: (Uri) -> Unit,
    onDiscardImages: (List<Uri>) -> Unit,
    onToggleFavorite: () -> Unit,
    onDroppedUri: (Uri, DragAndDropPermissions?) -> Unit,
    onCreateShareableUri: suspend (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var focusedFieldEnum by rememberSaveable { mutableStateOf(FocusedFieldEnum.None) }
    val titleFocusRequester = remember { FocusRequester() }
    val bodyFocusRequester = remember { FocusRequester() }
    val activity = LocalActivity.current as? ComponentActivity

    LaunchedEffect(focusedFieldEnum) {
        when (focusedFieldEnum) {
            FocusedFieldEnum.Title -> titleFocusRequester.requestFocus()
            FocusedFieldEnum.Body -> {
                if (uiState.note.text != null) {
                    bodyFocusRequester.requestFocus()
                } else {
                    focusedFieldEnum = FocusedFieldEnum.None
                }
            }

            FocusedFieldEnum.None -> {
                /* Do nothing. */
            }
        }
    }

    val dropTarget: DragAndDropTarget = remember { createDropTarget(activity, onDroppedUri) }

    var showCameraDialog by remember { mutableStateOf(false) }

    if (showCameraDialog) {
        CameraDialog(
            onImageCaptured = { imageUri ->
                onImageCaptured(imageUri)
            },
            onDismissRequest = { imageList ->
                onDiscardImages(imageList)
                showCameraDialog = false
            }
        )
    }

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        event.mimeTypes().any { it.startsWith("image/") }
                    },
                    target = dropTarget,
                ),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                NoteCanvasTopBar(
                    titleState = titleState,
                    onTitleChange = onTitleChange,
                    titleFocusRequester = titleFocusRequester,
                    onTitleFocusChanged = {
                        if (it.isFocused)
                            focusedFieldEnum = FocusedFieldEnum.Title
                    },
                    imagePickerLauncher = imagePickerLauncher,
                    onShowCameraDialog = { showCameraDialog = true },
                    isFavorite = uiState.note.isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onExit = onExit
                )

                NoteCanvasBody(
                    note = uiState.note,
                    bodyState = bodyState,
                    onBodyChange = onBodyChange,
                    bodyFocusRequester = bodyFocusRequester,
                    onBodyFocusChanged = {
                        if (it.isFocused) focusedFieldEnum = FocusedFieldEnum.Body
                    },
                    onCreateShareableUri = onCreateShareableUri,
                )
            }



        }

    }
}

@Composable
private fun NoteCanvasTopBar(
    titleState: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    titleFocusRequester: FocusRequester,
    onTitleFocusChanged: (FocusState) -> Unit,
    imagePickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
    onShowCameraDialog: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var optionsMenuExpanded by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // TODO(b/573149579)
        @Suppress("DEPRECATION")
        TextField(
            value = titleState,
            onValueChange = onTitleChange,
            placeholder = { Text(stringResource(R.string.title)) },
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(titleFocusRequester)
                    .onFocusChanged(onTitleFocusChanged),
            keyboardOptions =
                KeyboardOptions(
                    autoCorrectEnabled = true,
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            textStyle = MaterialTheme.typography.titleLarge,
        )

        Box {
            IconButton(onClick = { optionsMenuExpanded = true }) {
                Icon(
                    painter = painterResource(R.drawable.menu_24px),
                    contentDescription = stringResource(R.string.more_options),
                )
            }
            NoteCanvasDropdownMenu(
                expanded = optionsMenuExpanded,
                onDismissRequest = { optionsMenuExpanded = false },
                onUploadImage = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onCaptureImage = onShowCameraDialog,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onExit = onExit
            )
        }
    }
}

@Composable
private fun NoteCanvasDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onUploadImage: () -> Unit,
    onCaptureImage: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.upload_image)) },
            onClick = {
                onDismissRequest()
                onUploadImage()
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.image_24px),
                    contentDescription = stringResource(R.string.add_image),
                )
            },
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.capture_image)) },
            onClick = {
                onDismissRequest()
                onCaptureImage()
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_add_photo_24),
                    contentDescription = stringResource(R.string.add_image),
                )
            },
        )

        DropdownMenuItem(
            text = {
                Text(
                    if (isFavorite) stringResource(R.string.unfavorite) else stringResource(R.string.favorite)
                )
            },
            onClick = {
                onDismissRequest()
                onToggleFavorite()
            },
            leadingIcon = {
                Icon(
                    painter =
                        painterResource(
                            if (isFavorite) R.drawable.favorite_24px_filled else R.drawable.favorite_24px
                        ),
                    contentDescription =
                        if (isFavorite) stringResource(R.string.unfavorite)
                        else stringResource(R.string.favorite),
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            },
        )

        DropdownMenuItem(
            text = { Text(stringResource(R.string.exit)) },
            onClick = {
                onDismissRequest()
                onExit()
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.exit_to_app_24px),
                    contentDescription = null
                )
            },
        )
    }
}

@Composable
private fun NoteCanvasBody(
    note: Note,
    bodyState: TextFieldValue,
    onBodyChange: (TextFieldValue) -> Unit,
    bodyFocusRequester: FocusRequester,
    onBodyFocusChanged: (FocusState) -> Unit,
    onCreateShareableUri: suspend (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        item {
            note.text?.let {
                // TODO(b/573149579)
                @Suppress("DEPRECATION")
                TextField(
                    value = bodyState,
                    placeholder = { Text(stringResource(R.string.note)) },
                    onValueChange = onBodyChange,
                    keyboardOptions =
                        KeyboardOptions(
                            autoCorrectEnabled = true,
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .focusRequester(bodyFocusRequester)
                            .onFocusChanged(onBodyFocusChanged),
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        items(items = note.imageUriList ?: emptyList(), key = { it }) { imageUriString ->
            NoteImage(imageUriString = imageUriString, onCreateShareableUri = onCreateShareableUri)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteImage(
    imageUriString: String,
    onCreateShareableUri: suspend (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var clipData by remember { mutableStateOf<ClipData?>(null) }

    LaunchedEffect(imageUriString) {
        val shareableUri = onCreateShareableUri(imageUriString)
        shareableUri.let {
            clipData =
                ClipData(
                    ClipDescription("Image", arrayOf("image/*")),
                    ClipData.Item(shareableUri.toString()),
                )
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .dragAndDropSource { _ ->
                    clipData?.let {
                        DragAndDropTransferData(
                            clipData = it,
                            flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
                        )
                    }
                }
    ) {
        AsyncImage(
            model = imageUriString,
            contentDescription = stringResource(R.string.uploaded_image),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun NoteCanvasScreenPreview(@PreviewParameter(NotePreviewParameterProvider::class) note: Note) {
    CahierAppTheme {
        NoteCanvasContent(
            uiState = CahierUiState(note = note),
            titleState = TextFieldValue(note.title),
            onTitleChange = {},
            bodyState = TextFieldValue(note.text ?: ""),
            onBodyChange = {},
            onExit = {},
            imagePickerLauncher =
                rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia(),
                    onResult = {},
                ),
            onToggleFavorite = {},
            onDroppedUri = { _, _ -> },
            onCreateShareableUri = { _ -> },
            onImageCaptured = {},
            onDiscardImages = {}
        )
    }
}
