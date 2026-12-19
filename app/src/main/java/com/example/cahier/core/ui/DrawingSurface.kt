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

package com.example.cahier.core.ui

import android.annotation.SuppressLint
import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import coil3.compose.AsyncImage
import com.example.cahier.core.utils.pointerInputWithSiblingFallthrough
import kotlin.math.max
import kotlin.math.min

val BRUSH_SIZES: List<Int> = (2..4 step 1) + (6..10 step 2) + (20..40 step 10) + (50..100 step 25)
private val SELECT_HIT_RADIUS = 12.dp
private val SELECTION_BOX_PADDING = 4.dp

/**
 * @param strokes Returns the finished strokes to draw. It is a function so that it's only called
 *   while drawing: a state read there only re-runs the draw step, so new strokes appear in the same
 *   frame that [InProgressStrokes] stops drawing them.
 */
@SuppressLint("RestrictedApi", "VisibleForTests")
@Composable
fun DrawingSurface(
  strokes: () -> List<Stroke>,
  canvasStrokeRenderer: CanvasStrokeRenderer,
  onStrokesFinished: (List<Stroke>) -> Unit,
  currentBrush: Brush,
  onGetNextBrush: () -> Brush,
  backgroundImageUri: String?,
  onStartDrag: () -> Unit,
  modifier: Modifier = Modifier,
  onEndDrag: () -> Unit = {},
  maskPath: Path? = null,
  isSelectMode: Boolean = false,
  selectedBounds: () -> RectF? = { null },
  onSelectPoint: (x: Float, y: Float, hitRadius: Float) -> Unit = { _, _, _ -> },
  onSelectArea: (left: Float, top: Float, right: Float, bottom: Float) -> Unit = { _, _, _, _ -> },
) {
  val textureStore = LocalTextureStore.current
  val selectionColor = MaterialTheme.colorScheme.primary
  var marqueeRect by remember { mutableStateOf<Rect?>(null) }

  Box(modifier = modifier) {
    backgroundImageUri?.let {
      AsyncImage(
        model = it,
        contentDescription = "Background Image",
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
      )
    }

    val strokeToScreenTransform = remember { Matrix() }
    Canvas(modifier = Modifier.fillMaxSize()) {
      val canvas = drawContext.canvas.nativeCanvas
      for (stroke in strokes()) {
        canvasStrokeRenderer.draw(
          stroke = stroke,
          canvas = canvas,
          strokeToScreenTransform = strokeToScreenTransform,
        )
      }
      drawSelectionOverlay(selectedBounds(), marqueeRect, selectionColor)
    }

    Box(
      modifier =
        Modifier.fillMaxSize().pointerInputWithSiblingFallthrough {
          detectDragGesturesAfterLongPress(
            onDragStart = { onStartDrag() },
            onDrag = { change, _ -> change.consume() },
            onDragEnd = { onEndDrag() },
            onDragCancel = { onEndDrag() },
          )
        }
    )

    if (isSelectMode) {
      val currentOnSelectPoint by rememberUpdatedState(onSelectPoint)
      val currentOnSelectArea by rememberUpdatedState(onSelectArea)
      Box(
        modifier =
          Modifier.fillMaxSize().pointerInput(Unit) {
            val hitRadiusPx = SELECT_HIT_RADIUS.toPx()
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              var dragging = false
              try {
                while (true) {
                  val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                  if (
                    !dragging &&
                      (change.position - down.position).getDistance() >= viewConfiguration.touchSlop
                  ) {
                    dragging = true
                  }
                  if (dragging) {
                    change.consume()
                    val rect = normalizedRect(down.position, change.position)
                    if (change.pressed) {
                      marqueeRect = rect
                    } else {
                      currentOnSelectArea(rect.left, rect.top, rect.right, rect.bottom)
                    }
                  } else if (!change.pressed) {
                    change.consume()
                    currentOnSelectPoint(down.position.x, down.position.y, hitRadiusPx)
                  }
                  if (!change.pressed) break
                }
              } finally {
                marqueeRect = null
              }
            }
          }
      )
    } else {
      val cacheGen by textureStore.generation.collectAsState()
      key(cacheGen) {
        InProgressStrokes(
          defaultBrush = currentBrush,
          nextBrush = onGetNextBrush,
          onStrokesFinished = onStrokesFinished,
          textureBitmapStore = textureStore,
          maskPath = maskPath,
        )
      }
    }
  }
}

private fun normalizedRect(start: Offset, end: Offset): Rect =
  Rect(
    left = min(start.x, end.x),
    top = min(start.y, end.y),
    right = max(start.x, end.x),
    bottom = max(start.y, end.y),
  )

private fun DrawScope.drawSelectionOverlay(
  selectedBounds: RectF?,
  marqueeRect: Rect?,
  selectionColor: Color,
) {
  selectedBounds?.let { bounds ->
    val pad = SELECTION_BOX_PADDING.toPx()
    drawRect(
      color = selectionColor,
      topLeft = Offset(bounds.left - pad, bounds.top - pad),
      size = Size(bounds.width() + pad * 2f, bounds.height() + pad * 2f),
      style =
        ComposeStroke(
          width = 2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        ),
    )
  }
  marqueeRect?.let { rect ->
    drawRect(color = selectionColor.copy(alpha = 0.12f), topLeft = rect.topLeft, size = rect.size)
    drawRect(
      color = selectionColor,
      topLeft = rect.topLeft,
      size = rect.size,
      style = ComposeStroke(width = 1.dp.toPx()),
    )
  }
}

@Preview
@Composable
fun DrawingSurfacePreview() {
  val textureStore = LocalTextureStore.current
  val cacheGen by textureStore.generation.collectAsState()
  val canvasStrokeRenderer = remember(cacheGen) { CanvasStrokeRenderer.create(textureStore) }
  var currentBrush by remember {
    mutableStateOf(
      Brush.createWithComposeColor(
        family = StockBrushes.highlighter(),
        color = Color.Blue,
        size = 10F,
        epsilon = 0.01F,
      )
    )
  }

  DrawingSurface(
    strokes = { emptyList() },
    canvasStrokeRenderer = canvasStrokeRenderer,
    onStrokesFinished = {},
    currentBrush = currentBrush,
    onGetNextBrush = { currentBrush },
    backgroundImageUri = null,
    onStartDrag = {},
  )
}
