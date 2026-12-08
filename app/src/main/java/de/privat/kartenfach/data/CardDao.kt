package de.privat.kartenfach.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {

    /** Alle Karten – Sortierung und Filter passieren in [Sorting]. */
    @Query("SELECT * FROM cards")
    fun observeAll(): Flow<List<Card>>

    @Query("SELECT * FROM cards")
    suspend fun getAll(): List<Card>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun get(id: Long): Card?

    @Insert
    suspend fun insert(card: Card): Long

    @Update
    suspend fun update(card: Card)

    @Delete
    suspend fun delete(card: Card)

    @Query("UPDATE cards SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE cards SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE cards SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("UPDATE cards SET useCount = useCount + 1, lastUsed = :time WHERE id = :id")
    suspend fun markUsed(id: Long, time: Long)

    // --- Filialstandorte ---

    @Query("SELECT * FROM places")
    fun observePlaces(): Flow<List<Place>>

    @Query("SELECT * FROM places")
    suspend fun getAllPlaces(): List<Place>

    @Query("SELECT * FROM places WHERE cardId = :cardId AND automatic = 0")
    suspend fun manualPlacesFor(cardId: Long): List<Place>

    @Insert
    suspend fun insertPlaces(places: List<Place>)

    @Query("DELETE FROM places WHERE cardId = :cardId AND automatic = 0")
    suspend fun deleteManualPlaces(cardId: Long)

    @Query("DELETE FROM places WHERE cardId = :cardId")
    suspend fun deletePlacesFor(cardId: Long)

    @Query("DELETE FROM places WHERE automatic = 1")
    suspend fun deleteAutomaticPlaces()
}
