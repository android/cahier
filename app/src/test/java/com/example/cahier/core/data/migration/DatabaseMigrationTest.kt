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

package com.example.cahier.core.data.migration

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cahier.core.data.MIGRATION_10_11
import com.example.cahier.core.data.MIGRATION_9_10
import com.example.cahier.core.data.NoteDatabase
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val TEST_DATABASE = "migration-test"

@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {
  @get:Rule
  val helper =
    MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), NoteDatabase::class.java)

  @Test
  fun migrate9To10_savedBrush_keepsItsNameAsIdAndKeepsItsData() {
    helper.createDatabase(TEST_DATABASE, 9).use { db ->
      db.insertVersion9Brush(name = "My Brush", brushBytes = byteArrayOf(1, 2, 3))
    }

    val db = migrateToVersion10()

    val brush = readBrushes(db).single()
    assertThat(brush.id).isEqualTo("My Brush")
    assertThat(brush.name).isEqualTo("My Brush")
    assertThat(brush.brushBytes).isEqualTo(byteArrayOf(1, 2, 3))
    assertThat(brush.lastModifiedMillis).isGreaterThan(0L)
  }

  @Test
  fun migrate9To10_savedBrushesNamedLikePresets_getNewIdsAndKeepTheirNames() {
    helper.createDatabase(TEST_DATABASE, 9).use { db ->
      db.insertVersion9Brush(name = "Lace", brushBytes = byteArrayOf(1))
      db.insertVersion9Brush(name = "Music", brushBytes = byteArrayOf(2))
    }

    val db = migrateToVersion10()

    val (lace, music) = readBrushes(db)
    assertThat(lace.name).isEqualTo("Lace")
    assertThat(music.name).isEqualTo("Music")
    assertThat(lace.id).isNotEqualTo("Lace")
    assertThat(music.id).isNotEqualTo("Music")
    assertThat(lace.id).isNotEqualTo(music.id)
    assertThat(lace.id).isNotEmpty()
  }

  @Test
  fun migrate9To10_noteBrushReferences_areKeptAndMatchTheBrushId() {
    val strokesData = """["{\"brush\":{\"clientBrushFamilyId\":\"My Brush\"}}"]"""
    helper.createDatabase(TEST_DATABASE, 9).use { db ->
      db.insertVersion9Brush(name = "My Brush", brushBytes = byteArrayOf(1))
      db.execSQL(
        "INSERT INTO notes (id, title, type, strokes_data, client_brush_family_id) " +
          "VALUES (1, '', 'Drawing', ?, 'My Brush')",
        arrayOf<Any>(strokesData),
      )
    }

    val db = migrateToVersion10()

    db.query("SELECT strokes_data, client_brush_family_id FROM notes WHERE id = 1").use { cursor ->
      assertThat(cursor.moveToFirst()).isTrue()
      assertThat(cursor.getString(0)).isEqualTo(strokesData)
      assertThat(cursor.getString(1)).isEqualTo(readBrushes(db).single().id)
    }
  }

  @Test
  fun migrate10To11_movesEditorBrushToDraftsAndKeepsSavedBrushes() {
    helper.createDatabase(TEST_DATABASE, 10).use { db ->
      db.insertVersion10Brush(
        id = "__autosave__",
        brushBytes = byteArrayOf(1, 2, 3),
        lastModifiedMillis = 1234L,
      )
      db.insertVersion10Brush(id = "saved-id", brushBytes = byteArrayOf(1))
    }

    val db = migrateToVersion11()

    val savedBrush = readBrushes(db).single()
    assertThat(savedBrush.id).isEqualTo("saved-id")
    assertThat(savedBrush.brushBytes).isEqualTo(byteArrayOf(1))
    db.query("SELECT id, name, brush_bytes, position, last_selected FROM draft_brushes").use {
      cursor ->
      assertThat(cursor.count).isEqualTo(1)
      assertThat(cursor.moveToFirst()).isTrue()
      assertThat(cursor.getString(0)).isNotEqualTo("__autosave__")
      assertThat(cursor.getString(0)).isNotEmpty()
      assertThat(cursor.getString(1)).isEmpty()
      assertThat(cursor.getBlob(2)).isEqualTo(byteArrayOf(1, 2, 3))
      assertThat(cursor.getInt(3)).isEqualTo(0)
      assertThat(cursor.getLong(4)).isEqualTo(1234L)
    }
  }

  /** Runs the migration and checks the result against the exported schema of version 10. */
  private fun migrateToVersion10(): SupportSQLiteDatabase =
    helper.runMigrationsAndValidate(TEST_DATABASE, 10, validateDroppedTables = true, MIGRATION_9_10)

  /** Runs the migration and checks the result against the exported schema of version 11. */
  private fun migrateToVersion11(): SupportSQLiteDatabase =
    helper.runMigrationsAndValidate(
      TEST_DATABASE,
      11,
      validateDroppedTables = true,
      MIGRATION_10_11,
    )

  private fun SupportSQLiteDatabase.insertVersion9Brush(name: String, brushBytes: ByteArray) {
    val values = ContentValues()
    values.put("name", name)
    values.put("brushBytes", brushBytes)
    insert("custom_brushes", SQLiteDatabase.CONFLICT_ABORT, values)
  }

  private fun SupportSQLiteDatabase.insertVersion10Brush(
    id: String,
    brushBytes: ByteArray,
    lastModifiedMillis: Long = 0L,
  ) {
    val values = ContentValues()
    values.put("id", id)
    values.put("name", "Name")
    values.put("brushBytes", brushBytes)
    values.put("last_modified", lastModifiedMillis)
    insert("custom_brushes", SQLiteDatabase.CONFLICT_ABORT, values)
  }

  private class BrushRow(
    val id: String,
    val name: String,
    val brushBytes: ByteArray,
    val lastModifiedMillis: Long,
  )

  /** Returns the saved brushes, ordered by name. */
  private fun readBrushes(db: SupportSQLiteDatabase): List<BrushRow> =
    db.query("SELECT id, name, brushBytes, last_modified FROM custom_brushes ORDER BY name").use {
      cursor ->
      buildList {
        while (cursor.moveToNext()) {
          add(
            BrushRow(
              id = cursor.getString(0),
              name = cursor.getString(1),
              brushBytes = cursor.getBlob(2),
              lastModifiedMillis = cursor.getLong(3),
            )
          )
        }
      }
    }
}
