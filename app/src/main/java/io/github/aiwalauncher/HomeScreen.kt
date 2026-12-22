package io.github.aiwalauncher

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import java.util.Date
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.*
import io.github.aiwalauncher.localsend_receiver.RecibirScreen

private data class Status(
    val net: String = Icons.OFFLINE, val online: Boolean = false,
    val bluetooth: Boolean = false, val usb: Boolean = false
)

private fun connection(c: Context): Status {
    val cm = c.getSystemService(ConnectivityManager::class.java)
    val n = cm.getNetworkCapabilities(cm.activeNetwork)
    val net = when {
        n == null -> Icons.OFFLINE
        n.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Icons.LAN
        else -> Icons.WIFI
    }
    val usb = c.getSystemService(StorageManager::class.java).storageVolumes
        .any { it.isRemovable && it.state.startsWith(Environment.MEDIA_MOUNTED) }
    return Status(net, n?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        Settings.Global.getInt(c.contentResolver, "bluetooth_on", 0) == 1, usb)
}

@Composable
fun HomeScreen(vm: LauncherViewModel) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf<AppInfo?>(null) }
    var showApps by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val more = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    val time by produceState(Date()) { while (true) { value = Date(); delay(1000) } }
    val status by produceState(Status()) { while (true) { value = runCatching { connection(context) }.getOrDefault(Status()); delay(5000) } }

    val grid = rememberLazyGridState()
    val row = rememberLazyListState()
    val mover = remember { FocusRequester() }
    var okDown by remember { mutableStateOf(false) }
    BackHandler(vm.moving != null) { vm.endMove(false) }
    LaunchedEffect(vm.moving, vm.steps) {
        val pkg = vm.moving ?: return@LaunchedEffect
        showApps = false
        delay(80)
        val favorites = vm.byPackage(vm.pinned)
        val inRow = favorites.indexOfFirst { it.pkg == pkg }
        if (inRow >= 0) { grid.scrollToItem(0); row.scrollToItem(inRow) }
        else {
            val i = vm.ordered().filter { it.pkg !in vm.pinned }.indexOfFirst { it.pkg == pkg }
            val index = i + if (favorites.isEmpty()) 1 else 2
            if (i >= 0 && grid.layoutInfo.visibleItemsInfo.none { it.index == index }) grid.scrollToItem(index)
        }
        delay(80)
        runCatching { mover.requestFocus() }
    }
    fun tap(a: AppInfo) { if (vm.moving != null) vm.endMove(true) else vm.open(a) }

    LaunchedEffect(vm.homePresses) {
        vm.endMove(true)
        menu = null; showApps = false; showSettings = false; receiving = false }
    LaunchedEffect(Unit) { delay(300); runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent {
        val pkg = vm.moving ?: return@onPreviewKeyEvent false
        val down = it.type == KeyEventType.KeyDown
        val vertical = if (pkg in vm.pinned) 0 else 5
        when (it.key) {
            Key.DirectionLeft -> if (down) vm.move(pkg, -1)
            Key.DirectionRight -> if (down) vm.move(pkg, 1)
            Key.DirectionUp -> if (down && vertical > 0) vm.move(pkg, -vertical)
            Key.DirectionDown -> if (down && vertical > 0) vm.move(pkg, vertical)
            Key.DirectionCenter, Key.Enter ->
                if (down) okDown = true else if (okDown) { okDown = false; vm.endMove(true) }
            else -> return@onPreviewKeyEvent false
        }
        true
    }) {
        Wallpaper(vm.wallpaper, vm.resumed)
        Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 20.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Logo(vm.logo, vm.logoText)
                Pill("Buscar con Asistente", Modifier.focusRequester(first)) {
                    vm.start(Intent(Intent.ACTION_VOICE_COMMAND))
                }
                Spacer(Modifier.weight(1f))
                Pill(onClick = { vm.start(Intent(Settings.ACTION_WIFI_SETTINGS)) }) {
                    LineIcon(status.net, if (status.online) Color.White else Color(0xFFFFB74D))
                    if (status.bluetooth) LineIcon(Icons.BLUETOOTH)
                    if (status.usb) LineIcon(Icons.USB)
                }
                Pill(onClick = { vm.start(Intent(Settings.ACTION_SETTINGS)) }) { LineIcon(Icons.GEAR) }
                Pill(onClick = { showSettings = true }) { LineIcon(Icons.HEART) }
                Pill(onClick = { receiving = true }) { LineIcon(Icons.RECEIVE) }
                Column(horizontalAlignment = Alignment.End) {
                    Label(DateFormat.getTimeFormat(context).format(time), 22)
                    Label(DateFormat.format("EEE d MMM", time).toString(), 12)
                }
            }
            val pinned = vm.byPackage(vm.pinned)
            LazyVerticalGrid(
                GridCells.Fixed(5), Modifier.weight(1f).padding(top = 12.dp), state = grid,
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (pinned.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(8.dp)) {
                        items(pinned, key = { it.pkg }) { a ->
                            val m = vm.moving == a.pkg
                            Banner(a, Modifier.width(150.dp).then(if (m) Modifier.focusRequester(mover) else Modifier),
                                { tap(a) }, if (m) 1 else 0, { vm.move(a.pkg, it) }) { menu = a }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Label("Todas las aplicaciones", 14) }
                items(vm.ordered().filter { it.pkg !in vm.pinned }, key = { it.pkg }) { a ->
                    val m = vm.moving == a.pkg
                    Banner(a, Modifier.fillMaxWidth().then(if (m) Modifier.focusRequester(mover) else Modifier),
                        { tap(a) }, if (m) 2 else 0, { vm.move(a.pkg, it) }) { menu = a }
                }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally)
                    .background(Color.Black.copy(alpha = .6f), CircleShape).padding(horizontal = 24.dp, vertical = 8.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically
            ) {
                vm.byPackage(vm.recent).forEach { a -> Circle(a, false, { vm.open(a) }) { menu = a } }
                Box(Modifier.width(1.dp).height(36.dp).background(Color.Gray))
                vm.byPackage(vm.dock).forEach { a -> Circle(a, false, { vm.open(a) }) { menu = a } }
                MoreButton(Modifier.focusRequester(more)) { showApps = true }
            }
        }
    }

    if (showApps) AppsPanel(vm, onMenu = { menu = it }) { showApps = false }
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showApps) {
        if (showApps) wasOpen = true
        else if (wasOpen) { delay(100); runCatching { more.requestFocus() } }
    }
    if (showSettings) SettingsPanel(vm) { showSettings = false }
    if (receiving) RecibirScreen(vm.resumed) { receiving = false }
    menu?.let { AppMenu(vm, it) { menu = null } }
}
