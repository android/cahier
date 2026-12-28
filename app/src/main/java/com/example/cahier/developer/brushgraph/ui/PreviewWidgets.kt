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

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.ink.authoring.compose.strokePaintAnimatorClockStateMillisAsState
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.InProgressStroke
import androidx.ink.strokes.MutableStrokeInputBatch
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalInkAnimationApi::class)
@Composable
fun SineWavePreview(
  brush: Brush,
  strokeRenderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val animatorClockStateMillis =
    strokePaintAnimatorClockStateMillisAsState(
      isPaused = brush.family.paintAnimationLoopDurationMillis == 0L
    )
  BoxWithConstraints(modifier = modifier) {
    val canvasWidth = with(LocalDensity.current) { maxWidth.toPx() }
    val canvasHeight = with(LocalDensity.current) { maxHeight.toPx() }

    val stroke =
      remember(brush, canvasWidth, canvasHeight) {
        if (canvasWidth <= 0f || canvasHeight <= 0f) return@remember null
        val inputs = MutableStrokeInputBatch()
        val numPoints = 100
        val horizontalBuffer = 40f
        val effectiveWidth = canvasWidth - 2 * horizontalBuffer
        if (effectiveWidth <= 0f) return@remember null

        val midY = canvasHeight / 2f
        val amplitude = canvasHeight * 0.2f
        val period = 1.5f
        val frequency = 2f * Math.PI.toFloat() * period / effectiveWidth

        for (i in 0 until numPoints) {
          val xOffset = i.toFloat() * effectiveWidth / (numPoints - 1)
          val x = horizontalBuffer + xOffset
          val y = midY + amplitude * sin(frequency * xOffset)
          inputs.add(type = InputToolType.STYLUS, x = x, y = y, elapsedTimeMillis = i.toLong() * 10)
        }
        val inProgressStroke = InProgressStroke()
        inProgressStroke.start(brush)
        inProgressStroke.enqueueInputs(inputs, MutableStrokeInputBatch())
        inProgressStroke.updateShape(numPoints.toLong() * 10)
        inProgressStroke.toImmutable()
      }

    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCheckerboard(surface, surfaceVariant)

      if (stroke != null) {
        drawIntoCanvas { canvas ->
          strokeRenderer.draw(canvas.nativeCanvas, stroke, Matrix(), animatorClockStateMillis.value)
        }
      }
    }
  }
}

/**
 * Fills the draw area with a centered checkerboard of [lightColor] and [darkColor] tiles, so that
 * transparent parts of strokes and textures drawn on top remain legible.
 */
internal fun DrawScope.drawCheckerboard(lightColor: Color, darkColor: Color) {
  val tileSize = 7.dp.toPx()
  val numTilesX = (size.width / tileSize).toInt() + 2
  val numTilesY = (size.height / tileSize).toInt() + 2
  val startX = (size.width - numTilesX * tileSize) / 2f
  val startY = (size.height - numTilesY * tileSize) / 2f
  for (ix in 0 until numTilesX) {
    for (iy in 0 until numTilesY) {
      drawRect(
        color = if ((ix + iy) % 2 == 0) lightColor else darkColor,
        topLeft = Offset(startX + ix * tileSize, startY + iy * tileSize),
        size = Size(tileSize, tileSize),
      )
    }
  }
}

