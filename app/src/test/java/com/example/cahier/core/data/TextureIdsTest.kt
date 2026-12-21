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

import android.graphics.Bitmap
import android.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class TextureIdsTest {

  private fun solidBitmap(width: Int, height: Int, color: Int): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

  @Test
  fun contentHash_returns16LowercaseHexDigits() {
    val hash = TextureIds.contentHash(solidBitmap(2, 2, Color.RED))

    assertThat(hash).matches("[0-9a-f]{16}")
  }

  @Test
  fun contentHash_identicalPixels_returnsSameHash() {
    assertThat(TextureIds.contentHash(solidBitmap(2, 2, Color.RED)))
      .isEqualTo(TextureIds.contentHash(solidBitmap(2, 2, Color.RED)))
  }

  @Test
  fun contentHash_differentPixels_returnsDifferentHash() {
    assertThat(TextureIds.contentHash(solidBitmap(2, 2, Color.BLUE)))
      .isNotEqualTo(TextureIds.contentHash(solidBitmap(2, 2, Color.RED)))
  }

  @Test
  fun contentHash_differentDimensions_returnsDifferentHash() {
    assertThat(TextureIds.contentHash(solidBitmap(4, 1, Color.RED)))
      .isNotEqualTo(TextureIds.contentHash(solidBitmap(2, 2, Color.RED)))
  }

  @Test
  fun contentHash_nonArgb8888Bitmap_hashesAsArgb8888() {
    val rgb565Bitmap =
      Bitmap.createBitmap(2, 2, Bitmap.Config.RGB_565).apply { eraseColor(Color.RED) }

    assertThat(TextureIds.contentHash(rgb565Bitmap))
      .isEqualTo(TextureIds.contentHash(solidBitmap(2, 2, Color.RED)))
  }

  @Test
  fun contentHash_bitmapsLargerThanOneReadDifferInLastRow_returnsDifferentHash() {
    // 300 x 300 pixels is more than the hash reads from a bitmap at a time.
    val bitmap = solidBitmap(300, 300, Color.RED)
    val bitmapWithOtherLastPixel =
      solidBitmap(300, 300, Color.RED).apply { setPixel(299, 299, Color.BLUE) }

    assertThat(TextureIds.contentHash(bitmapWithOtherLastPixel))
      .isNotEqualTo(TextureIds.contentHash(bitmap))
  }

  @Test
  fun nameFromUserInput_nameWithSurroundingWhitespace_returnsTrimmedName() {
    assertThat(TextureIds.nameFromUserInput(" my pencil ")).isEqualTo("my pencil")
  }

  @Test
  fun nameFromUserInput_blankName_returnsNull() {
    assertThat(TextureIds.nameFromUserInput("  ")).isNull()
  }

  @Test
  fun nameFromUserInput_nameWithReservedMarker_returnsNull() {
    assertThat(TextureIds.nameFromUserInput("pencil__CAHIER_TUID__0123456789abcdef")).isNull()
  }

  @Test
  fun withHash_appendsMarkerAndHash() {
    val bitmap = solidBitmap(2, 2, Color.GREEN)

    val hashedId = TextureIds.withHash("pencil", bitmap)

    assertThat(hashedId).isEqualTo("pencil__CAHIER_TUID__${TextureIds.contentHash(bitmap)}")
  }

  @Test
  fun withHash_isIdempotent() {
    val bitmap = solidBitmap(2, 2, Color.GREEN)
    val hashedId = TextureIds.withHash("pencil", bitmap)

    assertThat(TextureIds.withHash(hashedId, bitmap)).isEqualTo(hashedId)
  }

  @Test
  fun withHash_keepsClientTextureIdUnchanged() {
    val bitmap = solidBitmap(2, 2, Color.GREEN)
    val hash = TextureIds.contentHash(bitmap)

    assertThat(TextureIds.withHash("pencil_0123456789abcdef", bitmap))
      .isEqualTo("pencil_0123456789abcdef__CAHIER_TUID__$hash")
    assertThat(TextureIds.withHash("ink://ink/texture:pencil", bitmap))
      .isEqualTo("ink://ink/texture:pencil__CAHIER_TUID__$hash")
  }

  @Test
  fun withoutHash_stripsMarkedSuffix() {
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__0123456789abcdef")).isEqualTo("pencil")
    assertThat(TextureIds.withoutHash("my_texture_name__CAHIER_TUID__fedcba9876543210"))
      .isEqualTo("my_texture_name")
  }

  @Test
  fun withoutHash_nameWithLineBreak_stripsMarkedSuffix() {
    assertThat(TextureIds.withoutHash("my\npencil__CAHIER_TUID__0123456789abcdef"))
      .isEqualTo("my\npencil")
  }

  @Test
  fun withoutHash_leavesUnmarkedOrMalformedSuffixesUnchanged() {
    assertThat(TextureIds.withoutHash("pencil")).isEqualTo("pencil")
    assertThat(TextureIds.withoutHash("wood_deadbeefdeadbeef")).isEqualTo("wood_deadbeefdeadbeef")
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__0123456789ABCDEF"))
      .isEqualTo("pencil__CAHIER_TUID__0123456789ABCDEF")
    assertThat(TextureIds.withoutHash("pencil__CAHIER_TUID__short"))
      .isEqualTo("pencil__CAHIER_TUID__short")
  }

  @Test
  fun withName_idWithHash_returnsIdWithNewNameAndSameHash() {
    assertThat(TextureIds.withName("pencil__CAHIER_TUID__085f5d1ec8042e62", "my-pencil"))
      .isEqualTo("my-pencil__CAHIER_TUID__085f5d1ec8042e62")
  }

  @Test
  fun withName_idWithoutHash_returnsNull() {
    assertThat(TextureIds.withName("pencil", "my-pencil")).isNull()
  }

  @Test
  fun isNameInUse_textureWithThatName_returnsTrue() {
    val pencil = "pencil__CAHIER_TUID__085f5d1ec8042e62"

    assertThat(TextureIds.isNameInUse("pencil", setOf(pencil))).isTrue()
  }

  @Test
  fun isNameInUse_onlyTexturesWithOtherNames_returnsFalse() {
    val pencil = "pencil__CAHIER_TUID__085f5d1ec8042e62"

    assertThat(TextureIds.isNameInUse("pen", setOf(pencil))).isFalse()
  }

  @Test
  fun displayName_uniqueName_returnsNameWithoutHash() {
    val pencil = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val heart = "emoji-heart__CAHIER_TUID__1111222233334444"

    assertThat(TextureIds.displayName(pencil, setOf(pencil, heart))).isEqualTo("pencil")
  }

  @Test
  fun displayName_nameSharedWithAnotherTexture_appendsShortHash() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val pencilB = "pencil__CAHIER_TUID__e4b43f426c4bce06"

    assertThat(TextureIds.displayName(pencilA, setOf(pencilA, pencilB))).isEqualTo("pencil (085f)")
  }

  @Test
  fun displayName_idWithoutHash_returnsIdUnchanged() {
    val pencilA = "pencil__CAHIER_TUID__085f5d1ec8042e62"
    val pencilB = "pencil__CAHIER_TUID__e4b43f426c4bce06"

    assertThat(TextureIds.displayName("wood_deadbeefdeadbeef", setOf(pencilA, pencilB)))
      .isEqualTo("wood_deadbeefdeadbeef")
  }
}
