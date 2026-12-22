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

package com.example.cahier.features.drawing

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cahier.R
import com.example.cahier.core.data.CustomBrush
import com.example.cahier.core.ui.BRUSH_SIZES
import com.example.cahier.core.ui.ColorPickerDropdownMenu
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.features.drawing.viewmodel.ActiveTool
import com.example.cahier.features.drawing.viewmodel.DrawingCanvasViewModel
import com.example.cahier.features.drawing.viewmodel.EraserMode
import kotlinx.coroutines.launch

@Composable
fun DrawingToolbox(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  imagePickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
  canUndo: Boolean,
  canRedo: Boolean,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onExit: () -> Unit,
  onEditActiveBrush: () -> Unit,
  isVertical: Boolean,
  onColorPickerClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier, tonalElevation = 4.dp, shape = MaterialTheme.shapes.medium) {
    if (isVertical) {
      VerticalToolbox(
        drawingCanvasViewModel = drawingCanvasViewModel,
        imagePickerLauncher = imagePickerLauncher,
        canUndo = canUndo,
        canRedo = canRedo,
        onUndo = onUndo,
        onRedo = onRedo,
        onExit = onExit,
        onEditActiveBrush = onEditActiveBrush,
        onColorPickerClick = onColorPickerClick,
      )
    } else {
      HorizontalToolbox(
        drawingCanvasViewModel = drawingCanvasViewModel,
        imagePickerLauncher = imagePickerLauncher,
        canUndo = canUndo,
        canRedo = canRedo,
        onUndo = onUndo,
        onRedo = onRedo,
        onExit = onExit,
        onEditActiveBrush = onEditActiveBrush,
        onColorPickerClick = onColorPickerClick,
      )
    }
  }
}

@Composable
internal fun ToolboxBrushControls(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  isVertical: Boolean,
  onColorPickerClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val brushesMenuExpanded = rememberSaveable { mutableStateOf(false) }
  val colorMenuExpanded = rememberSaveable { mutableStateOf(false) }
  val sizeMenuExpanded = rememberSaveable { mutableStateOf(false) }
  val customBrushes by drawingCanvasViewModel.customBrushes.collectAsStateWithLifecycle()
  val activeTool by drawingCanvasViewModel.activeTool.collectAsStateWithLifecycle()

  if (isVertical) {
    Column(modifier = modifier) {
      ToolBoxContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        brushesMenuExpanded = brushesMenuExpanded,
        colorMenuExpanded = colorMenuExpanded,
        sizeMenuExpanded = sizeMenuExpanded,
        customBrushes = customBrushes,
        onColorPickerClick = onColorPickerClick,
        isBrushSelected = activeTool is ActiveTool.Brush,
      )
    }
  } else {
    Row(modifier = modifier) {
      ToolBoxContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        brushesMenuExpanded = brushesMenuExpanded,
        colorMenuExpanded = colorMenuExpanded,
        sizeMenuExpanded = sizeMenuExpanded,
        customBrushes = customBrushes,
        onColorPickerClick = onColorPickerClick,
        isBrushSelected = activeTool is ActiveTool.Brush,
      )
    }
  }
}

@Composable
private fun ToolBoxContent(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  brushesMenuExpanded: MutableState<Boolean>,
  colorMenuExpanded: MutableState<Boolean>,
  sizeMenuExpanded: MutableState<Boolean>,
  customBrushes: List<CustomBrush>,
  onColorPickerClick: () -> Unit,
  isBrushSelected: Boolean,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier) {
    IconButton(onClick = { brushesMenuExpanded.value = true }, modifier = Modifier.size(48.dp)) {
      Icon(
        painter = painterResource(R.drawable.brush_24px),
        contentDescription = stringResource(R.string.brush),
        modifier =
          Modifier.background(
            color =
              if (isBrushSelected) MaterialTheme.colorScheme.inversePrimary else Color.Transparent,
            shape = CircleShape,
          ),
      )
    }
    BrushesDropdownMenu(
      expanded = brushesMenuExpanded.value,
      onDismissRequest = { brushesMenuExpanded.value = false },
      onBrushChange = { newBrush ->
        drawingCanvasViewModel.changeBrush(newBrush)
        brushesMenuExpanded.value = false
      },
      onCustomBrushChange = { customBrush ->
        drawingCanvasViewModel.changeBrush(customBrush)
        brushesMenuExpanded.value = false
      },
      customBrushes = customBrushes,
    )
  }
  Box {
    IconButton(
      onClick = {
        colorMenuExpanded.value = true
        drawingCanvasViewModel.setActiveTool(ActiveTool.Brush)
      },
      modifier = Modifier.size(48.dp),
    ) {
      Icon(
        painter = painterResource(R.drawable.palette_24px),
        contentDescription = stringResource(R.string.color),
      )
    }
    ColorPickerDropdownMenu(
      expanded = colorMenuExpanded.value,
      onDismissRequest = { colorMenuExpanded.value = false },
      onColorSelected = { newColor ->
        drawingCanvasViewModel.changeBrushColor(newColor)
        colorMenuExpanded.value = false
      },
      onCustomColorClick = {
        colorMenuExpanded.value = false
        onColorPickerClick()
      },
    )
  }
  Box {
    IconButton(onClick = { sizeMenuExpanded.value = true }, modifier = Modifier.size(48.dp)) {
      Icon(
        painter = painterResource(R.drawable.line_weight_24px),
        contentDescription = stringResource(R.string.brush_size),
      )
    }
    SizeDropdownMenu(
      expanded = sizeMenuExpanded.value,
      onDismissRequest = { sizeMenuExpanded.value = false },
      onSizeChange = { newSize ->
        drawingCanvasViewModel.changeBrushSize(newSize)
        sizeMenuExpanded.value = false
      },
    )
  }
}

