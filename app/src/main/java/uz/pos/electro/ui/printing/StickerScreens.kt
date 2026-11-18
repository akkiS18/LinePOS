package uz.pos.electro.ui.printing

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pos.electro.printing.BluetoothLabelPrinter
import uz.pos.electro.printing.LabelContent
import uz.pos.electro.printing.LabelPrinterSettings
import uz.pos.electro.printing.LabelRenderer
import uz.pos.electro.printing.LabelSize
import uz.pos.electro.printing.Tspl
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import java.util.Locale
import kotlin.math.floor

/** Qaysi tovarga stiker chiqariladi. */
data class StickerRequest(val name: String, val barcode: String, val price: Double, val stock: Double)

private val SAMPLE = StickerRequest("Avtomat 32A bir qutbli", "4780012300091", 42000.0, 1.0)

/**
 * Maket "Stiker chop etish" (desktopdagi BarcodePrintDialog kabi): jonli ko'rinish, nusxa soni
 * (1 / 5 / 10 / qoldiq), nom 1–2 qator, chap/markaz, Nomi/Shtrix-kod/Narx, sinov va chop etish.
 */
@Composable
fun StickerPrintDialog(request: StickerRequest, onDismiss: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val settings = remember { LabelPrinterSettings.get(context) }
    val changes by settings.changes.collectAsState()
    val size = remember(changes) { LabelSize.of(settings.sizeId) }
    val stockCopies = maxOf(1, floor(request.stock).toInt())
    var copies by remember { mutableIntStateOf(1) }
    var showName by remember { mutableStateOf(true) }
    var showBarcode by remember { mutableStateOf(request.barcode.isNotBlank()) }
    var showPrice by remember { mutableStateOf(true) }
    var printerOpen by remember { mutableStateOf(false) }
    val printer = rememberLabelPrint { printerOpen = true }

    val content = LabelContent(
        name = request.name, barcode = request.barcode, price = request.price,
        showName = showName, showBarcode = showBarcode && request.barcode.isNotBlank(), showPrice = showPrice,
        nameLines = settings.nameLines(size.id), nameCenter = settings.nameCenter(size.id)
    )

    FullScreen(onDismiss) {
        Header("Stiker chop etish", "${request.name} · qoldiq ${qty(request.stock)}", onDismiss) {
            PrinterPill(settings) { printerOpen = true }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LabelPreview(size, content, settings, changes)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nusxalar soni", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f))
                Stepper(copies.toString(), "Kamaytirish", "Ko'paytirish",
                    onMinus = { copies = maxOf(1, copies - 1) }, onPlus = { copies = minOf(9999, copies + 1) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "1", 5 to "5", 10 to "10", stockCopies to "Qoldiq: $stockCopies").forEach { (n, label) ->
                    Chip(label, copies == n, Modifier.weight(if (label.length > 3) 1.6f else 1f)) { copies = n }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Caption("Qatorlar")
                    LkSegmented(listOf(1, 2), settings.nameLines(size.id), { "$it qator" }, { settings.setNameLines(size.id, it) })
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Caption("Joylashuv")
                    LkSegmented(listOf(false, true), settings.nameCenter(size.id), { if (it) "Markaz" else "Chap" }, { settings.setNameCenter(size.id, it) })
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Caption("Stikerda ko'rsatish")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip((if (showName) "✓ " else "") + "Nomi", showName, Modifier.weight(1f)) { showName = !showName }
                    Chip((if (showBarcode) "✓ " else "") + "Shtrix-kod", showBarcode, Modifier.weight(1.3f),
                        enabled = request.barcode.isNotBlank()) { showBarcode = !showBarcode }
                    Chip((if (showPrice) "✓ " else "") + "Narx", showPrice, Modifier.weight(1f)) { showPrice = !showPrice }
                }
                if (request.barcode.isBlank()) Text("Tovarda shtrix-kod yo'q — formada \"Yaratish\" bilan qo'shish mumkin.", fontSize = 12.sp, color = lk.ink3)
            }

            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(lk.surface)
                    .border(1.dp, lk.line, RoundedCornerShape(14.dp)).clickable { printerOpen = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Printer va kalibrovka", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f))
                Text("${size.title} · nom ${mm(settings.nameOffset(size.id))} · umumiy ${mm(settings.offset(size.id))}", fontSize = 12.sp, color = lk.ink3)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = lk.ink3, modifier = Modifier.size(18.dp))
            }
        }
        BottomBar {
            OutlinedButton(
                onClick = { printer.print(size, content, 1) }, enabled = !printer.busy,
                shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, lk.strong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                modifier = Modifier.height(52.dp)
            ) { Text("Sinov (1 dona)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            Button(
                onClick = { printer.print(size, content, copies) }, enabled = !printer.busy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                if (printer.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = lk.onAccent)
                else Text("$copies ta chop etish", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (printerOpen) LabelPrinterDialog(onDismiss = { printerOpen = false })
}

/** Maket "Stiker printeri": juftlangan Bluetooth qurilmalar, o'lcham, surish (0,5 mm), oraliqni aniqlash, sinov. */
@Composable
fun LabelPrinterDialog(onDismiss: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val settings = remember { LabelPrinterSettings.get(context) }
    val changes by settings.changes.collectAsState()
    val size = remember(changes) { LabelSize.of(settings.sizeId) }
    var refresh by remember { mutableIntStateOf(0) }
    val permissionGranted = remember(refresh) { BluetoothLabelPrinter.hasPermission(context) }
    val enabled = remember(refresh) { BluetoothLabelPrinter.isEnabled(context) }
    val devices = remember(refresh, permissionGranted) { BluetoothLabelPrinter.pairedDevices(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val printer = rememberLabelPrint { }
    val scope = rememberCoroutineScope()

    // Telefon sozlamalarida juftlab qaytganda ro'yxat yangilansin.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    FullScreen(onDismiss) {
        Header("Stiker printeri", null, onDismiss) { }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card {
                when {
                    !permissionGranted -> Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Printerni topish uchun \"Yaqin qurilmalar\" (Bluetooth) ruxsati kerak.", fontSize = 14.sp, color = lk.ink2)
                        Button(
                            onClick = { BluetoothLabelPrinter.requiredPermission?.let { permission.launch(it) } },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Ruxsat berish", fontWeight = FontWeight.Bold) }
                    }
                    else -> {
                        if (!enabled) Text("Bluetooth o'chiq. Yoqing va printerni telefon bilan juftlang.",
                            fontSize = 14.sp, color = lk.warn, modifier = Modifier.padding(14.dp))
                        if (devices.isEmpty() && enabled) Text("Juftlangan qurilma yo'q. Printerni yoqib, pastdagi tugma orqali juftlang (PIN odatda 0000 yoki 1234).",
                            fontSize = 14.sp, color = lk.ink2, modifier = Modifier.padding(14.dp))
                        devices.forEach { d ->
                            val on = d.address == settings.address
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(if (on) lk.okSoft else lk.soft),
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Outlined.Bluetooth, null, tint = if (on) lk.ok else lk.ink2, modifier = Modifier.size(18.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(d.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (on) "Tanlangan · stiker printeri" else d.address, fontSize = 12.sp,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) lk.ok else lk.ink3)
                                }
                                if (on) OutlinedButton(
                                    onClick = { settings.setDevice(null, null) }, shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, lk.strong), colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink2),
                                    contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.height(36.dp)
                                ) { Text("Uzish", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                else Button(
                                    onClick = { settings.setDevice(d.address, d.name) }, shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                                    contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.height(36.dp)
                                ) { Text("Tanlash", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                            }
                            HorizontalDivider(thickness = 1.dp, color = lk.soft)
                        }
                    }
                }
                Text(
                    "Yangi printerni juftlash…", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                    modifier = Modifier.fillMaxWidth().clickable {
                        try { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) { }
                    }.padding(vertical = 14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            Text("Chek printeri alohida sozlanadi. Stiker printeri TSPL tilini tushunishi kerak (Xprinter XP-365B, XP-P323B va shunga o'xshash).",
                fontSize = 12.sp, lineHeight = 17.sp, color = lk.ink3)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Caption("Stiker o'lchami")
                LkSegmented(LabelSize.ALL, size, { it.title }, { settings.setSize(it.id) }, Modifier.fillMaxWidth())
            }

            Card {
                OffsetRow("Nomni surish", "Faqat nom qatori, o'ngga/chapga", settings.nameOffset(size.id)) { settings.setNameOffset(size.id, it) }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
                OffsetRow("Umumiy surish", "Butun stiker, o'ngga/chapga", settings.offset(size.id)) { settings.setOffset(size.id, it) }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Qog'oz oralig'i", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        Text("Printer stiker uzunligini o'zi o'lchaydi", fontSize = 12.sp, color = lk.ink3)
                    }
                    OutlinedButton(
                        onClick = {
                            val addr = settings.address
                            if (addr == null) Toast.makeText(context, "Avval printerni tanlang", Toast.LENGTH_SHORT).show()
                            else scope.launch {
                                val r = BluetoothLabelPrinter.send(context, addr, Tspl.GAP_DETECT)
                                Toast.makeText(context, if (r.isSuccess) "Printer oraliqni o'lchadi" else r.exceptionOrNull()?.message, Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, lk.strong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink2), modifier = Modifier.height(40.dp)
                    ) { Text("Aniqlash", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("180° aylantirish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        Text("Stiker teskari chiqsa yoqing", fontSize = 12.sp, color = lk.ink3)
                    }
                    Switch(
                        checked = settings.rotate180, onCheckedChange = { settings.setRotate180(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = lk.accent, checkedThumbColor = lk.onAccent)
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.soft).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Info, null, tint = lk.ink2, modifier = Modifier.size(18.dp))
                Text("Desktopdagi kabi: matn chetga yopishsa yoki kesilsa — surish qiymatini 0,5 mm qadam bilan o'zgartirib, sinov stikerini chiqaring.",
                    fontSize = 13.sp, lineHeight = 19.sp, color = lk.ink2)
            }
        }
        BottomBar {
            Button(
                onClick = {
                    printer.print(size, LabelContent(SAMPLE.name, SAMPLE.barcode, SAMPLE.price,
                        nameLines = settings.nameLines(size.id), nameCenter = settings.nameCenter(size.id)), 1)
                },
                enabled = !printer.busy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                if (printer.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = lk.onAccent)
                else Text("Sinov stikerini chop etish", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------- Umumiy qismlar ----------------

/** Chop etish holati: printer tanlanmagan bo'lsa [onNoPrinter], ruxsat bo'lmasa so'raydi. */
class LabelPrintState(private val start: (LabelSize, LabelContent, Int) -> Unit) {
    var busy by mutableStateOf(false)
    fun print(size: LabelSize, content: LabelContent, copies: Int) = start(size, content, copies)
}

@Composable
private fun rememberLabelPrint(onNoPrinter: () -> Unit): LabelPrintState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { LabelPrinterSettings.get(context) }
    var pending by remember { mutableStateOf<Triple<LabelSize, LabelContent, Int>?>(null) }
    lateinit var state: LabelPrintState

    fun run(size: LabelSize, content: LabelContent, copies: Int) {
        val addr = settings.address ?: run { onNoPrinter(); return }
        state.busy = true
        scope.launch {
            val bytes = withContext(Dispatchers.Default) { LabelRenderer.tspl(size, content, settings, copies) }
            val result = BluetoothLabelPrinter.send(context, addr, bytes)
            state.busy = false
            Toast.makeText(
                context,
                result.fold({ "$copies ta stiker printerga yuborildi" }, { it.message ?: "Chop etib bo'lmadi" }),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending
        pending = null
        if (granted && p != null) run(p.first, p.second, p.third)
        else if (!granted) Toast.makeText(context, "Bluetooth ruxsatisiz printerga ulanib bo'lmaydi", Toast.LENGTH_SHORT).show()
    }
    state = remember {
        LabelPrintState { size, content, copies ->
            if (settings.address == null) onNoPrinter()
            else if (!BluetoothLabelPrinter.hasPermission(context)) {
                pending = Triple(size, content, copies)
                BluetoothLabelPrinter.requiredPermission?.let { permission.launch(it) }
            } else run(size, content, copies)
        }
    }
    return state
}

@Composable
private fun LabelPreview(size: LabelSize, content: LabelContent, settings: LabelPrinterSettings, changes: Long) {
    val lk = MaterialTheme.lk
    val bitmap = remember(size, content, changes) {
        LabelRenderer.render(size, content, settings.offset(size.id), settings.nameOffset(size.id)).asImageBitmap()
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.soft).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("JONLI KO'RINISH · ${size.widthMm}×${size.heightMm} MM", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.ink3)
        Image(
            bitmap, contentDescription = "Stiker namunasi", filterQuality = FilterQuality.None,
            modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(0.72f)
                .aspectRatio(size.widthMm.toFloat() / size.heightMm)
                .clip(RoundedCornerShape(6.dp)).border(1.dp, lk.line, RoundedCornerShape(6.dp))
        )
    }
}

@Composable
private fun FullScreen(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val lk = MaterialTheme.lk
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(lk.bg).statusBarsPadding().navigationBarsPadding(), content = content)
    }
}

@Composable
private fun Header(title: String, sub: String?, onBack: () -> Unit, trailing: @Composable () -> Unit) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Orqaga", onClick = onBack),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Orqaga", tint = lk.ink) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            if (sub != null) Text(sub, fontSize = 12.sp, color = lk.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
    HorizontalDivider(thickness = 1.dp, color = lk.line)
}

@Composable
private fun PrinterPill(settings: LabelPrinterSettings, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    val name = settings.deviceName
    val (bg, fg) = if (name != null) lk.okSoft to lk.ok else lk.warnSoft to lk.warn
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(name ?: "Printer tanlanmagan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
    }
}

@Composable
private fun BottomBar(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val lk = MaterialTheme.lk
    HorizontalDivider(thickness = 1.dp, color = lk.line)
    Row(
        Modifier.fillMaxWidth().background(lk.surface).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    val lk = MaterialTheme.lk
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
private fun Caption(text: String) = Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.lk.ink2)

@Composable
private fun Chip(label: String, on: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(10.dp))
            .background(if (on && enabled) lk.accentSoft else lk.surface)
            .border(1.dp, if (on && enabled) lk.accent else lk.line, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = when { !enabled -> lk.ink3; on -> lk.accentInk; else -> lk.ink2 }, maxLines = 1)
    }
}

@Composable
private fun Stepper(value: String, minusLabel: String, plusLabel: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, lk.strong, RoundedCornerShape(10.dp)).background(lk.surface),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clickable(onClickLabel = minusLabel, onClick = onMinus), contentAlignment = Alignment.Center) {
            Text("−", fontSize = 20.sp, color = lk.ink)
        }
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 60.dp))
        Box(Modifier.size(44.dp).clickable(onClickLabel = plusLabel, onClick = onPlus), contentAlignment = Alignment.Center) {
            Text("+", fontSize = 20.sp, color = lk.ink)
        }
    }
}

@Composable
private fun OffsetRow(label: String, hint: String, value: Double, onChange: (Double) -> Unit) {
    val lk = MaterialTheme.lk
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
            Text(hint, fontSize = 12.sp, color = lk.ink3)
        }
        Stepper(mm(value), "$label: kamaytirish", "$label: oshirish",
            onMinus = { onChange(((value - 0.5) * 10).let { Math.round(it) / 10.0 }.coerceAtLeast(-10.0)) },
            onPlus = { onChange(((value + 0.5) * 10).let { Math.round(it) / 10.0 }.coerceAtMost(10.0)) })
    }
}

private fun mm(v: Double) = (if (v > 0.001) "+" else "") + String.format(Locale.US, "%.1f", v).replace('.', ',') + " mm"
private fun qty(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
