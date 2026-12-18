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
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushFamily.InputModel.SlidingWindowModel
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.ColorFunction
import androidx.ink.brush.BrushPaint.ColorFunction.ChromaMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.HueOffset
import androidx.ink.brush.BrushPaint.ColorFunction.LightnessOffset
import androidx.ink.brush.BrushPaint.ColorFunction.OpacityMultiplier
import androidx.ink.brush.BrushPaint.ColorFunction.ReplaceColor
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction
import androidx.ink.brush.behavior.EasingFunction.CubicBezier
import androidx.ink.brush.behavior.EasingFunction.Linear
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
import androidx.ink.brush.behavior.ValueNode
import androidx.ink.geometry.ImmutableVec
import androidx.ink.geometry.Vec

private const val TAG = "BrushGraphSafeCopy"

private inline fun <T> T.tryConstruct(label: String, block: () -> T): T =
  try {
    block()
  } catch (e: IllegalArgumentException) {
    Log.e(TAG, "Failed to create $label.", e)
    this
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun BrushTip.safeCopy(
  scaleX: Float = this.scaleX,
  scaleY: Float = this.scaleY,
  cornerRounding: Float = this.cornerRounding,
  slantDegrees: Float = this.slantDegrees,
  pinch: Float = this.pinch,
  rotationDegrees: Float = this.rotationDegrees,
  particleGapDistanceScale: Float = this.particleGapDistanceScale,
  particleGapDurationMillis: Long = this.particleGapDurationMillis,
  behaviors: List<BrushBehavior> = this.behaviors,
): BrushTip =
  tryConstruct("brush tip") {
    copy(
      scaleX = scaleX,
      scaleY = scaleY,
      cornerRounding = cornerRounding,
      slantDegrees = slantDegrees,
      pinch = pinch,
      rotationDegrees = rotationDegrees,
      particleGapDistanceScale = particleGapDistanceScale,
      particleGapDurationMillis = particleGapDurationMillis,
      behaviors = behaviors,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun BrushPaint.safeCopy(
  textureLayers: List<TextureLayer> = this.textureLayers,
  colorFunctions: List<ColorFunction> = this.colorFunctions,
  selfOverlap: SelfOverlap = this.selfOverlap,
): BrushPaint =
  tryConstruct("brush paint") {
    BrushPaint(
      textureLayers = textureLayers,
      colorFunctions = colorFunctions,
      selfOverlap = selfOverlap,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun TilingTexture.safeCopy(
  clientTextureId: String = this.clientTextureId,
  sizeX: Float = this.sizeX,
  sizeY: Float = this.sizeY,
  offsetX: Float = this.offsetX,
  offsetY: Float = this.offsetY,
  rotationDegrees: Float = this.rotationDegrees,
  sizeUnit: SizeUnit = this.sizeUnit,
  origin: Origin = this.origin,
  wrapX: Wrap = this.wrapX,
  wrapY: Wrap = this.wrapY,
  blendMode: BlendMode = this.blendMode,
): TilingTexture =
  tryConstruct("tiling texture layer") {
    copy(
      clientTextureId = clientTextureId,
      sizeX = sizeX,
      sizeY = sizeY,
      offsetX = offsetX,
      offsetY = offsetY,
      rotationDegrees = rotationDegrees,
      sizeUnit = sizeUnit,
      origin = origin,
      wrapX = wrapX,
      wrapY = wrapY,
      blendMode = blendMode,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun StampingTexture.safeCopy(
  clientTextureId: String = this.clientTextureId,
  blendMode: BlendMode = this.blendMode,
): StampingTexture =
  tryConstruct("stamping texture layer") {
    copy(clientTextureId = clientTextureId, blendMode = blendMode)
  }

/** Returns a copy with modified animation properties. On invalid input, logs and returns `this`. */
@OptIn(ExperimentalInkAnimationApi::class)
internal fun StampingTexture.safeCopyAnimation(
  animationFrames: Int = this.animationFrames,
  animationRows: Int = this.animationRows,
  animationColumns: Int = this.animationColumns,
  animationDurationMillis: Long = this.animationDurationMillis,
  animationRepeatMode: AnimationRepeatMode = this.animationRepeatMode,
): StampingTexture =
  tryConstruct("stamping texture layer animation") {
    copy(
      animationFrames = animationFrames,
      animationRows = animationRows,
      animationColumns = animationColumns,
      animationDurationMillis = animationDurationMillis,
      animationRepeatMode = animationRepeatMode,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun OpacityMultiplier.safeCopy(multiplier: Float = this.multiplier): OpacityMultiplier =
  tryConstruct("opacity multiplier") { OpacityMultiplier(multiplier) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
@OptIn(ExperimentalInkCustomBrushApi::class)
internal fun ChromaMultiplier.safeCopy(multiplier: Float = this.multiplier): ChromaMultiplier =
  tryConstruct("chroma multiplier") { ChromaMultiplier(multiplier) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
@OptIn(ExperimentalInkCustomBrushApi::class)
internal fun HueOffset.safeCopy(offsetDegrees: Float = this.offsetDegrees): HueOffset =
  tryConstruct("hue offset") { HueOffset(offsetDegrees) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
@OptIn(ExperimentalInkCustomBrushApi::class)
internal fun LightnessOffset.safeCopy(offset: Float = this.offset): LightnessOffset =
  tryConstruct("lightness offset") { LightnessOffset(offset) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun ReplaceColor.safeCopy(colorLong: Long = this.colorLong): ReplaceColor =
  tryConstruct("replace color") { ReplaceColor.withColorLong(colorLong) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun SlidingWindowModel.safeCopy(
  windowDurationMillis: Long = this.windowDurationMillis,
  upsamplingFrequencyHz: Int = this.upsamplingFrequencyHz,
): SlidingWindowModel =
  tryConstruct("sliding window model") {
    SlidingWindowModel(
      windowDurationMillis = windowDurationMillis,
      upsamplingFrequencyHz = upsamplingFrequencyHz,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun SourceNode.safeCopy(
  source: Source = this.source,
  sourceValueRangeStart: Float = this.sourceValueRangeStart,
  sourceValueRangeEnd: Float = this.sourceValueRangeEnd,
  sourceOutOfRangeBehavior: OutOfRange = this.sourceOutOfRangeBehavior,
): SourceNode =
  tryConstruct("source node") {
    SourceNode(
      source = source,
      sourceValueRangeStart = sourceValueRangeStart,
      sourceValueRangeEnd = sourceValueRangeEnd,
      sourceOutOfRangeBehavior = sourceOutOfRangeBehavior,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun ConstantNode.safeCopy(value: Float = this.value): ConstantNode =
  tryConstruct("constant node") { ConstantNode(value = value) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun NoiseNode.safeCopy(
  seed: Int = this.seed,
  varyOver: ProgressDomain = this.varyOver,
  basePeriod: Float = this.basePeriod,
): NoiseNode =
  tryConstruct("noise node") {
    NoiseNode(seed = seed, varyOver = varyOver, basePeriod = basePeriod)
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun ToolTypeFilterNode.safeCopy(
  enabledToolTypes: Set<InputToolType> = this.enabledToolTypes,
  input: ValueNode = this.input,
): ToolTypeFilterNode =
  tryConstruct("tool type filter node") {
    ToolTypeFilterNode(enabledToolTypes = enabledToolTypes, input = input)
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun DampingNode.safeCopy(
  dampOver: ProgressDomain = this.dampOver,
  strength: Float = this.strength,
  input: ValueNode = this.input,
): DampingNode =
  tryConstruct("damping node") {
    DampingNode(dampOver = dampOver, strength = strength, input = input)
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun ResponseNode.safeCopy(
  responseCurve: EasingFunction = this.responseCurve,
  input: ValueNode = this.input,
): ResponseNode =
  tryConstruct("response node") { ResponseNode(responseCurve = responseCurve, input = input) }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun IntegralNode.safeCopy(
  integrateOver: ProgressDomain = this.integrateOver,
  integralValueRangeStart: Float = this.integralValueRangeStart,
  integralValueRangeEnd: Float = this.integralValueRangeEnd,
  integralOutOfRangeBehavior: OutOfRange = this.integralOutOfRangeBehavior,
  input: ValueNode = this.input,
): IntegralNode =
  tryConstruct("integral node") {
    IntegralNode(
      integrateOver = integrateOver,
      integralValueRangeStart = integralValueRangeStart,
      integralValueRangeEnd = integralValueRangeEnd,
      integralOutOfRangeBehavior = integralOutOfRangeBehavior,
      input = input,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun BinaryOpNode.safeCopy(
  operation: BinaryOp = this.operation,
  firstInput: ValueNode = this.firstInput,
  secondInput: ValueNode = this.secondInput,
): BinaryOpNode =
  tryConstruct("binary op node") {
    BinaryOpNode(operation = operation, firstInput = firstInput, secondInput = secondInput)
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun InterpolationNode.safeCopy(
  interpolation: Interpolation = this.interpolation,
  paramInput: ValueNode = this.paramInput,
  startInput: ValueNode = this.startInput,
  endInput: ValueNode = this.endInput,
): InterpolationNode =
  tryConstruct("interpolation node") {
    InterpolationNode(
      interpolation = interpolation,
      paramInput = paramInput,
      startInput = startInput,
      endInput = endInput,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun TargetNode.safeCopy(
  target: Target = this.target,
  targetModifierRangeStart: Float = this.targetModifierRangeStart,
  targetModifierRangeEnd: Float = this.targetModifierRangeEnd,
  input: ValueNode = this.input,
): TargetNode =
  tryConstruct("target node") {
    TargetNode(
      target = target,
      targetModifierRangeStart = targetModifierRangeStart,
      targetModifierRangeEnd = targetModifierRangeEnd,
      input = input,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun PolarTargetNode.safeCopy(
  target: PolarTarget = this.target,
  angleRangeStart: Float = this.angleRangeStart,
  angleRangeEnd: Float = this.angleRangeEnd,
  angleInput: ValueNode = this.angleInput,
  magnitudeRangeStart: Float = this.magnitudeRangeStart,
  magnitudeRangeEnd: Float = this.magnitudeRangeEnd,
  magnitudeInput: ValueNode = this.magnitudeInput,
): PolarTargetNode =
  tryConstruct("polar target node") {
    PolarTargetNode(
      target = target,
      angleRangeStart = angleRangeStart,
      angleRangeEnd = angleRangeEnd,
      angleInput = angleInput,
      magnitudeRangeStart = magnitudeRangeStart,
      magnitudeRangeEnd = magnitudeRangeEnd,
      magnitudeInput = magnitudeInput,
    )
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun CubicBezier.safeCopy(p1: Vec = this.p1, p2: Vec = this.p2): CubicBezier =
  tryConstruct("cubic bezier easing function") { CubicBezier(p1, p2) }

/**
 * Returns a modified copy based on set arguments. When switching [stepPosition] to
 * [StepPosition.JUMP_NONE] with fewer than 2 steps, raises `stepCount` to 2. On other invalid
 * input, logs and returns `this`.
 */
internal fun Steps.safeCopy(
  stepCount: Int = this.stepCount,
  stepPosition: StepPosition = this.stepPosition,
): Steps =
  tryConstruct("steps easing function") {
    val adjustedCount =
      if (
        stepPosition == StepPosition.JUMP_NONE &&
          this.stepPosition != StepPosition.JUMP_NONE &&
          stepCount < 2
      ) {
        2
      } else {
        stepCount
      }
    Steps(adjustedCount, stepPosition)
  }

/** Returns a modified copy based on set arguments. On invalid input, logs and returns `this`. */
internal fun Linear.safeCopy(points: List<ImmutableVec> = this.points): Linear =
  tryConstruct("linear easing function") { Linear(points) }
