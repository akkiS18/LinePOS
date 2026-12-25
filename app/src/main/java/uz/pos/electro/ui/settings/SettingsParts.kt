package uz.pos.electro.ui.settings

import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.ui.theme.lk

/** Maket "Sozlamalar": ro'yxat bo'limlari va ichki sahifalar. */
internal enum class SettingsPage { HOME, PASSWORD, TELEGRAM, SYNC, HELP, DEBTS }

@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val lk = MaterialTheme.lk
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.ink3, modifier = Modifier.padding(start = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp)),
            content = content
        )
    }
}

@Composable
internal fun SettingsRow(icon: ImageVector, label: String, sub: String, subColor: Color = MaterialTheme.lk.ink3, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(lk.accentSoft), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
            Text(sub, fontSize = 13.sp, color = subColor)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = lk.ink3)
    }
}

@Composable
internal fun SettingsSubPage(
    title: String,
    onBack: () -> Unit,
    bottomBar: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val lk = MaterialTheme.lk
    Column(Modifier.fillMaxSize().background(lk.bg)) {
        Row(
            Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Orqaga", onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink)
            }
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)
                .then(if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            content()
            Spacer(Modifier.height(16.dp))
        }
        if (bottomBar != null) {
            HorizontalDivider(thickness = 1.dp, color = lk.line)
            Row(
                Modifier.fillMaxWidth().background(lk.surface).padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = bottomBar
            )
        }
    }
}

/** Rangli fonli izoh qatori (maketdagi ma'lumot va ogohlantirish bloklari). */
@Composable
internal fun SettingsNote(icon: ImageVector, text: String, tint: Color, bg: Color, border: Color? = null) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(14.dp)) else Modifier)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, fontSize = 14.sp, lineHeight = 21.sp, color = lk.ink2, modifier = Modifier.weight(1f))
    }
}

/** Bog'lanish qatori: bosilsa ochadi (qo'ng'iroq / Telegram), o'ngda nusxalash tugmasi. */
@Composable
internal fun SettingsContactRow(icon: ImageVector, label: String, value: String, onOpen: () -> Unit, onCopy: () -> Unit) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClickLabel = "$label: ochish", onClick = onOpen)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(lk.accentSoft), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp, color = lk.ink3)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
        }
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "$label: nusxalash", onClick = onCopy),
            contentAlignment = Alignment.Center
        ) { Icon(androidx.compose.material.icons.Icons.Outlined.ContentCopy, contentDescription = "Nusxalash", tint = lk.ink2, modifier = Modifier.size(20.dp)) }
    }
}
