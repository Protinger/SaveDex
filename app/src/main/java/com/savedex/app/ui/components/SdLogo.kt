package com.savedex.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val BallGreenStops = listOf(0f to Color(0xFF6BE3AA), 0.5f to Color(0xFF1FB577), 1f to Color(0xFF0B6B4F))
private val BallWhiteStops = listOf(
    0f to Color(0xFFFFFFFF),
    0.55f to Color(0xFFFFFFFF),
    0.8f to Color(0xFFDCE4E0),
    1f to Color(0xFFAFBBB5),
)
private val BallInk = Color(0xFF0A3B2C)
private val BallBlack = Color(0xFF111A17)
private val BallGrey = Color(0xFFC9D3CE)

/**
 * Poke Ball "SV" mark, drawn on the same 108-unit grid as the launcher foreground
 * (ic_launcher_foreground.xml). Keep the two in sync when the design changes.
 */
@Composable
fun SdLogo(modifier: Modifier = Modifier, size: Dp = 96.dp) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 108f
        fun p(x: Float, y: Float) = Offset(x * k, y * k)
        fun u(v: Float) = v * k
        val ballCentre = p(54f, 54f)
        val ballTopLeft = p(24f, 24f)
        val ballSize = Size(u(60f), u(60f))
        val lightCentre = p(44f, 36f)

        // Top half: green, lit from top-left, darker toward the band.
        drawArc(
            brush = Brush.radialGradient(*BallGreenStops.toTypedArray(), center = lightCentre, radius = u(42f)),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = ballTopLeft,
            size = ballSize,
        )
        // Bottom half: white with light grey shading toward the bottom.
        drawArc(
            brush = Brush.radialGradient(*BallWhiteStops.toTypedArray(), center = lightCentre, radius = u(50f)),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = ballTopLeft,
            size = ballSize,
        )

        // Centre band: the chord between y=50.5 and y=57.5, bounded by the ball's edge.
        val band = Path().apply {
            moveTo(u(24.2f), u(50.5f))
            lineTo(u(83.8f), u(50.5f))
            arcTo(Rect(ballTopLeft, ballSize), -6.7f, 13.4f, false)
            lineTo(u(24.2f), u(57.5f))
            arcTo(Rect(ballTopLeft, ballSize), 173.3f, 13.4f, false)
            close()
        }
        drawPath(band, BallBlack)

        // Soft specular highlight, top-left.
        drawArc(
            color = Color.White.copy(alpha = 0.55f),
            startAngle = 205f,
            sweepAngle = 20f,
            useCenter = false,
            topLeft = p(28f, 28f),
            size = Size(u(52f), u(52f)),
            style = Stroke(width = u(3f), cap = StrokeCap.Round),
        )

        // Outline.
        drawCircle(color = BallInk, radius = u(30f), center = ballCentre, style = Stroke(width = u(2.4f)))

        // Centre button: black ring, white core.
        drawCircle(color = BallBlack, radius = u(7.6f), center = ballCentre)
        drawCircle(color = Color.White, radius = u(5.2f), center = ballCentre)
        drawCircle(color = BallGrey, radius = u(3.2f), center = ballCentre, style = Stroke(width = u(1f)))

        // "SV" letters: dark outline underneath, white strokes on top.
        val letters = Path().apply {
            // S
            moveTo(u(49f), u(35.2f)); quadraticTo(u(49f), u(33f), u(46.2f), u(33f)); lineTo(u(42.8f), u(33f))
            quadraticTo(u(40f), u(33f), u(40f), u(36f)); quadraticTo(u(40f), u(39f), u(42.8f), u(39f))
            lineTo(u(46.2f), u(39f)); quadraticTo(u(49f), u(39f), u(49f), u(42f))
            quadraticTo(u(49f), u(45f), u(46.2f), u(45f)); lineTo(u(42.8f), u(45f))
            quadraticTo(u(40f), u(45f), u(40f), u(42.8f))
            // V
            moveTo(u(56f), u(33f)); lineTo(u(56f), u(39f)); lineTo(u(62f), u(45f))
            lineTo(u(68f), u(39f)); lineTo(u(68f), u(33f))
        }
        val joins = Stroke(width = u(6.6f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(letters, BallInk, style = joins)
        drawPath(
            letters,
            Color.White,
            style = Stroke(width = u(3.4f), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