@Composable
internal fun ToolboxHistoryControls(
  onUndo: () -> Unit,
  canUndo: Boolean,
  onRedo: () -> Unit,
  canRedo: Boolean,
  drawingCanvasViewModel: DrawingCanvasViewModel,
  onClear: () -> Unit,
  isVertical: Boolean,
  modifier: Modifier = Modifier,
) {
  if (isVertical) {
    Column(modifier = modifier) {
      ToolboxHistoryControlsContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        onUndo = onUndo,
        canUndo = canUndo,
        onRedo = onRedo,
        canRedo = canRedo,
        onClear = onClear,
      )
    }
  } else {
    Row(modifier = modifier) {
      ToolboxHistoryControlsContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        onUndo = onUndo,
        canUndo = canUndo,
        onRedo = onRedo,
        canRedo = canRedo,
        onClear = onClear,
      )
    }
  }
}

@Composable
private fun ToolboxHistoryControlsContent(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  onUndo: () -> Unit,
  canUndo: Boolean,
  onRedo: () -> Unit,
  canRedo: Boolean,
  onClear: () -> Unit,
) {
  val activeTool by drawingCanvasViewModel.activeTool.collectAsStateWithLifecycle()
  var eraserMenuExpanded by rememberSaveable { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()
  IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(48.dp)) {
    Icon(
      painter = painterResource(R.drawable.undo_24px),
      contentDescription = stringResource(R.string.undo),
    )
  }
  IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(48.dp)) {
    Icon(
      painter = painterResource(R.drawable.redo_24px),
      contentDescription = stringResource(R.string.redo),
    )
  }
  Box {
    IconButton(onClick = { eraserMenuExpanded = true }, modifier = Modifier.size(48.dp)) {
      val eraserIconModifier =
        Modifier.background(
          color =
            if (activeTool is ActiveTool.Eraser) MaterialTheme.colorScheme.inversePrimary
            else Color.Transparent,
          shape = CircleShape,
        )
      if (activeTool == ActiveTool.Eraser(EraserMode.WHOLE_STROKE)) {
        Icon(
          imageVector = Icons.Default.DeleteSweep,
          contentDescription = stringResource(R.string.eraser),
          modifier = eraserIconModifier,
        )
      } else {
        Icon(
          painter = painterResource(R.drawable.ink_eraser_24px),
          contentDescription = stringResource(R.string.eraser),
          modifier = eraserIconModifier,
        )
      }
    }
    DropdownMenu(
      expanded = eraserMenuExpanded,
      onDismissRequest = { eraserMenuExpanded = false },
      properties = PopupProperties(focusable = true),
    ) {
      EraserModeMenuItem(
        text = stringResource(R.string.partial_stroke_eraser),
        selected = activeTool == ActiveTool.Eraser(EraserMode.PARTIAL_STROKE),
        leadingIcon = {
          Icon(painter = painterResource(R.drawable.ink_eraser_24px), contentDescription = null)
        },
        onClick = {
          drawingCanvasViewModel.setActiveTool(ActiveTool.Eraser(EraserMode.PARTIAL_STROKE))
          eraserMenuExpanded = false
        },
      )
      EraserModeMenuItem(
        text = stringResource(R.string.whole_stroke_eraser),
        selected = activeTool == ActiveTool.Eraser(EraserMode.WHOLE_STROKE),
        leadingIcon = { Icon(imageVector = Icons.Default.DeleteSweep, contentDescription = null) },
        onClick = {
          drawingCanvasViewModel.setActiveTool(ActiveTool.Eraser(EraserMode.WHOLE_STROKE))
          eraserMenuExpanded = false
        },
      )
    }
  }
  IconButton(
    onClick = { drawingCanvasViewModel.setActiveTool(ActiveTool.Select) },
    modifier = Modifier.size(48.dp),
  ) {
    Icon(
      imageVector = Icons.Default.HighlightAlt,
      contentDescription = stringResource(R.string.select),
      modifier =
        Modifier.background(
          color =
            if (activeTool is ActiveTool.Select) MaterialTheme.colorScheme.inversePrimary
            else Color.Transparent,
          shape = CircleShape,
        ),
    )
  }
  IconButton(onClick = { coroutineScope.launch { onClear() } }, modifier = Modifier.size(48.dp)) {
    Icon(
      painter = painterResource(R.drawable.delete_24px),
      contentDescription = stringResource(R.string.clear),
    )
  }
}

