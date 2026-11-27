package app.flashcards.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [DeckEntity::class, CardEntity::class, ExampleEntity::class, ReviewEntity::class, ReverseScheduleEntity::class],
  version = 2,
  exportSchema = true,
)
abstract class FlashDatabase : RoomDatabase() {
  abstract fun decks(): DeckDao

  abstract fun cards(): CardDao

  abstract fun reviews(): ReviewDao

  companion object {
    const val NAME = "flashcards.db"

    fun open(context: Context): FlashDatabase =
      Room.databaseBuilder(context.applicationContext, FlashDatabase::class.java, NAME).addMigrations(*Migrations.ALL).build()
  }
}
