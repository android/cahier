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

package com.example.cahier.developer.brushgraph.ui.fields

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.ink.authoring.compose.strokePaintAnimatorClockStateMillisAsState
import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.R
import com.example.cahier.core.data.TextureIds
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.clientTextureId
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.BlendModePreviewWidget
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.NameTextureDialog
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.TextureLayerPreviewWidget
import com.example.cahier.developer.brushgraph.ui.TextureWrapPreviewWidget
import com.example.cahier.developer.brushgraph.ui.drawCheckerboard
import com.example.cahier.developer.brushgraph.ui.getTooltip
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.reflect.KClass

private const val TAG = "TextureLayerNodeFields"

private val DEFAULT_TEXTURE_LAYERS: Map<KClass<out TextureLayer>, Lazy<TextureLayer>> =
  mapOf(
    TilingTexture::class to lazy { TilingTexture(clientTextureId = "", sizeX = 20f, sizeY = 20f) },
    StampingTexture::class to lazy { StampingTexture(clientTextureId = "") },
  )

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun TextureLayerNodeFields(
  layer: TextureLayer,
  allTextureIds: Set<String>,
  onLoadTexture: () -> Unit,
  onCopyTextureAs: (textureId: String, newName: String) -> Unit,
  onUpdate: (NodeData.TextureLayer) -> Unit,
  strokeRenderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  if (layer !is TilingTexture && layer !is StampingTexture) {
    Text(stringResource(R.string.bg_unknown_texture_layer_type), modifier = modifier.padding(16.dp))
    return
  }

  var showCopyTextureDialog by remember { mutableStateOf(false) }
  var copyNameInput by remember { mutableStateOf("") }
  val copyName = TextureIds.nameFromUserInput(copyNameInput)
  // Copying a texture under its own name would not create a copy.
  val isOwnName = copyName == TextureIds.withoutHash(layer.clientTextureId)

  NameTextureDialog(
    show = showCopyTextureDialog,
    title = stringResource(R.string.bg_copy_texture_as_title),
    textureNameInput = copyNameInput,
    notice =
      when {
        copyNameInput.isBlank() -> null
        copyName == null ->
          stringResource(R.string.bg_notice_texture_id_reserved, TextureIds.TUID_MARKER)
        isOwnName -> stringResource(R.string.bg_notice_copy_needs_new_name, copyName)
        TextureIds.isNameInUse(copyName, allTextureIds) ->
          stringResource(R.string.bg_notice_copy_texture_id_in_use, copyName)
        else -> null
      },
    onTextureNameInputChange = { copyNameInput = it },
    onConfirm = {
      if (copyName != null) {
        onCopyTextureAs(layer.clientTextureId, copyName)
      }
      showCopyTextureDialog = false
      copyNameInput = ""
    },
    onDismiss = {
      showCopyTextureDialog = false
      copyNameInput = ""
    },
    confirmEnabled = copyName != null && !isOwnName,
  )

  Column(modifier = modifier) {
    Row(verticalAlignment = Alignment.Bottom) {
      EnumDropdown(
        label = stringResource(R.string.bg_texture_id),
        currentValue = layer.clientTextureId,
        values = allTextureIds.toList(),
        modifier = Modifier.weight(1f),
        displayName = { TextureIds.displayName(it, allTextureIds) },
        onSelected = { id ->
          val newLayer =
            when (layer) {
              is TilingTexture -> layer.safeCopy(clientTextureId = id)
              is StampingTexture -> layer.safeCopy(clientTextureId = id)
              else -> {
                Log.e(TAG, "Unsupported TextureLayer type: ${layer::class}")
                return@EnumDropdown
              }
            }
          onUpdate(NodeData.TextureLayer(newLayer))
        },
      )
      IconButton(onClick = onLoadTexture, enabled = true) {
        Icon(
          Icons.Default.Upload,
          contentDescription = stringResource(R.string.bg_cd_upload_texture),
        )
      }
    }
    TextButton(
      onClick = { showCopyTextureDialog = true },
      enabled = layer.clientTextureId in allTextureIds,
      modifier = Modifier.padding(bottom = 8.dp),
    ) {
      Icon(
        Icons.Default.ContentCopy,
        contentDescription = null,
        modifier = Modifier.size(ButtonDefaults.IconSize),
      )
      Spacer(Modifier.size(ButtonDefaults.IconSpacing))
      Text(stringResource(R.string.bg_copy_texture_as))
    }

    TextureLayerPreviewWidget(textureLayer = layer, renderer = strokeRenderer)

    InspectorSectionHeader(
      stringResource(R.string.bg_section_mapping),
      stringResource(R.string.bg_section_mapping_sub),
    )

    FieldWithTooltip(
      tooltipTitle =
        stringResource(
          R.string.bg_label_mapping_mode_with_value,
          stringResource(layer::class.displayStringRId()),
        ),
      tooltipText = stringResource(layer::class.getTooltip()),
      modifier = Modifier.padding(vertical = 4.dp),
    ) {
      EnumDropdown(
        label = stringResource(R.string.bg_mapping_mode),
        currentValue = layer::class,
        values = DEFAULT_TEXTURE_LAYERS.keys.toList(),
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { mappingClass ->
          DEFAULT_TEXTURE_LAYERS[mappingClass]?.value?.calculateMinimumRequiredVersion()
            ?: Version.DEVELOPMENT
        },
        maxVersion = targetVersion,
        onSelected = { mappingClass ->
          if (mappingClass != layer::class) {
            val newLayer =
              when (mappingClass) {
                TilingTexture::class ->
                  TilingTexture(
                    clientTextureId = layer.clientTextureId,
                    blendMode = layer.blendMode,
                    sizeX = 20f,
                    sizeY = 20f,
                  )
                StampingTexture::class ->
                  StampingTexture(
                    clientTextureId = layer.clientTextureId,
                    blendMode = layer.blendMode,
                  )
                else -> {
                  Log.e(TAG, "Unsupported TextureLayer type: $mappingClass")
                  null
                }
              }
            if (newLayer != null) {
              onUpdate(NodeData.TextureLayer(newLayer))
            }
          }
        },
      )
    }

    if (layer is TilingTexture) {
      NumericField(
        title = stringResource(R.string.bg_label_size_x),
        value = layer.sizeX,
        limits = NumericLimits(0.1f, 1000f, 0.1f),
        onValueChanged = { onUpdate(NodeData.TextureLayer(layer.safeCopy(sizeX = it))) },
      )
      NumericField(
        title = stringResource(R.string.bg_label_size_y),
        value = layer.sizeY,
        limits = NumericLimits(0.1f, 1000f, 0.1f),
        onValueChanged = { onUpdate(NodeData.TextureLayer(layer.safeCopy(sizeY = it))) },
      )
      FieldWithTooltip(
        tooltipTitle =
          stringResource(
            R.string.bg_label_size_unit_with_value,
            stringResource(layer.sizeUnit.displayStringRId()),
          ),
        tooltipText = stringResource(layer.sizeUnit.getTooltip()),
        modifier = Modifier.padding(vertical = 4.dp),
      ) {
        EnumDropdown(
          label = stringResource(R.string.bg_size_unit),
          currentValue = layer.sizeUnit,
          values = listOf(SizeUnit.BRUSH_SIZE, SizeUnit.STROKE_COORDINATES),
          displayName = { stringResource(it.displayStringRId()) },
          getItemVersion = { it.calculateMinimumRequiredVersion() },
          maxVersion = targetVersion,
          onSelected = { unit -> onUpdate(NodeData.TextureLayer(layer.safeCopy(sizeUnit = unit))) },
        )
      }

      InspectorSectionHeader(
        stringResource(R.string.bg_section_positioning),
        stringResource(R.string.bg_section_positioning_sub),
      )

      FieldWithTooltip(
        tooltipTitle =
          stringResource(
            R.string.bg_label_origin_with_value,
            stringResource(layer.origin.displayStringRId()),
          ),
        tooltipText = stringResource(layer.origin.getTooltip()),
        modifier = Modifier.padding(vertical = 4.dp),
      ) {
        EnumDropdown(
          label = stringResource(R.string.bg_origin),
          currentValue = layer.origin,
          values =
            listOf(Origin.STROKE_SPACE_ORIGIN, Origin.FIRST_STROKE_INPUT, Origin.LAST_STROKE_INPUT),
          displayName = { stringResource(it.displayStringRId()) },
          getItemVersion = { it.calculateMinimumRequiredVersion() },
          maxVersion = targetVersion,
          onSelected = { origin ->
            onUpdate(NodeData.TextureLayer(layer.safeCopy(origin = origin)))
          },
        )
      }
      NumericField(
        title = stringResource(R.string.bg_label_offset_x),
        value = layer.offsetX,
        limits = NumericLimits(-1f, 1f, 0.01f),
        onValueChanged = { onUpdate(NodeData.TextureLayer(layer.safeCopy(offsetX = it))) },
      )
      NumericField(
        title = stringResource(R.string.bg_label_offset_y),
        value = layer.offsetY,
        limits = NumericLimits(-1f, 1f, 0.01f),
        onValueChanged = { onUpdate(NodeData.TextureLayer(layer.safeCopy(offsetY = it))) },
      )
      NumericField(
        title = stringResource(R.string.bg_label_rotation_degrees),
        value = layer.rotationDegrees,
        limits = NumericLimits.degrees(0f, 360f),
        onValueChanged = { onUpdate(NodeData.TextureLayer(layer.safeCopy(rotationDegrees = it))) },
      )

      InspectorSectionHeader(
        stringResource(R.string.bg_section_wrapping),
        stringResource(R.string.bg_section_wrapping_sub),
      )

      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          FieldWithTooltip(
            tooltipTitle =
              stringResource(
                R.string.bg_label_wrap_x_with_value,
                stringResource(layer.wrapX.displayStringRId()),
              ),
            tooltipText = stringResource(layer.wrapX.getTooltip()),
            modifier = Modifier.padding(vertical = 4.dp),
          ) {
            EnumDropdown(
              label = stringResource(R.string.bg_wrap_x),
              currentValue = layer.wrapX,
              values = listOf(Wrap.REPEAT, Wrap.MIRROR, Wrap.CLAMP),
              displayName = { stringResource(it.displayStringRId()) },
              getItemVersion = { it.calculateMinimumRequiredVersion() },
              maxVersion = targetVersion,
              onSelected = { wrap -> onUpdate(NodeData.TextureLayer(layer.safeCopy(wrapX = wrap))) },
            )
          }
          FieldWithTooltip(
            tooltipTitle =
              stringResource(
                R.string.bg_label_wrap_y_with_value,
                stringResource(layer.wrapY.displayStringRId()),
              ),
            tooltipText = stringResource(layer.wrapY.getTooltip()),
            modifier = Modifier.padding(vertical = 4.dp),
          ) {
            EnumDropdown(
              label = stringResource(R.string.bg_wrap_y),
              currentValue = layer.wrapY,
              values = listOf(Wrap.REPEAT, Wrap.MIRROR, Wrap.CLAMP),
              displayName = { stringResource(it.displayStringRId()) },
              getItemVersion = { it.calculateMinimumRequiredVersion() },
              maxVersion = targetVersion,
              onSelected = { wrap -> onUpdate(NodeData.TextureLayer(layer.safeCopy(wrapY = wrap))) },
            )
          }
        }
        Box(modifier = Modifier.padding(start = 8.dp)) {
          TextureWrapPreviewWidget(
            wrapX = layer.wrapX,
            wrapY = layer.wrapY,
            renderer = strokeRenderer,
            clientTextureId = layer.clientTextureId,
          )
        }
      }
    }

    if (layer is StampingTexture) {
      StampingAnimationSection(layer = layer, onUpdate = onUpdate, targetVersion = targetVersion)
    }

    InspectorSectionHeader(
      stringResource(R.string.bg_section_blending),
      stringResource(R.string.bg_section_blending_sub),
    )

    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(modifier = Modifier.weight(1f)) {
        FieldWithTooltip(
          tooltipTitle =
            stringResource(
              R.string.bg_label_blend_mode_with_value,
              stringResource(layer.blendMode.displayStringRId()),
            ),
          tooltipText = stringResource(layer.blendMode.getTooltip()),
          modifier = Modifier.padding(vertical = 4.dp),
        ) {
          EnumDropdown(
            label = stringResource(R.string.bg_blend_mode),
            currentValue = layer.blendMode,
            values =
              listOf(
                BlendMode.SRC_OVER,
                BlendMode.SRC,
                BlendMode.MODULATE,
                BlendMode.DST_OVER,
                BlendMode.DST,
                BlendMode.SRC_IN,
                BlendMode.DST_IN,
                BlendMode.SRC_OUT,
                BlendMode.DST_OUT,
                BlendMode.SRC_ATOP,
                BlendMode.DST_ATOP,
                BlendMode.XOR,
              ),
            displayName = { stringResource(it.displayStringRId()) },
            getItemVersion = { it.calculateMinimumRequiredVersion() },
            maxVersion = targetVersion,
            onSelected = { mode ->
              val newLayer =
                when (layer) {
                  is TilingTexture -> layer.safeCopy(blendMode = mode)
                  is StampingTexture -> layer.safeCopy(blendMode = mode)
                  else -> {
                    Log.e(TAG, "Unsupported TextureLayer type: ${layer::class}")
                    return@EnumDropdown
                  }
                }
              onUpdate(NodeData.TextureLayer(newLayer))
            },
          )
        }
      }
      Box(modifier = Modifier.padding(start = 8.dp)) {
        BlendModePreviewWidget(
          blendMode = layer.blendMode,
          renderer = strokeRenderer,
          clientTextureId = layer.clientTextureId,
        )
      }
    }
  }
}

