package com.example.mediaplayer.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface CancionDao {
    @Query("SELECT * FROM canciones")
    suspend fun obtenerTodas (): List<CancionEntity>

    @Upsert
    suspend fun guardar (canciones: List<CancionEntity>)
}