@Composable
fun CoatPreviewWidget(
  brushCoat: BrushCoat,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val family by
    produceState<BrushFamily>(initialValue = StockBrushes.marker(), key1 = brushCoat) {
      value =
        withContext(Dispatchers.IO) {
          runCatching { BrushFamily(coats = listOf(brushCoat)) }.getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(
    modifier = modifier,
    family = family,
    renderer = renderer,
    brushSize = 10f,
    showSingleInput = false,
  )
}

@Composable
fun TipPreviewWidget(
  brushTip: BrushTip,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val family by
    produceState<BrushFamily>(initialValue = StockBrushes.marker(), key1 = brushTip) {
      value =
        withContext(Dispatchers.IO) {
          runCatching { BrushFamily(coats = listOf(BrushCoat(tip = brushTip))) }
            .getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(modifier = modifier, family = family, renderer = renderer)
}

@Composable
fun ColorFunctionPreviewWidget(
  colorFunction: ColorFunction,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val family by
    produceState<BrushFamily>(initialValue = StockBrushes.marker(), key1 = colorFunction) {
      value =
        withContext(Dispatchers.IO) {
          runCatching {
              BrushFamily(
                coats =
                  listOf(
                    BrushCoat(
                      tip = BrushTip(cornerRounding = 0f),
                      paintPreferences = listOf(BrushPaint(colorFunctions = listOf(colorFunction))),
                    )
                  )
              )
            }
            .getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(
    modifier = modifier,
    family = family,
    renderer = renderer,
    brushSize = 30f,
    zoom = 3f,
  )
}

@Composable
fun TextureLayerPreviewWidget(
  textureLayer: TextureLayer,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val family by
    produceState<BrushFamily>(initialValue = StockBrushes.marker(), key1 = textureLayer) {
      value =
        withContext(Dispatchers.IO) {
          runCatching {
              BrushFamily(
                coats =
                  listOf(
                    BrushCoat(
                      tip = BrushTip(cornerRounding = 0f),
                      paintPreferences = listOf(BrushPaint(textureLayers = listOf(textureLayer))),
                    )
                  )
              )
            }
            .getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(
    modifier = modifier,
    family = family,
    renderer = renderer,
    brushSize = 30f,
    zoom = 3f,
  )
}

@Composable
fun TextureWrapPreviewWidget(
  wrapX: Wrap,
  wrapY: Wrap,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
  clientTextureId: String = "",
) {
  val family by
    produceState<BrushFamily>(
      initialValue = StockBrushes.marker(),
      key1 = Triple(wrapX, wrapY, clientTextureId),
    ) {
      value =
        withContext(Dispatchers.IO) {
          val textureLayer =
            TilingTexture(
              clientTextureId = clientTextureId,
              sizeX = 1f / 3f,
              sizeY = 1f / 3f,
              wrapX = wrapX,
              wrapY = wrapY,
              sizeUnit = SizeUnit.BRUSH_SIZE,
            )

          runCatching {
              BrushFamily(
                coats =
                  listOf(
                    BrushCoat(
                      tip = BrushTip(cornerRounding = 0f),
                      paintPreferences = listOf(BrushPaint(textureLayers = listOf(textureLayer))),
                    )
                  )
              )
            }
            .getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(
    modifier = modifier,
    family = family,
    renderer = renderer,
    brushSize = 30f,
    zoom = 3f,
  )
}

@Composable
fun BlendModePreviewWidget(
  blendMode: BlendMode,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
  clientTextureId: String = "",
) {
  val family by
    produceState<BrushFamily>(
      initialValue = StockBrushes.marker(),
      key1 = Pair(blendMode, clientTextureId),
    ) {
      value =
        withContext(Dispatchers.IO) {
          val topLayer =
            TilingTexture(
              clientTextureId = clientTextureId,
              blendMode = blendMode,
              sizeX = 1f,
              sizeY = 1f,
            )

          val bottomLayer =
            TilingTexture(
              clientTextureId = clientTextureId,
              offsetX = 0.2f,
              offsetY = 0.2f,
              sizeX = 1f,
              sizeY = 1f,
            )

          runCatching {
              BrushFamily(
                coats =
                  listOf(
                    BrushCoat(
                      tip = BrushTip(cornerRounding = 0f),
                      paintPreferences =
                        listOf(BrushPaint(textureLayers = listOf(bottomLayer, topLayer))),
                    )
                  )
              )
            }
            .getOrDefault(StockBrushes.marker())
        }
    }
  StrokePreviewWidget(
    modifier = modifier,
    family = family,
    renderer = renderer,
    brushSize = 30f,
    zoom = 3f,
  )
}

@OptIn(ExperimentalInkAnimationApi::class)
@Composable
fun StrokePreviewWidget(
  family: BrushFamily,
  renderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
  brushSize: Float = 30f,
  showSingleInput: Boolean = true,
  zoom: Float = 1f,
) {
  val animatorClockStateMillis =
    strokePaintAnimatorClockStateMillisAsState(
      isPaused = family.paintAnimationLoopDurationMillis == 0L
    )
  val canvasBackground = MaterialTheme.colorScheme.surface
  val brush =
    Brush.createWithComposeColor(
      family,
      MaterialTheme.colorScheme.primary,
      size = brushSize,
      epsilon = 0.1f,
    )

  // The two [StrokeInputBatch]s for the preview widget.
  val zigzagStroke =
    remember(brush) {
      val mutable =
        MutableStrokeInputBatch()
          .add(type = InputToolType.STYLUS, x = -30f, y = -24f, elapsedTimeMillis = 0L)
          .add(type = InputToolType.STYLUS, x = 15f, y = -30f, elapsedTimeMillis = 100L)
          .add(type = InputToolType.STYLUS, x = -24f, y = 24f, elapsedTimeMillis = 200L)
          .add(type = InputToolType.STYLUS, x = 30f, y = 6f, elapsedTimeMillis = 300L)
      val inProgress = InProgressStroke()
      inProgress.start(brush)
      inProgress.enqueueInputs(mutable, MutableStrokeInputBatch())
      inProgress.updateShape(300L)
      inProgress.toImmutable()
    }

  val dotStroke =
    remember(brush) {
      val mutable =
        MutableStrokeInputBatch()
          .add(type = InputToolType.STYLUS, x = 0f, y = 0f, elapsedTimeMillis = 0L)
      val inProgress = InProgressStroke()
      inProgress.start(brush)
      inProgress.enqueueInputs(mutable, MutableStrokeInputBatch())
      inProgress.updateShape(0L)
      inProgress.toImmutable()
    }

  var zigzag by remember(brush) { mutableStateOf(zigzagStroke) }
  var singleDot by remember(brush) { mutableStateOf(dotStroke) }

  // maxTipWidth is 4x the Brush.size. BrushTip.scale and BrushTip.slant each can double the width.
  val maxTipWidth = with(LocalDensity.current) { (4f * brush.size).toDp() }
  val maxStrokeWidth = with(LocalDensity.current) { (3f * 4f * brush.size).toDp() }
  val canvasSize = if (showSingleInput) maxTipWidth else maxStrokeWidth
  Canvas(
    modifier =
      modifier
        .height(canvasSize)
        .width(canvasSize)
        .clip(RectangleShape)
        .background(canvasBackground),
    onDraw = {
      drawIntoCanvas { canvas ->
        // Translate stroke to center of the canvas.
        canvas.scale(zoom, zoom)
        canvas.translate(size.width / (2f * zoom), size.height / (2f * zoom))
        renderer.draw(
          canvas.nativeCanvas,
          if (showSingleInput) singleDot else zigzag,
          Matrix(),
          animatorClockStateMillis.value,
        )
      }
    },
  )
}