/** Limits, defaults and frame math for the stamping texture animation controls and preview. */
@OptIn(ExperimentalInkAnimationApi::class)
internal object StampingAnimation {
  const val ATLAS_PREVIEW_TAG = "animation_atlas_preview"
  const val DEFAULT_DURATION_MILLIS: Long = 1000L

  /** Editor limit for animation rows and columns. Ink itself allows up to 4096. */
  const val MAX_GRID_SIZE = 16

  /** Editor limit for the speed control, matching SSA. Not an Ink limit. */
  const val MAX_FPS = 60f

  /**
   * Granularity of the speed control. Speeds are snapped to this step so the slowest non-zero speed
   * keeps durations within Ink's 2^24 ms limit: even the largest editor grid (16 x 16 frames in
   * REVERSE, 510 steps per loop) at 0.1 fps is 5.1M ms.
   */
  const val FPS_STEP = 0.1f

  /**
   * Minimum cell size, in dp, at which the atlas preview draws per-cell decorations (grid lines and
   * unused-cell diagonals). Bounds the draw cost for imported textures with very large grids.
   */
  const val MIN_DECORATED_CELL_SIZE_DP = 4f

  /** Returns the number of frame steps in one loop, counting both directions for REVERSE. */
  private fun loopFrames(animationFrames: Int, animationRepeatMode: AnimationRepeatMode): Int =
    when (animationRepeatMode) {
      AnimationRepeatMode.REVERSE -> 2 * (animationFrames - 1)
      else -> animationFrames
    }

