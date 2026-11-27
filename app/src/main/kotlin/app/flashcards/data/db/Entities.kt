package app.flashcards.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import app.flashcards.domain.model.DetailsOrigin
import app.flashcards.domain.model.Direction
import app.flashcards.domain.srs.CardPhase
import app.flashcards.domain.srs.FsrsState
import app.flashcards.domain.srs.Grade

// Enums are stored by name: renaming an enum constant needs a migration.
// Instants are stored as epoch milliseconds (UTC).

@Entity(tableName = "decks")
data class DeckEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val frontLang: String,
  val backLang: String,
  val createdAt: Long,
  @ColumnInfo(defaultValue = "0") val studyReverse: Boolean = false,
)

enum class ImageKind {
  Library,
  Svg,
  Photo,
}

@Entity(
  tableName = "cards",
  foreignKeys = [ForeignKey(entity = DeckEntity::class, parentColumns = ["id"], childColumns = ["deckId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index("deckId"), Index("due")],
)
data class CardEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val deckId: Long,
  val front: String,
  val back: String,
  val notes: String,
  val pronunciation: String,
  val details: String,
  val detailsOrigin: DetailsOrigin,
  val imageKind: ImageKind?,
  /** Library key, SVG source, or photo file name, depending on [imageKind]. */
  val imageRef: String?,
  val fsrsState: FsrsState,
  val step: Int?,
  val stability: Double?,
  val difficulty: Double?,
  val due: Long,
  val lastReview: Long?,
  val createdAt: Long,
  val updatedAt: Long,
)

@Entity(
  tableName = "examples",
  foreignKeys = [ForeignKey(entity = CardEntity::class, parentColumns = ["id"], childColumns = ["cardId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index("cardId")],
)
data class ExampleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val cardId: Long,
  val position: Int,
  val text: String,
  val translation: String,
)

@Entity(
  tableName = "reviews",
  foreignKeys = [
    // Statistics outlive deleted cards...
    ForeignKey(entity = CardEntity::class, parentColumns = ["id"], childColumns = ["cardId"], onDelete = ForeignKey.SET_NULL),
    // ...but not deleted decks.
    ForeignKey(entity = DeckEntity::class, parentColumns = ["id"], childColumns = ["deckId"], onDelete = ForeignKey.CASCADE),
  ],
  indices = [Index("cardId"), Index("deckId", "reviewedAt"), Index("reviewedAt")],
)
data class ReviewEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val cardId: Long?,
  val deckId: Long,
  val grade: Grade,
  val phaseBefore: CardPhase,
  val reviewedAt: Long,
  val durationMillis: Long,
  val ahead: Boolean,
  @ColumnInfo(defaultValue = "Forward") val direction: Direction = Direction.Forward,
)

/** A card's back → front schedule. Every card has one; decks choose whether to study it. */
@Entity(
  tableName = "reverse_schedules",
  foreignKeys = [ForeignKey(entity = CardEntity::class, parentColumns = ["id"], childColumns = ["cardId"], onDelete = ForeignKey.CASCADE)],
)
data class ReverseScheduleEntity(
  @PrimaryKey val cardId: Long,
  val fsrsState: FsrsState,
  val step: Int?,
  val stability: Double?,
  val difficulty: Double?,
  val due: Long,
  val lastReview: Long?,
)

data class CardWithExamples(
  @Embedded val card: CardEntity,
  @Relation(parentColumn = "id", entityColumn = "cardId") val examples: List<ExampleEntity>,
  @Relation(parentColumn = "id", entityColumn = "cardId") val reverse: ReverseScheduleEntity? = null,
)

/** Just the columns needed to count due cards. */
data class ScheduleRow(
  val deckId: Long,
  val fsrsState: FsrsState,
  val step: Int?,
  val due: Long,
  val lastReview: Long?,
  /** A card's reverse side: not a card of its own, so not counted as one. */
  val reverse: Boolean = false,
)
