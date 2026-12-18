/*
 * Copyright 2025 Google LLC. All rights reserved.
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

import android.util.Log
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import androidx.room.TypeConverter
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.Json

private const val TAG = "Converters"

/**
 * Converts strokes and Room column values to and from their stored forms.
 *
 * @param textureStore The store that holds the textures of the emoji highlighters. It is required
 *   to convert strokes. Room creates this class without one, to convert column values.
 */
class Converters(private val textureStore: CahierTextureBitmapStore? = null) {

  private val json = Json { ignoreUnknownKeys = true }

  // TODO(b/594394953): Give the stock brushes IDs in BrushRegistry, as presets and user brushes
  // have, and record the ID of a stroke's stock brush in CahierStroke. This class then does not
  // compare brush content or build brushes, and does not need the texture store, and all of the
  // brushes can live together in BrushRegistry.
  private fun emojiTextureId(baseName: String): String =
    checkNotNull(textureStore) { "Converting strokes requires a texture store" }
      .builtInTextureId(baseName)

  private val stockBrushToEnumValues: Map<BrushFamily, SerializedStockBrush> by lazy {
    mapOf(
      StockBrushes.marker() to SerializedStockBrush.MarkerLatest,
      StockBrushes.pressurePen() to SerializedStockBrush.PressurePenLatest,
      StockBrushes.highlighter() to SerializedStockBrush.HighlighterLatest,
      StockBrushes.dashedLine() to SerializedStockBrush.DashedLineLatest,
      StockBrushes.emojiHighlighter(emojiTextureId("emoji-heart"), showMiniEmojiTrail = true) to
        SerializedStockBrush.EmojiHighlighterHeartLatest,
      StockBrushes.emojiHighlighter(emojiTextureId("emoji-star"), showMiniEmojiTrail = true) to
        SerializedStockBrush.EmojiHighlighterStarLatest,
      StockBrushes.emojiHighlighter(emojiTextureId("emoji-poop"), showMiniEmojiTrail = true) to
        SerializedStockBrush.EmojiHighlighterPoopLatest,
    )
  }

  private val enumToStockBrush: Map<SerializedStockBrush, BrushFamily> by lazy {
    stockBrushToEnumValues.entries.associate { (key, value) -> value to key }
  }

  private fun serializeBrush(brush: Brush, customBrushId: String?): SerializedBrush {
    return SerializedBrush(
      size = brush.size,
      color = brush.colorLong,
      epsilon = brush.epsilon,
      stockBrush = stockBrushToEnumValues[brush.family] ?: SerializedStockBrush.MarkerLatest,
      clientBrushFamilyId = customBrushId,
    )
  }

  fun serializeStroke(cahierStroke: CahierStroke): String {
    // TODO(b/562033248): Also persist `stroke.shape`.
    val stroke = cahierStroke.stroke
    val serializedBrush = serializeBrush(stroke.brush, cahierStroke.customBrushId)
    val encodedSerializedInputs =
      ByteArrayOutputStream().use { outputStream ->
        stroke.inputs.encode(outputStream)
        outputStream.toByteArray()
      }

    val serializedStroke =
      SerializedStroke(inputs = encodedSerializedInputs, brush = serializedBrush)
    return json.encodeToString(serializedStroke)
  }

  private fun deserializeStroke(
    serializedStroke: SerializedStroke,
    customBrushes: List<CustomBrush>,
  ): CahierStroke? {
    val inputs =
      ByteArrayInputStream(serializedStroke.inputs).use { inputStream ->
        StrokeInputBatch.decode(inputStream)
      }
    val brush = deserializeBrush(serializedStroke.brush, customBrushes)
    return CahierStroke(
      Stroke(brush = brush, inputs = inputs),
      customBrushId = serializedStroke.brush.clientBrushFamilyId,
    )
  }

  private fun deserializeBrush(
    serializedBrush: SerializedBrush,
    customBrushes: List<CustomBrush>,
  ): Brush {
    val stockBrushFamily = enumToStockBrush[serializedBrush.stockBrush]
    val customBrush = customBrushes.find { it.id == serializedBrush.clientBrushFamilyId }

    val brushFamily = customBrush?.brushFamily ?: stockBrushFamily ?: StockBrushes.marker()

    return Brush.createWithColorLong(
      family = brushFamily,
      colorLong = serializedBrush.color,
      size = serializedBrush.size,
      epsilon = serializedBrush.epsilon,
    )
  }

  fun deserializeStrokeFromString(data: String, customBrushes: List<CustomBrush>): CahierStroke? {
    val serializedStroke = json.decodeFromString<SerializedStroke>(data)
    return deserializeStroke(serializedStroke, customBrushes)
  }

  @TypeConverter
  fun fromStringList(list: List<String>?): String? {
    return list?.let { json.encodeToString(it) }
  }

  @TypeConverter
  fun toStringList(jsonString: String?): List<String>? {
    if (jsonString == null) {
      return emptyList()
    }
    return try {
      json.decodeFromString<List<String>>(jsonString)
    } catch (e: Exception) {
      Log.e(TAG, "Error decoding string list from JSON: $jsonString", e)
      emptyList()
    }
  }
}
