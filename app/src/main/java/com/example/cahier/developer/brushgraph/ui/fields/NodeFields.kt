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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.ink.brush.Version
import androidx.ink.brush.behavior.Node
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.data.GraphNode
import com.example.cahier.developer.brushgraph.data.NodeData
import kotlin.reflect.KClass

/** Renders the editable fields for a node. */
@Composable
fun NodeFields(
  node: GraphNode,
  textFieldsLocked: Boolean,
  strokeRenderer: CanvasStrokeRenderer,
  allTextureIds: Set<String>,
  onChooseColor: (Color, (Color) -> Unit) -> Unit,
  onUpdate: (NodeData) -> Unit,
  onLoadTexture: () -> Unit,
  onCopyTextureAs: (textureId: String, newName: String) -> Unit,
  modifier: Modifier = Modifier,
  targetVersion: Version = Version.DEVELOPMENT,
  onFieldEditComplete: () -> Unit = {},
  onDropdownEditComplete: () -> Unit = {},
) {
  Column(
    modifier =
      modifier.padding(top = 8.dp).heightIn(max = 600.dp).verticalScroll(rememberScrollState())
  ) {
    when (val data = node.data) {
      is NodeData.Behavior -> {
        BehaviorNodeFields(
          data = data,
          onUpdate = onUpdate,
          onDropdownEditComplete = onDropdownEditComplete,
          onFieldEditComplete = onFieldEditComplete,
          textFieldsLocked = textFieldsLocked,
          targetVersion = targetVersion,
        )
      }

      is NodeData.ColorFunction -> {
        ColorFunctionNodeFields(
          function = data.function,
          onUpdate = onUpdate,
          onChooseColor = onChooseColor,
          onDropdownEditComplete = onDropdownEditComplete,
          onFieldEditComplete = onFieldEditComplete,
          targetVersion = targetVersion,
        )
      }

      is NodeData.Family -> {
        FamilyNodeFields(
          data = data,
          onUpdate = onUpdate,
          onDropdownEditComplete = onDropdownEditComplete,
          textFieldsLocked = textFieldsLocked,
          targetVersion = targetVersion,
        )
      }

      is NodeData.Tip -> {
        TipNodeFields(
          data = data,
          onUpdate = onUpdate,
          onFieldEditComplete = onFieldEditComplete,
          strokeRenderer = strokeRenderer,
        )
      }

      is NodeData.Coat -> {
        CoatNodeFields()
      }

      is NodeData.Paint -> {
        PaintNodeFields(
          data = data,
          onUpdate = onUpdate,
          onDropdownEditComplete = onDropdownEditComplete,
          targetVersion = targetVersion,
        )
      }

      is NodeData.TextureLayer -> {
        // Unlike the other node fields, which read everything from `node.data`, the texture layer
        // inspector shows an animation speed (fps) that isn't stored on `StampingTexture`; Ink only
        // stores a whole-millisecond loop duration. The inspector remembers the user's fps so it
        // can keep the speed when frames change and avoid drift from millisecond rounding. Keying
        // by node id discards that remembered fps when switching directly to another texture layer
        // node, so it's recomputed from the new layer instead of briefly showing the previous one.
        key(node.id) {
          TextureLayerNodeFields(
            layer = data.layer,
            allTextureIds = allTextureIds,
            onLoadTexture = onLoadTexture,
            onCopyTextureAs = onCopyTextureAs,
            onUpdate = { onUpdate(it) },
            strokeRenderer = strokeRenderer,
            targetVersion = targetVersion,
          )
        }
      }
    }
  }
}

internal fun createDefaultNode(nodeClass: KClass<out Node>): NodeData =
  NodeData.Behavior(BehaviorNodeDefaults.defaultBehaviorNode(nodeClass))
