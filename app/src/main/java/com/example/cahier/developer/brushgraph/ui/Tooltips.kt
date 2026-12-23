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
@file:OptIn(ExperimentalInkBarrelTwistApi::class, ExperimentalInkAnimationApi::class)

package com.example.cahier.developer.brushgraph.ui

import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.ExperimentalInkBarrelTwistApi
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.behavior.BinaryOpNode
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.ConstantNode
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.EasingFunction.StepPosition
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
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.NodeData
import kotlin.reflect.KClass

/** Extension functions to provide tooltips for nodes and enums. */
fun NodeData.getTooltip(): Int =
  when (this) {
    is NodeData.Tip -> R.string.bg_tooltip_node_tip
    is NodeData.Paint -> R.string.bg_tooltip_node_paint
    is NodeData.Behavior ->
      when (this.node) {
        is SourceNode -> R.string.bg_tooltip_node_source
        is ConstantNode -> R.string.bg_tooltip_node_constant
        is NoiseNode -> R.string.bg_tooltip_node_noise
        is ToolTypeFilterNode -> R.string.bg_tooltip_node_tool_type_filter
        is DampingNode -> R.string.bg_tooltip_node_damping
        is ResponseNode -> R.string.bg_tooltip_node_response
        is BinaryOpNode -> R.string.bg_tooltip_node_binary_op
        is InterpolationNode -> R.string.bg_tooltip_node_interpolation
        is IntegralNode -> R.string.bg_tooltip_node_integral
        is TargetNode -> R.string.bg_tooltip_node_target
        is PolarTargetNode -> R.string.bg_tooltip_node_polar_target
        else -> R.string.bg_tooltip_node_unknown
      }

    is NodeData.TextureLayer -> R.string.bg_tooltip_node_texture_layer
    is NodeData.ColorFunction -> R.string.bg_tooltip_node_color_func
    is NodeData.Coat -> R.string.bg_tooltip_node_coat
    is NodeData.Family -> R.string.bg_tooltip_node_family
  }

