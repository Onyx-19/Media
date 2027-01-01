package com.example.mediaplayer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mediaplayer.data.AppDataBase
import com.example.mediaplayer.data.Cancion
import com.example.mediaplayer.data.CancionEntity
import com.example.mediaplayer.data.Etiquetas
import com.example.mediaplayer.ui.theme.MediaPlayerTheme
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.collections.emptyList

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MediaPlayerTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                      PantallaPermiso(Modifier.padding(innerPadding))
                }
            }
        }
    }
}

private var reproducir: MediaPlayer? = null
private var idActual: Long? = null

@Composable
fun PantallaPermiso (modifier: Modifier = Modifier){
    val context = LocalContext.current;
    val permiso = if(Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var concedido by remember {
        mutableStateOf(context.checkSelfPermission(permiso)
            == PackageManager.PERMISSION_GRANTED)
    }
    val solicitar = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido = it }

    LaunchedEffect(Unit) {
        if (!concedido) solicitar.launch(permiso)
    }

    Column(modifier = modifier
        .fillMaxSize()
        .padding(10.dp)) {

        if (concedido) {
            val canciones by produceState<List<Cancion>?>(initialValue = null) {
                value = withContext(Dispatchers.IO) { cargaCanciones(context) }
            }
            val lista = canciones
            if (lista == null) {
                Text("Cargando temas")
            } else {
                PantallaGeneros(lista)
            }
        } else {
            Text ("Falta el permiso de audio")
            Button(onClick = {
                solicitar.launch(permiso)
            }) {
                Text("Permitir acceso")
            }
        }
    }
}

@Composable
fun ListaCanciones(canciones: List<Cancion>) {
    val context = LocalContext.current
    var seleccionada by remember { mutableStateOf<Long?>(null) }
    LazyColumn {
        items(canciones){ cancion ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable{
                            reproduccion(context, cancion)
                            seleccionada = cancion.id
                        }
                        .padding(12.dp),
            ) {
                Text(
                    cancion.titulo,
                    fontWeight = (
                        if (seleccionada == cancion.id) {
                            FontWeight.ExtraBold
                        } else {
                            FontWeight.Normal
                        }
                    )
                )
                Text(
                    cancion.artistas.joinToString(", ")
                )
            }
        }
    }
}

@Composable
fun ListaGeneros (canciones: List<Cancion>, alElegir: (String) -> Unit) {
    val generos = canciones.flatMap { it.generos }.distinct().sorted()
    LazyColumn {
        items(generos) { genero ->
            Text(
                genero,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable{ alElegir(genero) }
                    .padding(12.dp)
            )
        }
    }
}

@Composable
fun PantallaGeneros (canciones: List<Cancion>) {
    var generoElegido by remember { mutableStateOf<String?> (null) }

    if (generoElegido == null ) {
        ListaGeneros(canciones) { genero -> generoElegido = genero}
    } else {
        BackHandler() {generoElegido = null }
        ListaCanciones(canciones.filter{ generoElegido in it.generos } )
    }
}

fun leerCanciones(context: Context, guardadas: Map<Long, CancionEntity>): List<Cancion>{
    val canciones = mutableListOf<Cancion>()

    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DATE_MODIFIED
        ),
        "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null

    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val id = cursor.getLong(0)
            val titulo = cursor.getString(1)
            val anterior = guardadas[id]
            val uri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
            )
            val fechaModificacion = cursor.getLong(2)
            val etiquetas = if (anterior != null && anterior.fechaModificacion == fechaModificacion ) {
                Etiquetas(
                    artistas = anterior.artistas.split(";").filter { it.isNotEmpty() },
                    generos = anterior.generos.split(";").filter { it.isNotEmpty() },
                    album = anterior.album,
                    pista = anterior.pista
                )
            } else {
                leerEtiquetas(context, uri)
            }

            val cancion = Cancion (
                id,
                titulo,
                etiquetas.artistas,
                etiquetas.generos,
                etiquetas.album,
                fechaModificacion,
                etiquetas.pista
            )
            canciones.add(cancion)
        }
    }
    return canciones
}

suspend fun cargaCanciones (context: Context): List<Cancion> {
    val dao = AppDataBase.obtener(context).cancionDao()
    val guardadas = dao.obtenerTodas().associateBy { it.id }

    val canciones = leerCanciones(context, guardadas)

    dao.guardar(canciones.map {
        CancionEntity(
            id = it.id,
            titulo = it.titulo,
            artistas = it.artistas.joinToString (";"),
            generos = it.generos.joinToString ( ";" ),
            album = it.album,
            fechaModificacion = it.fechaModificacion,
            pista = it.pista,
        )
    })

    return canciones.sortedWith ( compareBy <Cancion> ( { it.album }, { it.pista } ))
}

fun reproduccion (context: Context, cancion: Cancion){
    val uri = ContentUris.withAppendedId(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cancion.id
    )

    if (idActual != cancion.id){
        reproducir?.release()
        reproducir = MediaPlayer.create(context, uri)
        reproducir?.start()
        idActual = cancion.id
    } else {
        if (reproducir?.isPlaying == true){
            reproducir?.pause()
        } else {
            reproducir?.start()
        }
    }
}

fun leerEtiquetas(context: Context, uri: Uri): Etiquetas {
    return context.contentResolver.openFileDescriptor(uri, "r")?.use { archivo ->
        val metadata = TagLib.getMetadata(archivo.dup().detachFd())
        val artistas = metadata?.propertyMap?.get("ARTIST")
        val generos = metadata?.propertyMap?.get("GENRE")
        val album = metadata?.propertyMap?.get("ALBUM")
        val pista = metadata?.propertyMap?.get("TRACKNUMBER")

        Etiquetas(
            artistas?.flatMap { it.split(";") }?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: emptyList(),
            generos?.flatMap { it.split(";") }?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: emptyList(),
            album?.firstOrNull() ?: "",
            pista?.firstOrNull()?.substringBefore("/")?.toIntOrNull() ?: 0
        )
    }?: Etiquetas(emptyList(),emptyList(), "", 0 )
}