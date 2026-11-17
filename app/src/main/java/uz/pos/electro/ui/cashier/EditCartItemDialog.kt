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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.model.CartItemModel
import uz.pos.electro.data.model.SaleAccounting
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom
import kotlin.math.abs

private enum class DiscountMode(val label: String) { SOM("so'm"), PERCENT("%") }

/**
 * Maket "Narx": miqdor, 1/2-narx tanlovi va chegirma (so'm yoki %).
 * Chegirma alohida saqlanmaydi — yakuniy sotuv narxi `priceAtSale` bo'lib qaytadi,
 * asl narx esa `listPrice` sifatida (desktop bilan bir xil yondashuv).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCartItemDialog(
    item: CartItemModel,
    onDismissRequest: () -> Unit,
    onSave: (newQuantity: Double, newPrice: Double, listPrice: Double) -> Unit,
    onDelete: () -> Unit
) {
    val lk = MaterialTheme.lk
    val product = item.product
    val isFractional = product.unitType != UnitType.DONA
    val unit = unitLabel(product.unitType)

    var qtyText by remember { mutableStateOf(formatQty(item.quantity)) }
    val price1 = product.sellingPrice
    val price2 = product.sellingPrice2?.takeIf { it > 0 }
    var usePrice2 by remember { mutableStateOf(price2 != null && abs(item.basePrice - price2) < 0.01) }
    var mode by remember { mutableStateOf(DiscountMode.SOM) }
    var discText by remember {
        mutableStateOf(if (item.lineDiscount > 0.5) formatPlain(item.lineDiscount) else "")
    }

    val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val base = if (usePrice2 && price2 != null) price2 else price1
    val discValue = discText.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').toDoubleOrNull() ?: 0.0
    val lineBase = base * qty
    val lineDiscount = when (mode) {
        DiscountMode.SOM -> discValue.coerceIn(0.0, lineBase)
        DiscountMode.PERCENT -> lineBase * discValue.coerceIn(0.0, 100.0) / 100.0
    }
    val unitPrice = if (qty > 0) SaleAccounting.money((lineBase - lineDiscount) / qty) else base
    val lineTotal = SaleAccounting.money(unitPrice * qty)
    val belowCost = product.costPrice > 0 && unitPrice < product.costPrice

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(product.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    Text(
                        "Omborda: ${formatQty(product.stockQuantity)} $unit" +
                            if (product.costPrice > 0) " · tannarx ${formatSom(product.costPrice)} so'm" else "",
                        fontSize = 13.sp, color = lk.ink3
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(lk.badSoft)
                        .clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Savatdan olib tashlash", tint = lk.bad, modifier = Modifier.size(20.dp))
                }
            }

            // ---- Miqdor ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel("Miqdor ($unit)")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepButton("−", "Kamaytirish") {
                        val n = (qty - 1).coerceAtLeast(if (isFractional) 0.1 else 1.0)
                        qtyText = formatQty(n)
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { v -> qtyText = v.filter { it.isDigit() || (isFractional && (it == '.' || it == ',')) } },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = lk.ink),
                        keyboardOptions = KeyboardOptions(keyboardType = if (isFractional) KeyboardType.Decimal else KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    StepButton("+", "Ko'paytirish") { qtyText = formatQty(qty + 1) }
                }
            }

            // ---- Narx (1 / 2) ----
            if (price2 != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel("Narx")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PriceOption("1-narx · chakana", price1, !usePrice2, Modifier.weight(1f)) { usePrice2 = false }
                        PriceOption("2-narx · ulgurji", price2, usePrice2, Modifier.weight(1f)) { usePrice2 = true }
                    }
                }
            }

            // ---- Chegirma ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldLabel("Chegirma", Modifier.weight(1f))
                    LkSegmented(
                        options = DiscountMode.entries,
                        selected = mode,
                        label = { it.label },
                        onSelect = { mode = it; discText = "" },
                        modifier = Modifier.width(120.dp),
                        height = 34.dp
                    )
                }
                OutlinedTextField(
                    value = discText,
                    onValueChange = { v -> discText = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    singleLine = true,
                    placeholder = { Text("0", fontSize = 20.sp, color = lk.ink3) },
                    suffix = { Text(mode.label, color = lk.ink3, fontWeight = FontWeight.SemiBold) },
                    textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = lk.ink),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                val quick = if (mode == DiscountMode.PERCENT) listOf("Yo'q", "5%", "10%", "15%")
                else listOf("Yo'q", "1 000", "5 000", "10 000")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.forEach { q ->
                        OutlinedButton(
                            onClick = { discText = if (q == "Yo'q") "" else q.filter { it.isDigit() } },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, lk.line),
                            modifier = Modifier.weight(1f).height(40.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                        ) { Text(q, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2) }
                    }
                }
                if (belowCost) {
                    Text(
                        "Diqqat: narx tannarxdan past (${formatSom(product.costPrice)} so'm) — zarar bilan sotiladi.",
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lk.bad
                    )
                }
            }

            // ---- Natija ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(lk.soft)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${formatQty(qty)} × ${formatSom(unitPrice)}", fontSize = 12.sp, color = lk.ink3)
                    if (lineDiscount > 0.5) {
                        Text("Tejaldi: ${formatSom(lineDiscount)} so'm", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lk.ok)
                    }
                }
                Text("${formatSom(lineTotal)} so'm", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismissRequest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, lk.strong),
                    modifier = Modifier.height(52.dp)
                ) { Text("Bekor", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
                Button(
                    onClick = { if (qty > 0) onSave(qty, unitPrice, base) },
                    enabled = qty > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Saqlash", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.lk.ink2, modifier = modifier)
}

@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, lk.strong, RoundedCornerShape(12.dp))
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, fontSize = 24.sp, color = lk.ink) }
}

@Composable
private fun PriceOption(title: String, price: Double, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Column(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) lk.accentSoft else lk.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) lk.accent else lk.strong, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (selected) lk.accentInk else lk.ink3)
        Spacer(Modifier.height(2.dp))
        Text(formatSom(price), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = if (selected) lk.accentInk else lk.ink)
    }
}

@Composable
internal fun fieldColors() = MaterialTheme.lk.let { lk ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = lk.accent,
        unfocusedBorderColor = lk.strong,
        focusedContainerColor = lk.surface,
        unfocusedContainerColor = lk.surface,
        cursorColor = lk.accentInk
    )
}

internal fun unitLabel(type: UnitType) = when (type) {
    UnitType.METR -> "m"
    UnitType.KG -> "kg"
    UnitType.DONA -> "dona"
}

internal fun formatQty(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')

private fun formatPlain(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
