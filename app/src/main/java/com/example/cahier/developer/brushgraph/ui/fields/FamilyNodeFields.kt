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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.brush.BrushFamily.InputModel
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.getInputModelTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun FamilyNodeFields(
  data: NodeData.Family,
  onUpdate: (NodeData) -> Unit,
  onDropdownEditComplete: () -> Unit,
  textFieldsLocked: Boolean,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  Column(modifier = modifier) {
    // TODO(b/573149579)
    @Suppress("DEPRECATION")
    OutlinedTextField(
      value = data.name,
      onValueChange = { onUpdate(data.copy(name = it)) },
      label = { Text(stringResource(R.string.bg_brush_family_name)) },
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
      singleLine = true,
      enabled = !textFieldsLocked,
    )
    // TODO(b/573149579)
    @Suppress("DEPRECATION")
    OutlinedTextField(
      value = data.developerComment,
      onValueChange = { onUpdate(data.copy(developerComment = it)) },
      label = { Text(stringResource(R.string.bg_brush_developer_comment)) },
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
      minLines = 3,
      enabled = !textFieldsLocked,
    )

    FieldWithTooltip(
      tooltipTitle =
        stringResource(
          R.string.bg_title_input_model_format,
          stringResource(data.inputModel.displayStringRId()),
        ),
      tooltipText = stringResource(getInputModelTooltip(data.inputModel.displayStringRId())),
    ) {
      EnumDropdown(
        label = stringResource(R.string.bg_input_model),
        currentValue = data.inputModel.displayStringRId(),
        values = listOf(R.string.bg_model_sliding_window, R.string.bg_model_passthrough),
        displayName = { stringResource(it) },
        getItemVersion = { modelResId ->
          when (modelResId) {
            R.string.bg_model_passthrough -> InputModel.PASSTHROUGH_MODEL
            else -> InputModel.DEFAULT_INPUT_MODEL
          }.calculateMinimumRequiredVersion()
        },
        maxVersion = targetVersion,
        onSelected = { modelResId ->
          val newModel =
            when (modelResId) {
              R.string.bg_model_passthrough -> InputModel.PASSTHROUGH_MODEL
              R.string.bg_model_sliding_window ->
                SlidingWindowModel(windowDurationMillis = 20L, upsamplingFrequencyHz = 200)
              else -> SlidingWindowModel(windowDurationMillis = 20L, upsamplingFrequencyHz = 200)
            }
          onUpdate(data.copy(inputModel = newModel))
          onDropdownEditComplete()
        },
      )
    }

    val inputModel = data.inputModel
    if (inputModel is SlidingWindowModel) {
      val windowMs = inputModel.windowDurationMillis
      val upsamplingHz = inputModel.upsamplingFrequencyHz

      Spacer(Modifier.height(16.dp))

      NumericField(
        title = stringResource(R.string.brush_designer_window_size_ms),
        value = windowMs.toFloat(),
        limits = NumericLimits(1f, 100f, 1f),
        onValueChanged = { newValue ->
          onUpdate(
            data.copy(inputModel = inputModel.safeCopy(windowDurationMillis = newValue.toLong()))
          )
        },
      )

      NumericField(
        title = stringResource(R.string.brush_designer_upsampling_frequency_hz),
        value = upsamplingHz.toFloat(),
        limits = NumericLimits(0f, 500f, 1f),
        onValueChanged = { newValue ->
          onUpdate(
            data.copy(inputModel = inputModel.safeCopy(upsamplingFrequencyHz = newValue.toInt()))
          )
        },
      )
    }
  }
}
