package com.example.mediaplayer.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [CancionEntity::class], version = 1)
abstract class AppDataBase : RoomDatabase() {
    abstract fun cancionDao(): CancionDao

    companion object {
        @Volatile private var instancia: AppDataBase? = null

        fun obtener(context: Context): AppDataBase = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(
                context.applicationContext,
                AppDataBase::class.java,
                "musica.db"
            ).build().also { instancia = it }
        }

    }
}