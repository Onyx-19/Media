package com.example.mediaplayer.data

data class Cancion(
    val id: Long,
    val titulo: String,
    val artistas: List<String>,
    val generos: List<String>,
    val album: String,
    val fechaModificacion: Long,
    val pista: Int
) {
}