@Composable
private fun EraserModeMenuItem(
  text: String,
  selected: Boolean,
  leadingIcon: @Composable () -> Unit,
  onClick: () -> Unit,
) {
  DropdownMenuItem(
    text = { Text(text = text) },
    modifier = Modifier.semantics { this.selected = selected },
    leadingIcon = leadingIcon,
    trailingIcon =
      if (selected) {
        { Icon(Icons.Default.Check, contentDescription = null) }
      } else {
        null
      },
    onClick = onClick,
  )
}

@Composable
internal fun ToolboxNoteActions(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  imagePickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
  onExit: () -> Unit,
  onEditActiveBrush: () -> Unit,
  isVertical: Boolean,
  modifier: Modifier = Modifier,
) {
  if (isVertical) {
    Column(modifier = modifier) {
      ToolboxNoteActionsContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        imagePickerLauncher = imagePickerLauncher,
        onExit = onExit,
        onEditActiveBrush = onEditActiveBrush,
      )
    }
  } else {
    Row(modifier = modifier) {
      ToolboxNoteActionsContent(
        drawingCanvasViewModel = drawingCanvasViewModel,
        imagePickerLauncher = imagePickerLauncher,
        onExit = onExit,
        onEditActiveBrush = onEditActiveBrush,
      )
    }
  }
}

@Composable
private fun ToolboxNoteActionsContent(
  drawingCanvasViewModel: DrawingCanvasViewModel,
  imagePickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
  onExit: () -> Unit,
  onEditActiveBrush: () -> Unit,
) {
  val uiState by drawingCanvasViewModel.uiState.collectAsStateWithLifecycle()
  var optionsMenuExpanded by rememberSaveable { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()
  IconButton(
    onClick = { drawingCanvasViewModel.toggleFavorite() },
    modifier = Modifier.size(48.dp),
  ) {
    Icon(
      painter =
        if (uiState.note.isFavorite) painterResource(R.drawable.favorite_24px_filled)
        else painterResource(R.drawable.favorite_24px),
      contentDescription =
        if (uiState.note.isFavorite) stringResource(R.string.unfavorite)
        else stringResource(R.string.favorite),
      tint =
        if (uiState.note.isFavorite) MaterialTheme.colorScheme.primary
        else LocalContentColor.current,
    )
  }
  Spacer(modifier = Modifier.size(4.dp))
  IconButton(
    onClick = {
      imagePickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    },
    modifier = Modifier.size(48.dp),
  ) {
    Icon(
      painter = painterResource(R.drawable.image_24px),
      contentDescription = stringResource(R.string.add_image),
    )
  }
  Box {
    IconButton(onClick = { optionsMenuExpanded = true }, modifier = Modifier.size(48.dp)) {
      Icon(
        painter = painterResource(R.drawable.menu_24px),
        contentDescription = stringResource(R.string.more_options),
      )
    }
    DropdownMenu(
      expanded = optionsMenuExpanded,
      onDismissRequest = { optionsMenuExpanded = false },
    ) {
      DropdownMenuItem(
        text = { Text("Edit active brush") },
        onClick = {
          optionsMenuExpanded = false
          coroutineScope.launch {
            drawingCanvasViewModel.saveCurrentBrushToAutosave()
            onEditActiveBrush()
          }
        },
        leadingIcon = {
          Icon(painter = painterResource(R.drawable.edit_24px), contentDescription = null)
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(R.string.exit)) },
        onClick = {
          optionsMenuExpanded = false
          onExit()
        },
        leadingIcon = {
          Icon(painter = painterResource(R.drawable.exit_to_app_24px), contentDescription = null)
        },
      )
    }
  }
}

@Composable
fun SizeDropdownMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  onSizeChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    properties = PopupProperties(focusable = true),
    modifier = modifier,
  ) {
    for (size in BRUSH_SIZES) {
      DropdownMenuItem(
        text = { Text(text = stringResource(R.string.bg_size_px, size)) },
        onClick = { onSizeChange(size.toFloat()) },
      )
    }
  }
}

