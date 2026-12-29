package com.example.mediaplayer

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.example.mediaplayer.ui.theme.MediaPlayerTheme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mediaplayer.data.AppDataBase
import com.example.mediaplayer.data.Cancion
import com.example.mediaplayer.data.CancionEntity
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext
import java.util.stream.Collectors
import kotlin.math.log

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

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MediaPlayerTheme {
        Greeting("Android")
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
                ListaCanciones(lista)
            }

        }else {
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

fun leerCanciones(context: Context): List<Cancion>{
    val canciones = mutableListOf<Cancion>()

    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DATE_MODIFIED
        ),
        null, null, null

    )?.use { cursor ->
        while (cursor.moveToNext()){
            val id = cursor.getLong(0)
            val titulo = cursor.getString(1)
            val uri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
            )
            val artistas = leerArtistas(context, uri)
            val fechaModificacion = cursor.getLong(2)

            val cancion = Cancion (id, titulo, artistas, fechaModificacion)
            canciones.add(cancion)
        }
    }
    return canciones
}

suspend fun cargaCanciones (context: Context): List<Cancion> {
    val dao = AppDataBase.obtener(context).cancionDao()

    if(dao.obtenerTodas().isEmpty()) {
        val nuevas = leerCanciones(context).map {
            CancionEntity(it.id, it.titulo, it.artistas.joinToString (";"), it.fechaModificacion)
        }
        dao.guardar(nuevas)
    }

    return dao.obtenerTodas().map {
        Cancion(it.id, it.titulo, it.artistas.split(";"), it.fechaModificacion)
    }
}

fun reproduccion (context: Context, cancion: Cancion){
    val uri = ContentUris.withAppendedId(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cancion.id
    )

    if (idActual != cancion.id){
        reproducir?.release()
        reproducir = MediaPlayer.create(context, uri)
        reproducir?.start()
        leerArtistas(context, uri)
        idActual = cancion.id
    } else {
        if (reproducir?.isPlaying == true){
            reproducir?.pause()
        } else {
            reproducir?.start()
        }
    }
}

fun leerArtistas(context: Context, uri: Uri): List<String> {
    return context.contentResolver.openFileDescriptor(uri, "r")?.use { archivo ->
        val metadata = TagLib.getMetadata(archivo.dup().detachFd())
        val artistas = metadata?.propertyMap?.get("ARTIST")

        artistas?.toList()
    }?:emptyList()
}