fun Source.getTooltip(): Int =
  when (this) {
    Source.NORMALIZED_PRESSURE -> R.string.bg_tooltip_source_pressure
    Source.TILT_IN_RADIANS -> R.string.bg_tooltip_source_tilt
    Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_tooltip_source_speed
    Source.VELOCITY_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_tooltip_source_velocity_x
    Source.VELOCITY_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND -> R.string.bg_tooltip_source_velocity_y
    Source.NORMALIZED_DIRECTION_X -> R.string.bg_tooltip_source_direction_x
    Source.NORMALIZED_DIRECTION_Y -> R.string.bg_tooltip_source_direction_y
    Source.DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_source_distance_traveled
    Source.TIME_OF_INPUT_IN_SECONDS -> R.string.bg_tooltip_source_time_of_input_s
    Source.PREDICTED_DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_source_predicted_distance_traveled
    Source.PREDICTED_TIME_ELAPSED_IN_SECONDS -> R.string.bg_tooltip_source_predicted_time_elapsed_s
    Source.TILT_X_IN_RADIANS -> R.string.bg_tooltip_source_tilt_x
    Source.TILT_Y_IN_RADIANS -> R.string.bg_tooltip_source_tilt_y
    Source.ORIENTATION_IN_RADIANS -> R.string.bg_tooltip_source_orientation
    Source.ORIENTATION_ABOUT_ZERO_IN_RADIANS -> R.string.bg_tooltip_source_orientation_about_zero
    Source.DISTANCE_REMAINING_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_source_distance_remaining
    Source.TIME_SINCE_INPUT_IN_SECONDS -> R.string.bg_tooltip_source_time_since_input_s
    Source.DIRECTION_IN_RADIANS -> R.string.bg_tooltip_source_direction
    Source.DIRECTION_ABOUT_ZERO_IN_RADIANS -> R.string.bg_tooltip_source_direction_about_zero
    Source.ACCELERATION_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration
    Source.ACCELERATION_X_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_x
    Source.ACCELERATION_Y_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_y
    Source.ACCELERATION_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_forward
    Source.ACCELERATION_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_lateral
    Source.SPEED_IN_CENTIMETERS_PER_SECOND -> R.string.bg_tooltip_source_speed_absolute
    Source.VELOCITY_X_IN_CENTIMETERS_PER_SECOND -> R.string.bg_tooltip_source_velocity_x_absolute
    Source.VELOCITY_Y_IN_CENTIMETERS_PER_SECOND -> R.string.bg_tooltip_source_velocity_y_absolute
    Source.DISTANCE_TRAVELED_IN_CENTIMETERS -> R.string.bg_tooltip_source_distance_traveled_absolute
    Source.PREDICTED_DISTANCE_TRAVELED_IN_CENTIMETERS ->
      R.string.bg_tooltip_source_predicted_distance_traveled_absolute
    Source.ACCELERATION_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_absolute
    Source.ACCELERATION_X_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_x_absolute
    Source.ACCELERATION_Y_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_y_absolute
    Source.ACCELERATION_FORWARD_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_forward_absolute
    Source.ACCELERATION_LATERAL_IN_CENTIMETERS_PER_SECOND_SQUARED ->
      R.string.bg_tooltip_source_acceleration_lateral_absolute
    Source.DISTANCE_REMAINING_AS_FRACTION_OF_STROKE_LENGTH ->
      R.string.bg_tooltip_source_distance_remaining_fraction
    Source.TIME_SINCE_STROKE_END_IN_SECONDS -> R.string.bg_tooltip_source_time_since_stroke_end
    Source.TIME_FROM_INPUT_TO_STROKE_END_IN_SECONDS ->
      R.string.bg_tooltip_source_time_from_input_to_stroke_end
    Source.BARREL_TWIST_ABOUT_ZERO_IN_RADIANS -> R.string.bg_tooltip_source_barrel_twist_about_zero
    Source.BARREL_TWIST_IN_RADIANS -> R.string.bg_tooltip_source_barrel_twist
    else -> R.string.bg_tooltip_source_unknown
  }

fun Target.getTooltip(): Int =
  when (this) {
    Target.WIDTH_MULTIPLIER -> R.string.bg_tooltip_target_width_multiplier
    Target.HEIGHT_MULTIPLIER -> R.string.bg_tooltip_target_height_multiplier
    Target.SIZE_MULTIPLIER -> R.string.bg_tooltip_target_size_multiplier
    Target.ROTATION_OFFSET_IN_RADIANS -> R.string.bg_tooltip_target_rotation_offset
    Target.CORNER_ROUNDING_OFFSET -> R.string.bg_tooltip_target_corner_rounding_offset
    Target.HUE_OFFSET_IN_RADIANS -> R.string.bg_tooltip_target_hue_offset
    Target.CHROMA_MULTIPLIER -> R.string.bg_tooltip_target_chroma_multiplier
    Target.LIGHTNESS_OFFSET -> R.string.bg_tooltip_target_lightness
    Target.SLANT_OFFSET_IN_RADIANS -> R.string.bg_tooltip_target_slant_offset
    Target.PINCH_OFFSET -> R.string.bg_tooltip_target_pinch_offset
    Target.OPACITY_MULTIPLIER -> R.string.bg_tooltip_target_opacity_multiplier
    Target.POSITION_OFFSET_X_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_target_position_offset_x
    Target.POSITION_OFFSET_Y_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_target_position_offset_y
    Target.POSITION_OFFSET_FORWARD_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_target_position_offset_forward
    Target.POSITION_OFFSET_LATERAL_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_target_position_offset_lateral
    Target.PAINT_ANIMATION_PROGRESS_OFFSET ->
      R.string.bg_tooltip_target_paint_animation_progress_offset
    else -> R.string.bg_tooltip_target_unknown
  }

