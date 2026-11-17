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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom

private enum class CartDiscMode(val label: String) { PERCENT("%"), SOM("so'm") }

/** "% Chegirma" chipi: butun savatga foiz yoki so'm chegirma. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CartDiscountSheet(
    subtotal: Double,
    currentDiscount: Double,
    onApply: (percent: Double?, amount: Double?) -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    var mode by remember { mutableStateOf(CartDiscMode.PERCENT) }
    var text by remember { mutableStateOf("") }
    val value = text.replace(',', '.').toDoubleOrNull() ?: 0.0
    val discount = when (mode) {
        CartDiscMode.PERCENT -> subtotal * value.coerceIn(0.0, 100.0) / 100.0
        CartDiscMode.SOM -> value.coerceIn(0.0, subtotal)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Savatga chegirma", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    Text("Oraliq jami: ${formatSom(subtotal)} so'm", fontSize = 13.sp, color = lk.ink3)
                }
                LkSegmented(
                    options = CartDiscMode.entries, selected = mode, label = { it.label },
                    onSelect = { mode = it; text = "" }, modifier = Modifier.width(120.dp), height = 34.dp
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                singleLine = true,
                placeholder = { Text("0", fontSize = 20.sp, color = lk.ink3) },
                suffix = { Text(mode.label, color = lk.ink3, fontWeight = FontWeight.SemiBold) },
                textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = lk.ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            val quick = if (mode == CartDiscMode.PERCENT) listOf("3", "5", "10", "15") else listOf("5000", "10000", "20000", "50000")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.forEach { q ->
                    OutlinedButton(
                        onClick = { text = q },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, lk.line),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Text(if (mode == CartDiscMode.PERCENT) "$q%" else formatSom(q.toDouble()), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.soft).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Chegirma −${formatSom(discount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ok)
                    Text("Har bir tovar narxiga teng taqsimlanadi", fontSize = 12.sp, color = lk.ink3)
                }
                Text("${formatSom(subtotal - discount)} so'm", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentDiscount > 0.5) {
                    OutlinedButton(
                        onClick = { onApply(0.0, null) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, lk.badLine),
                        modifier = Modifier.height(52.dp)
                    ) { Text("Olib tashlash", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad) }
                }
                Button(
                    onClick = {
                        if (mode == CartDiscMode.PERCENT) onApply(value, null) else onApply(null, value)
                    },
                    enabled = value > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Qo'llash", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** "Mijoz" chipi: savdoga mijoz biriktirish (nasiya uchun oldindan tanlanadi). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomerPickerSheet(
    customers: List<DebtCustomerItemDto>,
    onPick: (DebtCustomerItemDto) -> Unit,
    onNewCustomer: () -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, customers) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) customers else customers.filter { it.name.lowercase().contains(q) || it.phone.contains(q) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Mijoz tanlash", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Ism yoki telefon", color = lk.ink3) },
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 380.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, lk.line, RoundedCornerShape(14.dp))
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text("Mijoz topilmadi", fontSize = 14.sp, color = lk.ink3, modifier = Modifier.padding(16.dp))
                    }
                }
                items(filtered, key = { it.guid }) { c ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(c) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(lk.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                c.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            if (c.phone.isNotBlank()) Text(c.phone, fontSize = 12.sp, color = lk.ink3)
                        }
                        if (c.balanceMinor > 0) {
                            Text("${formatSom(c.balanceMinor / 100.0)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.bad)
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = lk.soft)
                }
            }
            OutlinedButton(
                onClick = onNewCustomer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, lk.strong),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("+ Yangi mijoz", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk) }
        }
    }
}
