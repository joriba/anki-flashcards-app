package app.flashcards.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object Migrations {
  /**
   * 1 → 2: reverse cards. Decks get a "study reverse" switch (off), reviews remember their
   * direction (forward), and every existing card gets a fresh back → front schedule.
   */
  val V1_TO_2 =
    object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE decks ADD COLUMN studyReverse INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE reviews ADD COLUMN direction TEXT NOT NULL DEFAULT 'Forward'")
        db.execSQL(
          "CREATE TABLE IF NOT EXISTS `reverse_schedules` (`cardId` INTEGER NOT NULL, `fsrsState` TEXT NOT NULL, " +
            "`step` INTEGER, `stability` REAL, `difficulty` REAL, `due` INTEGER NOT NULL, `lastReview` INTEGER, " +
            "PRIMARY KEY(`cardId`), FOREIGN KEY(`cardId`) REFERENCES `cards`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        // Same as SrsState.newCard: Learning, step 0, due from when the card was made.
        db.execSQL(
          "INSERT INTO reverse_schedules (cardId, fsrsState, step, stability, difficulty, due, lastReview) " +
            "SELECT id, 'Learning', 0, NULL, NULL, createdAt, NULL FROM cards"
        )
      }
    }

  val ALL = arrayOf(V1_TO_2)
}