fun Wrap.getTooltip(): Int =
  when (this) {
    Wrap.REPEAT -> R.string.bg_tooltip_wrap_repeat
    Wrap.MIRROR -> R.string.bg_tooltip_wrap_mirror
    Wrap.CLAMP -> R.string.bg_tooltip_wrap_clamp
    else -> R.string.bg_tooltip_wrap_unknown
  }

fun SizeUnit.getTooltip(): Int =
  when (this) {
    SizeUnit.STROKE_COORDINATES -> R.string.bg_tooltip_size_unit_stroke_coordinates
    SizeUnit.BRUSH_SIZE -> R.string.bg_tooltip_size_unit_brush_size
    else -> R.string.bg_tooltip_size_unit_unknown
  }

fun Origin.getTooltip(): Int =
  when (this) {
    Origin.STROKE_SPACE_ORIGIN -> R.string.bg_tooltip_origin_stroke_space_origin
    Origin.FIRST_STROKE_INPUT -> R.string.bg_tooltip_origin_first_stroke_input
    Origin.LAST_STROKE_INPUT -> R.string.bg_tooltip_origin_last_stroke_input
    else -> R.string.bg_tooltip_origin_unknown
  }

fun KClass<out TextureLayer>.getTooltip(): Int =
  when (this) {
    TilingTexture::class -> R.string.bg_tooltip_mapping_tiling
    StampingTexture::class -> R.string.bg_tooltip_mapping_stamping
    else -> R.string.bg_tooltip_mapping_unknown
  }

fun BlendMode.getTooltip(): Int =
  when (this) {
    BlendMode.MODULATE -> R.string.bg_tooltip_blend_mode_modulate
    BlendMode.DST_IN -> R.string.bg_tooltip_blend_mode_dst_in
    BlendMode.DST_OUT -> R.string.bg_tooltip_blend_mode_dst_out
    BlendMode.SRC_ATOP -> R.string.bg_tooltip_blend_mode_src_atop
    BlendMode.SRC_IN -> R.string.bg_tooltip_blend_mode_src_in
    BlendMode.SRC_OVER -> R.string.bg_tooltip_blend_mode_src_over
    BlendMode.DST_OVER -> R.string.bg_tooltip_blend_mode_dst_over
    BlendMode.SRC -> R.string.bg_tooltip_blend_mode_src
    BlendMode.DST -> R.string.bg_tooltip_blend_mode_dst
    BlendMode.SRC_OUT -> R.string.bg_tooltip_blend_mode_src_out
    BlendMode.DST_ATOP -> R.string.bg_tooltip_blend_mode_dst_atop
    BlendMode.XOR -> R.string.bg_tooltip_blend_mode_xor
    else -> R.string.bg_tooltip_blend_mode_unknown
  }

internal fun AnimationRepeatMode.getTooltip(): Int =
  when (this) {
    AnimationRepeatMode.RESTART -> R.string.bg_tooltip_animation_repeat_restart
    AnimationRepeatMode.REVERSE -> R.string.bg_tooltip_animation_repeat_reverse
    else -> R.string.bg_tooltip_animation_repeat_unknown
  }

fun SelfOverlap.getTooltip(): Int =
  when (this) {
    SelfOverlap.ANY -> R.string.bg_tooltip_self_overlap_any
    SelfOverlap.ACCUMULATE -> R.string.bg_tooltip_self_overlap_accumulate
    SelfOverlap.DISCARD -> R.string.bg_tooltip_self_overlap_discard
    else -> R.string.bg_tooltip_self_overlap_unknown
  }

fun PolarTarget.getTooltip(): Int =
  when (this) {
    PolarTarget.POSITION_OFFSET_ABSOLUTE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_polar_target_absolute
    PolarTarget.POSITION_OFFSET_RELATIVE_IN_RADIANS_AND_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_polar_target_relative
    else -> R.string.bg_tooltip_polar_target_unknown
  }

fun OutOfRange.getTooltip(): Int =
  when (this) {
    OutOfRange.CLAMP -> R.string.bg_tooltip_out_of_range_clamp
    OutOfRange.REPEAT -> R.string.bg_tooltip_out_of_range_repeat
    OutOfRange.MIRROR -> R.string.bg_tooltip_out_of_range_mirror
    else -> R.string.bg_tooltip_out_of_range_unknown
  }

