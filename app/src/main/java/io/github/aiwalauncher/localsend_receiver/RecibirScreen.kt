package io.github.aiwalauncher.localsend_receiver

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.aiwalauncher.*
import io.github.aiwalauncher.R
import kotlinx.coroutines.delay
import java.io.File

private fun mime(f: File) = if (f.extension.equals("apk", true)) "application/vnd.android.package-archive"
    else MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

private fun abrir(context: Context, f: File) {
    try {
        if (f.extension.equals("apk", true) && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, R.string.permiso, Toast.LENGTH_LONG).show()
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + context.packageName)))
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", f)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, R.string.no_abre, Toast.LENGTH_LONG).show()
    }
}

/** Emblema propio: un televisor con ondas que palpitan mientras se puede recibir. */
@Composable
private fun Latido() {
    val fase by rememberInfiniteTransition(label = "latido").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800)), label = "fase")
    Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(120.dp).graphicsLayer {
            scaleX = 1f + fase * .4f; scaleY = scaleX; alpha = 1f - fase
        }.border(2.dp, Color.White, CircleShape))
        Box(Modifier.size(110.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            LineIcon(Icons.TV, Color.Black, tam = 56.dp)
        }
    }
}

@Composable
fun RecibirScreen(visible: Boolean, onClose: () -> Unit) =
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        val context = LocalContext.current
        val prefs = remember { context.getSharedPreferences("launcher", Context.MODE_PRIVATE) }
        var receptor by remember { mutableStateOf<Receptor?>(null) }
        var pestana by remember { mutableIntStateOf(0) }
        var reinicio by remember { mutableIntStateOf(0) }
        var escrito by remember { mutableStateOf(prefs.getString("alias", "").orEmpty()) }
        val menu = remember { FocusRequester() }
        val aceptar = remember { FocusRequester() }
        val vista = LocalView.current
        DisposableEffect(visible, reinicio) {
            val r = if (visible) Receptor(context.applicationContext).also { it.iniciar() } else null
            receptor = r
            vista.keepScreenOn = true
            onDispose { r?.detener() }
        }
        val pedido = receptor?.pedido
        LaunchedEffect(Unit) { delay(300); runCatching { menu.requestFocus() } }
        LaunchedEffect(pedido) {
            if (pedido != null) { pestana = 0; delay(300); runCatching { aceptar.requestFocus() } }
        }

        Row(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.width(240.dp).fillMaxHeight().background(Color(0xFF1B1B1B)).padding(20.dp),
                Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineIcon(Icons.TV, tam = 30.dp); Label("FORJA\nLAUNCHER", 12)
                }
                Spacer(Modifier.height(12.dp))
                listOf(Icons.WIFI to R.string.tab_recibir, Icons.FOLDER to R.string.archivos, Icons.GEAR to R.string.ajustes).forEachIndexed { i, (icono, texto) ->
                    val activo = pestana == i
                    val tinta = if (activo) Color.Black else Color.White
                    Focusable(Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(menu) else Modifier),
                        RoundedCornerShape(24.dp), if (activo) Color.White else Color.Transparent, { pestana = i }) {
                        Row(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            LineIcon(icono, tinta)
                            Text(stringResource(texto), color = tinta, fontSize = 15.sp)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(24.dp),
                Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                when (pestana) {
                    0 -> {
                        val error = receptor?.error == true
                        if (pedido == null && !error) Latido()
                        Label(receptor?.nombre.orEmpty(), 30)
                        if (error) Label(stringResource(R.string.puerto_ocupado), 14)
                        else Label(stringResource(R.string.estado), 13)
                        if (pedido != null) {
                            Label(stringResource(R.string.pedido, pedido.alias, pedido.cantidad,
                                Formatter.formatShortFileSize(context, pedido.bytes)), 16)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Pill(stringResource(R.string.aceptar), Modifier.focusRequester(aceptar)) { pedido.responder(true) }
                                Pill(stringResource(R.string.rechazar)) { pedido.responder(false) }
                            }
                        }
                    }
                    1 -> Archivos(receptor?.recibidos ?: 0)
                    else -> {
                        Label(stringResource(R.string.nombre), 14)
                        BasicTextField(escrito, { escrito = it.take(20) }, singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 20.sp), cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.width(280.dp).border(1.dp, Color.Gray).padding(10.dp))
                        Pill(stringResource(R.string.guardar)) {
                            prefs.edit().putString("alias", escrito.trim().ifEmpty { null }).apply()
                            reinicio++
                            pestana = 0
                            runCatching { menu.requestFocus() }
                        }
                        Spacer(Modifier.height(12.dp))
                        Label("Los archivos se guardan en:", 14)
                        Label(carpeta(context).absolutePath.substringAfter("/0/"), 14)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("Download" to "Usar Descargas", "Documents" to "Usar Documentos").forEach { (tipo, texto) ->
                                Pill(texto) { prefs.edit().putString("carpeta", tipo).apply(); reinicio++; pestana = 1 }
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun Archivos(recibidos: Int) {
    val context = LocalContext.current
    var borrados by remember { mutableIntStateOf(0) }
    var porBorrar by remember { mutableStateOf<File?>(null) }
    val archivos = remember(recibidos, borrados) {
        carpeta(context).listFiles().orEmpty().filter { it.extension != "part" }.sortedByDescending { it.lastModified() }
    }
    if (archivos.isEmpty()) Label(stringResource(R.string.vacio), 12)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(8.dp)) {
        items(archivos, key = { it.name }) { f ->
            val apk = f.extension.equals("apk", true)
            val tipo = stringResource(when {
                apk -> R.string.app
                mime(f).startsWith("image/") -> R.string.foto
                mime(f).startsWith("video/") -> R.string.video
                mime(f).startsWith("audio/") -> R.string.musica
                else -> R.string.archivo
            })
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("$tipo · ${f.name} · ${Formatter.formatShortFileSize(context, f.length())}", 12)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Pill(stringResource(if (apk) R.string.instalar else R.string.abrir)) { abrir(context, f) }
                    Pill(stringResource(if (porBorrar == f) R.string.confirmar else R.string.borrar)) {
                        if (porBorrar == f) { f.delete(); borrados++; porBorrar = null } else porBorrar = f
                    }
                }
            }
        }
    }
}
