package uz.pos.electro.ui.printing

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pos.electro.data.model.PaymentType
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.printing.BluetoothPrinter
import uz.pos.electro.printing.LabelPrinterSettings
import uz.pos.electro.printing.ReceiptData
import uz.pos.electro.printing.ReceiptItem
import uz.pos.electro.printing.ReceiptLayout
import uz.pos.electro.printing.ReceiptPrinterSettings
import uz.pos.electro.printing.ReceiptRenderer
import uz.pos.electro.ui.cashier.CompletedSaleState
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import java.util.Locale

/** Savdo natijasidan chek ma'lumoti. Narx chegirmagacha ko'rsatiladi, chegirma alohida qator. */
fun CompletedSaleState.toReceipt(): ReceiptData {
    val rows = items.map { it ->
        val unit = when (it.product.unitType) { UnitType.METR -> " m"; UnitType.KG -> " kg"; UnitType.DONA -> "" }
        val q = if (it.quantity % 1.0 == 0.0) it.quantity.toLong().toString()
            else String.format(Locale.US, "%.3f", it.quantity).trimEnd('0').trimEnd('.')
        ReceiptItem(it.product.name, q + unit, maxOf(it.basePrice, it.priceAtSale), it.lineSubtotal)
    }
    val discount = (rows.sumOf { it.lineTotal } - totalAmount).coerceAtLeast(0.0)
    val pays = ArrayList<Pair<String, Double>>()
    var title: String? = null
    val notes = ArrayList<Pair<String, String>>()
    when (paymentType) {
        PaymentType.CASH -> pays += "Naqd" to totalAmount
        PaymentType.CARD -> pays += "Karta" to totalAmount
        PaymentType.SPLIT -> { pays += "Naqd" to cashAmount; pays += "Karta" to cardAmount }
        PaymentType.DEBT -> {
            title = "NASIYA"
            customerName?.takeIf { it.isNotBlank() }?.let { notes += "Mijoz" to it }
            if (cashAmount > 0) pays += "Naqd (oldindan)" to cashAmount
            if (cardAmount > 0) pays += "Karta (oldindan)" to cardAmount
            pays += "Qarzga" to (totalAmount - cashAmount - cardAmount).coerceAtLeast(0.0)
        }
        else -> Unit
    }
    if (taxAmount >= 0.5) pays += "Karta xizmat haqi" to taxAmount
    return ReceiptData(receiptNumber.take(14), timestamp, rows, discount, totalAmount, pays, title, notes)
}

/** Chek chop etish holati. Printer tanlanmagan bo'lsa [onNoPrinter]; ruxsat yo'q bo'lsa so'raydi. */
class ReceiptPrintState(private val start: (ReceiptData, Int) -> Unit) {
    var busy by mutableStateOf(false)
    fun print(data: ReceiptData, copies: Int = 1) = start(data, copies)
}

@Composable
fun rememberReceiptPrint(onNoPrinter: () -> Unit): ReceiptPrintState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { ReceiptPrinterSettings.get(context) }
    var pending by remember { mutableStateOf<Pair<ReceiptData, Int>?>(null) }
    lateinit var state: ReceiptPrintState

    fun run(data: ReceiptData, copies: Int) {
        val addr = settings.address ?: run { onNoPrinter(); return }
        state.busy = true
        scope.launch {
            val style = settings.style()
            val bytes = withContext(Dispatchers.Default) {
                ReceiptRenderer.escPos(context, ReceiptLayout.lines(data, style), style, copies)
            }
            val result = BluetoothPrinter.send(context, addr, bytes)
            state.busy = false
            Toast.makeText(context, result.fold({ "Chek printerga yuborildi" }, { it.message ?: "Chop etib bo'lmadi" }), Toast.LENGTH_SHORT).show()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending
        pending = null
        if (granted && p != null) run(p.first, p.second)
        else if (!granted) Toast.makeText(context, "Bluetooth ruxsatisiz printerga ulanib bo'lmaydi", Toast.LENGTH_SHORT).show()
    }
    state = remember {
        ReceiptPrintState { data, copies ->
            if (settings.address == null) onNoPrinter()
            else if (!BluetoothPrinter.hasPermission(context)) {
                pending = data to copies
                BluetoothPrinter.requiredPermission?.let { permission.launch(it) }
            } else run(data, copies)
        }
    }
    return state
}