fun BinaryOp.getTooltip(): Int =
  when (this) {
    BinaryOp.PRODUCT -> R.string.bg_tooltip_binary_op_product
    BinaryOp.SUM -> R.string.bg_tooltip_binary_op_sum
    BinaryOp.MIN -> R.string.bg_tooltip_binary_op_min
    BinaryOp.MAX -> R.string.bg_tooltip_binary_op_max
    BinaryOp.AND_THEN -> R.string.bg_tooltip_binary_op_and_then
    BinaryOp.OR_ELSE -> R.string.bg_tooltip_binary_op_or_else
    BinaryOp.XOR_ELSE -> R.string.bg_tooltip_binary_op_xor_else
    else -> R.string.bg_tooltip_binary_op_unknown
  }

fun ProgressDomain.getTooltip(): Int =
  when (this) {
    ProgressDomain.TIME_IN_SECONDS -> R.string.bg_tooltip_progress_domain_time
    ProgressDomain.DISTANCE_IN_CENTIMETERS -> R.string.bg_tooltip_progress_domain_distance_cm
    ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE ->
      R.string.bg_tooltip_progress_domain_distance_size
    else -> R.string.bg_tooltip_progress_domain_unknown
  }

fun Interpolation.getTooltip(): Int =
  when (this) {
    Interpolation.LERP -> R.string.bg_tooltip_interpolation_lerp
    Interpolation.INVERSE_LERP -> R.string.bg_tooltip_interpolation_inverse_lerp
    else -> R.string.bg_tooltip_interpolation_unknown
  }

fun Predefined.getTooltip(): Int =
  when (this) {
    Predefined.LINEAR -> R.string.bg_tooltip_predefined_easing_linear
    Predefined.EASE -> R.string.bg_tooltip_predefined_easing_ease
    Predefined.EASE_IN -> R.string.bg_tooltip_predefined_easing_ease_in
    Predefined.EASE_OUT -> R.string.bg_tooltip_predefined_easing_ease_out
    Predefined.EASE_IN_OUT -> R.string.bg_tooltip_predefined_easing_ease_in_out
    Predefined.STEP_START -> R.string.bg_tooltip_predefined_easing_step_start
    Predefined.STEP_END -> R.string.bg_tooltip_predefined_easing_step_end
    else -> R.string.bg_tooltip_predefined_easing_unknown
  }

fun StepPosition.getTooltip(): Int =
  when (this) {
    StepPosition.JUMP_START -> R.string.bg_tooltip_step_position_jump_start
    StepPosition.JUMP_END -> R.string.bg_tooltip_step_position_jump_end
    StepPosition.JUMP_NONE -> R.string.bg_tooltip_step_position_jump_none
    StepPosition.JUMP_BOTH -> R.string.bg_tooltip_step_position_jump_both
    else -> R.string.bg_tooltip_step_position_unknown
  }

internal fun getInputModelTooltip(resId: Int): Int =
  when (resId) {
    R.string.bg_model_sliding_window -> R.string.bg_tooltip_model_sliding_window
    R.string.bg_model_passthrough -> R.string.bg_tooltip_model_passthrough
    else -> R.string.bg_tooltip_model_unknown
  }

internal fun getColorFunctionTooltip(resId: Int): Int =
  when (resId) {
    R.string.bg_target_opacity_multiplier -> R.string.bg_tooltip_color_func_opacity
    R.string.bg_replace_color -> R.string.bg_tooltip_color_func_replace
    R.string.bg_target_lightness_offset -> R.string.bg_tooltip_color_func_lightness
    R.string.bg_target_hue_offset -> R.string.bg_tooltip_color_func_hue
    R.string.bg_target_chroma_multiplier -> R.string.bg_tooltip_color_func_chroma
    else -> R.string.bg_tooltip_color_func_unknown
  }
