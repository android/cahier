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

import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer.BlendMode
import androidx.ink.brush.BrushPaint.TextureLayer.SizeUnit
import androidx.ink.brush.BrushPaint.TextureLayer.Wrap
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.BrushPaint.TilingTexture.Origin
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.behavior.BinaryOpNode.BinaryOp
import androidx.ink.brush.behavior.EasingFunction.Predefined
import androidx.ink.brush.behavior.EasingFunction.StepPosition
import androidx.ink.brush.behavior.InterpolationNode.Interpolation
import androidx.ink.brush.behavior.OutOfRange
import androidx.ink.brush.behavior.PolarTargetNode.PolarTarget
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.SourceNode.Source
import androidx.ink.brush.behavior.TargetNode.Target
import com.example.cahier.R
import com.example.cahier.developer.brushgraph.data.BehaviorNodeDefaults
import com.example.cahier.developer.brushgraph.data.NodeData
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.lang.reflect.Modifier
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Verifies that all supported brush graph values map to distinct, non-fallback tooltip resources.
 */
@RunWith(RobolectricTestRunner::class)
class TooltipsTest {

  private inline fun <reified T : Any> allStaticInstances(): List<T> =
    T::class
      .java
      .declaredFields
      .filter { Modifier.isStatic(it.modifiers) && it.type == T::class.java }
      .map {
        it.isAccessible = true
        it.get(null) as T
      }

  private inline fun <reified T : Any> assertAllTooltipsUniqueAndNonFallback(
    fallbackTooltip: Int,
    noinline getTooltip: (T) -> Int,
  ) {
    assertAllTooltipsUniqueAndNonFallback(allStaticInstances<T>(), fallbackTooltip, getTooltip)
  }

  private fun <T> assertAllTooltipsUniqueAndNonFallback(
    values: List<T>,
    fallbackTooltip: Int,
    getTooltip: (T) -> Int,
  ) {
    assertThat(values).isNotEmpty()
    val valuesByTooltip = values.groupBy(getTooltip)
    assertWithMessage("Values mapped to fallback tooltip")
      .that(valuesByTooltip[fallbackTooltip].orEmpty())
      .isEmpty()
    val duplicates = valuesByTooltip.filterValues { it.size > 1 }
    assertWithMessage("Duplicate tooltips found").that(duplicates).isEmpty()
  }

  @Test
  fun nodeDataTooltips_checked_areUniqueAndNonFallback() {
    val nodes =
      listOf(
        NodeData.Tip(),
        NodeData.Paint(),
        NodeData.TextureLayer(),
        NodeData.ColorFunction(),
        NodeData.Coat(),
        NodeData.Family(),
      ) + BehaviorNodeDefaults.DEFAULT_BEHAVIOR_NODES.values.map { NodeData.Behavior(it.value) }
    assertAllTooltipsUniqueAndNonFallback(
      nodes,
      R.string.bg_tooltip_node_unknown,
      NodeData::getTooltip,
    )
  }

  @Test
  fun sourceEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(R.string.bg_tooltip_source_unknown, Source::getTooltip)
  }

  @Test
  fun targetEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(R.string.bg_tooltip_target_unknown, Target::getTooltip)
  }

  @Test
  fun wrapEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(R.string.bg_tooltip_wrap_unknown, Wrap::getTooltip)
  }

  @Test
  fun sizeUnitEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_size_unit_unknown,
      SizeUnit::getTooltip,
    )
  }

  @Test
  fun originEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(R.string.bg_tooltip_origin_unknown, Origin::getTooltip)
  }

  @Test
  fun mappingEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      listOf(TilingTexture::class, StampingTexture::class),
      R.string.bg_tooltip_mapping_unknown,
    ) {
      it.getTooltip()
    }
  }

  @Test
  fun blendModeEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_blend_mode_unknown,
      BlendMode::getTooltip,
    )
  }

  @OptIn(ExperimentalInkAnimationApi::class)
  @Test
  fun animationRepeatModeTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_animation_repeat_unknown,
      AnimationRepeatMode::getTooltip,
    )
  }

  @Test
  fun selfOverlapEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_self_overlap_unknown,
      SelfOverlap::getTooltip,
    )
  }

  @Test
  fun polarTargetEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_polar_target_unknown,
      PolarTarget::getTooltip,
    )
  }

  @Test
  fun outOfRangeEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_out_of_range_unknown,
      OutOfRange::getTooltip,
    )
  }

  @Test
  fun binaryOpEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_binary_op_unknown,
      BinaryOp::getTooltip,
    )
  }

  @Test
  fun progressDomainEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_progress_domain_unknown,
      ProgressDomain::getTooltip,
    )
  }

  @Test
  fun interpolationEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_interpolation_unknown,
      Interpolation::getTooltip,
    )
  }

  @Test
  fun predefinedEasingFunctionEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_predefined_easing_unknown,
      Predefined::getTooltip,
    )
  }

  @Test
  fun stepPositionEnumsTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      R.string.bg_tooltip_step_position_unknown,
      StepPosition::getTooltip,
    )
  }

  @Test
  fun inputModelTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      listOf(R.string.bg_model_sliding_window, R.string.bg_model_passthrough),
      R.string.bg_tooltip_model_unknown,
      ::getInputModelTooltip,
    )
  }

  @Test
  fun colorFunctionTooltips_checked_areUniqueAndNonFallback() {
    assertAllTooltipsUniqueAndNonFallback(
      listOf(
        R.string.bg_target_opacity_multiplier,
        R.string.bg_replace_color,
        R.string.bg_target_chroma_multiplier,
        R.string.bg_target_hue_offset,
        R.string.bg_target_lightness_offset,
      ),
      R.string.bg_tooltip_color_func_unknown,
      ::getColorFunctionTooltip,
    )
  }
}
