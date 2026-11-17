package uz.pos.electro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.ui.theme.lk

/**
 * Maketdagi "bittadan tanlov" segmenti (Tizim / Yorug' / Qorong'i, 58 / 80 mm, so'm / %).
 * Kulrang yo'lak ichida tanlangan variant oq "kartochka" bo'lib ko'tariladi.
 */
@Composable
fun <T> LkSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp
) {
    val lk = MaterialTheme.lk
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(lk.soft)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = height)
                    .then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(9.dp)) else Modifier)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) lk.surface else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(option),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (on) lk.accentInk else lk.ink2,
                    maxLines = 1
                )
            }
        }
    }
}

/** Bo'lim sarlavhasi: kichik, katta harfli, kulrang (maketdagi "DO'KON", "MA'LUMOTLAR"). */
@Composable
fun LkSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.lk.ink3,
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp)
    )
}
