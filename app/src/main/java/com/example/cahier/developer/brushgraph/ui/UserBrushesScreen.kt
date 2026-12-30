/*
 * Copyright 2026 Google LLC. All rights reserved.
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

package com.example.cahier.developer.brushgraph.ui

import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cahier.R
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.ui.EmptyListState
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.core.ui.theme.CahierAppTheme
import com.example.cahier.developer.brushgraph.viewmodel.UserBrushesViewModel
import kotlin.time.Instant

private object UserBrushesDefaults {
  val MIN_CARD_WIDTH = 160.dp
  // Leaves room below the last row for the speed dial button and its margins.
  val GRID_BOTTOM_PADDING = 88.dp
  val STROKE_PREVIEW_HEIGHT = 96.dp
  const val STROKE_PREVIEW_BRUSH_SIZE = 10f
  const val STROKE_PREVIEW_BRUSH_EPSILON = 0.1f
}

/**
 * Lists the user brushes. A brush that is tapped, created or imported here is opened in the Brush
 * Graph editor.
 */
@Composable
fun UserBrushesScreen(
  navigateToBrushGraph: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: UserBrushesViewModel = hiltViewModel(),
) {
  val userBrushes by viewModel.userBrushes.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val brushFilePickerLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri: Uri?
      ->
      if (uri != null) {
        viewModel.importBrush(uri.toString(), navigateToBrushGraph)
      }
    }

  LaunchedEffect(viewModel, context) {
    viewModel.loadFailed.collect {
      Toast.makeText(context, R.string.bg_err_load_brush, Toast.LENGTH_SHORT).show()
    }
  }

  UserBrushesContent(
    userBrushes = userBrushes,
    onNewBrush = { viewModel.startNewBrush(navigateToBrushGraph) },
    onImportBrush = { brushFilePickerLauncher.launch(arrayOf("*/*")) },
    onOpenBrush = { id -> viewModel.openUserBrush(id, navigateToBrushGraph) },
    onDeleteBrush = viewModel::deleteUserBrush,
    modifier = modifier,
  )
}

@VisibleForTesting
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserBrushesContent(
  userBrushes: List<CustomBrush>,
  onNewBrush: () -> Unit,
  onImportBrush: () -> Unit,
  onOpenBrush: (id: String) -> Unit,
  onDeleteBrush: (id: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val textureStore = LocalTextureStore.current
  val textureGeneration by textureStore.generation.collectAsState()
  val strokeRenderer = remember(textureGeneration) { CanvasStrokeRenderer.create(textureStore) }
  var isSpeedDialExpanded by rememberSaveable { mutableStateOf(false) }

  Scaffold(
    topBar = { TopAppBar(title = { Text(stringResource(R.string.brush_designer_title)) }) },
    floatingActionButton = {
      SpeedDial(
        expanded = isSpeedDialExpanded,
        onExpandedChange = { isSpeedDialExpanded = it },
        contentDescription = stringResource(R.string.user_brushes_cd_add_brush),
      ) { onClose ->
        DropdownMenuItem(
          text = { Text(stringResource(R.string.user_brushes_new)) },
          leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null) },
          onClick = {
            onNewBrush()
            onClose()
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.bg_import)) },
          leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
          onClick = {
            onImportBrush()
            onClose()
          },
        )
      }
    },
    modifier = modifier,
  ) { paddingValues ->
    if (userBrushes.isEmpty()) {
      EmptyListState(
        icon = painterResource(R.drawable.brush_24px),
        title = stringResource(R.string.bg_no_saved_brushes),
        description = stringResource(R.string.user_brushes_empty_description),
        actionPrompt = stringResource(R.string.user_brushes_empty_action_prompt),
        showActionPointer = !isSpeedDialExpanded,
        modifier = Modifier.fillMaxSize().padding(paddingValues),
      )
    } else {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(UserBrushesDefaults.MIN_CARD_WIDTH),
        modifier = Modifier.fillMaxSize().padding(paddingValues),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = UserBrushesDefaults.GRID_BOTTOM_PADDING,
          ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        items(userBrushes, key = { it.id }) { userBrush ->
          UserBrushCard(
            userBrush = userBrush,
            strokeRenderer = strokeRenderer,
            onOpen = { onOpenBrush(userBrush.id) },
            onDelete = { onDeleteBrush(userBrush.id) },
          )
        }
      }
    }
  }
}

