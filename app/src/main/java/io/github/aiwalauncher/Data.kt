package io.github.aiwalauncher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppInfo(val pkg: String, val name: String, val intent: Intent, val banner: ImageBitmap?, val icon: ImageBitmap, val system: Boolean)

class AppRepository(private val context: Context) {
    private val pm = context.packageManager
    private val cache = HashMap<String, AppInfo>()
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<AppInfo> = listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
        .map { it.activityInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .mapNotNull { a -> runCatching {
            cache.getOrPut(a.packageName + "/" + a.name) {
                val banner = a.loadBanner(pm) ?: a.applicationInfo.loadBanner(pm)
                val intent = Intent(Intent.ACTION_MAIN).setClassName(a.packageName, a.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                AppInfo(a.packageName, a.loadLabel(pm).toString(), intent,
                    banner?.toBitmap(320, 180)?.asImageBitmap(),
                    a.loadIcon(pm).toBitmap(96, 96).asImageBitmap(),
                    a.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0)
            }
        }.getOrNull() }
        .sortedBy { it.name.lowercase() }

    fun list(key: String): List<String> = prefs.getString(key, "").orEmpty().split(",").filter { it.isNotEmpty() }
    fun saveList(key: String, value: List<String>) = prefs.edit().putString(key, value.joinToString(",")).apply()
    var logo: Int
        get() = prefs.getInt("logo", 0)
        set(v) = prefs.edit().putInt("logo", v).apply()
    var logoText: String
        get() = prefs.getString("logoText", "Mi TV") ?: "Mi TV"
        set(v) = prefs.edit().putString("logoText", v).apply()
    var wallpaper: Int
        get() = prefs.getInt("wallpaper", 0)
        set(v) = prefs.edit().putInt("wallpaper", v).apply()
}
