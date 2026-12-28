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

import android.graphics.Color
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.ColorFunction.ChromaMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.ColorFunction.LightnessOffset
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.ReplaceColor
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction.CubicBezier
import androidx.ink.brush.behavior.EasingFunction.Linear
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.EasingFunction.StepPosition
import androidx.ink.brush.behavior.EasingFunction.Steps
import androidx.ink.brush.behavior.IntegralNode
import androidx.ink.brush.behavior.InterpolationNode
import androidx.ink.brush.behavior.InterpolationNode.Interpolation
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode
import androidx.ink.brush.behavior.PolarTargetNode.PolarTarget
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.TargetNode.Target
import androidx.ink.brush.behavior.ToolTypeFilterNode
import androidx.ink.geometry.ImmutableVec
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.ui.fields.safeCopy
import com.example.cahier.developer.brushgraph.ui.fields.safeCopyAnimation
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SafeCopyTest {

  @Test
  fun brushTipSafeCopy_validChange_returnsUpdatedCopy() {
    val tip = BrushTip(scaleX = 0f, scaleY = 1f)

    assertThat(tip.safeCopy(scaleX = 0.5f).scaleX).isEqualTo(0.5f)
  }

  @Test
  fun brushTipSafeCopy_bothScalesZero_returnsOriginal() {
    val tip = BrushTip(scaleX = 0f, scaleY = 1f)

    assertThat(tip.safeCopy(scaleY = 0f)).isSameInstanceAs(tip)
  }

  @Test
  fun brushPaintSafeCopy_validChange_returnsUpdatedCopy() {
    val paint = BrushPaint(selfOverlap = SelfOverlap.ANY)

    assertThat(paint.safeCopy(selfOverlap = SelfOverlap.DISCARD).selfOverlap)
      .isEqualTo(SelfOverlap.DISCARD)
  }

  @Test
  fun brushPaintSafeCopy_mixedTextureMappingModes_returnsOriginal() {
    val paint = BrushPaint(selfOverlap = SelfOverlap.ANY)
    val mixedLayers =
      listOf(TilingTexture(clientTextureId = "a", sizeX = 1f, sizeY = 1f), StampingTexture("b"))

    assertThat(paint.safeCopy(textureLayers = mixedLayers)).isSameInstanceAs(paint)
  }

  @Test
  fun tilingTextureSafeCopy_validChange_returnsUpdatedCopy() {
    val layer = TilingTexture(clientTextureId = "", sizeX = 1f, sizeY = 1f)

    assertThat(layer.safeCopy(sizeX = 2f).sizeX).isEqualTo(2f)
  }

  @Test
  fun tilingTextureSafeCopy_nonPositiveSize_returnsOriginal() {
    val layer = TilingTexture(clientTextureId = "", sizeX = 1f, sizeY = 1f)

    assertThat(layer.safeCopy(sizeX = 0f)).isSameInstanceAs(layer)
  }

  // Public StampingTexture.safeCopy parameters (String, BlendMode) cannot violate validation rules.
  @Test
  fun stampingTextureSafeCopy_validChange_returnsUpdatedCopy() {
    val layer = StampingTexture(clientTextureId = "a", blendMode = BlendMode.MODULATE)

    val updated = layer.safeCopy(clientTextureId = "b", blendMode = BlendMode.SRC_IN)
    assertThat(updated.clientTextureId).isEqualTo("b")
    assertThat(updated.blendMode).isEqualTo(BlendMode.SRC_IN)
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun stampingTextureSafeCopyAnimation_validChange_returnsUpdatedCopy() {
    val layer = StampingTexture(clientTextureId = "fire")

    val updated =
      layer.safeCopyAnimation(
        animationFrames = 5,
        animationRows = 2,
        animationColumns = 3,
        animationDurationMillis = 500L,
        animationRepeatMode = AnimationRepeatMode.REVERSE,
      )

    assertThat(updated.animationFrames).isEqualTo(5)
    assertThat(updated.animationRows).isEqualTo(2)
    assertThat(updated.animationColumns).isEqualTo(3)
    assertThat(updated.animationDurationMillis).isEqualTo(500L)
    assertThat(updated.animationRepeatMode).isEqualTo(AnimationRepeatMode.REVERSE)
    assertThat(updated.clientTextureId).isEqualTo("fire")
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun stampingTextureSafeCopyAnimation_framesExceedGridCells_returnsOriginal() {
    val layer = StampingTexture(clientTextureId = "fire")

    assertThat(
        layer.safeCopyAnimation(animationFrames = 5, animationRows = 2, animationColumns = 2)
      )
      .isSameInstanceAs(layer)
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun stampingTextureSafeCopyAnimation_nonPositiveRows_returnsOriginal() {
    val layer = StampingTexture(clientTextureId = "fire")

    assertThat(layer.safeCopyAnimation(animationRows = 0)).isSameInstanceAs(layer)
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun stampingTextureSafeCopyAnimation_negativeDuration_returnsOriginal() {
    val layer = StampingTexture(clientTextureId = "fire")

    assertThat(layer.safeCopyAnimation(animationDurationMillis = -1L)).isSameInstanceAs(layer)
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun stampingTextureSafeCopyAnimation_durationAboveMaximum_returnsOriginal() {
    val layer = StampingTexture(clientTextureId = "fire")

    assertThat(layer.safeCopyAnimation(animationDurationMillis = (1L shl 24) + 1L))
      .isSameInstanceAs(layer)
  }

  @Test
  fun opacityMultiplierSafeCopy_validChange_returnsUpdatedCopy() {
    val colorFunction = OpacityMultiplier(1f)

    assertThat(colorFunction.safeCopy(multiplier = 0.5f).multiplier).isEqualTo(0.5f)
  }

  @Test
  fun opacityMultiplierSafeCopy_negativeMultiplier_returnsOriginal() {
    val colorFunction = OpacityMultiplier(1f)

    assertThat(colorFunction.safeCopy(multiplier = -1f)).isSameInstanceAs(colorFunction)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun chromaMultiplierSafeCopy_validChange_returnsUpdatedCopy() {
    val colorFunction = ChromaMultiplier(1f)

    assertThat(colorFunction.safeCopy(multiplier = 0.5f).multiplier).isEqualTo(0.5f)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun chromaMultiplierSafeCopy_negativeMultiplier_returnsOriginal() {
    val colorFunction = ChromaMultiplier(1f)

    assertThat(colorFunction.safeCopy(multiplier = -1f)).isSameInstanceAs(colorFunction)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun hueOffsetSafeCopy_validChange_returnsUpdatedCopy() {
    val colorFunction = HueOffset(0f)

    assertThat(colorFunction.safeCopy(offsetDegrees = 45f).offsetDegrees).isEqualTo(45f)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun hueOffsetSafeCopy_nanOffset_returnsOriginal() {
    val colorFunction = HueOffset(0f)

    assertThat(colorFunction.safeCopy(offsetDegrees = Float.NaN)).isSameInstanceAs(colorFunction)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun lightnessOffsetSafeCopy_validChange_returnsUpdatedCopy() {
    val colorFunction = LightnessOffset(0f)

    assertThat(colorFunction.safeCopy(offset = 0.25f).offset).isEqualTo(0.25f)
  }

  @OptIn(ExperimentalInkCustomBrushApi::class)
  @Test
  fun lightnessOffsetSafeCopy_nanOffset_returnsOriginal() {
    val colorFunction = LightnessOffset(0f)

    assertThat(colorFunction.safeCopy(offset = Float.NaN)).isSameInstanceAs(colorFunction)
  }

  // ReplaceColor.withColorLong accepts any valid packed ColorLong without throwing
  // IllegalArgumentException.
  @Test
  fun replaceColorSafeCopy_validChange_returnsUpdatedCopy() {
    val red = Color.pack(1f, 0f, 0f)
    val green = Color.pack(0f, 1f, 0f)
    val colorFunction = ReplaceColor.withColorLong(red)

    assertThat(colorFunction.safeCopy(colorLong = green).colorLong).isEqualTo(green)
  }

  // SlidingWindowModel does not validate in its own constructor (validation runs when constructing
  // BrushFamily), so no argument throws IllegalArgumentException here yet.
  @Test
  fun slidingWindowModelSafeCopy_validChange_returnsUpdatedCopy() {
    val model = SlidingWindowModel(windowDurationMillis = 20L, upsamplingFrequencyHz = 180)

    assertThat(model.safeCopy(windowDurationMillis = 30L).windowDurationMillis).isEqualTo(30L)
  }

  @Test
  fun sourceNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f, OutOfRange.CLAMP)

    assertThat(node.safeCopy(sourceValueRangeEnd = 2f).sourceValueRangeEnd).isEqualTo(2f)
  }

  @Test
  fun sourceNodeSafeCopy_equalRangeEndpoints_returnsOriginal() {
    val node = SourceNode(Source.NORMALIZED_PRESSURE, 0f, 1f, OutOfRange.CLAMP)

    assertThat(node.safeCopy(sourceValueRangeEnd = 0f)).isSameInstanceAs(node)
  }

  @Test
  fun constantNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node = ConstantNode(1f)

    assertThat(node.safeCopy(value = 2.5f).value).isEqualTo(2.5f)
  }

  @Test
  fun constantNodeSafeCopy_nanValue_returnsOriginal() {
    val node = ConstantNode(1f)

    assertThat(node.safeCopy(value = Float.NaN)).isSameInstanceAs(node)
  }

  @Test
  fun noiseNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node = NoiseNode(seed = 1, varyOver = ProgressDomain.TIME_IN_SECONDS, basePeriod = 1f)

    assertThat(node.safeCopy(basePeriod = 2f).basePeriod).isEqualTo(2f)
  }

  @Test
  fun noiseNodeSafeCopy_nonPositiveBasePeriod_returnsOriginal() {
    val node = NoiseNode(seed = 1, varyOver = ProgressDomain.TIME_IN_SECONDS, basePeriod = 1f)

    assertThat(node.safeCopy(basePeriod = 0f)).isSameInstanceAs(node)
  }

  @Test
  fun toolTypeFilterNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      ToolTypeFilterNode(setOf(InputToolType.STYLUS), BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(enabledToolTypes = setOf(InputToolType.TOUCH)).enabledToolTypes)
      .containsExactly(InputToolType.TOUCH)
  }

  @Test
  fun toolTypeFilterNodeSafeCopy_emptyToolTypes_returnsOriginal() {
    val node =
      ToolTypeFilterNode(setOf(InputToolType.STYLUS), BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(enabledToolTypes = emptySet())).isSameInstanceAs(node)
  }

  @Test
  fun dampingNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      DampingNode(ProgressDomain.TIME_IN_SECONDS, 0.1f, BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(strength = 0.5f).strength).isEqualTo(0.5f)
  }

  @Test
  fun dampingNodeSafeCopy_negativeStrength_returnsOriginal() {
    val node =
      DampingNode(ProgressDomain.TIME_IN_SECONDS, 0.1f, BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(strength = -1f)).isSameInstanceAs(node)
  }

  // ResponseNode only takes already-validated EasingFunction and ValueNode instances.
  @Test
  fun responseNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node = ResponseNode(Predefined.LINEAR, BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(responseCurve = Predefined.EASE_IN).responseCurve)
      .isEqualTo(Predefined.EASE_IN)
  }

  @Test
  fun integralNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      IntegralNode(
        ProgressDomain.DISTANCE_IN_CENTIMETERS,
        0f,
        1f,
        OutOfRange.CLAMP,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(integralValueRangeEnd = 2f).integralValueRangeEnd).isEqualTo(2f)
  }

  @Test
  fun integralNodeSafeCopy_equalRangeEndpoints_returnsOriginal() {
    val node =
      IntegralNode(
        ProgressDomain.DISTANCE_IN_CENTIMETERS,
        0f,
        1f,
        OutOfRange.CLAMP,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(integralValueRangeEnd = 0f)).isSameInstanceAs(node)
  }

  // BinaryOpNode only takes already-validated BinaryOp and ValueNode instances.
  @Test
  fun binaryOpNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      BinaryOpNode(
        BinaryOp.SUM,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(operation = BinaryOp.PRODUCT).operation).isEqualTo(BinaryOp.PRODUCT)
  }

  // InterpolationNode only takes already-validated Interpolation and ValueNode instances.
  @Test
  fun interpolationNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      InterpolationNode(
        Interpolation.LERP,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(interpolation = Interpolation.INVERSE_LERP).interpolation)
      .isEqualTo(Interpolation.INVERSE_LERP)
  }

  @Test
  fun targetNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(targetModifierRangeEnd = 2f).targetModifierRangeEnd).isEqualTo(2f)
  }

  @Test
  fun targetNodeSafeCopy_equalRangeEndpoints_returnsOriginal() {
    val node =
      TargetNode(Target.WIDTH_MULTIPLIER, 0f, 1f, BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE)

    assertThat(node.safeCopy(targetModifierRangeEnd = 0f)).isSameInstanceAs(node)
  }

  @Test
  fun polarTargetNodeSafeCopy_validChange_returnsUpdatedCopy() {
    val node =
      PolarTargetNode(
        PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
        0f,
        6.28f,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        0f,
        1f,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(magnitudeRangeEnd = 2f).magnitudeRangeEnd).isEqualTo(2f)
  }

  @Test
  fun polarTargetNodeSafeCopy_equalAngleRangeEndpoints_returnsOriginal() {
    val node =
      PolarTargetNode(
        PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE,
        0f,
        6.28f,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
        0f,
        1f,
        BehaviorNodeDefaults.PLACEHOLDER_VALUE_NODE,
      )

    assertThat(node.safeCopy(angleRangeEnd = 0f)).isSameInstanceAs(node)
  }

  @Test
  fun cubicBezierSafeCopy_validChange_returnsUpdatedCopy() {
    val curve = CubicBezier(ImmutableVec(0.25f, 0.1f), ImmutableVec(0.25f, 1f))
    val updatedP1 = ImmutableVec(0.4f, 0.2f)

    assertThat(curve.safeCopy(p1 = updatedP1).p1).isEqualTo(updatedP1)
  }

  @Test
  fun cubicBezierSafeCopy_xOutOfUnitRange_returnsOriginal() {
    val curve = CubicBezier(ImmutableVec(0.25f, 0.1f), ImmutableVec(0.25f, 1f))

    assertThat(curve.safeCopy(p1 = ImmutableVec(-0.1f, 0f))).isSameInstanceAs(curve)
  }

  @Test
  fun stepsSafeCopy_validChange_returnsUpdatedCopy() {
    val curve = Steps(3, StepPosition.JUMP_START)

    assertThat(curve.safeCopy(stepCount = 4).stepCount).isEqualTo(4)
  }

  @Test
  fun stepsSafeCopy_nonPositiveStepCount_returnsOriginal() {
    val curve = Steps(3, StepPosition.JUMP_START)

    assertThat(curve.safeCopy(stepCount = 0)).isSameInstanceAs(curve)
  }

  @Test
  fun stepsSafeCopy_switchToJumpNoneWithOneStep_raisesStepCountToTwo() {
    val curve = Steps(1, StepPosition.JUMP_START)

    val updated = curve.safeCopy(stepPosition = StepPosition.JUMP_NONE)

    assertThat(updated.stepCount).isEqualTo(2)
    assertThat(updated.stepPosition).isEqualTo(StepPosition.JUMP_NONE)
  }

  @Test
  fun stepsSafeCopy_alreadyJumpNoneLoweredToOneStep_returnsOriginal() {
    val curve = Steps(2, StepPosition.JUMP_NONE)

    assertThat(curve.safeCopy(stepCount = 1)).isSameInstanceAs(curve)
  }

  @Test
  fun linearSafeCopy_validChange_returnsUpdatedCopy() {
    val curve = Linear(listOf(ImmutableVec(0.2f, 0.2f), ImmutableVec(0.8f, 0.8f)))
    val updatedPoints = listOf(ImmutableVec(0.5f, 0.7f))

    assertThat(curve.safeCopy(points = updatedPoints).points).isEqualTo(updatedPoints)
  }

  @Test
  fun linearSafeCopy_nonMonotonicX_returnsOriginal() {
    val curve = Linear(listOf(ImmutableVec(0.2f, 0.2f), ImmutableVec(0.8f, 0.8f)))
    val unsortedPoints = listOf(ImmutableVec(0.8f, 0f), ImmutableVec(0.2f, 1f))

    assertThat(curve.safeCopy(points = unsortedPoints)).isSameInstanceAs(curve)
  }
}
