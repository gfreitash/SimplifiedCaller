package br.com.ghfreitas.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_contacts")
data class FavoriteContact(
    @PrimaryKey
    val contactId: String
)
