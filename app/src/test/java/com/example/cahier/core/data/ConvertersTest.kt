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

package com.example.cahier.core.data

import android.content.Context
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.ImmutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class ConvertersTest {

  private val textureStore =
    CahierTextureBitmapStore(ApplicationProvider.getApplicationContext<Context>())

  @Test
  fun deserializeStrokeFromString_emojiHighlighterStroke_restoresSameBrushFamily() {
    val converters = Converters(textureStore)
    val emojiHighlighter =
      StockBrushes.emojiHighlighter(
        textureStore.builtInTextureId("emoji-heart"),
        showMiniEmojiTrail = true,
      )
    val stroke = Stroke(Brush(emojiHighlighter, 10f, 1f), ImmutableStrokeInputBatch.EMPTY)

    val serialized = converters.serializeStroke(CahierStroke(stroke))
    val deserialized =
      converters.deserializeStrokeFromString(serialized, customBrushes = emptyList())

    assertThat(deserialized?.stroke?.brush?.family).isEqualTo(emojiHighlighter)
  }

  @Test
  fun serializeStroke_convertersWithoutTextureStore_throwsIllegalStateException() {
    val stroke = Stroke(Brush(StockBrushes.marker(), 10f, 1f), ImmutableStrokeInputBatch.EMPTY)

    assertThrows(IllegalStateException::class.java) {
      Converters().serializeStroke(CahierStroke(stroke))
    }
  }
}
