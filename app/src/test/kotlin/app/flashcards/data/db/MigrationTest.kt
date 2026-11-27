package app.flashcards.data.db

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.flashcards.domain.model.Direction
import app.flashcards.domain.srs.FsrsState
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/**
 * Builds a database exactly as an older version left it (from the committed schema JSON), then
 * opens it with today's Room: Room runs the migrations and refuses to open if the result
 * doesn't match the current schema.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
  @get:Rule val tmp = TemporaryFolder()

  private fun createAt(version: Int, file: File, seed: SQLiteDatabase.() -> Unit) {
    val schema = JSONObject(File("schemas/${FlashDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
      val entities = schema.getJSONArray("entities")
      for (i in 0 until entities.length()) {
        val e = entities.getJSONObject(i)
        val table = e.getString("tableName")
        db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
        val indices = e.optJSONArray("indices") ?: continue
        for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
      }
      val setup = schema.getJSONArray("setupQueries")
      for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
      db.seed()
      db.version = version
    }
  }

  @Test
  fun v1To2KeepsEverythingAndGivesEachCardAReverseSchedule() {
    val file = tmp.newFile("flash.db").also { it.delete() }
    createAt(1, file) {
      execSQL("INSERT INTO decks (id, name, frontLang, backLang, createdAt) VALUES (1, 'Deutsch ⇄ English', 'de', 'en', 1000)")
      execSQL(
        "INSERT INTO cards (id, deckId, front, back, notes, pronunciation, details, detailsOrigin, imageKind, imageRef, " +
          "fsrsState, step, stability, difficulty, due, lastReview, createdAt, updatedAt) VALUES " +
          "(7, 1, 'der Apfel', 'apple', '', '', '', 'None', NULL, NULL, 'Review', NULL, 12.5, 4.0, 90000, 5000, 2000, 2000)"
      )
      execSQL(
        "INSERT INTO reviews (cardId, deckId, grade, phaseBefore, reviewedAt, durationMillis, ahead) VALUES (7, 1, 'Know', 'New', 5000, 8000, 0)"
      )
    }

    val room =
      Room.databaseBuilder(ApplicationProvider.getApplicationContext(), FlashDatabase::class.java, file.path)
        .addMigrations(*Migrations.ALL)
        .allowMainThreadQueries()
        .build()
    try {
      runBlocking {
        assertFalse(room.decks().get(1)!!.studyReverse)
        val card = room.cards().get(7)!!
        assertEquals(12.5, card.stability!!, 0.0) // forward progress untouched
        val reverse = room.cards().reverse(7)!!
        assertEquals(FsrsState.Learning, reverse.fsrsState)
        assertEquals(0, reverse.step)
        assertEquals(2000L, reverse.due)
        assertNull(reverse.lastReview)
        assertEquals(Direction.Forward, room.reviews().between(1, 0, 10_000).single().direction)
      }
    } finally {
      room.close()
    }
  }
}
