package br.com.ghfreitas.data

import kotlinx.coroutines.flow.Flow

class FavoritesRepository(private val dao: FavoriteContactDao) {

    fun getAllFavorites(): Flow<List<FavoriteContact>> = dao.getAllFavorites()

    suspend fun isFavorite(contactId: String): Boolean = dao.isFavorite(contactId)

    suspend fun toggleFavorite(contactId: String) {
        if (dao.isFavorite(contactId)) {
            dao.deleteFavorite(contactId)
        } else {
            dao.insertFavorite(FavoriteContact(contactId))
        }
    }
}