  fun calculateFps(
    animationFrames: Int,
    animationDurationMillis: Long,
    animationRepeatMode: AnimationRepeatMode,
  ): Float =
    if (animationFrames <= 1 || animationDurationMillis <= 0L) {
      0f
    } else {
      loopFrames(animationFrames, animationRepeatMode).toFloat() * 1000f /
        animationDurationMillis.toFloat()
    }

  /** Snaps [fps] to the nearest [FPS_STEP] within `[0, MAX_FPS]`. NaN snaps to 0 (stopped). */
  fun snapFps(fps: Float): Float =
    if (fps.isNaN()) 0f else ((fps / FPS_STEP).roundToInt() * FPS_STEP).coerceIn(0f, MAX_FPS)

  fun calculateDurationMillis(
    animationFrames: Int,
    fps: Float,
    animationRepeatMode: AnimationRepeatMode,
  ): Long =
    when {
      animationFrames <= 1 -> DEFAULT_DURATION_MILLIS
      // Negated so that NaN is also treated as "stopped".
      !(fps > 0f) -> 0L
      else ->
        (1000f * loopFrames(animationFrames, animationRepeatMode).toFloat() / fps).roundToLong()
    }

  fun calculateActiveFrame(
    clockMillis: Long,
    animationFrames: Int,
    animationDurationMillis: Long,
    animationRepeatMode: AnimationRepeatMode,
  ): Int {
    if (animationFrames <= 1 || animationDurationMillis <= 0L) return 0
    val progress = clockMillis.mod(animationDurationMillis).toFloat() / animationDurationMillis
    return when (animationRepeatMode) {
      // Same formula as Ink's calculateAnimationReverseModeFrameIndex shader, so the highlighted
      // frame is the one Ink draws.
      AnimationRepeatMode.REVERSE -> {
        val zigzag = abs(2f * ((progress + 0.5f) % 1f) - 1f)
        floor(zigzag * (animationFrames - 1) + 0.5f).toInt().coerceIn(0, animationFrames - 1)
      }
      else -> (progress * animationFrames).toInt().coerceIn(0, animationFrames - 1)
    }
  }
}

