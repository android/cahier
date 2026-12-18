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

package com.example.cahier.developer.brushgraph.ui.node

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.ink.brush.BrushCoat
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.developer.brushgraph.data.BrushFamilyConverter
import com.example.cahier.developer.brushgraph.data.BrushGraph
import com.example.cahier.developer.brushgraph.data.GraphNode
import com.example.cahier.developer.brushgraph.data.NodeData
import com.example.cahier.developer.brushgraph.ui.CoatPreviewWidget
import com.example.cahier.developer.brushgraph.ui.ColorFunctionPreviewWidget
import com.example.cahier.developer.brushgraph.ui.TextureLayerPreviewWidget
import com.example.cahier.developer.brushgraph.ui.TipPreviewWidget
import com.example.cahier.developer.brushgraph.ui.asString
import com.example.cahier.developer.brushgraph.ui.shortDisplayStringRId
import com.example.cahier.developer.brushgraph.ui.titleHeight

@Composable
fun NodeHeader(
  node: GraphNode,
  graph: BrushGraph,
  strokeRenderer: CanvasStrokeRenderer,
  textColor: Color,
  modifier: Modifier = Modifier,
  allTextureIds: Set<String>,
) {
  val data = node.data
  Column(modifier = modifier) {
    Row(
      modifier =
        Modifier.height(with(LocalDensity.current) { data.titleHeight().toDp() })
          .padding(horizontal = 8.dp, vertical = 4.dp)
          .fillMaxWidth(),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
        Text(
          text = stringResource(data.title()),
          color = textColor,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        for (subtitle in data.subtitles(allTextureIds)) {
          val subtitleText = subtitle.asString()
          Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Previews for Tip and Coat nodes, and version badge for Family node.
      when (data) {
        is NodeData.Tip -> {
          Box(modifier = Modifier.size(60.dp).padding(4.dp)) {
            TipPreviewWidget(data.tip, strokeRenderer)
          }
        }
        is NodeData.Coat -> {
          val coat =
            remember(node, graph) {
              try {
                BrushFamilyConverter.createCoat(node, graph)
              } catch (e: Exception) {
                BrushCoat()
              }
            }

          Box(modifier = Modifier.size(60.dp).padding(4.dp)) {
            CoatPreviewWidget(coat, strokeRenderer)
          }
        }
        is NodeData.Family -> {
          val currentVersion = remember(graph) { graph.calculateMinimumRequiredVersion() }
          val isVersionMismatch = currentVersion > graph.targetVersion
          Surface(
            shape = RoundedCornerShape(12.dp),
            color =
              if (isVersionMismatch) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.secondaryContainer
              },
            contentColor =
              if (isVersionMismatch) {
                MaterialTheme.colorScheme.onError
              } else {
                MaterialTheme.colorScheme.onSecondaryContainer
              },
            modifier = Modifier.padding(start = 8.dp, top = 2.dp),
          ) {
            Text(
              text = stringResource(currentVersion.shortDisplayStringRId()),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
        else -> Unit // Other node types render previews below the header or have none.
      }
    }

    if (data is NodeData.ColorFunction) {
      Box(modifier = Modifier.size(60.dp).padding(4.dp)) {
        ColorFunctionPreviewWidget(data.function, strokeRenderer)
      }
    }
    if (data is NodeData.TextureLayer) {
      Box(modifier = Modifier.size(60.dp).padding(4.dp)) {
        TextureLayerPreviewWidget(data.layer, strokeRenderer)
      }
    }
  }
}
