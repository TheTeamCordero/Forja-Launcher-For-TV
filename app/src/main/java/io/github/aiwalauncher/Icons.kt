package io.github.aiwalauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object Icons {
    const val WIFI = "M2 9C8 3.5 16 3.5 22 9 M5.5 12.5C9.5 9 14.5 9 18.5 12.5 M9 16C11 14.5 13 14.5 15 16 M12 19.5L12.01 19.5"
    const val OFFLINE = WIFI + " M4 3L20 21"
    const val LAN = "M9 3H15V8H9Z M12 8V12 M5 16V12H19V16 M2 16H8V21H2Z M16 16H22V21H16Z"
    const val BLUETOOTH = "M7 7L17 17L12 21V3L17 7L7 17"
    const val USB = "M12 3V20 M9 6L12 3L15 6 M12 17L7 14V10 M12 14L17 11V8 M12 21L12.01 21 M7 9L7.01 9 M16 7H18V8H16Z"
    const val HEART = "M12 20C5 15 3 12 3 8.5C3 5.5 5 4 7.5 4C9.5 4 11 5 12 7C13 5 14.5 4 16.5 4C19 4 21 5.5 21 8.5C21 12 19 15 12 20Z"
    const val GEAR = "M19.3 10.2 L21.9 10.4 L21.9 13.6 L19.3 13.8 L18.4 15.9 L20.1 17.9 L17.9 20.1 L15.9 18.4 L13.8 19.3 L13.6 21.9 L10.4 21.9 L10.2 19.3 L8.1 18.4 L6.1 20.1 L3.9 17.9 L5.6 15.9 L4.7 13.8 L2.1 13.6 L2.1 10.4 L4.7 10.2 L5.6 8.1 L3.9 6.1 L6.1 3.9 L8.1 5.6 L10.2 4.7 L10.4 2.1 L13.6 2.1 L13.8 4.7 L15.9 5.6 L17.9 3.9 L20.1 6.1 L18.4 8.1Z M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12Z"
    const val RECEIVE = "M12 3V15 M7 10L12 15L17 10 M4 17V21H20V17"
    const val SEND = "M3 4L21 12L3 20L6 12Z M6 12H13"
    const val FOLDER = "M3 6H10L12 8H21V19H3Z"
    const val TV = "M3 7H21V20H3Z M8 3L12 7L16 3 M10 10.5L15 13.5L10 16.5Z"
    const val OPEN = "M9 4H20V20H9 M3 12H14 M10 8L14 12L10 16"
    const val MOVE = "M4 8H18 M14 4L18 8L14 12 M20 16H6 M10 12L6 16L10 20"
    const val INFO = "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M12 11V17 M12 7.5L12.01 7.5"
    const val TRASH = "M4 6H20 M9 6V3H15V6 M6 6V21H18V6 M10 10V17 M14 10V17"
    const val DOTS = "M5 12L5.01 12 M12 12L12.01 12 M19 12L19.01 12"
}

@Composable
fun LineIcon(data: String, color: Color = Color.White, width: Float = 2f, tam: Dp = 22.dp) {
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(Modifier.size(tam)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
