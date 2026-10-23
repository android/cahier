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
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.data.NumericLimits
import com.example.cahier.developer.brushgraph.ui.NumericField
import com.example.cahier.developer.brushgraph.ui.TipPreviewWidget

@Composable
fun TipNodeFields(
  data: NodeData.Tip,
  onUpdate: (NodeData) -> Unit,
  onFieldEditComplete: () -> Unit,
  strokeRenderer: CanvasStrokeRenderer,
  modifier: Modifier = Modifier,
) {
  val tip = data.tip
  Column(modifier = modifier) {
    TipPreviewWidget(brushTip = tip, renderer = strokeRenderer)

    NumericField(
      title = stringResource(R.string.bg_label_scale_x),
      value = tip.scaleX,
      limits = NumericLimits(0f, 2f, 0.01f),
      onValueChanged = {
        onUpdate(NodeData.Tip(tip.safeCopy(scaleX = it), behaviorPortIds = data.behaviorPortIds))
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_scale_y),
      value = tip.scaleY,
      limits = NumericLimits(0f, 2f, 0.01f),
      onValueChanged = {
        onUpdate(NodeData.Tip(tip.safeCopy(scaleY = it), behaviorPortIds = data.behaviorPortIds))
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_corner_rounding),
      value = tip.cornerRounding,
      limits = NumericLimits(0f, 1f, 0.01f),
      onValueChanged = {
        onUpdate(
          NodeData.Tip(tip.safeCopy(cornerRounding = it), behaviorPortIds = data.behaviorPortIds)
        )
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_slant_degrees),
      value = tip.slantDegrees,
      limits = NumericLimits.degrees(-90f, 90f),
      onValueChanged = {
        onUpdate(
          NodeData.Tip(tip.safeCopy(slantDegrees = it), behaviorPortIds = data.behaviorPortIds)
        )
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_pinch),
      value = tip.pinch,
      limits = NumericLimits(0f, 1f, 0.01f),
      onValueChanged = {
        onUpdate(NodeData.Tip(tip.safeCopy(pinch = it), behaviorPortIds = data.behaviorPortIds))
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_rotation_degrees),
      value = tip.rotationDegrees,
      limits = NumericLimits.degrees(0f, 360f),
      onValueChanged = {
        onUpdate(
          NodeData.Tip(tip.safeCopy(rotationDegrees = it), behaviorPortIds = data.behaviorPortIds)
        )
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_particle_gap_distance_scale),
      value = tip.particleGapDistanceScale,
      limits = NumericLimits(0f, 5f, 0.01f),
      onValueChanged = {
        onUpdate(
          NodeData.Tip(
            tip.safeCopy(particleGapDistanceScale = it),
            behaviorPortIds = data.behaviorPortIds,
          )
        )
      },
      onValueChangeFinished = onFieldEditComplete,
    )
    NumericField(
      title = stringResource(R.string.bg_label_particle_gap_duration_ms),
      value = tip.particleGapDurationMillis.toFloat(),
      limits = NumericLimits(0f, 1000f, 1f, "ms", unitScale = 1f),
      onValueChanged = {
        onUpdate(
          NodeData.Tip(
            tip.safeCopy(particleGapDurationMillis = it.toLong()),
            behaviorPortIds = data.behaviorPortIds,
          )
        )
      },
      onValueChangeFinished = onFieldEditComplete,
    )
  }
}
