package io.github.aiwalauncher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppInfo(val pkg: String, val name: String, val intent: Intent, val banner: ImageBitmap?, val icon: ImageBitmap, val system: Boolean, val tone: Int)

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
                val icon = a.loadIcon(pm).toBitmap(96, 96)
                // Color medio del icono, para el difuminado de las apps sin banner.
                var r = 0; var g = 0; var b = 0; var n = 0
                for (x in 0 until 96 step 4) for (y in 0 until 96 step 4) {
                    val c = icon.getPixel(x, y)
                    if (android.graphics.Color.alpha(c) > 200) {
                        r += android.graphics.Color.red(c); g += android.graphics.Color.green(c); b += android.graphics.Color.blue(c); n++
                    }
                }
                val tone = if (n == 0) android.graphics.Color.DKGRAY else android.graphics.Color.rgb(r / n, g / n, b / n)
                val wide = banner?.takeIf { it.intrinsicHeight <= 0 || it.intrinsicWidth.toFloat() / it.intrinsicHeight > 1.4f }
                AppInfo(a.packageName, a.loadLabel(pm).toString(), intent,
                    wide?.toBitmap(320, 180)?.asImageBitmap(),
                    icon.asImageBitmap(),
                    a.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0, tone)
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
