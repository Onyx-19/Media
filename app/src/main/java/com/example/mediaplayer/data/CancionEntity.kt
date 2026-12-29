package com.example.mediaplayer.data

import androidx.room.PrimaryKey

data class CancionEntity(
    @PrimaryKey val id: Long,
    val titulo: String,
    val artistas: String = "",
    val fechaModificacion: Long
)
