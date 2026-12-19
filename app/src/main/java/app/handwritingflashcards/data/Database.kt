package app.handwritingflashcards.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.handwritingflashcards.core.SrsState
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    /** Default paper template for new cards (see core.Ink bg/bgSize). */
    val bg: Int = 0,
    val bgSize: Int = 1,
)

@Entity(
    tableName = "cards",
    foreignKeys = [ForeignKey(entity = DeckEntity::class, parentColumns = ["id"], childColumns = ["deckId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("deckId"), Index("dueDay")],
)
data class CardEntity(
    @PrimaryKey val id: String,
    val deckId: String,
    /** Ink serialised as JSON (see core.Ink). */
    val front: String,
    val back: String,
    val createdAt: Long,
    val updatedAt: Long,
    val dueDay: Long,
    val intervalDays: Int,
    val ease: Double,
    val reps: Int,
    val lapses: Int,
    val name: String = "",
) {
    fun srs() = SrsState(reps, intervalDays, ease, lapses)
}

data class DeckSummary(val id: String, val name: String, val total: Int, val due: Int)

@Dao
interface FlashDao {
    @Query(
        "SELECT d.id AS id, d.name AS name, COUNT(c.id) AS total, " +
            "COALESCE(SUM(CASE WHEN c.dueDay <= :today THEN 1 ELSE 0 END), 0) AS due " +
            "FROM decks d LEFT JOIN cards c ON c.deckId = d.id GROUP BY d.id ORDER BY d.name COLLATE NOCASE"
    )
    fun observeDecks(today: Long): Flow<List<DeckSummary>>

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY createdAt DESC")
    fun observeCards(deckId: String): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE deckId = :deckId AND dueDay <= :today ORDER BY dueDay, createdAt LIMIT :limit")
    suspend fun dueCards(deckId: String, today: Long, limit: Int): List<CardEntity>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun card(id: String): CardEntity?

    @Query("SELECT * FROM decks")
    suspend fun allDecks(): List<DeckEntity>

    @Query("SELECT * FROM cards")
    suspend fun allCards(): List<CardEntity>

    // IGNORE, never REPLACE: replacing a deck row would cascade-delete its cards.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDeckIfMissing(deck: DeckEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCard(card: CardEntity)

    @Query("UPDATE decks SET name = :name WHERE id = :id")
    suspend fun renameDeck(id: String, name: String)

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun deck(id: String): DeckEntity?

    @Query("UPDATE decks SET bg = :bg, bgSize = :bgSize WHERE id = :id")
    suspend fun setDeckTemplate(id: String, bg: Int, bgSize: Int)

    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun deleteDeck(id: String)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCard(id: String)
}

@Database(entities = [DeckEntity::class, CardEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FlashDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "flashcards.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}


private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE cards ADD COLUMN name TEXT NOT NULL DEFAULT ''")
    }
}


private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE decks ADD COLUMN bg INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE decks ADD COLUMN bgSize INTEGER NOT NULL DEFAULT 1")
    }
}
