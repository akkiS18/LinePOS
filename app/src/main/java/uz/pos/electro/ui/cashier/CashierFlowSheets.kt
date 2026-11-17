package uz.pos.electro.ui.cashier

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import uz.pos.electro.data.model.CartItemModel
import uz.pos.electro.data.model.HeldCart
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Maket "Kutish": hozirgi savatni izoh bilan kutishga qo'yish + kutishdagi savatlar ro'yxati. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HoldCartsSheet(
    currentItems: List<CartItemModel>,
    currentTotal: Double,
    heldCarts: List<HeldCart>,
    onHoldCurrent: (note: String?) -> Unit,
    onResume: (HeldCart) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    var note by remember { mutableStateOf("") }
    val time = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (currentItems.isNotEmpty()) {
                Text("Kutishga qo'yish", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.soft).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Hozirgi savat · ${currentItems.size} xil · ${formatSom(currentTotal)} so'm",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        singleLine = true,
                        label = { Text("Izoh (kim uchun)") },
                        placeholder = { Text("Masalan: Usta Bobur — pul olib keladi", color = lk.ink3) },
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onHoldCurrent(note.trim().ifEmpty { null }) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Kutishga qo'yish va yangi savat", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Text("Kutishda · ${heldCarts.size}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            if (heldCarts.isEmpty()) {
                Text("Kutishdagi savat yo'q", fontSize = 14.sp, color = lk.ink3)
            } else {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, lk.line, RoundedCornerShape(14.dp))
                ) {
                    heldCarts.forEach { h ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(lk.warnSoft),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Outlined.Pause, contentDescription = null, tint = lk.warn, modifier = Modifier.size(18.dp)) }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, maxLines = 2)
                                Text(
                                    "${time.format(Date(h.heldAt))} · ${h.itemCount} xil" + (h.customerName?.let { " · $it" } ?: ""),
                                    fontSize = 12.sp, color = lk.ink3
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatSom(h.totalAmount), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                                Text(
                                    "Ochish", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onResume(h) }.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            Box(
                                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "O'chirish") { onDelete(h.id) },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Outlined.Delete, contentDescription = "O'chirish", tint = lk.bad, modifier = Modifier.size(18.dp)) }
                        }
                        HorizontalDivider(thickness = 1.dp, color = lk.soft)
                    }
                }
            }
            Text(
                "Ochilgan savat hozirgi savat o'rniga keladi; hozirgisi bo'lsa, u kutishga o'tadi.",
                fontSize = 12.sp, color = lk.ink3
            )
        }
    }
}

/** Maket "Brak": savatdagi tovarlar 0 so'mga hisobdan chiqadi, zarar tannarx bo'yicha. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrakSheet(
    items: List<CartItemModel>,
    isSubmitting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    val totalLoss = items.sumOf { it.product.costPrice * it.quantity }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(lk.badSoft),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = lk.bad, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Brak sifatida chiqarish", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    Text("Savatdagi tovarlar 0 so'mga hisobdan chiqadi", fontSize = 13.sp, color = lk.ink3)
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, lk.line, RoundedCornerShape(14.dp))) {
                items.forEach { it ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.product.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            Text(
                                "${formatQty(it.quantity)} ${unitLabel(it.product.unitType)} · tannarx ${formatSom(it.product.costPrice)}",
                                fontSize = 12.sp, color = lk.ink3
                            )
                        }
                        Text("−${formatSom(it.product.costPrice * it.quantity)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.bad)
                    }
                    HorizontalDivider(thickness = 1.dp, color = lk.soft)
                }
                Row(Modifier.fillMaxWidth().background(lk.badSoft).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("Zarar (tannarx bo'yicha)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad, modifier = Modifier.weight(1f))
                    Text("−${formatSom(totalLoss)} so'm", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = lk.bad)
                }
            }
            Text(
                "Ombor qoldig'idan ayiriladi, chek chiqmaydi. Hisobotda «Brak» bo'lib alohida ko'rinadi va kompyuterga sinxronlanadi.",
                fontSize = 12.sp, color = lk.ink3
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, lk.strong),
                    modifier = Modifier.height(52.dp)
                ) { Text("Bekor", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
                Button(
                    onClick = onConfirm,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.bad, contentColor = androidx.compose.ui.graphics.Color.White),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text(if (isSubmitting) "Saqlanmoqda…" else "Brak qilib chiqarish", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Maket "Topilmadi": shtrix-kod bazada yo'q. */
@Composable
fun UnrecognizedBarcodeDialog(
    barcode: String,
    onDismissRequest: () -> Unit,
    onAddProduct: (String) -> Unit,
    onSearchByName: () -> Unit = onDismissRequest
) {
    val lk = MaterialTheme.lk
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(lk.surface).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(lk.warnSoft),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.QrCode, contentDescription = null, tint = lk.warn, modifier = Modifier.size(28.dp)) }
            Text("Bu shtrix-kod bazada yo'q", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink, textAlign = TextAlign.Center)
            Text(
                barcode, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = lk.ink2,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(lk.soft).padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Text(
                "Tovar omborga hali kiritilmagan. Hozir qo'shsangiz, savatga ham tushadi.",
                fontSize = 14.sp, color = lk.ink2, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { onAddProduct(barcode) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Yangi tovar qo'shish", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onSearchByName,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, lk.strong),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Qidiruvda nomi bilan topish", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
            Text(
                "Bekor qilish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink3,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismissRequest).padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}