/** Shows a stroke of [userBrush], its name and the date it was last saved. */
@Composable
private fun UserBrushCard(
  userBrush: CustomBrush,
  strokeRenderer: CanvasStrokeRenderer,
  onOpen: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strokeColor = MaterialTheme.colorScheme.primary
  val strokeBrush =
    remember(userBrush.brushFamily, strokeColor) {
      Brush.createWithComposeColor(
        userBrush.brushFamily,
        strokeColor,
        size = UserBrushesDefaults.STROKE_PREVIEW_BRUSH_SIZE,
        epsilon = UserBrushesDefaults.STROKE_PREVIEW_BRUSH_EPSILON,
      )
    }
  var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }

  if (showDeleteConfirmation) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirmation = false },
      title = { Text(stringResource(R.string.bg_delete_brush)) },
      text = { Text(stringResource(R.string.user_brushes_delete_confirmation, userBrush.name)) },
      confirmButton = {
        TextButton(
          onClick = {
            onDelete()
            showDeleteConfirmation = false
          }
        ) {
          Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirmation = false }) {
          Text(stringResource(R.string.bg_cancel))
        }
      },
    )
  }

  Card(onClick = onOpen, modifier = modifier) {
    // The preview draws its background a little past its bounds, so it is clipped.
    SineWavePreview(
      brush = strokeBrush,
      strokeRenderer = strokeRenderer,
      modifier =
        Modifier.fillMaxWidth().height(UserBrushesDefaults.STROKE_PREVIEW_HEIGHT).clipToBounds(),
    )
    Row(
      modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = userBrush.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val lastModified = userBrush.lastModified
        if (lastModified != null) {
          Text(
            text =
              DateUtils.formatDateTime(
                LocalContext.current,
                lastModified.toEpochMilliseconds(),
                DateUtils.FORMAT_SHOW_DATE or
                  DateUtils.FORMAT_SHOW_YEAR or
                  DateUtils.FORMAT_ABBREV_MONTH,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      IconButton(onClick = { showDeleteConfirmation = true }) {
        Icon(
          painter = painterResource(R.drawable.delete_24px),
          contentDescription = stringResource(R.string.user_brushes_delete, userBrush.name),
        )
      }
    }
  }
}

@Preview(widthDp = 411, heightDp = 600)
@Composable
private fun UserBrushesContentEmptyPreview() {
  CahierAppTheme {
    UserBrushesContent(
      userBrushes = emptyList(),
      onNewBrush = {},
      onImportBrush = {},
      onOpenBrush = {},
      onDeleteBrush = {},
    )
  }
}

@Preview(widthDp = 411, heightDp = 600)
@Composable
private fun UserBrushesContentPreview() {
  CahierAppTheme {
    UserBrushesContent(
      userBrushes =
        listOf(
          CustomBrush(
            id = "1",
            name = "Marker",
            icon = R.drawable.edit_24px,
            brushFamily = StockBrushes.marker(),
            isRemovable = true,
            lastModified = Instant.fromEpochMilliseconds(1_780_000_000_000L),
          ),
          CustomBrush(
            id = "2",
            name = "A dashed line with a long name",
            icon = R.drawable.edit_24px,
            brushFamily = StockBrushes.dashedLine(),
            isRemovable = true,
            lastModified = Instant.fromEpochMilliseconds(1_770_000_000_000L),
          ),
        ),
      onNewBrush = {},
      onImportBrush = {},
      onOpenBrush = {},
      onDeleteBrush = {},
    )
  }
}
