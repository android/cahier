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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.R
import com.example.cahier.core.data.TextureIds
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
import com.example.cahier.developer.brushgraph.ui.getTooltip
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
