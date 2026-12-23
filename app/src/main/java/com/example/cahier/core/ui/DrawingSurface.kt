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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.authoring.compose.strokePaintAnimatorClockStateMillisAsState
import androidx.ink.brush.Brush
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokePaintAnimationClock
import coil3.compose.AsyncImage
import com.example.cahier.core.utils.pointerInputWithSiblingFallthrough

val BRUSH_SIZES: List<Int> = (2..4 step 1) + (6..10 step 2) + (20..40 step 10) + (50..100 step 25)

/**
 * @param strokes Returns the finished strokes to draw. It is a function so that it's only called
 *   while drawing: a state read there only re-runs the draw step, so new strokes appear in the same
 *   frame that [InProgressStrokes] stops drawing them.
 */
@SuppressLint("RestrictedApi", "VisibleForTests")
@OptIn(ExperimentalInkAnimationApi::class)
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
) {
  val textureStore = LocalTextureStore.current
  // Derived so that finishing a stroke only recomposes when this flips, keeping stroke handoff
  // free of recomposition.
  val currentStrokes by rememberUpdatedState(strokes)
  val anyDryStrokeAnimated by remember {
    derivedStateOf {
      // NOMUTANTS -- Only decides whether the animation clock runs; rendered output is unchanged.
      currentStrokes().any { it.brush.family.paintAnimationLoopDurationMillis != 0L }
    }
  }
  val hasAnimatedStrokes =
    currentBrush.family.paintAnimationLoopDurationMillis != 0L || anyDryStrokeAnimated
  val animatorClockStateMillis =
    strokePaintAnimatorClockStateMillisAsState(isPaused = !hasAnimatedStrokes)
  val strokePaintAnimationClock =
    remember(animatorClockStateMillis) {
      StrokePaintAnimationClock { animatorClockStateMillis.value }
    }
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
      // Only read the clock when a dry stroke is animated, so static canvases aren't redrawn
      // every frame while the clock runs for an animated wet stroke.
      val clockStateMillis = if (anyDryStrokeAnimated) animatorClockStateMillis.value else 0L
      for (stroke in strokes()) {
        canvasStrokeRenderer.draw(
          canvas = canvas,
          stroke = stroke,
          strokeToScreenTransform = strokeToScreenTransform,
          animatorClockStateMillis = clockStateMillis,
        )
      }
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

    val cacheGen by textureStore.generation.collectAsState()
    key(cacheGen) {
      InProgressStrokes(
        defaultBrush = currentBrush,
        nextBrush = onGetNextBrush,
        onStrokesFinished = onStrokesFinished,
        textureBitmapStore = textureStore,
        maskPath = maskPath,
        strokePaintAnimationClock = strokePaintAnimationClock,
      )
    }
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
