package uz.pos.electro.ui.sync

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import uz.pos.electro.data.sync.LiveSyncStatus
import uz.pos.electro.data.sync.LocalSyncManager
import uz.pos.electro.data.sync.ServerChangedException
import uz.pos.electro.scanner.CameraScannerDialog
import uz.pos.electro.ui.theme.lk

/**
 * Maket "32 · Kompyuterga ulash". Ulanish tartibi va tekshiruvlari avvalgidek:
 * QR (JSON) yoki IP + 8 xonali kod → pairDesktop, faqat IP → pingDesktop; boshqa kompyuter bo'lsa tasdiq so'raladi.
 */
@Composable
fun WifiSyncDialog(
    syncManager: LocalSyncManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var serverUrl by remember { mutableStateOf(syncManager.getServerUrl() ?: "") }
    var pairingCode by remember { mutableStateOf("") }
    val pendingCount by syncManager.pendingCount.collectAsState()
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var isConnected by remember { mutableStateOf(false) }
    var isScannerOpen by remember { mutableStateOf(false) }
    var pendingRePair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isUnlinkDialogOpen by remember { mutableStateOf(false) }

    val liveStatus by syncManager.liveSyncStatus.collectAsState()

    fun testAndConnect(urlToTest: String) {
        if (urlToTest.isBlank()) {
            statusText = "Server IP manzilini kiriting"
            return
        }
        val normalized = runCatching { LocalSyncManager.normalizeUrl(urlToTest) }.getOrElse {
            statusText = it.message ?: "IP noto‘g‘ri"
            return
        }
        serverUrl = normalized

        scope.launch {
            isLoading = true
            statusText = "Ulanish tekshirilmoqda..."
            val res = if (urlToTest.trim().startsWith("{") || pairingCode.isNotBlank())
                syncManager.pairDesktop(urlToTest, pairingCode) else syncManager.pingDesktop(normalized)
            if (res.isSuccess) {
                pairingCode = ""
                statusText = "Bog'landi. Sinxronlashtirilmoqda..."
                syncManager.restartLiveSyncEngine()
                val syncRes = syncManager.syncWithDesktop()
                isLoading = false
                if (syncRes.isSuccess) {
                    statusText = "Jonli aloqa o'rnatildi"
                    Toast.makeText(context, "Kompyuter bilan jonli aloqa o'rnatildi", Toast.LENGTH_SHORT).show()
                } else {
                    val syncErr = syncRes.exceptionOrNull()?.message ?: "Sinxron xatosi"
                    statusText = "Ulandi, lekin: $syncErr"
                }
            } else {
                isLoading = false
                val err = res.exceptionOrNull()
                if (err is ServerChangedException) {
                    pendingRePair = Pair(urlToTest, pairingCode)
                    statusText = "Boshqa kompyuter aniqlandi. Tasdiqlash kutilmoqda."
                } else {
                    val rawMsg = err?.message ?: "Qurilmalar bir xil Wi-Fi tarmog'ida bo'lishi kerak"
                    statusText = if (rawMsg.contains("Kompyuter bazasi almashgan")) {
                        "Kompyuter bazasi yangilangan. Kompyuterdagi QR kodni skanerlang."
                    } else {
                        "Ulanib bo'lmadi: $rawMsg"
                    }
                }
            }
        }
    }

    if (isScannerOpen) {
        CameraScannerDialog(
            onDismissRequest = { isScannerOpen = false },
            onBarcodeScanned = { scannedValue ->
                isScannerOpen = false
                testAndConnect(scannedValue)
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        val lk = MaterialTheme.lk
        val isCurrentlyLive = liveStatus == LiveSyncStatus.CONNECTED
        val busy = liveStatus == LiveSyncStatus.CONNECTING || isLoading
        var manualOpen by remember { mutableStateOf(true) }

        Column(Modifier.fillMaxSize().background(lk.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
            // ---- Sarlavha ----
            Row(
                Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Orqaga", onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink) }
                Text("Kompyuterga ulash", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(thickness = 1.dp, color = lk.line)

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ---- Holat kartasi ----
                val border = when {
                    isCurrentlyLive -> lk.okLine
                    busy || liveStatus == LiveSyncStatus.CONFLICT -> lk.warn
                    else -> lk.line
                }
                val tileBg = when {
                    isCurrentlyLive -> lk.okSoft
                    busy || liveStatus == LiveSyncStatus.CONFLICT -> lk.warnSoft
                    else -> lk.soft
                }
                val tileFg = when {
                    isCurrentlyLive -> lk.ok
                    busy || liveStatus == LiveSyncStatus.CONFLICT -> lk.warn
                    else -> lk.ink2
                }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface)
                        .border(1.dp, border, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(if (isCurrentlyLive) Icons.Outlined.CheckCircle else Icons.Outlined.Computer, tileBg, tileFg, busy = busy)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                when {
                                    isCurrentlyLive -> "Ulangan"
                                    liveStatus == LiveSyncStatus.CONFLICT -> "Tahrirni tanlang"
                                    busy -> "Ulanmoqda…"
                                    serverUrl.isBlank() -> "Ulanmagan"
                                    else -> "Aloqa yo'q"
                                },
                                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink
                            )
                            if (serverUrl.isNotBlank()) Text(
                                serverUrl.removePrefix("http://").trimEnd('/') + if (pendingCount > 0) " · navbatda $pendingCount" else "",
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (isCurrentlyLive) lk.ok else lk.ink3
                            )
                        }
                        if (syncManager.getServerUrl() != null || serverUrl.isNotBlank()) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Aloqani uzish") { isUnlinkDialogOpen = true },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Outlined.LinkOff, contentDescription = "Aloqani uzish", tint = lk.bad, modifier = Modifier.size(22.dp)) }
                        }
                    }
                    if (!isCurrentlyLive && statusText.isNotBlank()) {
                        Text(statusText, fontSize = 13.sp, lineHeight = 19.sp, color = if (busy) lk.ink2 else lk.bad)
                    }
                }

                // ---- Ziddiyat (faqat bo'lsa) ----
                SyncConflictCard(syncManager)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(Modifier.weight(1f), thickness = 1.dp, color = lk.line)
                    Text(if (serverUrl.isBlank()) "Ulash usuli" else "Qayta ulash", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lk.ink3)
                    HorizontalDivider(Modifier.weight(1f), thickness = 1.dp, color = lk.line)
                }

                // ---- 1 · QR ----
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(lk.surface)
                        .border(1.dp, lk.line, RoundedCornerShape(16.dp))
                        .clickable(enabled = !isLoading, onClickLabel = "QR kodni skanerlash") { isScannerOpen = true }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconTile(Icons.Outlined.QrCodeScanner, lk.accentSoft, lk.accentInk, size = 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("1 · QR kodni skanerlash", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        Text("Kompyuter › Sozlamalar › Wi‑Fi sinxron", fontSize = 13.sp, color = lk.ink3)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = lk.ink3, modifier = Modifier.size(18.dp))
                }

                // ---- 2 · Qo'lda ulash ----
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface)
                        .border(1.dp, lk.line, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { manualOpen = !manualOpen }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("2 · Qo'lda ulash", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            Text("IP manzil va 8 xonali kod", fontSize = 13.sp, color = lk.ink3)
                        }
                        Icon(
                            if (manualOpen) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = if (manualOpen) "Yopish" else "Ochish", tint = lk.ink3
                        )
                    }
                    if (manualOpen) Column(
                        Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FieldLabel("Kompyuter IP")
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it; isConnected = false },
                            placeholder = { Text("192.168.1.5:8080", color = lk.ink3, fontFamily = FontFamily.Monospace) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, color = lk.ink),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(12.dp), colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FieldLabel("Ulanish kodi")
                        OutlinedTextField(
                            value = pairingCode,
                            onValueChange = { pairingCode = it },
                            placeholder = { Text("8 xonali kod", color = lk.ink3) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 3.sp, color = lk.ink),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp), colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(2.dp))
                        val canConnect = !isLoading && serverUrl.isNotBlank()
                        OutlinedButton(
                            onClick = { testAndConnect(serverUrl) },
                            enabled = canConnect,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (canConnect) lk.accent else lk.line),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.accentInk, disabledContentColor = lk.ink3),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(strokeWidth = 2.dp, color = lk.accentInk, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Bog'lanmoqda…", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Text("Bog'lanish", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Text(
                    "Telefon va kompyuter bitta Wi‑Fi tarmog'ida bo'lishi kerak. Internet shart emas. Avval ulangan kompyuter boshqa IP olsa, telefon uni o'zi qayta topadi.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = lk.ink3
                )
            }
        }

        if (pendingRePair != null) {
            AlertDialog(
                containerColor = lk.surface,
                onDismissRequest = { pendingRePair = null },
                title = { Text("Yangi kompyuterga ulash", fontWeight = FontWeight.Bold, color = lk.ink) },
                text = {
                    Text(
                        text = "Telefon avval boshqa kompyuter bazasiga ulangan edi. Yangi kompyuterga qayta bog'lanishni tasdiqlaysizmi?\n\nBarcha tovarlar va ma'lumotlar saqlanadi.",
                        color = lk.ink2
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val target = pendingRePair!!
                            pendingRePair = null
                            scope.launch {
                                isLoading = true
                                statusText = "Yangi kompyuterga bog'lanmoqda..."
                                val res = syncManager.pairDesktop(target.first, target.second, force = true)
                                isLoading = false
                                if (res.isSuccess) {
                                    isConnected = true
                                    pairingCode = ""
                                    statusText = "Bog'landi"
                                    syncManager.restartLiveSyncEngine()
                                    Toast.makeText(context, "Kompyuter bilan jonli aloqa o'rnatildi", Toast.LENGTH_SHORT).show()
                                } else {
                                    isConnected = false
                                    statusText = "Xatolik: ${res.exceptionOrNull()?.message}"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent)
                    ) {
                        Text("Ha, bog'lash", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRePair = null }) {
                        Text("Bekor qilish", color = lk.ink2)
                    }
                }
            )
        }

        if (isUnlinkDialogOpen) {
            AlertDialog(
                containerColor = lk.surface,
                onDismissRequest = { isUnlinkDialogOpen = false },
                title = { Text("Kompyuterdan uzish", fontWeight = FontWeight.Bold, color = lk.bad) },
                text = {
                    Text(
                        text = "Hozirgi kompyuter bilan aloqani uzmoqchimisiz?\n\nTelefon xotirasi tozalangan holda yangi kompyuterga ulanishga tayyor bo'ladi (tovarlar va savdolar o'chirilmaydi).",
                        color = lk.ink2
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            isUnlinkDialogOpen = false
                            scope.launch {
                                syncManager.unlinkDesktop()
                                serverUrl = ""
                                isConnected = false
                                statusText = "Kompyuter bilan aloqa uzildi."
                                Toast.makeText(context, "Aloqa uzildi", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = lk.bad, contentColor = Color.White)
                    ) {
                        Text("Ha, uzish", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { isUnlinkDialogOpen = false }) {
                        Text("Bekor qilish", color = lk.ink2)
                    }
                }
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) =
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.lk.ink2)

@Composable
private fun fieldColors() = MaterialTheme.lk.let { lk ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
        focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface,
        cursorColor = lk.accent, focusedTextColor = lk.ink, unfocusedTextColor = lk.ink
    )
}
