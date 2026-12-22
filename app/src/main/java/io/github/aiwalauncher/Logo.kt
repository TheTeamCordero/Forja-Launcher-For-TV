package io.github.aiwalauncher

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

val logoNames = listOf("Forja Launcher", "Android TV", "TV BOX", "Sin logo", "Personalizado", "Corazón")

@Composable
fun Logo(index: Int, custom: String) = when (index) {
    0 -> Image(painterResource(R.drawable.logo_forja), "Forja Launcher", Modifier.height(42.dp))
    5 -> Image(painterResource(R.drawable.logo_corazon), "Corazón", Modifier.height(32.dp))
    1 -> Label("Android TV", 22)
    2 -> Image(painterResource(R.drawable.logo_tvbox), "TV BOX", Modifier.height(28.dp))
    4 -> Label(custom, 22)
    else -> Spacer(Modifier.height(40.dp))
}
