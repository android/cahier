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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.ColorFunction.ChromaMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.ColorFunction.LightnessOffset
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.ReplaceColor
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.getColorFunctionTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun ColorFunctionNodeFields(
  function: ColorFunction,
  onUpdate: (NodeData) -> Unit,
  onChooseColor: (Color, (Color) -> Unit) -> Unit,
  onDropdownEditComplete: () -> Unit,
  onFieldEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val currentTypeResId = function.displayStringRId()

  Column(modifier = modifier) {
    FieldWithTooltip(
      tooltipTitle =
        stringResource(R.string.bg_title_function_type_format, stringResource(currentTypeResId)),
      tooltipText = stringResource(getColorFunctionTooltip(currentTypeResId)),
    ) {
      EnumDropdown(
        label = stringResource(R.string.bg_function_type),
        currentValue = currentTypeResId,
        values =
          listOf(
            R.string.bg_target_opacity_multiplier,
            R.string.bg_replace_color,
            R.string.bg_target_hue_offset,
            R.string.bg_target_chroma_multiplier,
            R.string.bg_target_lightness_offset,
          ),
        displayName = { stringResource(it) },
        onSelected = { resId ->
          if (resId != currentTypeResId) {
            onUpdate(
              when (resId) {
                R.string.bg_target_opacity_multiplier -> {
                  NodeData.ColorFunction(OpacityMultiplier(1f))
                }

                R.string.bg_replace_color -> {
                  NodeData.ColorFunction(ReplaceColor.withColorLong(Color.Black.value.toLong()))
                }

                R.string.bg_target_hue_offset -> {
                  NodeData.ColorFunction(HueOffset(0f))
                }

                R.string.bg_target_chroma_multiplier -> {
                  NodeData.ColorFunction(ChromaMultiplier(1f))
                }

                else -> { // bg_target_lightness_offset
                  NodeData.ColorFunction(LightnessOffset(0f))
                }
              }
            )
          }
          onDropdownEditComplete()
        },
      )
    }

    when (function) {
      is OpacityMultiplier -> {
        NumericField(
          title = stringResource(R.string.bg_label_opacity_multiplier),
          value = function.multiplier,
          limits = NumericLimits(0f, 2f, 0.01f, "x"),
          onValueChanged = { onUpdate(NodeData.ColorFunction(function.safeCopy(multiplier = it))) },
          onValueChangeFinished = onFieldEditComplete,
        )
      }

      is ChromaMultiplier -> {
        NumericField(
          title = stringResource(R.string.bg_label_chroma_multiplier),
          value = function.multiplier,
          limits = NumericLimits(0f, 2f, 0.01f, "x"),
          onValueChanged = { onUpdate(NodeData.ColorFunction(function.safeCopy(multiplier = it))) },
          onValueChangeFinished = onFieldEditComplete,
        )
      }

      is HueOffset -> {
        NumericField(
          title = stringResource(R.string.bg_label_hue_offset),
          value = function.offsetDegrees,
          limits = NumericLimits.degrees(-360f, 360f),
          onValueChanged = {
            onUpdate(NodeData.ColorFunction(function.safeCopy(offsetDegrees = it)))
          },
          onValueChangeFinished = onFieldEditComplete,
        )
      }

      is LightnessOffset -> {
        NumericField(
          title = stringResource(R.string.bg_label_lightness_offset),
          value = function.offset,
          limits = NumericLimits.floatShownAsPercent(-100f, 100f),
          onValueChanged = { onUpdate(NodeData.ColorFunction(function.safeCopy(offset = it))) },
          onValueChangeFinished = onFieldEditComplete,
        )
      }

      is ReplaceColor -> {
        val composeColor = Color(function.colorLong.toULong())
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(vertical = 8.dp),
        ) {
          Text(stringResource(R.string.bg_color_label), style = MaterialTheme.typography.bodyMedium)
          Surface(
            onClick = {
              onChooseColor(composeColor) { newColor ->
                onUpdate(
                  NodeData.ColorFunction(function.safeCopy(colorLong = newColor.value.toLong()))
                )
              }
            },
            shape = RoundedCornerShape(4.dp),
            color = composeColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(40.dp),
          ) {}
          Spacer(Modifier.width(8.dp))
          Text(
            text = String.format("ARGB #%08X", (composeColor.toArgb())),
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
    }
  }
}
