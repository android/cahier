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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.PolarTargetNode
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.data.displayStringRId
import com.example.cahier.developer.brushgraph.ui.EnumDropdown
import com.example.cahier.developer.brushgraph.ui.FieldWithTooltip
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.getTooltip

@OptIn(ExperimentalInkCustomBrushApi::class)
@Composable
fun PolarTargetNodeFields(
  polarNode: PolarTargetNode,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  onDropdownEditComplete: () -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
) {
  Column(modifier = modifier) {
    FieldWithTooltip(
      tooltipTitle =
        stringResource(
          R.string.bg_title_polar_target_format,
          stringResource(polarNode.target.displayStringRId()),
        ),
      tooltipText = stringResource(polarNode.target.getTooltip()),
    ) {
      EnumDropdown(
        label = stringResource(R.string.bg_polar_target),
        currentValue = polarNode.target,
        values = ALL_POLAR_TARGETS,
        displayName = { stringResource(it.displayStringRId()) },
        getItemVersion = { it.calculateMinimumRequiredVersion() },
        maxVersion = targetVersion,
        onSelected = { target ->
          val newMagLimits = NumericLimits(-10.0f, 10.0f, 0.01f)
          val clampedMagStart =
            polarNode.magnitudeRangeStart.coerceIn(newMagLimits.min, newMagLimits.max)
          val clampedMagEnd =
            polarNode.magnitudeRangeEnd.coerceIn(newMagLimits.min, newMagLimits.max)

          onUpdate(
            NodeData.Behavior(
              polarNode.safeCopy(
                target = target,
                magnitudeRangeStart = clampedMagStart,
                magnitudeRangeEnd = clampedMagEnd,
              )
            )
          )
          onDropdownEditComplete()
        },
      )
    }

    NumericField(
      title = stringResource(R.string.bg_label_angle_start),
      value = polarNode.angleRangeStart,
      limits = NumericLimits.radiansShownAsDegrees(-360f, 360f),
      onValueChanged = { onUpdate(NodeData.Behavior(polarNode.safeCopy(angleRangeStart = it))) },
      onValueChangeFinished = onFieldEditComplete,
    )

    NumericField(
      title = stringResource(R.string.bg_label_angle_end),
      value = polarNode.angleRangeEnd,
      limits = NumericLimits.radiansShownAsDegrees(-360f, 360f),
      onValueChanged = { onUpdate(NodeData.Behavior(polarNode.safeCopy(angleRangeEnd = it))) },
      onValueChangeFinished = onFieldEditComplete,
    )

    val magLimits = NumericLimits(-10.0f, 10.0f, 0.01f)

    NumericField(
      title = stringResource(R.string.bg_label_mag_start),
      value = polarNode.magnitudeRangeStart,
      limits = magLimits,
      onValueChanged = {
        onUpdate(NodeData.Behavior(polarNode.safeCopy(magnitudeRangeStart = it)))
      },
      onValueChangeFinished = onFieldEditComplete,
    )

    NumericField(
      title = stringResource(R.string.bg_label_mag_end),
      value = polarNode.magnitudeRangeEnd,
      limits = magLimits,
      onValueChanged = { onUpdate(NodeData.Behavior(polarNode.safeCopy(magnitudeRangeEnd = it))) },
      onValueChangeFinished = onFieldEditComplete,
    )
  }
}
