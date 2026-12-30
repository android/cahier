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

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_7_8: Migration =
  object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL("UPDATE notes SET type = 'Drawing' WHERE type = 'DRAWING'")
    }
  }

val MIGRATION_8_9: Migration =
  object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        "CREATE TABLE IF NOT EXISTS `custom_brushes` (`name` TEXT NOT NULL, `brushBytes` BLOB NOT NULL, PRIMARY KEY(`name`))"
      )
    }
  }

/**
 * The names that notes used up to version 9 to refer to the brushes that ship with the app.
 *
 * This is a record of the names in use at version 9. Do not update it when a brush is renamed.
 */
private val VERSION_9_PRESET_BRUSH_NAMES =
  listOf(
    "Calligraphy",
    "Flag Banner",
    "Graffiti",
    "Groovy",
    "Holiday Lights",
    "Jelly Wobble",
    "Lace",
    "Music",
    "Pressure Wave",
    "Shading Pencil",
    "Shadow",
    "Twisted Yarn",
    "Wet Paint",
  )

/**
 * Gives each saved brush an ID that does not change when the brush is renamed.
 *
 * Up to version 9, a brush was identified by its name, and notes store that name. Each brush keeps
 * that name as its ID, so notes keep referring to the same brush and do not need to change.
 *
 * The one exception is a saved brush with the name of a brush that ships with the app. Notes that
 * use that name get the brush that ships with the app, so the saved brush gets a new ID.
 */
val MIGRATION_9_10: Migration =
  object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        "CREATE TABLE `custom_brushes_new` (`name` TEXT NOT NULL, `brushBytes` BLOB NOT NULL, `id` TEXT NOT NULL, `last_modified` INTEGER NOT NULL, PRIMARY KEY(`id`))"
      )
      val presetNamePlaceholders = VERSION_9_PRESET_BRUSH_NAMES.joinToString { "?" }
      val bindArgs: List<Any> = VERSION_9_PRESET_BRUSH_NAMES + System.currentTimeMillis()
      db.execSQL(
        """
        INSERT INTO `custom_brushes_new` (`id`, `name`, `brushBytes`, `last_modified`)
        SELECT
          CASE
            WHEN `name` IN ($presetNamePlaceholders) THEN lower(hex(randomblob(16)))
            ELSE `name`
          END,
          `name`,
          `brushBytes`,
          ?
        FROM `custom_brushes`
        """
          .trimIndent(),
        bindArgs.toTypedArray(),
      )
      db.execSQL("DROP TABLE `custom_brushes`")
      db.execSQL("ALTER TABLE `custom_brushes_new` RENAME TO `custom_brushes`")
    }
  }

/** The ID of the row of `custom_brushes` that held the brush in the Brush Graph editor. */
private const val VERSION_10_EDITOR_BRUSH_ID = "__autosave__"

/**
 * Moves the brush that is open in the Brush Graph editor into its own table, `draft_brushes`.
 *
 * Up to version 10, that brush was a row of `custom_brushes` with a reserved ID, and every query
 * for the user brushes had to leave that row out.
 */
val MIGRATION_10_11: Migration =
  object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        "CREATE TABLE IF NOT EXISTS `draft_brushes` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `brush_bytes` BLOB NOT NULL, `position` INTEGER NOT NULL, `last_selected` INTEGER NOT NULL, PRIMARY KEY(`id`))"
      )
      // The draft gets a new ID and no name, like a brush that the user has not saved yet.
      db.execSQL(
        """
        INSERT INTO `draft_brushes` (`id`, `name`, `brush_bytes`, `position`, `last_selected`)
        SELECT lower(hex(randomblob(16))), '', `brushBytes`, 0, `last_modified`
        FROM `custom_brushes`
        WHERE `id` = ?
        """
          .trimIndent(),
        arrayOf<Any>(VERSION_10_EDITOR_BRUSH_ID),
      )
      db.execSQL(
        "DELETE FROM `custom_brushes` WHERE `id` = ?",
        arrayOf<Any>(VERSION_10_EDITOR_BRUSH_ID),
      )
    }
  }
