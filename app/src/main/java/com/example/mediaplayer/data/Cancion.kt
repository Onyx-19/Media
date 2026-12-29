package com.example.mediaplayer.data

data class Cancion(
    val id: Long,
    val titulo: String,
    val artistas: List<String>,
    val fechaModificacion: Long
) {
}