package uz.pos.electro.ui.licensing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import uz.pos.electro.ui.theme.lk

/**
 * Maket "25 · Admin PIN": qulf belgisi, nuqtalar, 3×4 raqam paneli.
 * Uzunlik o'zgaruvchan (kamida [minLength]) — shuning uchun pastki chapdagi ✓ bilan tasdiqlanadi.
 */
@Composable
fun PinPadScreen(
    pin: String,
    onPinChange: (String) -> Unit,
    title: String,
    subtitle: String,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    busy: Boolean = false,
    error: String? = null,
    forgotLabel: String? = "PIN esdan chiqdimi?",
    onForgot: () -> Unit = {},
    minLength: Int = 4,
    maxLength: Int = 12
) {
    Dialog(
        onDismissRequest = { if (!busy) onBack() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)
    ) {
        val lk = MaterialTheme.lk
        Column(Modifier.fillMaxSize().background(lk.bg).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 10.dp)) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = !busy, onClickLabel = "Orqaga", onClick = onBack),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink) }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(lk.accentSoft), contentAlignment = Alignment.Center) {
                    if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = lk.accentInk)
                    else Icon(Icons.Outlined.Lock, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(30.dp))
                }
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = lk.ink, textAlign = TextAlign.Center)
                Text(subtitle, fontSize = 14.sp, lineHeight = 21.sp, color = lk.ink2, textAlign = TextAlign.Center)
                val dots = maxOf(minLength, pin.length)
                Row(
                    Modifier.padding(top = 18.dp, bottom = 6.dp)
                        .semantics { contentDescription = "${pin.length} ta raqam kiritildi" },
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    repeat(dots) { i ->
                        val filled = i < pin.length
                        Box(
                            Modifier.size(16.dp).clip(CircleShape)
                                .then(
                                    if (filled) Modifier.background(if (error != null) lk.bad else lk.accentInk)
                                    else Modifier.border(2.dp, lk.strong, CircleShape)
                                )
                        )
                    }
                }
                Text(
                    error ?: " ", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            Spacer(Modifier.weight(1f))

            val canSubmit = pin.length >= minLength && !busy
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "OK", "0", "DEL")
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                keys.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { k ->
                            val mod = Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(18.dp))
                            when (k) {
                                "OK" -> Box(
                                    mod.background(if (canSubmit) lk.accent else androidx.compose.ui.graphics.Color.Transparent)
                                        .semantics { role = Role.Button; contentDescription = "Tasdiqlash" }
                                        .clickable(enabled = canSubmit, onClick = onSubmit),
                                    contentAlignment = Alignment.Center
                                ) { if (canSubmit) Icon(Icons.Outlined.Check, contentDescription = null, tint = lk.onAccent, modifier = Modifier.size(28.dp)) }
                                "DEL" -> Box(
                                    mod.semantics { role = Role.Button; contentDescription = "O'chirish" }
                                        .clickable(enabled = pin.isNotEmpty() && !busy) { onPinChange(pin.dropLast(1)) },
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = lk.ink, modifier = Modifier.size(26.dp)) }
                                else -> Box(
                                    mod.background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(18.dp))
                                        .clickable(enabled = !busy && pin.length < maxLength) { onPinChange(pin + k) },
                                    contentAlignment = Alignment.Center
                                ) { Text(k, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
                if (forgotLabel != null) {
                    Box(
                        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy, onClick = onForgot)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(forgotLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk) }
                }
            }
        }
    }
}
