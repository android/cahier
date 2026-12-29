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
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.Version
import androidx.ink.storage.decode
import com.example.cahier.R
import com.example.cahier.core.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Provides the presets and the user brushes.
 *
 * A preset is a brush that ships with the app. A user brush is a brush that the user saved; it is a
 * row of the `custom_brushes` table. A [CustomBrush] is either of the two. The stock brushes that
 * Ink provides are not included.
 *
 * This is the one place that decodes presets and user brushes, so every screen uses the same
 * [BrushFamily] objects. It always decodes on the IO dispatcher, so every member can be used on the
 * main thread.
 */
@Singleton
class BrushRegistry
@Inject
constructor(
  @param:ApplicationContext private val context: Context,
  private val customBrushDao: CustomBrushDao,
  private val textureStore: CahierTextureBitmapStore,
  @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
  /** A decoded user brush, with the database row that it was decoded from. */
  private data class DecodedUserBrush(val entity: CustomBrushEntity, val brush: CustomBrush)

  /** The decoded user brushes by ID. */
  private val decodedUserBrushes = mutableMapOf<String, DecodedUserBrush>()

  /**
   * The presets. Each ID is the English name of its preset, because notes used to refer to a brush
   * by its name. Saved notes contain these IDs, so they must not change.
   */
  private val decodedPresets: List<CustomBrush> by lazy {
    listOfNotNull(
      decodePreset("Calligraphy", R.string.calligraphy, R.raw.calligraphy, R.drawable.draw_24px),
      decodePreset("Fire", R.string.fire, R.raw.fire, R.drawable.local_fire_department_24px),
      decodePreset("Flag Banner", R.string.flag_banner, R.raw.flag_banner, R.drawable.flag_24px),
      decodePreset("Graffiti", R.string.graffiti, R.raw.graffiti, R.drawable.format_paint_24px),
      decodePreset("Groovy", R.string.groovy, R.raw.groovy, R.drawable.bubble_chart_24px),
      decodePreset(
        "Holiday Lights",
        R.string.holiday_lights,
        R.raw.holiday_lights,
        R.drawable.lightbulb_24px,
      ),
      decodePreset(
        "Jelly Wobble",
        R.string.jelly_wobble,
        R.raw.jelly_wobble,
        R.drawable.airwave_24px,
      ),
      decodePreset("Lace", R.string.lace, R.raw.lace, R.drawable.styler_24px),
      decodePreset("Music", R.string.music, R.raw.music, R.drawable.music_note_24px),
      decodePreset(
        "Pressure Wave",
        R.string.pressure_wave,
        R.raw.pressure_wave,
        R.drawable.vital_signs_24px,
      ),
      decodePreset(
        "Shading Pencil",
        R.string.shading_pencil,
        R.raw.shading_pencil,
        R.drawable.stylus_pencil_24px,
      ),
      decodePreset("Shadow", R.string.shadow, R.raw.shadow, R.drawable.blur_on_24px),
      decodePreset(
        "Twisted Yarn",
        R.string.twisted_yarn,
        R.raw.twisted_yarn,
        R.drawable.line_weight_24px,
      ),
      decodePreset("Wet Paint", R.string.wet_paint, R.raw.wet_paint, R.drawable.water_drop_24px),
    )
  }

  /**
   * Returns the brushes that ship with the app.
   *
   * The first call decodes them. They are decoded on the IO dispatcher, so this can be called on
   * the main thread.
   */
  suspend fun getPresets(): List<CustomBrush> = withContext(ioDispatcher) { decodedPresets }

  /**
   * The user brushes. Emits again when a user brush is added, changed or deleted.
   *
   * The brushes are decoded on the IO dispatcher, so this flow can be collected on the main thread.
   */
  val userBrushes: Flow<List<CustomBrush>>
    get() = customBrushDao.getAllCustomBrushes().map { decodeUserBrushes(it) }.flowOn(ioDispatcher)

  /**
   * The presets, followed by the user brushes. Emits again when a user brush is added, changed or
   * deleted.
   *
   * The brushes are decoded on the IO dispatcher, so this flow can be collected on the main thread.
   */
  val customBrushes: Flow<List<CustomBrush>>
    get() =
      customBrushDao
        .getAllCustomBrushes()
        .map { decodedPresets + decodeUserBrushes(it) }
        .flowOn(ioDispatcher)

  /**
   * Returns the user brush with this ID, or null if there is none or it cannot be decoded.
   *
   * The brush is decoded on the IO dispatcher, so this can be called on the main thread.
   */
  suspend fun getUserBrush(id: String): CustomBrush? =
    withContext(ioDispatcher) {
      customBrushDao.getCustomBrushById(id)?.let { getOrDecodeUserBrush(it) }
    }

  /** Decodes [entities], reusing the brushes whose rows have not changed since the last call. */
  @Synchronized
  private fun decodeUserBrushes(entities: List<CustomBrushEntity>): List<CustomBrush> {
    decodedUserBrushes.keys.retainAll(entities.map { it.id }.toSet())
    return entities.mapNotNull { getOrDecodeUserBrush(it) }
  }

  /** Returns the brush of [entity]. Decodes it only if the row has changed since the last time. */
  @Synchronized
  private fun getOrDecodeUserBrush(entity: CustomBrushEntity): CustomBrush? {
    val decoded = decodedUserBrushes[entity.id]
    if (decoded != null && decoded.entity == entity) return decoded.brush
    return decodeUserBrush(entity)?.also {
      decodedUserBrushes[entity.id] = DecodedUserBrush(entity, it)
    }
  }

  private fun decodePreset(
    id: String,
    @StringRes name: Int,
    @RawRes brushFamily: Int,
    @DrawableRes icon: Int,
  ): CustomBrush? {
    return try {
      val decodedBrushFamily =
        context.resources.openRawResource(brushFamily).use { decodeBrushFamily(it) }
      CustomBrush(id, context.getString(name), icon, decodedBrushFamily)
    } catch (e: Exception) {
      // Catches any exception on purpose. A preset that cannot be decoded is left out, so that it
      // cannot crash the app when the brushes are loaded.
      Log.e(TAG, "Error decoding preset $id", e)
      null
    }
  }

  private fun decodeUserBrush(entity: CustomBrushEntity): CustomBrush? {
    return try {
      val brushFamily = ByteArrayInputStream(entity.brushBytes).use { decodeBrushFamily(it) }
      CustomBrush(
        id = entity.id,
        name = entity.name,
        icon = R.drawable.edit_24px,
        brushFamily = brushFamily,
        isRemovable = true,
        lastModified = Instant.fromEpochMilliseconds(entity.lastModifiedMillis),
      )
    } catch (e: Exception) {
      // Catches any exception on purpose. User brushes are stored, so a brush that throws here
      // would crash the app every time the brushes are loaded. Such a brush is left out instead.
      Log.e(TAG, "Error decoding brush ${entity.name}", e)
      null
    }
  }

  /** Decodes a brush, and adds the textures that are stored with it to the texture store. */
  private fun decodeBrushFamily(inputStream: InputStream): BrushFamily =
    BrushFamily.decode(
      inputStream,
      maxVersion = Version.DEVELOPMENT,
      getClientTextureId = textureStore.decodeCallback,
    )

  companion object {
    private const val TAG = "BrushRegistry"
  }
}
