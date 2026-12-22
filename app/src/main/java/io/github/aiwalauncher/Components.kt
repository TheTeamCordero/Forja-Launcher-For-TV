@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)
package io.github.aiwalauncher

import android.media.MediaPlayer
import android.view.Surface as VideoSurface
import android.view.TextureView
import android.graphics.SurfaceTexture
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.*

private val images = listOf(R.drawable.fondo1, R.drawable.fondo2, R.drawable.fondo3, R.drawable.fondo4, R.drawable.fondo5)
private val videos = listOf(R.raw.video1, R.raw.video2, R.raw.video3, R.raw.video4, R.raw.video5)
private val names = listOf("Ondas grises", "Ondas turquesa", "Noche azul", "Violeta", "Bosque", "Animado gris", "Animado turquesa", "Animado azul", "Animado violeta", "Animado bosque")

@Composable
fun Wallpaper(index: Int, resumed: Boolean) {
    val video = index - images.size
    val still = if (video >= 0) images[video.coerceAtMost(images.lastIndex)] else images[index]
    Image(painterResource(still), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (video in videos.indices && resumed) key(video) {
        AndroidView({ context ->
            TextureView(context).apply {
                isFocusable = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    var player: MediaPlayer? = null
                    var salida: VideoSurface? = null
                    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
                        player = MediaPlayer.create(context, videos[video])?.apply {
                            setSurface(VideoSurface(s).also { salida = it }); isLooping = true; setVolume(0f, 0f); start()
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
                    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
                        player?.release(); player = null; salida?.release(); salida = null; return true
                    }
                }
            }
        }, Modifier.fillMaxSize())
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)))
}

@Composable
fun Label(text: String, size: Int) = Text(text, fontSize = size.sp, color = Color.White)

@Composable
fun Focusable(
    modifier: Modifier, shape: Shape, color: Color, onClick: () -> Unit,
    onLong: (() -> Unit)? = null, focused: Color = color, content: @Composable BoxScope.() -> Unit
) {
    // tv-material solo atiende al control remoto: esto añade el toque para celulares.
    val tap by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onLong)
    Surface(
    onClick = onClick, onLongClick = onLong,
    modifier = modifier.pointerInput(Unit) {
        detectTapGestures(onTap = { tap() }, onLongPress = { (hold ?: tap)() })
    },
    shape = ClickableSurfaceDefaults.shape(shape),
    colors = ClickableSurfaceDefaults.colors(containerColor = color, focusedContainerColor = focused,
        contentColor = Color.White, focusedContentColor = Color.White),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
    border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape)),
    content = content
    )
}

private val dark = Color(0xE6222A30)

@Composable
fun Pill(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    Focusable(modifier, RoundedCornerShape(20.dp), dark, onClick) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically, content)
    }

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Focusable(modifier, RoundedCornerShape(20.dp), dark, onClick) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 12.sp)
    }

@Composable
fun Banner(app: AppInfo, modifier: Modifier, onClick: () -> Unit, moving: Int = 0,
           onStep: (Int) -> Unit = {}, onLong: () -> Unit) =
    Focusable(modifier.aspectRatio(16f / 9f), RoundedCornerShape(10.dp), dark, onClick, onLong) {
        if (app.banner != null) Image(app.banner, app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
            lerp(Color(app.tone), Color.White, .25f), lerp(Color(app.tone), Color.Black, .55f)))),
            Alignment.Center) { Image(app.icon, app.name, Modifier.fillMaxHeight(.68f).aspectRatio(1f)) }
        if (moving > 0) Canvas(Modifier.fillMaxSize().pointerInput(moving) {
            detectTapGestures { p ->
                when {
                    p.x < size.width * .3f -> onStep(-1)
                    p.x > size.width * .7f -> onStep(1)
                    moving == 2 && p.y < size.height * .3f -> onStep(-5)
                    moving == 2 && p.y > size.height * .7f -> onStep(5)
                    else -> onClick()
                }
            }
        }) {
            val k = size.height * .92f / 24f
            val path = PathParser().parsePathString(if (moving == 2)
                "M12 1L16 5H14V10H19V8L23 12L19 16V14H14V19H16L12 23L8 19H10V14H5V16L1 12L5 8V10H10V5H8Z"
                else "M1 12L5 8V10H19V8L23 12L19 16V14H5V16Z").toPath()
            translate((size.width - 24 * k) / 2, (size.height - 24 * k) / 2) {
                scale(k, pivot = Offset.Zero) {
                    drawPath(path, Color.Black, style = Stroke(2f, join = StrokeJoin.Round))
                    drawPath(path, Color.White, style = Stroke(1f, join = StrokeJoin.Round))
                }
            }
        }
    }

