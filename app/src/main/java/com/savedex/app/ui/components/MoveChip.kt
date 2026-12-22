package com.savedex.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savedex.app.sprites.MoveType
import com.savedex.app.sprites.MoveTypeTable
import com.savedex.app.sprites.MoveTypes
import com.savedex.app.sprites.TypeSymbol
import com.savedex.app.ui.theme.SaveDexColors
import com.savedex.app.ui.theme.concentricRadius
import com.savedex.app.ui.theme.typeColor
import com.savedex.app.ui.theme.typeContentColor
import com.savedex.core.domain.Term
import com.savedex.core.domain.tr

/**
 * A move in the Movimientos list. Its type (in [generation], null for the current one) tints the chip and gives its
 * symbol. Until the table is read, or for a move it does not know, the chip is the plain glass cell.
 */
@Composable
fun MoveChip(
    name: String,
    generation: Int?,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val table by produceState<Map<String, MoveType>?>(null) { value = MoveTypeTable.load(context) }
    val type = table?.let { MoveTypes.typeOf(it, name, generation) }
    val cornerRadius = concentricRadius(GlassDefaults.PanelCorner, GlassDefaults.PanelPadding)

    if (type == null) {
        Text(
            text = Term.MOVE.of(name),
            style = MaterialTheme.typography.titleSmall,
            color = SaveDexColors.Ink,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
                .glassCell(cornerRadius)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        return
    }

    val base = typeColor(type)
    val content = typeContentColor(base)
    val top = lerp(base, Color.White, 0.16f)
    val shape = RoundedCornerShape(cornerRadius)

    Row(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, base)))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.45f), shape = shape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = tr("{0}, tipo {1}", Term.MOVE.of(name), Term.TYPE.of(type)) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TypeSymbol(type, size = 20.dp) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(content.copy(alpha = 0.85f)),
            )
        }
        Text(
            text = Term.MOVE.of(name),
            style = MaterialTheme.typography.titleSmall,
            color = content,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
