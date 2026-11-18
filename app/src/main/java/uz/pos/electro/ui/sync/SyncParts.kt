package uz.pos.electro.ui.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.pos.electro.data.sync.LiveSyncStatus
import uz.pos.electro.data.sync.LocalSyncManager
import uz.pos.electro.data.sync.SyncLogEntry
import uz.pos.electro.data.sync.SyncLogKind
import uz.pos.electro.ui.theme.lk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rangli kvadrat ichidagi belgi (maketdagi 48 dp ikonka qutisi). */
@Composable
internal fun IconTile(icon: ImageVector, bg: Color, fg: Color, size: Int = 48, busy: Boolean = false) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.29f).dp)).background(bg), contentAlignment = Alignment.Center) {
        if (busy) CircularProgressIndicator(Modifier.size((size / 2).dp), strokeWidth = 2.dp, color = fg)
        else Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size((size / 2).dp))
    }
}

/**
 * Maket "34 · Qaysi tahrir saqlansin": ziddiyat bo'lsa ko'rinadi. Mantiq o'zgarmagan —
 * `resolveConflicts(true)` telefon tahririni, `false` kompyuter tahririni saqlaydi.
 */
@Composable
fun SyncConflictCard(syncManager: LocalSyncManager) {
    val lk = MaterialTheme.lk
    val hasConflict by syncManager.hasConflict.collectAsState()
    if (!hasConflict) return
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface)
            .border(2.dp, lk.warn, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Outlined.WarningAmber, lk.warnSoft, lk.warn, busy = busy)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Qaysi tahrir saqlansin?", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text("Sinxron to'xtab turibdi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.warn)
            }
        }
        Text(
            "Bir xil yozuv telefonda ham, kompyuterda ham o'zgartirilgan. Tanlov hamma shunday yozuvlarga birdan qo'llanadi.",
            fontSize = 14.sp, lineHeight = 21.sp, color = lk.ink2
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true to ("Telefon" to Icons.Outlined.PhoneAndroid), false to ("Kompyuter" to Icons.Outlined.Computer)).forEach { (keepLocal, v) ->
                Column(
                    Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(12.dp)).background(lk.surface)
                        .border(1.dp, lk.strong, RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy, onClickLabel = "${v.first} tahririni saqlash") {
                            busy = true
                            scope.launch { try { syncManager.resolveConflicts(keepLocal) } finally { busy = false } }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Icon(v.second, contentDescription = null, tint = lk.ink2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(v.first, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                }
            }
        }
    }
}

/** Maket "23 · Wi‑Fi sinxron" holat kartasi: kompyuter, holat, oxirgi sinxron, navbat, tovar/rasm, "Hozir sinxronlash". */
@Composable
fun SyncStatusCard(
    syncManager: LocalSyncManager,
    productCount: Int,
    photoCount: Int,
    syncing: Boolean,
    onSyncNow: () -> Unit,
    onConnect: () -> Unit
) {
    val lk = MaterialTheme.lk
    val status by syncManager.liveSyncStatus.collectAsState()
    val pending by syncManager.pendingCount.collectAsState()
    val lastSync by syncManager.lastSyncAt.collectAsState()
    val url = syncManager.getServerUrl()
    val paired = !url.isNullOrBlank()
    val host = url?.removePrefix("http://")?.removePrefix("https://")?.trimEnd('/')

    val (border, tileBg, tileFg, icon) = when {
        !paired -> Quad(lk.line, lk.soft, lk.ink2, Icons.Outlined.Computer)
        status == LiveSyncStatus.CONNECTED -> Quad(lk.okLine, lk.okSoft, lk.ok, Icons.Outlined.CheckCircle)
        status == LiveSyncStatus.OFFLINE -> Quad(lk.line, lk.soft, lk.ink2, Icons.Outlined.WifiOff)
        else -> Quad(lk.warn, lk.warnSoft, lk.warn, Icons.Outlined.Wifi)
    }
    val sub = when {
        !paired -> "Ulanmagan"
        status == LiveSyncStatus.CONNECTED -> "Ulangan · $host"
        status == LiveSyncStatus.CONNECTING -> "Ulanmoqda… · $host"
        status == LiveSyncStatus.CONFLICT -> "Tahrirni tanlang · $host"
        else -> "Aloqa yo'q · $host"
    }
    val subColor = when {
        !paired || status == LiveSyncStatus.OFFLINE -> lk.ink3
        status == LiveSyncStatus.CONNECTED -> lk.ok
        else -> lk.warn
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface)
            .border(1.dp, border, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, tileBg, tileFg, busy = paired && status == LiveSyncStatus.CONNECTING)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Kompyuter", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text(sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (paired) {
            HorizontalDivider(thickness = 1.dp, color = lk.soft)
            Row {
                Stat("Oxirgi sinxron", if (lastSync == 0L) "—" else ago(lastSync), Modifier.weight(1f))
                Stat("Yuborilmagan", "$pending amal", Modifier.weight(1f))
                Stat("Tovarlar · rasm", "$productCount · $photoCount", Modifier.weight(1f))
            }
        }
        Button(
            onClick = if (paired) onSyncNow else onConnect,
            enabled = !syncing,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            if (syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = lk.onAccent)
            else Text(if (paired) "Hozir sinxronlash" else "Kompyuterga ulash", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class Quad(val a: Color, val b: Color, val c: Color, val d: ImageVector)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    val lk = MaterialTheme.lk
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = lk.ink3, maxLines = 1)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.ink, maxLines = 1)
    }
}

/** Maket "Jurnal": sinxron voqealari (ilova ochiq turgan vaqt uchun). */
@Composable
fun SyncJournalCard(entries: List<SyncLogEntry>) {
    val lk = MaterialTheme.lk
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))
    ) {
        if (entries.isEmpty()) {
            Text("Hozircha voqea yo'q", fontSize = 14.sp, color = lk.ink3, modifier = Modifier.padding(14.dp))
        }
        entries.take(12).forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(thickness = 1.dp, color = lk.soft)
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(10.dp).clip(CircleShape).background(
                        when (e.kind) { SyncLogKind.OK -> lk.ok; SyncLogKind.INFO -> lk.accentInk; SyncLogKind.WARN -> lk.warn }
                    )
                )
                Spacer(Modifier.width(12.dp))
                Text(e.text, fontSize = 14.sp, color = lk.ink, modifier = Modifier.weight(1f))
                Text(fmt.format(Date(e.time)), fontSize = 12.sp, color = lk.ink3)
            }
        }
    }
}

private fun ago(t: Long): String {
    val s = (System.currentTimeMillis() - t) / 1000
    return when {
        s < 10 -> "hozirgina"
        s < 60 -> "$s soniya oldin"
        s < 3600 -> "${s / 60} daq oldin"
        else -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))
    }
}