@Composable
fun Circle(app: AppInfo, showName: Boolean, onClick: () -> Unit, onLong: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Focusable(Modifier.size(48.dp), CircleShape, Color.White, onClick, onLong) {
            Image(app.icon, app.name, Modifier.fillMaxSize().padding(6.dp))
        }
        if (showName) Text(app.name, Modifier.width(80.dp).padding(top = 6.dp), color = Color.White,
            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }

@Composable
fun MoreButton(modifier: Modifier, onClick: () -> Unit) =
    Focusable(modifier.size(48.dp), CircleShape, Color.DarkGray, onClick) {
        Box(Modifier.align(Alignment.Center)) { LineIcon(Icons.DOTS, width = 3f) }
    }

@Composable
fun Panel(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        // Evita que soltar OK tras una pulsación larga active el primer botón del panel.
        var pressed by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxWidth(.55f).fillMaxHeight(.75f)
                .background(Color.Black.copy(alpha = .88f), RoundedCornerShape(24.dp)).padding(24.dp)
                .onPreviewKeyEvent {
                    if (it.key != Key.DirectionCenter && it.key != Key.Enter) false
                    else {
                        if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) pressed = true
                        !pressed
                    }
                },
            Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally
        ) { Label(title, 20); content() }
    }

@Composable
fun AppsPanel(vm: LauncherViewModel, onMenu: (AppInfo) -> Unit, onClose: () -> Unit) =
    Panel("Todas las aplicaciones", onClose) {
        LazyVerticalGrid(GridCells.Fixed(4), contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(vm.apps, key = { it.pkg }) { a -> Circle(a, true, { vm.open(a) }) { onMenu(a) } }
        }
    }

@Composable
fun AppMenu(vm: LauncherViewModel, app: AppInfo, onClose: () -> Unit) = Panel(app.name, onClose) {
    val first = remember { FocusRequester() }
    val uri = Uri.parse("package:" + app.pkg)
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Pill("Abrir", Modifier.focusRequester(first)) { onClose(); vm.open(app) }
        Pill("Mover aplicación") { onClose(); vm.startMove(app.pkg) }
        Pill(if (app.pkg in vm.pinned) "Quitar de arriba" else "Fijar arriba") { vm.togglePinned(app.pkg); onClose() }
        Pill(if (app.pkg in vm.dock) "Quitar del dock" else "Añadir al dock") { vm.toggleDock(app.pkg); onClose() }
        Pill("Ocultar aplicación") { vm.hide(app.pkg); onClose() }
        Pill("Información") { onClose(); vm.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
        if (!app.system) Pill("Desinstalar") { onClose(); vm.start(Intent(Intent.ACTION_DELETE, uri)) }
    }
}

@Composable
fun SettingsPanel(vm: LauncherViewModel, onClose: () -> Unit) = Panel("Más funciones", onClose) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Label("Logo de la esquina", 12)
        logoNames.indices.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { i -> Pill((if (vm.logo == i) "✓ " else "") + logoNames[i]) { vm.selectLogo(i) } }
            }
        }
        if (vm.logo == 4) {
            Label("Escribe tu nombre (máximo 20 letras)", 12)
            BasicTextField(vm.logoText, { vm.writeLogo(it) }, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp), cursorBrush = SolidColor(Color.White),
                modifier = Modifier.width(260.dp).border(1.dp, Color.Gray).padding(8.dp))
        }
        Label("Aplicaciones ocultas", 12)
        val hidden = vm.hiddenNames()
        if (hidden.isEmpty()) Label("No hay aplicaciones ocultas", 11)
        hidden.forEach { (pkg, name) -> Pill("Mostrar: $name") { vm.show(pkg) } }
        Label("Fondo de pantalla", 12)
        names.indices.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { i -> Pill((if (vm.wallpaper == i) "✓ " else "") + names[i]) { vm.selectWallpaper(i) } }
            }
        }
    }
}