@OptIn(ExperimentalInkAnimationApi::class)
@Composable
private fun StampingAnimationSection(
  layer: StampingTexture,
  onUpdate: (NodeData.TextureLayer) -> Unit,
  targetVersion: Version,
) {
  val frames = layer.animationFrames
  val rows = layer.animationRows
  val columns = layer.animationColumns
  val durationMillis = layer.animationDurationMillis
  val repeatMode = layer.animationRepeatMode

  var fps by remember {
    mutableFloatStateOf(StampingAnimation.calculateFps(frames, durationMillis, repeatMode))
  }

  // Keep the displayed speed in sync when the layer changes from outside this section, while
  // preserving the user's chosen fps across frame count changes that only rescale the duration.
  LaunchedEffect(frames, durationMillis, repeatMode) {
    if (frames <= 1) {
      fps = 0f
    } else {
      val expectedDuration = StampingAnimation.calculateDurationMillis(frames, fps, repeatMode)
      if (abs(expectedDuration - durationMillis) > 1L) {
        fps = StampingAnimation.calculateFps(frames, durationMillis, repeatMode)
      }
    }
  }

  /** Applies the given animation properties and returns the resulting layer. */
  fun update(
    newFrames: Int = frames,
    newRows: Int = rows,
    newColumns: Int = columns,
    newDurationMillis: Long = durationMillis,
    newRepeatMode: AnimationRepeatMode = repeatMode,
  ): StampingTexture {
    val newLayer =
      layer.safeCopyAnimation(
        animationFrames = newFrames,
        animationRows = newRows,
        animationColumns = newColumns,
        animationDurationMillis = newDurationMillis,
        animationRepeatMode = newRepeatMode,
      )
    onUpdate(NodeData.TextureLayer(newLayer))
    return newLayer
  }

  InspectorSectionHeader(
    stringResource(R.string.bg_section_animation),
    stringResource(R.string.bg_section_animation_sub),
  )

  val borderShape = RoundedCornerShape(8.dp)
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(vertical = 4.dp)
        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), borderShape)
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
      AnimationAtlasPreviewWidget(
        clientTextureId = layer.clientTextureId,
        animationRows = rows,
        animationColumns = columns,
        animationFrames = frames,
        animationDurationMillis = durationMillis,
        animationRepeatMode = repeatMode,
      )

      NumericField(
        title = stringResource(R.string.bg_label_animation_rows),
        value = rows.toFloat(),
        limits =
          NumericLimits(min = 1f, max = StampingAnimation.MAX_GRID_SIZE.toFloat(), step = 1f),
        onValueChanged = { newValue ->
          val newRows = newValue.roundToInt().coerceIn(1, StampingAnimation.MAX_GRID_SIZE)
          val clampedFrames = frames.coerceIn(1, newRows * columns)
          val newDuration =
            if (clampedFrames != frames) {
              StampingAnimation.calculateDurationMillis(clampedFrames, fps, repeatMode)
            } else {
              durationMillis
            }
          update(newFrames = clampedFrames, newRows = newRows, newDurationMillis = newDuration)
        },
      )

      NumericField(
        title = stringResource(R.string.bg_label_animation_columns),
        value = columns.toFloat(),
        limits =
          NumericLimits(min = 1f, max = StampingAnimation.MAX_GRID_SIZE.toFloat(), step = 1f),
        onValueChanged = { newValue ->
          val newColumns = newValue.roundToInt().coerceIn(1, StampingAnimation.MAX_GRID_SIZE)
          val clampedFrames = frames.coerceIn(1, rows * newColumns)
          val newDuration =
            if (clampedFrames != frames) {
              StampingAnimation.calculateDurationMillis(clampedFrames, fps, repeatMode)
            } else {
              durationMillis
            }
          update(
            newFrames = clampedFrames,
            newColumns = newColumns,
            newDurationMillis = newDuration,
          )
        },
      )

      val maxFrames = (rows * columns).coerceAtLeast(1)
      NumericField(
        title = stringResource(R.string.bg_label_animation_frames),
        value = frames.toFloat(),
        limits = NumericLimits(min = 1f, max = maxFrames.toFloat(), step = 1f),
        enabled = maxFrames > 1,
        onValueChanged = { newValue ->
          val newFrames = newValue.roundToInt().coerceIn(1, maxFrames)
          val effectiveFps =
            if (frames <= 1 && newFrames > 1 && fps <= 0f) {
              val seedDuration =
                durationMillis.takeIf { it > 0L } ?: StampingAnimation.DEFAULT_DURATION_MILLIS
              StampingAnimation.snapFps(
                  StampingAnimation.calculateFps(newFrames, seedDuration, repeatMode)
                )
                .also { fps = it }
            } else {
              fps
            }
          update(
            newFrames = newFrames,
            newDurationMillis =
              StampingAnimation.calculateDurationMillis(newFrames, effectiveFps, repeatMode),
          )
        },
      )

      NumericField(
        title = stringResource(R.string.bg_label_animation_speed),
        value = fps,
        limits =
          NumericLimits(
            min = 0f,
            max = StampingAnimation.MAX_FPS,
            step = StampingAnimation.FPS_STEP,
            displayUnit = " fps",
          ),
        enabled = frames > 1,
        onValueChanged = { rawFps ->
          // Snap slider drags and typed values (not just the +/- buttons) to the step, which keeps
          // the resulting duration within Ink's limit; see FPS_STEP.
          val newFps = StampingAnimation.snapFps(rawFps)
          val newDuration = StampingAnimation.calculateDurationMillis(frames, newFps, repeatMode)
          // Only show the new speed if Ink accepted the duration. Imported layers can have more
          // frames than the editor allows, so a slow speed can exceed Ink's duration limit.
          if (update(newDurationMillis = newDuration).animationDurationMillis == newDuration) {
            fps = newFps
          }
        },
      )

      FieldWithTooltip(
        tooltipTitle =
          stringResource(
            R.string.bg_label_repeat_mode_with_value,
            stringResource(repeatMode.displayStringRId()),
          ),
        tooltipText = stringResource(repeatMode.getTooltip()),
        modifier = Modifier.padding(top = 4.dp),
      ) {
        EnumDropdown(
          label = stringResource(R.string.bg_repeat_mode),
          currentValue = repeatMode,
          values = listOf(AnimationRepeatMode.RESTART, AnimationRepeatMode.REVERSE),
          displayName = { stringResource(it.displayStringRId()) },
          getItemVersion = { it.calculateMinimumRequiredVersion() },
          maxVersion = targetVersion,
          enabled = frames > 1,
          onSelected = { newRepeatMode ->
            update(
              newDurationMillis =
                StampingAnimation.calculateDurationMillis(frames, fps, newRepeatMode),
              newRepeatMode = newRepeatMode,
            )
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalInkAnimationApi::class)
@Composable
private fun AnimationAtlasPreviewWidget(
  clientTextureId: String,
  animationRows: Int,
  animationColumns: Int,
  animationFrames: Int,
  animationDurationMillis: Long,
  animationRepeatMode: AnimationRepeatMode,
  modifier: Modifier = Modifier,
) {
  val textureStore = LocalTextureStore.current
  val cacheGen by textureStore.generation.collectAsState()
  val bitmap =
    remember(clientTextureId, cacheGen) {
      if (clientTextureId.isEmpty()) null else textureStore[clientTextureId]
    }
  val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

  val isAnimating = animationFrames > 1 && animationDurationMillis > 0L
  val clockMillisState = strokePaintAnimatorClockStateMillisAsState(isPaused = !isAnimating)

  val colorScheme = MaterialTheme.colorScheme

  BoxWithConstraints(
    modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    val density = LocalDensity.current
    val maxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
    val maxHeightPx = with(density) { 180.dp.toPx() }
    val aspect =
      if (imageBitmap != null && imageBitmap.height > 0) {
        imageBitmap.width.toFloat() / imageBitmap.height.toFloat()
      } else {
        1f
      }
    val widthPx = minOf(maxWidthPx, maxHeightPx * aspect).coerceAtLeast(1f)
    val heightPx = (widthPx / aspect).coerceAtLeast(1f)
    val previewWidthDp = with(density) { widthPx.toDp() }
    val previewHeightDp = with(density) { heightPx.toDp() }

    val shape = RoundedCornerShape(4.dp)
    Canvas(
      modifier =
        Modifier.width(previewWidthDp)
          .height(previewHeightDp)
          .clip(shape)
          .border(1.dp, colorScheme.outlineVariant, shape)
          .testTag(StampingAnimation.ATLAS_PREVIEW_TAG)
    ) {
      drawCheckerboard(colorScheme.surface, colorScheme.surfaceVariant)
      imageBitmap?.let {
        drawImage(image = it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
      }

      val rows = animationRows.coerceAtLeast(1)
      val cols = animationColumns.coerceAtLeast(1)
      // Imported brushes may use grids far larger than the editor allows (Ink permits up to 4096 x
      // 4096), so per-cell decorations are only drawn when cells are large enough to be legible.
      // This bounds their count by the preview area rather than by the grid size.
      val minDecoratedCellPx = StampingAnimation.MIN_DECORATED_CELL_SIZE_DP.dp.toPx()
      val drawCellDecorations =
        size.width / cols >= minDecoratedCellPx && size.height / rows >= minDecoratedCellPx

      drawUnusedCellScrim(
        rows,
        cols,
        usedCells = animationFrames,
        drawDiagonals = drawCellDecorations,
      )
      if (drawCellDecorations) drawGridLines(rows, cols)
      if (rows * cols > 1) {
        val activeFrame =
          StampingAnimation.calculateActiveFrame(
            clockMillis = clockMillisState.value,
            animationFrames = animationFrames,
            animationDurationMillis = animationDurationMillis,
            animationRepeatMode = animationRepeatMode,
          )
        drawActiveFrameHighlight(rows, cols, activeFrame, colorScheme.primary)
      }
    }
  }
}

/**
 * Shades the trailing cells of a [rows] x [cols] grid that are past [usedCells], using at most two
 * rectangles: the rest of the last partially used row, and all fully unused rows below it. When
 * [drawDiagonals] is set, also crosses out each unused cell.
 */
private fun DrawScope.drawUnusedCellScrim(
  rows: Int,
  cols: Int,
  usedCells: Int,
  drawDiagonals: Boolean,
) {
  val totalCells = rows * cols
  val clampedUsedCells = usedCells.coerceIn(0, totalCells)
  if (clampedUsedCells >= totalCells) return

  val cellWidth = size.width / cols
  val cellHeight = size.height / rows
  val scrimColor = Color.Black.copy(alpha = 0.45f)
  val partialRow = clampedUsedCells / cols
  val partialRowUsedCols = clampedUsedCells % cols
  if (partialRowUsedCols > 0) {
    drawRect(
      color = scrimColor,
      topLeft = Offset(partialRowUsedCols * cellWidth, partialRow * cellHeight),
      size = Size((cols - partialRowUsedCols) * cellWidth, cellHeight),
    )
  }
  val firstFullyUnusedRow = if (partialRowUsedCols > 0) partialRow + 1 else partialRow
  if (firstFullyUnusedRow < rows) {
    drawRect(
      color = scrimColor,
      topLeft = Offset(0f, firstFullyUnusedRow * cellHeight),
      size = Size(size.width, (rows - firstFullyUnusedRow) * cellHeight),
    )
  }

  if (!drawDiagonals) return
  val diagonalColor = Color.White.copy(alpha = 0.5f)
  for (cellIndex in clampedUsedCells until totalCells) {
    val topLeft = Offset((cellIndex % cols) * cellWidth, (cellIndex / cols) * cellHeight)
    drawLine(
      color = diagonalColor,
      start = topLeft,
      end = Offset(topLeft.x + cellWidth, topLeft.y + cellHeight),
      strokeWidth = 1.dp.toPx(),
    )
  }
}

/** Draws the splice grid lines (dark halo + light core for visibility on any texture). */
private fun DrawScope.drawGridLines(rows: Int, cols: Int) {
  val cellWidth = size.width / cols
  val cellHeight = size.height / rows
  val shadowColor = Color.Black.copy(alpha = 0.4f)
  val lightColor = Color.White.copy(alpha = 0.8f)
  val shadowStrokePx = 2.dp.toPx()
  val lightStrokePx = 1.dp.toPx()
  for (c in 1 until cols) {
    val x = c * cellWidth
    drawLine(shadowColor, Offset(x, 0f), Offset(x, size.height), shadowStrokePx)
    drawLine(lightColor, Offset(x, 0f), Offset(x, size.height), lightStrokePx)
  }
  for (r in 1 until rows) {
    val y = r * cellHeight
    drawLine(shadowColor, Offset(0f, y), Offset(size.width, y), shadowStrokePx)
    drawLine(lightColor, Offset(0f, y), Offset(size.width, y), lightStrokePx)
  }
}

/** Outlines the cell of a [rows] x [cols] grid at row-major index [activeFrame]. */
private fun DrawScope.drawActiveFrameHighlight(
  rows: Int,
  cols: Int,
  activeFrame: Int,
  color: Color,
) {
  val cellWidth = size.width / cols
  val cellHeight = size.height / rows
  val activeRow = (activeFrame / cols).coerceIn(0, rows - 1)
  val activeCol = (activeFrame % cols).coerceIn(0, cols - 1)
  val strokePx = 2.dp.toPx()
  val halfStroke = strokePx / 2f
  drawRect(
    color = color,
    topLeft = Offset(activeCol * cellWidth + halfStroke, activeRow * cellHeight + halfStroke),
    size =
      Size((cellWidth - strokePx).coerceAtLeast(0f), (cellHeight - strokePx).coerceAtLeast(0f)),
    style = Stroke(width = strokePx),
  )
}

@Composable
private fun InspectorSectionHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
  Column(modifier = modifier.padding(top = 16.dp, bottom = 4.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.secondary,
    )
    HorizontalDivider(
      modifier = Modifier.padding(top = 4.dp),
      color = MaterialTheme.colorScheme.outlineVariant,
    )
  }
}