@Composable
fun BrushesDropdownMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  onBrushChange: (BrushFamily) -> Unit,
  onCustomBrushChange: (CustomBrush) -> Unit,
  customBrushes: List<CustomBrush>,
  modifier: Modifier = Modifier,
) {
  val textureStore = LocalTextureStore.current
  var showEmojiSubMenu by remember { mutableStateOf(false) }

  DropdownMenu(
    expanded = expanded,
    onDismissRequest = {
      onDismissRequest()
      showEmojiSubMenu = false
    },
    properties = PopupProperties(focusable = true),
    modifier = modifier,
  ) {
    DropdownMenuItem(
      text = { Text(text = stringResource(R.string.pressure_pen)) },
      leadingIcon = {
        Icon(
          painter = painterResource(R.drawable.stylus_pen_24px),
          contentDescription = stringResource(R.string.pressure_pen),
        )
      },
      onClick = { onBrushChange(StockBrushes.pressurePen()) },
    )
    DropdownMenuItem(
      text = { Text(text = stringResource(R.string.marker)) },
      leadingIcon = {
        Icon(
          painter = painterResource(R.drawable.ink_marker_24px),
          contentDescription = stringResource(R.string.marker),
        )
      },
      onClick = { onBrushChange(StockBrushes.marker()) },
    )
    DropdownMenuItem(
      text = { Text(text = stringResource(R.string.highlighter)) },
      leadingIcon = {
        Icon(
          painter = painterResource(R.drawable.ink_highlighter_24px),
          contentDescription = stringResource(R.string.highlighter),
        )
      },
      onClick = { onBrushChange(StockBrushes.highlighter()) },
    )
    DropdownMenuItem(
      text = { Text(text = stringResource(R.string.dashed_line)) },
      leadingIcon = {
        Icon(
          painter = painterResource(R.drawable.road_24px),
          contentDescription = stringResource(R.string.dashed_line),
        )
      },
      onClick = { onBrushChange(StockBrushes.dashedLine()) },
    )
    var itemWidth by remember { mutableIntStateOf(0) }
    var itemHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Box(
      modifier =
        Modifier.onSizeChanged {
          itemWidth = it.width
          itemHeight = it.height
        }
    ) {
      DropdownMenuItem(
        text = { Text(text = stringResource(R.string.emoji_highlighter)) },
        leadingIcon = {
          Icon(
            painter = painterResource(R.drawable.ic_emoji_highlighter),
            contentDescription = stringResource(R.string.emoji_highlighter),
          )
        },
        trailingIcon = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        onClick = { showEmojiSubMenu = true },
      )
      DropdownMenu(
        expanded = showEmojiSubMenu,
        onDismissRequest = { showEmojiSubMenu = false },
        offset =
          DpOffset(x = density.run { itemWidth.toDp() }, y = density.run { -itemHeight.toDp() }),
        properties = PopupProperties(focusable = true),
      ) {
        DropdownMenuItem(
          text = { Text(text = stringResource(R.string.emoji_heart)) },
          leadingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_emoji_heart),
              contentDescription = stringResource(R.string.emoji_heart),
            )
          },
          onClick = {
            onBrushChange(
              StockBrushes.emojiHighlighter(
                textureStore.builtInTextureId("emoji-heart"),
                showMiniEmojiTrail = true,
              )
            )
            showEmojiSubMenu = false
            onDismissRequest()
          },
        )
        DropdownMenuItem(
          text = { Text(text = stringResource(R.string.emoji_star)) },
          leadingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_emoji_star),
              contentDescription = stringResource(R.string.emoji_star),
            )
          },
          onClick = {
            onBrushChange(
              StockBrushes.emojiHighlighter(
                textureStore.builtInTextureId("emoji-star"),
                showMiniEmojiTrail = true,
              )
            )
            showEmojiSubMenu = false
            onDismissRequest()
          },
        )
        DropdownMenuItem(
          text = { Text(text = stringResource(R.string.emoji_poop)) },
          leadingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_emoji_poop),
              contentDescription = stringResource(R.string.emoji_poop),
            )
          },
          onClick = {
            onBrushChange(
              StockBrushes.emojiHighlighter(
                textureStore.builtInTextureId("emoji-poop"),
                showMiniEmojiTrail = true,
              )
            )
            showEmojiSubMenu = false
            onDismissRequest()
          },
        )
      }
    }
    if (customBrushes.isNotEmpty()) {
      HorizontalDivider()
      Text(
        text = stringResource(R.string.custom_brush),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      for (customBrush in customBrushes) {
        DropdownMenuItem(
          text = { Text(text = customBrush.name) },
          leadingIcon = {
            Icon(painter = painterResource(customBrush.icon), contentDescription = customBrush.name)
          },
          onClick = { onCustomBrushChange(customBrush) },
        )
      }
    }
  }
}
