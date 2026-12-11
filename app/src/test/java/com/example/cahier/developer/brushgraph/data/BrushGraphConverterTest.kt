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

package com.example.cahier.developer.brushgraph.data

import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.PolarTargetNode.PolarTarget
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import androidx.ink.storage.decode
import com.example.cahier.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BrushGraphConverterTest {

  @Test
  fun fromBrushFamily_identicalNodes_areDeduplicated() {
    val sourceNode1 = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode1 = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode1)
    val sourceNode2 = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode2 = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode2)

    val behavior = BrushBehavior(terminalNodes = listOf(targetNode1, targetNode2))
    val tip = BrushTip(behaviors = listOf(behavior))
    val family = BrushFamily(coats = listOf(BrushCoat(tip = tip)))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val behaviorNodes = graph.nodes.filter { it.data is NodeData.Behavior }
    assertEquals(2, behaviorNodes.size)
  }

  @Test
  fun fromBrushFamily_identicalNodesAcrossBehaviors_areDeduplicated() {
    val sourceNode1 = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode1 = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode1)
    val behavior1 = BrushBehavior(terminalNodes = listOf(targetNode1))

    val sourceNode2 = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode2 = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode2)
    val behavior2 = BrushBehavior(terminalNodes = listOf(targetNode2))

    val tip = BrushTip(behaviors = listOf(behavior1, behavior2))
    val family = BrushFamily(coats = listOf(BrushCoat(tip = tip)))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val behaviorNodes = graph.nodes.filter { it.data is NodeData.Behavior }
    assertEquals(2, behaviorNodes.size)

    val tipNode = graph.nodes.find { it.data is NodeData.Tip }!!
    val edgesToTip = graph.edges.filter { it.toNodeId == tipNode.id }
    assertEquals(1, edgesToTip.size)

    val tipData = tipNode.data as NodeData.Tip
    assertEquals(1, tipData.behaviorPortIds.size)
  }

  @Test
  fun fromBrushFamily_polarTargetNodes_areDeduplicated() {
    val sourceNode = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val polarTargetNode =
      PolarTargetNode(
        PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
        angleRangeStart = 0f,
        angleRangeEnd = 6.28f,
        angleInput = sourceNode,
        magnitudeRangeStart = 0f,
        magnitudeRangeEnd = 1f,
        magnitudeInput = sourceNode,
      )

    val behavior1 = BrushBehavior(terminalNodes = listOf(polarTargetNode))
    val tip = BrushTip(behaviors = listOf(behavior1, behavior1))
    val family = BrushFamily(coats = listOf(BrushCoat(tip = tip)))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val behaviorNodes = graph.nodes.filter { it.data is NodeData.Behavior }
    assertEquals(2, behaviorNodes.size)
  }

  @Test
  fun fromBrushFamily_textureLayerNodes_areDeduplicated() {
    val textureLayer1 = TilingTexture(clientTextureId = "texture_1", sizeX = 20f, sizeY = 20f)

    val paint1 = BrushPaint(textureLayers = listOf(textureLayer1))
    val paint2 = BrushPaint(textureLayers = listOf(textureLayer1))

    val family = BrushFamily(coats = listOf(BrushCoat(paintPreferences = listOf(paint1, paint2))))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val textureNodes = graph.nodes.filter { it.data is NodeData.TextureLayer }
    assertEquals(1, textureNodes.size)
  }

  @Test
  fun fromBrushFamily_colorFunctionNodes_areDeduplicated() {
    val colorFunction1 = OpacityMultiplier(1f)

    val paint1 = BrushPaint(colorFunctions = listOf(colorFunction1))
    val paint2 = BrushPaint(colorFunctions = listOf(colorFunction1))

    val family = BrushFamily(coats = listOf(BrushCoat(paintPreferences = listOf(paint1, paint2))))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val colorNodes = graph.nodes.filter { it.data is NodeData.ColorFunction }
    assertEquals(1, colorNodes.size)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun fromBrushFamily_allCustomBrushesRoundTrip_preservesContent() {
    val brushResources =
      listOf(
        R.raw.calligraphy,
        R.raw.flag_banner,
        R.raw.graffiti,
        R.raw.groovy,
        R.raw.holiday_lights,
        R.raw.lace,
        R.raw.music,
        R.raw.shadow,
        R.raw.twisted_yarn,
        R.raw.wet_paint,
      )

    for (resId in brushResources) {
      val originalFamily =
        RuntimeEnvironment.getApplication().resources.openRawResource(resId).use { stream ->
          BrushFamily.decode(stream)
        }

      val graph = BrushGraphConverter.fromBrushFamily(originalFamily)
      val roundTrippedFamily = BrushFamilyConverter.convert(graph)

      val resName = RuntimeEnvironment.getApplication().resources.getResourceEntryName(resId)

      // Won't be identical, but we check for rough functional equivalency
      assertEquals(
        "Coats count mismatch for $resName",
        originalFamily.coats.size,
        roundTrippedFamily.coats.size,
      )
      assertEquals(
        "Client ID mismatch for $resName",
        originalFamily.clientBrushFamilyId,
        roundTrippedFamily.clientBrushFamilyId,
      )

      for (i in originalFamily.coats.indices) {
        val originalCoat = originalFamily.coats[i]
        val roundTrippedCoat = roundTrippedFamily.coats[i]

        val originalTargets =
          originalCoat.tip.behaviors
            .flatMap { it.terminalNodes }
            .map { it.withPlaceholderInputs() }
            .toSet()
        val roundTrippedTargets =
          roundTrippedCoat.tip.behaviors
            .flatMap { it.terminalNodes }
            .map { it.withPlaceholderInputs() }
            .toSet()

        assertEquals(
          "Targets mismatch for brush resource $resName coat $i",
          originalTargets,
          roundTrippedTargets,
        )

        assertEquals(
          "Paint preferences mismatch for brush resource $resName coat $i",
          originalCoat.paintPreferences,
          roundTrippedCoat.paintPreferences,
        )
      }
    }
  }

  @Test
  fun fromBrushFamily_targetNodesWithDifferentComments_areNotDeduplicated() {
    val sourceNode = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode)

    val behavior1 =
      BrushBehavior(terminalNodes = listOf(targetNode), developerComment = "Comment A")
    val behavior2 =
      BrushBehavior(terminalNodes = listOf(targetNode), developerComment = "Comment B")

    val tip = BrushTip(behaviors = listOf(behavior1, behavior2))
    val family = BrushFamily(coats = listOf(BrushCoat(tip = tip)))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val targetNodes =
      graph.nodes.filter {
        val data = it.data
        data is NodeData.Behavior && data.node is TargetNode
      }
    assertEquals(2, targetNodes.size)
    assertTrue(targetNodes.any { (it.data as NodeData.Behavior).developerComment == "Comment A" })
    assertTrue(targetNodes.any { (it.data as NodeData.Behavior).developerComment == "Comment B" })
  }

  @Test
  fun fromBrushFamily_replacesBehaviorNodeInputsWithPlaceholder() {
    val sourceNode = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f)
    val targetNode = TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, sourceNode)
    val tip = BrushTip(behaviors = listOf(BrushBehavior(terminalNodes = listOf(targetNode))))
    val family = BrushFamily(coats = listOf(BrushCoat(tip = tip)))

    val graph = BrushGraphConverter.fromBrushFamily(family)

    val storedTarget =
      graph.nodes
        .map { it.data }
        .filterIsInstance<NodeData.Behavior>()
        .first { it.node is TargetNode }
    assertEquals(listOf(BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE), storedTarget.node.inputs)
  }
}
