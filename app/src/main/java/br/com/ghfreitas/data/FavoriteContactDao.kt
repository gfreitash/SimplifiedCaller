package br.com.ghfreitas.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteContactDao {

    @Query("SELECT * FROM favorite_contacts")
    fun getAllFavorites(): Flow<List<FavoriteContact>>

    @Query("SELECT * FROM favorite_contacts WHERE contactId = :contactId LIMIT 1")
    suspend fun getFavorite(contactId: String): FavoriteContact?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: FavoriteContact)

    @Query("DELETE FROM favorite_contacts WHERE contactId = :contactId")
    suspend fun deleteFavorite(contactId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_contacts WHERE contactId = :contactId)")
    suspend fun isFavorite(contactId: String): Boolean
}
