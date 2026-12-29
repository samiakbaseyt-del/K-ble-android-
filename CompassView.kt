package com.samqibla.app

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.min

val Gold = Color(0xFFD4AF37)
val Emerald = Color(0xFF10B981)
val Navy = Color(0xFF0A1430)

/** [heading] is continuous degrees from true north. [qibla] is null until located. */
@Composable
fun CompassView(heading: Float, qibla: Float?, aligned: Boolean, modifier: Modifier = Modifier) {
    val smooth by animateFloatAsState(
        targetValue = heading,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "heading"
    )
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }
    Canvas(
        modifier.aspectRatio(1f).graphicsLayer {
            rotationX = 15f // gentle 3D tilt
            cameraDistance = 14f * density
        }
    ) {
        val r = min(size.width, size.height) / 2f * 0.9f
        val c = center

        // Drop shadow, metallic bezel and face
        drawCircle(Color.Black.copy(alpha = 0.35f), r * 1.02f, c + Offset(0f, r * 0.07f))
        drawCircle(
            Brush.linearGradient(
                listOf(Color(0xFFFFF1B0), Gold, Color(0xFF6E5512), Gold, Color(0xFFFFE680)),
                start = c - Offset(r, r), end = c + Offset(r, r)
            ), r, c
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF1C2E63), Navy), c - Offset(0f, r * 0.3f), r * 1.4f),
            r * 0.92f, c
        )
        if (aligned) {
            drawCircle(Emerald.copy(alpha = 0.25f), r * 0.92f, c)
            drawCircle(Emerald, r * 0.93f, c, style = Stroke(r * 0.035f))
        }

        // Rotating dial
        rotate(-smooth, c) {
            for (deg in 0 until 360 step 5) {
                rotate(deg.toFloat(), c) {
                    val major = deg % 30 == 0
                    drawLine(
                        if (major) Gold else Color.White.copy(alpha = 0.45f),
                        Offset(c.x, c.y - r * 0.89f),
                        Offset(c.x, c.y - r * if (major) 0.80f else 0.85f),
                        strokeWidth = r * if (major) 0.012f else 0.005f
                    )
                }
            }
            listOf("K" to "N", "D" to "E", "G" to "S", "B" to "W").forEachIndexed { i, pair ->
                val turkish = java.util.Locale.getDefault().language == "tr"
                rotate(i * 90f, c) {
                    paint.color = (if (i == 0) Color(0xFFFF6B6B) else Color.White).toArgb()
                    paint.textSize = r * 0.13f
                    drawContext.canvas.nativeCanvas.drawText(
                        if (turkish) pair.first else pair.second, c.x, c.y - r * 0.64f, paint
                    )
                }
            }
        }

        // Qibla arrow
        if (qibla != null) {
            rotate(qibla - smooth, c) {
                val arrow = Path().apply {
                    moveTo(c.x, c.y - r * 0.77f)
                    lineTo(c.x + r * 0.13f, c.y - r * 0.47f)
                    lineTo(c.x + r * 0.045f, c.y - r * 0.50f)
                    lineTo(c.x + r * 0.045f, c.y)
                    lineTo(c.x - r * 0.045f, c.y)
                    lineTo(c.x - r * 0.045f, c.y - r * 0.50f)
                    lineTo(c.x - r * 0.13f, c.y - r * 0.47f)
                    close()
                }
                drawPath(arrow, Brush.horizontalGradient(
                    listOf(Color(0xFF6EE7B7), Emerald, Color(0xFF047857)),
                    c.x - r * 0.13f, c.x + r * 0.13f
                ))
            }
        }

        drawKaaba(c, r * 0.19f)

        // Fixed marker: the direction the phone points
        val marker = Path().apply {
            moveTo(c.x, c.y - r * 0.90f)
            lineTo(c.x - r * 0.06f, c.y - r * 1.07f)
            lineTo(c.x + r * 0.06f, c.y - r * 1.07f)
            close()
        }
        drawPath(marker, Color.White)
    }
}

private fun DrawScope.drawKaaba(c: Offset, s: Float) {
    fun quad(color: Color, vararg p: Pair<Float, Float>) {
        val path = Path().apply {
            moveTo(c.x + p[0].first * s, c.y + p[0].second * s)
            p.drop(1).forEach { lineTo(c.x + it.first * s, c.y + it.second * s) }
            close()
        }
        drawPath(path, color)
    }
    drawCircle(Gold, s * 1.35f, c)
    drawCircle(Navy, s * 1.27f, c)
    quad(Color(0xFF2B2B2B), 0f to -0.9f, 0.85f to -0.5f, 0f to -0.1f, -0.85f to -0.5f)
    quad(Color(0xFF151515), -0.85f to -0.5f, 0f to -0.1f, 0f to 0.95f, -0.85f to 0.55f)
    quad(Color(0xFF050505), 0f to -0.1f, 0.85f to -0.5f, 0.85f to 0.55f, 0f to 0.95f)
    quad(Gold, -0.85f to -0.25f, 0f to 0.15f, 0f to 0.33f, -0.85f to -0.07f)
    quad(Gold, 0f to 0.15f, 0.85f to -0.25f, 0.85f to -0.07f, 0f to 0.33f)
    quad(Gold, 0.25f to 0.45f, 0.55f to 0.31f, 0.55f to 0.69f, 0.25f to 0.83f)
}
