package com.example.mediaplayer.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "canciones")
data class CancionEntity(
    @PrimaryKey val id: Long,
    val titulo: String,
    val artistas: String = "",
    val fechaModificacion: Long
)
