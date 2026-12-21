package com.savedex.app.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.SaveDexColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class SdIcon {
    Back,
    Add,
    Settings,
    Box,
    Bank,
    Save,
    History,
    Search,
    Check,
    Close,
    Edit,
    Trash,
    Swap,
    Download,
    Volume,
    Music,
    Screens,
    Star,
    Refresh,
    Left,
    Right,
    Copy,
    Pin,
    Medal,
    Move,
    Play,
}

@Composable
fun SdIconImage(
    icon: SdIcon,
    modifier: Modifier = Modifier,
    tint: Color = SaveDexColors.Ink,
) {
    Spacer(
        modifier = modifier
            .size(24.dp)
            .drawWithCache {
                val path = Path()
                val unit = (minOf(size.width, size.height) / 24f).coerceAtLeast(0.5f)
                val ox = (size.width - 24f * unit) * 0.5f
                val oy = (size.height - 24f * unit) * 0.5f
                val stroke = Stroke(
                    width = 2.15f * unit,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                val thinStroke = Stroke(
                    width = 1.85f * unit,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                onDrawBehind {
                    drawSdIcon(
                        icon = icon,
                        tint = tint,
                        path = path,
                        u = unit,
                        ox = ox,
                        oy = oy,
                        stroke = stroke,
                        thinStroke = thinStroke,
                    )
                }
            },
    )
}

private fun DrawScope.drawSdIcon(
    icon: SdIcon,
    tint: Color,
    path: Path,
    u: Float,
    ox: Float,
    oy: Float,
    stroke: Stroke,
    thinStroke: Stroke,
) {
    fun pt(x: Float, y: Float): Offset = Offset(ox + x * u, oy + y * u)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, s: Stroke = stroke) {
        drawLine(
            color = tint,
            start = pt(x1, y1),
            end = pt(x2, y2),
            strokeWidth = s.width,
            cap = StrokeCap.Round,
        )
    }

    path.reset()
    when (icon) {
        SdIcon.Back -> {
            line(19f, 12f, 5.5f, 12f)
            path.moveTo(ox + 11.2f * u, oy + 6.2f * u)
            path.lineTo(ox + 5.2f * u, oy + 12f * u)
            path.lineTo(ox + 11.2f * u, oy + 17.8f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Add -> {
            line(12f, 5.2f, 12f, 18.8f)
            line(5.2f, 12f, 18.8f, 12f)
        }

        SdIcon.Settings -> {
            val cx = 12f
            val cy = 12f
            drawCircle(tint, radius = 5.8f * u, center = pt(cx, cy), style = stroke)
            drawCircle(tint, radius = 2.1f * u, center = pt(cx, cy), style = thinStroke)
            for (i in 0 until 6) {
                val angle = (i * 60.0) * PI / 180.0
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                line(
                    cx + cosA * 6.4f,
                    cy + sinA * 6.4f,
                    cx + cosA * 9.0f,
                    cy + sinA * 9.0f,
                )
            }
        }

        SdIcon.Box -> {
            // Lid
            drawRoundRect(
                color = tint,
                topLeft = pt(3.5f, 5.0f),
                size = Size(17f * u, 4.4f * u),
                cornerRadius = CornerRadius(1.6f * u, 1.6f * u),
                style = stroke,
            )
            // Body
            path.moveTo(ox + 5.2f * u, oy + 9.4f * u)
            path.lineTo(ox + 5.2f * u, oy + 17.4f * u)
            path.quadraticTo(ox + 5.2f * u, oy + 19.2f * u, ox + 7.0f * u, oy + 19.2f * u)
            path.lineTo(ox + 17.0f * u, oy + 19.2f * u)
            path.quadraticTo(ox + 18.8f * u, oy + 19.2f * u, ox + 18.8f * u, oy + 17.4f * u)
            path.lineTo(ox + 18.8f * u, oy + 9.4f * u)
            drawPath(path, tint, style = stroke)
            // Recessed handle slot
            line(9.6f, 13.4f, 14.4f, 13.4f)
        }

        SdIcon.Bank -> {
            // Pediment roof
            path.moveTo(ox + 3.6f * u, oy + 9.6f * u)
            path.lineTo(ox + 12f * u, oy + 4.4f * u)
            path.lineTo(ox + 20.4f * u, oy + 9.6f * u)
            path.close()
            drawPath(path, tint, style = stroke)
            // Pillars
            line(6.8f, 10.6f, 6.8f, 16.4f)
            line(12f, 10.6f, 12f, 16.4f)
            line(17.2f, 10.6f, 17.2f, 16.4f)
            // Base plinth
            line(4.0f, 19.2f, 20.0f, 19.2f)
        }

        SdIcon.Save -> {
            path.moveTo(ox + 5.0f * u, oy + 6.6f * u)
            path.quadraticTo(ox + 5.0f * u, oy + 4.8f * u, ox + 6.8f * u, oy + 4.8f * u)
            path.lineTo(ox + 15.8f * u, oy + 4.8f * u)
            path.lineTo(ox + 19.2f * u, oy + 8.2f * u)
            path.lineTo(ox + 19.2f * u, oy + 17.4f * u)
            path.quadraticTo(ox + 19.2f * u, oy + 19.2f * u, ox + 17.4f * u, oy + 19.2f * u)
            path.lineTo(ox + 6.8f * u, oy + 19.2f * u)
            path.quadraticTo(ox + 5.0f * u, oy + 19.2f * u, ox + 5.0f * u, oy + 17.4f * u)
            path.close()
            drawPath(path, tint, style = stroke)
            // Top label slot
            drawRoundRect(
                color = tint,
                topLeft = pt(8.5f, 4.9f),
                size = Size(5.6f * u, 4.1f * u),
                cornerRadius = CornerRadius(1.0f * u, 1.0f * u),
                style = thinStroke,
            )
            // Bottom shutter
            drawRoundRect(
                color = tint,
                topLeft = pt(8.0f, 13.0f),
                size = Size(8.0f * u, 6.1f * u),
                cornerRadius = CornerRadius(1.4f * u, 1.4f * u),
                style = thinStroke,
            )
        }

        SdIcon.History -> {
            val rect = Rect(pt(4.8f, 4.8f), Size(14.4f * u, 14.4f * u))
            drawArc(
                color = tint,
                startAngle = -142f,
                sweepAngle = 292f,
                useCenter = false,
                topLeft = rect.topLeft,
                size = rect.size,
                style = stroke,
            )
            // Counter-clockwise arrowhead
            path.moveTo(ox + 4.8f * u, oy + 4.9f * u)
            path.lineTo(ox + 5.2f * u, oy + 9.2f * u)
            path.lineTo(ox + 9.4f * u, oy + 8.6f * u)
            drawPath(path, tint, style = stroke)
            // Clock hands
            path.reset()
            path.moveTo(ox + 12f * u, oy + 8.2f * u)
            path.lineTo(ox + 12f * u, oy + 12.2f * u)
            path.lineTo(ox + 14.9f * u, oy + 14.0f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Search -> {
            drawCircle(
                color = tint,
                radius = 5.7f * u,
                center = pt(10.5f, 10.5f),
                style = stroke,
            )
            line(14.8f, 14.8f, 19.3f, 19.3f)
        }

        SdIcon.Check -> {
            path.moveTo(ox + 5.0f * u, oy + 12.6f * u)
            path.lineTo(ox + 9.6f * u, oy + 17.2f * u)
            path.lineTo(ox + 19.0f * u, oy + 7.2f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Close -> {
            line(6.4f, 6.4f, 17.6f, 17.6f)
            line(17.6f, 6.4f, 6.4f, 17.6f)
        }

        SdIcon.Edit -> {
            path.moveTo(ox + 14.6f * u, oy + 5.2f * u)
            path.lineTo(ox + 18.8f * u, oy + 9.4f * u)
            path.lineTo(ox + 9.4f * u, oy + 18.8f * u)
            path.lineTo(ox + 4.8f * u, oy + 19.4f * u)
            path.lineTo(ox + 5.4f * u, oy + 14.8f * u)
            path.close()
            drawPath(path, tint, style = stroke)
            line(12.2f, 7.6f, 16.4f, 11.8f, thinStroke)
        }

        SdIcon.Trash -> {
            // Lid bar + arch handle
            line(4.5f, 7.2f, 19.5f, 7.2f)
            path.moveTo(ox + 9.1f * u, oy + 7.2f * u)
            path.lineTo(ox + 9.1f * u, oy + 5.6f * u)
            path.quadraticTo(ox + 9.1f * u, oy + 4.4f * u, ox + 10.5f * u, oy + 4.4f * u)
            path.lineTo(ox + 13.5f * u, oy + 4.4f * u)
            path.quadraticTo(ox + 14.9f * u, oy + 4.4f * u, ox + 14.9f * u, oy + 5.6f * u)
            path.lineTo(ox + 14.9f * u, oy + 7.2f * u)
            drawPath(path, tint, style = stroke)
            // Body
            path.reset()
            path.moveTo(ox + 6.4f * u, oy + 7.4f * u)
            path.lineTo(ox + 7.4f * u, oy + 17.6f * u)
            path.quadraticTo(ox + 7.6f * u, oy + 19.3f * u, ox + 9.2f * u, oy + 19.3f * u)
            path.lineTo(ox + 14.8f * u, oy + 19.3f * u)
            path.quadraticTo(ox + 16.4f * u, oy + 19.3f * u, ox + 16.6f * u, oy + 17.6f * u)
            path.lineTo(ox + 17.6f * u, oy + 7.4f * u)
            drawPath(path, tint, style = stroke)
            // Ribs
            line(10.3f, 11.2f, 10.5f, 15.8f, thinStroke)
            line(13.7f, 11.2f, 13.5f, 15.8f, thinStroke)
        }

        SdIcon.Swap -> {
            // Top arrow -> right
            line(5.2f, 8.6f, 18.6f, 8.6f)
            path.moveTo(ox + 14.8f * u, oy + 5.2f * u)
            path.lineTo(ox + 18.8f * u, oy + 8.6f * u)
            path.lineTo(ox + 14.8f * u, oy + 12.0f * u)
            drawPath(path, tint, style = stroke)
            // Bottom arrow -> left
            path.reset()
            line(18.8f, 15.6f, 5.4f, 15.6f)
            path.moveTo(ox + 9.2f * u, oy + 12.2f * u)
            path.lineTo(ox + 5.2f * u, oy + 15.6f * u)
            path.lineTo(ox + 9.2f * u, oy + 19.0f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Download -> {
            line(12f, 4.4f, 12f, 14.2f)
            path.moveTo(ox + 7.8f * u, oy + 10.4f * u)
            path.lineTo(ox + 12f * u, oy + 14.6f * u)
            path.lineTo(ox + 16.2f * u, oy + 10.4f * u)
            drawPath(path, tint, style = stroke)
            // Tray
            path.reset()
            path.moveTo(ox + 4.8f * u, oy + 15.2f * u)
            path.lineTo(ox + 4.8f * u, oy + 17.6f * u)
            path.quadraticTo(ox + 4.8f * u, oy + 19.2f * u, ox + 6.6f * u, oy + 19.2f * u)
            path.lineTo(ox + 17.4f * u, oy + 19.2f * u)
            path.quadraticTo(ox + 19.2f * u, oy + 19.2f * u, ox + 19.2f * u, oy + 17.6f * u)
            path.lineTo(ox + 19.2f * u, oy + 15.2f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Volume -> {
            path.moveTo(ox + 4.6f * u, oy + 9.8f * u)
            path.lineTo(ox + 8.0f * u, oy + 9.8f * u)
            path.lineTo(ox + 12.6f * u, oy + 5.8f * u)
            path.lineTo(ox + 12.6f * u, oy + 18.2f * u)
            path.lineTo(ox + 8.0f * u, oy + 14.2f * u)
            path.lineTo(ox + 4.6f * u, oy + 14.2f * u)
            path.close()
            drawPath(path, tint, style = stroke)
            // Acoustic waves
            drawArc(
                color = tint,
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = pt(12.2f, 8.6f),
                size = Size(5.6f * u, 6.8f * u),
                style = thinStroke,
            )
            drawArc(
                color = tint,
                startAngle = -48f,
                sweepAngle = 96f,
                useCenter = false,
                topLeft = pt(13.2f, 5.8f),
                size = Size(7.4f * u, 12.4f * u),
                style = thinStroke,
            )
        }

        SdIcon.Music -> {
            // Noteheads
            drawOval(
                color = tint,
                topLeft = pt(4.6f, 14.8f),
                size = Size(5.2f * u, 4.0f * u),
                style = Fill,
            )
            drawOval(
                color = tint,
                topLeft = pt(13.8f, 13.0f),
                size = Size(5.2f * u, 4.0f * u),
                style = Fill,
            )
            // Stems + slanted beam
            path.moveTo(ox + 9.2f * u, oy + 16.4f * u)
            path.lineTo(ox + 9.2f * u, oy + 6.8f * u)
            path.lineTo(ox + 18.4f * u, oy + 5.0f * u)
            path.lineTo(ox + 18.4f * u, oy + 14.6f * u)
            drawPath(path, tint, style = stroke)
            line(9.2f, 10.1f, 18.4f, 8.3f, thinStroke)
        }

        SdIcon.Screens -> {
            // Dual-screen clamshell silhouette
            drawRoundRect(
                color = tint,
                topLeft = pt(4.2f, 4.6f),
                size = Size(15.6f * u, 6.4f * u),
                cornerRadius = CornerRadius(1.8f * u, 1.8f * u),
                style = stroke,
            )
            drawRoundRect(
                color = tint,
                topLeft = pt(5.8f, 13.6f),
                size = Size(12.4f * u, 5.8f * u),
                cornerRadius = CornerRadius(1.8f * u, 1.8f * u),
                style = stroke,
            )
        }

        SdIcon.Star -> {
            val cx = 12f
            val cy = 12.2f
            val outer = 8.2f
            val inner = 3.7f
            for (i in 0 until 10) {
                val r = if ((i and 1) == 0) outer else inner
                val angle = (-90.0 + i * 36.0) * PI / 180.0
                val x = ox + (cx + cos(angle).toFloat() * r) * u
                val y = oy + (cy + sin(angle).toFloat() * r) * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, tint.copy(alpha = 0.22f), style = Fill)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Refresh -> {
            val rect = Rect(pt(4.8f, 4.8f), Size(14.4f * u, 14.4f * u))
            drawArc(
                color = tint,
                startAngle = -35f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = rect.topLeft,
                size = rect.size,
                style = stroke,
            )
            // Clockwise arrowhead
            path.moveTo(ox + 19.2f * u, oy + 4.8f * u)
            path.lineTo(ox + 18.8f * u, oy + 9.1f * u)
            path.lineTo(ox + 14.5f * u, oy + 8.6f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Left -> {
            path.moveTo(ox + 14.6f * u, oy + 6.0f * u)
            path.lineTo(ox + 8.6f * u, oy + 12f * u)
            path.lineTo(ox + 14.6f * u, oy + 18.0f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Play -> {
            path.moveTo(ox + 7.5f * u, oy + 4.8f * u)
            path.lineTo(ox + 19f * u, oy + 12f * u)
            path.lineTo(ox + 7.5f * u, oy + 19.2f * u)
            path.close()
            drawPath(path, tint, style = Fill)
            drawPath(path, tint, style = thinStroke)
        }

        SdIcon.Right -> {
            path.moveTo(ox + 9.4f * u, oy + 6.0f * u)
            path.lineTo(ox + 15.4f * u, oy + 12f * u)
            path.lineTo(ox + 9.4f * u, oy + 18.0f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Copy -> {
            drawRoundRect(
                color = tint,
                topLeft = pt(8.6f, 8.6f),
                size = Size(10.8f * u, 10.8f * u),
                cornerRadius = CornerRadius(2.2f * u, 2.2f * u),
                style = stroke,
            )
            path.moveTo(ox + 15.2f * u, oy + 5.6f * u)
            path.lineTo(ox + 15.2f * u, oy + 5.4f * u)
            path.quadraticTo(ox + 15.2f * u, oy + 4.6f * u, ox + 14.4f * u, oy + 4.6f * u)
            path.lineTo(ox + 6.6f * u, oy + 4.6f * u)
            path.quadraticTo(ox + 4.6f * u, oy + 4.6f * u, ox + 4.6f * u, oy + 6.6f * u)
            path.lineTo(ox + 4.6f * u, oy + 14.4f * u)
            path.quadraticTo(ox + 4.6f * u, oy + 15.2f * u, ox + 5.4f * u, oy + 15.2f * u)
            path.lineTo(ox + 5.6f * u, oy + 15.2f * u)
            drawPath(path, tint, style = stroke)
        }

        SdIcon.Pin -> {
            path.moveTo(ox + 12f * u, oy + 20.6f * u)
            path.cubicTo(ox + 12f * u, oy + 20.6f * u, ox + 5.2f * u, oy + 13.6f * u, ox + 5.2f * u, oy + 9.2f * u)
            path.cubicTo(ox + 5.2f * u, oy + 5.4f * u, ox + 8.2f * u, oy + 3.0f * u, ox + 12f * u, oy + 3.0f * u)
            path.cubicTo(ox + 15.8f * u, oy + 3.0f * u, ox + 18.8f * u, oy + 5.4f * u, ox + 18.8f * u, oy + 9.2f * u)
            path.cubicTo(ox + 18.8f * u, oy + 13.6f * u, ox + 12f * u, oy + 20.6f * u, ox + 12f * u, oy + 20.6f * u)
            path.close()
            drawPath(path, tint, style = stroke)
            drawCircle(tint, radius = 2.2f * u, center = pt(12f, 9.2f), style = thinStroke)
        }

        SdIcon.Medal -> {
            line(8.4f, 3.6f, 12f, 10.4f)
            line(15.6f, 3.6f, 12f, 10.4f)
            drawCircle(tint, radius = 5.2f * u, center = pt(12f, 15.2f), style = stroke)
            drawCircle(tint, radius = 1.5f * u, center = pt(12f, 15.2f), style = thinStroke)
        }

        SdIcon.Move -> {
            line(12f, 4.4f, 12f, 19.6f)
            line(4.4f, 12f, 19.6f, 12f)
            path.moveTo(ox + 9.2f * u, oy + 7.2f * u)
            path.lineTo(ox + 12f * u, oy + 4.4f * u)
            path.lineTo(ox + 14.8f * u, oy + 7.2f * u)
            path.moveTo(ox + 9.2f * u, oy + 16.8f * u)
            path.lineTo(ox + 12f * u, oy + 19.6f * u)
            path.lineTo(ox + 14.8f * u, oy + 16.8f * u)
            path.moveTo(ox + 7.2f * u, oy + 9.2f * u)
            path.lineTo(ox + 4.4f * u, oy + 12f * u)
            path.lineTo(ox + 7.2f * u, oy + 14.8f * u)
            path.moveTo(ox + 16.8f * u, oy + 9.2f * u)
            path.lineTo(ox + 19.6f * u, oy + 12f * u)
            path.lineTo(ox + 16.8f * u, oy + 14.8f * u)
            drawPath(path, tint, style = stroke)
        }
    }
}
