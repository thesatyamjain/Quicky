package app.quicky.mobile.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared Apple-style tactile press-in scale (0.97f over 120ms ease-out).
 */
@Composable
fun rememberQuickyPressScale(interactionSource: MutableInteractionSource): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "quicky_press_scale"
    )
    return scale
}

@Composable
fun DownloadTabIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.75.dp.toPx()

        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.14f),
            end = Offset(w * 0.5f, h * 0.68f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.48f)
            lineTo(w * 0.5f, h * 0.70f)
            lineTo(w * 0.72f, h * 0.48f)
        }
        drawPath(
            path = arrow,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.72f)
            lineTo(w * 0.16f, h * 0.86f)
            lineTo(w * 0.84f, h * 0.86f)
            lineTo(w * 0.84f, h * 0.72f)
        }
        drawPath(
            path = tray,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun ConnectionsTabIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.75.dp.toPx()
        val center = Offset(w * 0.5f, h * 0.80f)

        drawCircle(color = tint, radius = 1.5.dp.toPx(), center = center)
        listOf(0.38f, 0.64f, 0.90f).forEach { factor ->
            val r = w * 0.48f * factor
            drawArc(
                color = tint,
                startAngle = 225f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun HistoryTabIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.75.dp.toPx()
        val r = minOf(w, h) * 0.38f
        val c = Offset(w * 0.5f, h * 0.5f)

        drawCircle(
            color = tint,
            radius = r,
            center = c,
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x, c.y - r * 0.54f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x + r * 0.44f, c.y + r * 0.18f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SettingsTabIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.75.dp.toPx()
        val c = Offset(w * 0.5f, h * 0.5f)
        val innerR = minOf(w, h) * 0.17f
        val outerR = minOf(w, h) * 0.34f
        val tipR = minOf(w, h) * 0.44f

        drawCircle(
            color = tint,
            radius = innerR,
            center = c,
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = outerR,
            center = c,
            style = Stroke(width = stroke)
        )
        for (i in 0 until 6) {
            val angle = (i * 60.0) * PI / 180.0
            val sx = c.x + (outerR * cos(angle)).toFloat()
            val sy = c.y + (outerR * sin(angle)).toFloat()
            val ex = c.x + (tipR * cos(angle)).toFloat()
            val ey = c.y + (tipR * sin(angle)).toFloat()
            drawLine(
                color = tint,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
