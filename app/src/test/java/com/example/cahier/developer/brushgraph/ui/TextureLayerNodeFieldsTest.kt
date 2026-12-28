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

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.ink.brush.BrushPaint.AnimationRepeatMode
import androidx.ink.brush.BrushPaint.StampingTexture
import androidx.ink.brush.BrushPaint.TextureLayer
import androidx.ink.brush.BrushPaint.TilingTexture
import androidx.ink.brush.ExperimentalInkAnimationApi
import androidx.ink.brush.Version
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import com.example.cahier.core.data.CahierTextureBitmapStore
import com.example.cahier.core.ui.LocalTextureStore
import com.example.cahier.developer.brushgraph.ui.fields.StampingAnimation
import com.example.cahier.developer.brushgraph.ui.fields.TextureLayerNodeFields
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalInkAnimationApi::class)
@RunWith(RobolectricTestRunner::class)
class TextureLayerNodeFieldsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun setUpFields(
    initialLayer: TextureLayer,
    targetVersion: Version = Version.DEVELOPMENT,
  ): () -> TextureLayer {
    val context = RuntimeEnvironment.getApplication()
    val textureStore = CahierTextureBitmapStore(context)
    val renderer = CanvasStrokeRenderer.create(textureStore)
    var currentLayer by mutableStateOf(initialLayer)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalTextureStore provides textureStore) {
        MaterialTheme {
          TextureLayerNodeFields(
            layer = currentLayer,
            allTextureIds = textureStore.getAllIds(),
            onLoadTexture = {},
            onCopyTextureAs = { _, _ -> },
            onUpdate = { currentLayer = it.layer },
            strokeRenderer = renderer,
            modifier = Modifier.verticalScroll(rememberScrollState()),
            targetVersion = targetVersion,
          )
        }
      }
    }
    return { currentLayer }
  }

  /**
   * A multi-frame layer that does not auto-animate (zero duration), so the atlas preview's clock
   * stays paused and the Compose test clock can keep auto-advancing.
   */
  private fun staticMultiFrameLayer(
    frames: Int = 4,
    rows: Int = 2,
    columns: Int = 2,
    repeatMode: AnimationRepeatMode = AnimationRepeatMode.RESTART,
  ) =
    StampingTexture(
      clientTextureId = "fire",
      animationFrames = frames,
      animationRows = rows,
      animationColumns = columns,
      animationDurationMillis = 0L,
      animationRepeatMode = repeatMode,
    )

  /** Clicks [contentDescription] and steps the paused Compose clock by one frame. */
  private fun clickAndAdvanceFrame(contentDescription: String) {
    composeTestRule.onNodeWithContentDescription(contentDescription).performClick()
    composeTestRule.mainClock.advanceTimeByFrame()
  }

  @Test
  fun tilingTexture_showsTilingOnlySections() {
    setUpFields(TilingTexture(clientTextureId = "emoji-star", sizeX = 20f, sizeY = 20f))

    composeTestRule.onNodeWithText("Size X").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Positioning").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Wrapping").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Blending").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun stampingTexture_hidesTilingOnlySections() {
    setUpFields(StampingTexture(clientTextureId = "emoji-star"))

    composeTestRule.onNodeWithText("Size X").assertDoesNotExist()
    composeTestRule.onNodeWithText("Positioning").assertDoesNotExist()
    composeTestRule.onNodeWithText("Wrapping").assertDoesNotExist()
    composeTestRule.onNodeWithText("Blending").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun tilingTexture_hidesAnimationSection() {
    setUpFields(TilingTexture(clientTextureId = "fire", sizeX = 20f, sizeY = 20f))

    composeTestRule.onNodeWithText("Animation").assertDoesNotExist()
  }

  @Test
  fun stampingTexture_singleFrame_showsAnimationSectionWithDisabledControls() {
    setUpFields(StampingTexture(clientTextureId = "fire"))

    composeTestRule.onNodeWithText("Animation").performScrollTo().assertIsDisplayed()
    composeTestRule
      .onNodeWithTag(StampingAnimation.ATLAS_PREVIEW_TAG)
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("Animation Rows").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Animation Columns").performScrollTo().assertIsDisplayed()
    composeTestRule
      .onNodeWithContentDescription("Increase Animation Frames")
      .performScrollTo()
      .assertIsNotEnabled()
    composeTestRule
      .onNodeWithContentDescription("Increase Animation Speed")
      .performScrollTo()
      .assertIsNotEnabled()
    composeTestRule.onNodeWithText("Repeat Mode").performScrollTo().assertIsNotEnabled()
  }

  @Test
  fun stampingAnimationControls_increaseRowsAndColumns_growsGridWithoutChangingFrames() {
    val currentLayer = setUpFields(StampingTexture(clientTextureId = "fire"))

    composeTestRule
      .onNodeWithContentDescription("Increase Animation Rows")
      .performScrollTo()
      .performClick()
    composeTestRule
      .onNodeWithContentDescription("Increase Animation Columns")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()

    val stamping = currentLayer() as StampingTexture
    assertThat(stamping.animationRows).isEqualTo(2)
    assertThat(stamping.animationColumns).isEqualTo(2)
    assertThat(stamping.animationFrames).isEqualTo(1)
    assertThat(stamping.clientTextureId).isEqualTo("fire")
  }

  @Test
  fun stampingAnimationControls_increaseFramesFromOne_seedsDefaultDuration() {
    // A single-row grid, so the frame limit has to come from rows * columns, not rows alone.
    val currentLayer =
      setUpFields(
        StampingTexture(clientTextureId = "fire", animationRows = 1, animationColumns = 2)
      )
    composeTestRule.onNodeWithContentDescription("Increase Animation Frames").performScrollTo()
    // The atlas preview animates once there are multiple frames, so step the clock manually.
    composeTestRule.mainClock.autoAdvance = false

    clickAndAdvanceFrame("Increase Animation Frames")

    val stamping = currentLayer() as StampingTexture
    assertThat(stamping.animationFrames).isEqualTo(2)
    assertThat(stamping.animationDurationMillis).isEqualTo(1000L)
  }

  @Test
  fun stampingAnimationControls_decreaseRowsBelowFrameCount_clampsFrames() {
    val currentLayer = setUpFields(staticMultiFrameLayer(frames = 4, rows = 2, columns = 2))

    composeTestRule
      .onNodeWithContentDescription("Decrease Animation Rows")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()

    val stamping = currentLayer() as StampingTexture
    assertThat(stamping.animationRows).isEqualTo(1)
    assertThat(stamping.animationColumns).isEqualTo(2)
    assertThat(stamping.animationFrames).isEqualTo(2)
  }

  @Test
  fun stampingAnimationControls_decreaseColumnsBelowFrameCount_clampsFrames() {
    val currentLayer = setUpFields(staticMultiFrameLayer(frames = 4, rows = 2, columns = 2))

    composeTestRule
      .onNodeWithContentDescription("Decrease Animation Columns")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()

    val stamping = currentLayer() as StampingTexture
    assertThat(stamping.animationRows).isEqualTo(2)
    assertThat(stamping.animationColumns).isEqualTo(1)
    assertThat(stamping.animationFrames).isEqualTo(2)
  }

  @Test
  fun stampingAnimationControls_increaseSpeedTwiceFromZero_accumulatesSteps() {
    val currentLayer = setUpFields(staticMultiFrameLayer(frames = 4))
    composeTestRule.onNodeWithContentDescription("Increase Animation Speed").performScrollTo()
    // A non-zero speed starts the atlas preview animation, so step the clock manually.
    composeTestRule.mainClock.autoAdvance = false

    clickAndAdvanceFrame("Increase Animation Speed")
    clickAndAdvanceFrame("Increase Animation Speed")

    // Two 0.1 fps steps from 0 fps: 4 frames at 0.2 fps take 20 seconds.
    assertThat((currentLayer() as StampingTexture).animationDurationMillis).isEqualTo(20_000L)
  }

  @Test
  fun stampingAnimationControls_speedExceedingInkDurationLimit_keepsLayerAndDisplayedSpeed() {
    // An imported layer with more frames than the editor allows: at 0.1 fps its 4096 frames would
    // take 40,960,000ms, over Ink's 2^24ms limit, so Ink rejects the change.
    val importedLayer = staticMultiFrameLayer(frames = 4096, rows = 64, columns = 64)
    val currentLayer = setUpFields(importedLayer)

    composeTestRule
      .onNodeWithContentDescription("Increase Animation Speed")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()

    assertThat(currentLayer()).isEqualTo(importedLayer)
    composeTestRule.onNodeWithText("0 fps").assertExists()
  }

  @Test
  fun repeatModeDropdown_reverseAboveTargetVersion_isDisabled() {
    setUpFields(staticMultiFrameLayer(), targetVersion = Version.V0)

    composeTestRule.onNodeWithText("Repeat Mode").performScrollTo().performClick()

    composeTestRule.onNodeWithText("reverse (requires Development)").assertIsNotEnabled()
  }

  @Test
  fun repeatModeDropdown_restartLayer_showsRestart() {
    setUpFields(staticMultiFrameLayer(repeatMode = AnimationRepeatMode.RESTART))

    composeTestRule.onNodeWithText("restart").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun repeatModeDropdown_selectReverse_updatesRepeatMode() {
    val currentLayer = setUpFields(staticMultiFrameLayer())

    composeTestRule.onNodeWithText("Repeat Mode").performScrollTo().performClick()
    composeTestRule.onNodeWithText("reverse").performClick()
    composeTestRule.waitForIdle()

    assertThat((currentLayer() as StampingTexture).animationRepeatMode)
      .isEqualTo(AnimationRepeatMode.REVERSE)
  }

  @Test
  fun calculateFps_restartMode_returnsFramesPerSecond() {
    // Fire brush: 120 frames over 2000ms.
    assertThat(StampingAnimation.calculateFps(120, 2000L, AnimationRepeatMode.RESTART))
      .isWithin(0.001f)
      .of(60f)
  }

  @Test
  fun calculateFps_reverseMode_countsFramesInBothDirections() {
    // 4 frames bounce through 2 * (4 - 1) = 6 steps per loop: 0, 1, 2, 3, 2, 1.
    assertThat(StampingAnimation.calculateFps(4, 1000L, AnimationRepeatMode.REVERSE))
      .isWithin(0.001f)
      .of(6f)
  }

  @Test
  fun calculateFps_singleFrameOrNonPositiveDuration_returnsZero() {
    assertThat(StampingAnimation.calculateFps(1, 1000L, AnimationRepeatMode.RESTART)).isEqualTo(0f)
    assertThat(StampingAnimation.calculateFps(4, 0L, AnimationRepeatMode.RESTART)).isEqualTo(0f)
  }

  @Test
  fun calculateDurationMillis_restartMode_returnsLoopDuration() {
    assertThat(StampingAnimation.calculateDurationMillis(120, 60f, AnimationRepeatMode.RESTART))
      .isEqualTo(2000L)
  }

  @Test
  fun calculateDurationMillis_reverseMode_returnsLoopDuration() {
    assertThat(StampingAnimation.calculateDurationMillis(4, 6f, AnimationRepeatMode.REVERSE))
      .isEqualTo(1000L)
  }

  @Test
  fun calculateDurationMillis_switchingRepeatMode_preservesFps() {
    assertThat(StampingAnimation.calculateDurationMillis(4, 10f, AnimationRepeatMode.RESTART))
      .isEqualTo(400L)
    assertThat(StampingAnimation.calculateDurationMillis(4, 10f, AnimationRepeatMode.REVERSE))
      .isEqualTo(600L)
  }

  @Test
  fun calculateDurationMillis_singleFrame_returnsDefaultDuration() {
    assertThat(StampingAnimation.calculateDurationMillis(1, 10f, AnimationRepeatMode.RESTART))
      .isEqualTo(1000L)
  }

  @Test
  fun calculateDurationMillis_nonPositiveOrNanFps_returnsZero() {
    assertThat(StampingAnimation.calculateDurationMillis(4, 0f, AnimationRepeatMode.RESTART))
      .isEqualTo(0L)
    assertThat(StampingAnimation.calculateDurationMillis(4, -1f, AnimationRepeatMode.RESTART))
      .isEqualTo(0L)
    assertThat(StampingAnimation.calculateDurationMillis(4, Float.NaN, AnimationRepeatMode.RESTART))
      .isEqualTo(0L)
  }

  @Test
  fun calculateDurationMillis_slowestSpeedAtLargestGrid_isWithinInkLimit() {
    val maxFrames = StampingAnimation.MAX_GRID_SIZE * StampingAnimation.MAX_GRID_SIZE

    val duration =
      StampingAnimation.calculateDurationMillis(
        maxFrames,
        StampingAnimation.FPS_STEP,
        AnimationRepeatMode.REVERSE,
      )

    assertThat(duration).isAtMost(1L shl 24)
  }

  @Test
  fun snapFps_roundsToNearestStep() {
    assertThat(StampingAnimation.snapFps(0.26f)).isWithin(0.0001f).of(0.3f)
    assertThat(StampingAnimation.snapFps(12.34f)).isWithin(0.0001f).of(12.3f)
  }

  @Test
  fun snapFps_belowHalfStep_snapsToStopped() {
    assertThat(StampingAnimation.snapFps(0.04f)).isEqualTo(0f)
  }

  @Test
  fun snapFps_outOfRangeOrNan_clampsToEditorRange() {
    assertThat(StampingAnimation.snapFps(-1f)).isEqualTo(0f)
    assertThat(StampingAnimation.snapFps(1000f)).isEqualTo(StampingAnimation.MAX_FPS)
    assertThat(StampingAnimation.snapFps(Float.NaN)).isEqualTo(0f)
  }

  @Test
  fun calculateActiveFrame_restartMode_advancesAndWraps() {
    val restart = AnimationRepeatMode.RESTART

    assertThat(StampingAnimation.calculateActiveFrame(0L, 4, 400L, restart)).isEqualTo(0)
    assertThat(StampingAnimation.calculateActiveFrame(100L, 4, 400L, restart)).isEqualTo(1)
    assertThat(StampingAnimation.calculateActiveFrame(399L, 4, 400L, restart)).isEqualTo(3)
    assertThat(StampingAnimation.calculateActiveFrame(400L, 4, 400L, restart)).isEqualTo(0)
  }

  @Test
  fun calculateActiveFrame_reverseMode_bouncesBetweenFirstAndLastFrames() {
    val reverse = AnimationRepeatMode.REVERSE

    assertThat(
        (0L..600L step 100L).map { StampingAnimation.calculateActiveFrame(it, 4, 600L, reverse) }
      )
      .containsExactly(0, 1, 2, 3, 2, 1, 0)
      .inOrder()
  }

  @Test
  fun calculateActiveFrame_reverseModeTwoFrames_alternates() {
    val reverse = AnimationRepeatMode.REVERSE

    assertThat(
        (0L..200L step 100L).map { StampingAnimation.calculateActiveFrame(it, 2, 200L, reverse) }
      )
      .containsExactly(0, 1, 0)
      .inOrder()
  }

  @Test
  fun calculateActiveFrame_reverseMode_switchesFramesMidwayBetweenSteps() {
    val reverse = AnimationRepeatMode.REVERSE

    // Like Ink's shader, each frame is centered on its step: with 2 frames over 200ms the switch
    // to frame 1 happens at 50ms, and with 4 frames the return to frame 0 starts at 550ms of 600.
    assertThat(StampingAnimation.calculateActiveFrame(40L, 2, 200L, reverse)).isEqualTo(0)
    assertThat(StampingAnimation.calculateActiveFrame(60L, 2, 200L, reverse)).isEqualTo(1)
    assertThat(StampingAnimation.calculateActiveFrame(570L, 4, 600L, reverse)).isEqualTo(0)
  }

  @Test
  fun calculateActiveFrame_negativeClock_wrapsIntoLoop() {
    assertThat(StampingAnimation.calculateActiveFrame(-100L, 4, 400L, AnimationRepeatMode.RESTART))
      .isEqualTo(3)
  }

  @Test
  fun calculateActiveFrame_singleFrameOrNonPositiveDuration_returnsZero() {
    assertThat(StampingAnimation.calculateActiveFrame(250L, 1, 400L, AnimationRepeatMode.RESTART))
      .isEqualTo(0)
    assertThat(StampingAnimation.calculateActiveFrame(250L, 4, 0L, AnimationRepeatMode.RESTART))
      .isEqualTo(0)
  }
}