/** Maket "22 · Chek printeri": qurilma, qog'oz kengligi, chek namunasi, sarlavha/pastki matn, logotip, QR, avtomatik chop etish. */
@Composable
fun ReceiptPrinterDialog(onDismiss: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val settings = remember { ReceiptPrinterSettings.get(context) }
    val labelSettings = remember { LabelPrinterSettings.get(context) }
    val changes by settings.changes.collectAsState()
    var header by remember { mutableStateOf(settings.header) }
    var footer by remember { mutableStateOf(settings.footer) }
    var qrLink by remember { mutableStateOf(settings.qrLink) }
    val printer = rememberReceiptPrint { Toast.makeText(context, "Avval printerni tanlang", Toast.LENGTH_SHORT).show() }
    val sample = remember { ReceiptLayout.sample() }

    FullScreen(onDismiss) {
        Header("Chek printeri", null, onDismiss) { }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrinterDevicesCard(
                selected = settings.address, role = "chek printeri",
                busyAddress = labelSettings.address, busyText = "Stiker printeri sifatida band",
                onSelect = { d -> settings.setDevice(d?.address, d?.name) }
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Qog'oz kengligi", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f))
                LkSegmented(listOf(58, 80), settings.paperMm, { "$it mm" }, { settings.setPaperMm(it) },
                    modifier = Modifier.width(170.dp), height = 40.dp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val bmp = remember(changes) {
                    val style = settings.style()
                    ReceiptRenderer.render(context, ReceiptLayout.lines(sample, style), style).asImageBitmap()
                }
                Box(
                    Modifier.width(160.dp).shadow(2.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
                        .background(Color.White).padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Image(bmp, contentDescription = "Chek namunasi",
                        modifier = Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caption("Sarlavha")
                    SmallField(header, "Do'kon nomi\nManzil, telefon", minLines = 3) { header = it; settings.setHeader(it) }
                    Caption("Pastki matn")
                    SmallField(footer, ReceiptPrinterSettings.DEFAULT_FOOTER, minLines = 2) { footer = it; settings.setFooter(it) }
                    CheckRow("Logotip", settings.logo) { settings.setLogo(it) }
                    CheckRow("QR (Telegram)", settings.qr) { settings.setQr(it) }
                }
            }
            if (settings.qr) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Caption("QR havolasi")
                    SmallField(qrLink, "https://t.me/dokon", keyboard = KeyboardType.Uri) { qrLink = it; settings.setQrLink(it) }
                }
            }

            CheckRow("Har savdodan keyin avtomatik chop etish", settings.autoPrint, big = true) { settings.setAutoPrint(it) }
            CheckRow("Ikki nusxa (nasiya savdoda)", settings.twoCopiesDebt, big = true) { settings.setTwoCopiesDebt(it) }
            Text("Chop etish ESC/POS printerlarida (XP-58, MPT-II va shunga o'xshash). Chek rasm sifatida chiqadi — kirill va lotin harflari bir xil bosiladi.",
                fontSize = 12.sp, lineHeight = 17.sp, color = lk.ink3)
        }
        BottomBar {
            Button(
                onClick = { printer.print(sample.copy(time = System.currentTimeMillis())) },
                enabled = !printer.busy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                if (printer.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = lk.onAccent)
                else Text("Sinov chekini chop etish", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SmallField(value: String, placeholder: String, minLines: Int = 1, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    val lk = MaterialTheme.lk
    OutlinedTextField(
        value = value, onValueChange = onChange, minLines = minLines, maxLines = maxOf(minLines, 4),
        singleLine = minLines == 1,
        placeholder = { Text(placeholder, fontSize = 13.sp, color = lk.ink3) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, color = lk.ink),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
            focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface, cursorColor = lk.accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, big: Boolean = false, onChange: (Boolean) -> Unit) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked, onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = lk.accent, checkmarkColor = lk.onAccent, uncheckedColor = lk.strong)
        )
        Text(label, fontSize = if (big) 14.sp else 13.sp, color = lk.ink, modifier = Modifier.weight(1f))
    }
}
