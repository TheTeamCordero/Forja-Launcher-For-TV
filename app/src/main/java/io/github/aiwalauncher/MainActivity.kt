package io.github.aiwalauncher

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AppRepository(app)
    private var all by mutableStateOf(listOf<AppInfo>())
    var hidden by mutableStateOf(repo.list("hidden")); private set
    val apps get() = all.filter { it.pkg !in hidden }
    var moving by mutableStateOf<String?>(null); private set
    var steps by mutableIntStateOf(0); private set
    private var before = listOf<String>() to listOf<String>()
    var pinned by mutableStateOf(repo.list("pinned")); private set
    var dock by mutableStateOf(repo.list("dock")); private set
    var recent by mutableStateOf(repo.list("recent")); private set
    var wallpaper by mutableIntStateOf(repo.wallpaper); private set
    var logo by mutableIntStateOf(repo.logo); private set
    var logoText by mutableStateOf(repo.logoText); private set
    private var order by mutableStateOf(repo.list("order"))
    var resumed by mutableStateOf(false)
    var homePresses by mutableIntStateOf(0)

    fun refresh() = viewModelScope.launch { all = withContext(Dispatchers.IO) { repo.load() } }

    /** Apps en el orden elegido; las nuevas quedan al final, por nombre. */
    fun ordered() = apps.sortedBy { order.indexOf(it.pkg).let { i -> if (i < 0) Int.MAX_VALUE else i } }

    fun move(pkg: String, step: Int) {
        val favorite = pkg in pinned
        val visible = if (favorite) byPackage(pinned).map { it.pkg }
            else ordered().map { it.pkg }.filter { it !in pinned }
        val from = visible.indexOf(pkg)
        if (from < 0) return
        val result = visible.toMutableList()
        result.removeAt(from)
        result.add((from + step).coerceIn(0, result.size), pkg)
        steps++
        if (favorite) { pinned = result + pinned.filter { it !in result }; repo.saveList("pinned", pinned) }
        else { order = result + pinned; repo.saveList("order", order) }
    }

    fun startMove(pkg: String) { before = pinned to order; moving = pkg }
    fun endMove(keep: Boolean) {
        if (moving == null) return
        if (!keep) {
            pinned = before.first; order = before.second
            repo.saveList("pinned", pinned); repo.saveList("order", order)
        }
        moving = null
    }
    fun hide(pkg: String) { hidden = hidden + pkg; repo.saveList("hidden", hidden) }
    fun show(pkg: String) { hidden = hidden - pkg; repo.saveList("hidden", hidden) }
    fun hiddenNames() = all.filter { it.pkg in hidden }.map { it.pkg to it.name }

    fun byPackage(list: List<String>) = list.mapNotNull { p -> apps.find { it.pkg == p } }

    fun open(app: AppInfo) {
        if (start(app.intent)) {
            recent = (listOf(app.pkg) + recent).distinct().take(3)
            repo.saveList("recent", recent)
        }
    }

    fun start(intent: Intent): Boolean = try {
        getApplication<Application>().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Toast.makeText(getApplication(), "Tu TV no permite abrir esto", Toast.LENGTH_LONG).show()
        false
    }

    fun togglePinned(pkg: String) {
        pinned = if (pkg in pinned) pinned - pkg else pinned + pkg
        repo.saveList("pinned", pinned)
    }

    fun toggleDock(pkg: String) {
        if (pkg !in dock && byPackage(dock).size >= 4) {
            Toast.makeText(getApplication(), "El dock admite 4 favoritas", Toast.LENGTH_LONG).show()
            return
        }
        dock = if (pkg in dock) dock - pkg else dock + pkg
        repo.saveList("dock", dock)
    }

    fun selectLogo(i: Int) { logo = i; repo.logo = i }
    fun writeLogo(t: String) { logoText = t.take(20); repo.logoText = logoText }
    fun selectWallpaper(i: Int) { wallpaper = i; repo.wallpaper = i }
}

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BackHandler { } // En la pantalla de inicio, Atrás no sale del launcher.
            HomeScreen(vm)
        }
    }

    override fun onResume() { super.onResume(); vm.resumed = true; vm.refresh() }
    override fun onPause() { vm.resumed = false; super.onPause() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); vm.homePresses++ }
}
