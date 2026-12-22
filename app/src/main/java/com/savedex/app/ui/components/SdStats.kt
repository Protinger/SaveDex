package com.savedex.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.sprites.TypeSymbol
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.typeColor
import com.savedex.app.ui.theme.typeContentColor
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr

@Composable
fun TypeChip(
    typeName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val base = typeColor(typeName)
    val content = typeContentColor(base)
    val top = lerp(base, Color.White, 0.16f)
    val shape = CircleShape

    Row(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, base)))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.45f), shape = shape)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 2.dp else 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = tr("Tipo {0}", Term.TYPE.of(typeName)) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!compact) {
            // The coloured dot stays until the official symbol is loaded (or when it is offline).
            TypeSymbol(typeName, size = 22.dp) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(content.copy(alpha = 0.85f)),
                )
            }
        }
        Text(
            text = Term.TYPE.of(typeName),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatBar(
    label: String,
    value: Int,
    max: Int,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val safeMax = max.coerceAtLeast(1)
    val safeValue = value.coerceIn(0, safeMax)
    val target = safeValue.toFloat() / safeMax.toFloat()
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduceMotion) {
            snap<Float>()
        } else {
            spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
        },
        label = "sd_stat_fill",
    )
    val trackShape = CircleShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = tr("{0}: {1} de {2}", label, safeValue, safeMax)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = SaveDexColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(96.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(trackShape)
                .background(SaveDexColors.Ink.copy(alpha = 0.16f))
                .border(width = 1.dp, color = Color.White.copy(alpha = 0.55f), shape = trackShape)
                .drawBehind {
                    // Fraction is clamped here: a spring may overshoot the target slightly.
                    val f = fraction.coerceIn(0f, 1f)
                    val fillWidth = size.width * f
                    if (fillWidth > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(SaveDexColors.Primary, SaveDexColors.Mint, SaveDexColors.Lime),
                                startX = 0f,
                                endX = size.width,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fillWidth, size.height),
                            cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f),
                        )
                    }
                },
        )
        Text(
            text = safeValue.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = SaveDexColors.Ink,
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp),
        )
    }
}
