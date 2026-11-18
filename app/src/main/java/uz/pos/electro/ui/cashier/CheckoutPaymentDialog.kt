package uz.pos.electro.ui.cashier

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.heightIn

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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.data.model.PaymentType
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom

private val PAY_TYPES = listOf(PaymentType.CASH, PaymentType.CARD, PaymentType.SPLIT, PaymentType.DEBT)

private fun PaymentType.uiLabel() = when (this) {
    PaymentType.CASH -> "Naqd"
    PaymentType.CARD -> "Karta"
    PaymentType.SPLIT -> "Aralash"
    PaymentType.DEBT -> "Nasiya"
    else -> name
}

/**
 * Maket "To'lov": jami (oraliq + chegirma), Naqd/Karta/Aralash/Nasiya segmenti,
 * naqdda olingan pul va qaytim, aralashda naqd+karta, nasiyada mijoz, avans va muddat.
 * Sotuvni saqlash mantiqi avvalgidek (onConfirmSale / onConfirmDebtSale).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckoutPaymentDialog(
    totalAmount: Double,
    isSubmitting: Boolean = false,
    cardTaxRate: Double,
    subtotalAmount: Double = totalAmount,
    discountAmount: Double = 0.0,
    itemKinds: Int = 0,
    activeDebtCustomers: List<DebtCustomerItemDto> = emptyList(),
    selectedDebtCustomer: DebtCustomerItemDto? = null,
    onSelectDebtCustomer: (DebtCustomerItemDto?) -> Unit = {},
    debtDueDate: String? = null,
    onSetDebtDueDate: (String?) -> Unit = {},
    debtCashAdvance: String = "0",
    onSetDebtCashAdvance: (String) -> Unit = {},
    debtCardAdvance: String = "0",
    onSetDebtCardAdvance: (String) -> Unit = {},
    onOpenQuickAddCustomer: () -> Unit = {},
    onDismissRequest: () -> Unit,
    onConfirmSale: (paymentType: PaymentType, cashAmount: Double, cardAmount: Double, taxAmount: Double, taxRate: Double) -> Unit,
    onConfirmDebtSale: (customerGuid: String, dueDate: String?, cashAdvance: Double, cardAdvance: Double) -> Unit = { _, _, _, _ -> }
) {
    val lk = MaterialTheme.lk
    var selectedType by remember {
        mutableStateOf(if (selectedDebtCustomer != null) PaymentType.DEBT else PaymentType.CASH)
    }
    var showCustomerPicker by remember { mutableStateOf(false) }

    // Naqd: mijozdan olingan pul (faqat qaytimni ko'rsatish uchun)
    var receivedInput by remember { mutableStateOf("") }
    val received = receivedInput.toDoubleOrNull() ?: 0.0
    val change = (received - totalAmount).coerceAtLeast(0.0)

    // Aralash
    var cashInput by remember { mutableStateOf((totalAmount / 2.0).toLong().toString()) }
    var cardInput by remember { mutableStateOf((totalAmount - (totalAmount / 2.0).toLong()).toLong().toString()) }

    val splitCard = cardInput.toDoubleOrNull() ?: 0.0
    val cardTax = when (selectedType) {
        PaymentType.CARD -> totalAmount * (cardTaxRate / 100.0)
        PaymentType.SPLIT -> splitCard * (cardTaxRate / 100.0)
        else -> 0.0
    }

    // Nasiya
    val cashAdvVal = debtCashAdvance.toDoubleOrNull() ?: 0.0
    val cardAdvVal = debtCardAdvance.toDoubleOrNull() ?: 0.0
    val totalAdvance = cashAdvVal + cardAdvVal
    val remainingDebt = (totalAmount - totalAdvance).coerceAtLeast(0.0)
    val isOverAdvance = totalAdvance > totalAmount
    val isDebtValid = selectedDebtCustomer != null && !isOverAdvance
    val cashShort = selectedType == PaymentType.CASH && receivedInput.isNotEmpty() && received < totalAmount

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismissRequest() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("To'lov", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(lk.soft).clickable(onClickLabel = "Yopish", onClick = onDismissRequest),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Close, contentDescription = "Yopish", tint = lk.ink2, modifier = Modifier.size(18.dp)) }
            }

            // ---- Jami bloki ----
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.hero).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (discountAmount > 0.5) {
                    Row {
                        Text("Oraliq jami${if (itemKinds > 0) " · $itemKinds xil" else ""}", fontSize = 13.sp, color = lk.heroSub, modifier = Modifier.weight(1f))
                        Text(formatSom(subtotalAmount), fontSize = 13.sp, color = lk.heroSub)
                    }
                    Row {
                        Text("Chegirma", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub, modifier = Modifier.weight(1f))
                        Text("−${formatSom(discountAmount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub)
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatSom(totalAmount), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White)
                    Text(" so'm", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub, modifier = Modifier.padding(bottom = 5.dp))
                }
            }

            LkSegmented(
                options = PAY_TYPES,
                selected = selectedType,
                label = { it.uiLabel() },
                onSelect = { selectedType = it },
                modifier = Modifier.fillMaxWidth()
            )

            when (selectedType) {
                PaymentType.CASH -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyField("Mijozdan olingan naqd", receivedInput, { receivedInput = it }, Modifier.fillMaxWidth())
                    val rounded = listOf(
                        totalAmount,
                        roundUp(totalAmount, 50_000.0),
                        roundUp(totalAmount, 100_000.0)
                    ).distinct()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rounded.forEach { v ->
                            OutlinedButton(
                                onClick = { receivedInput = v.toLong().toString() },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, lk.line),
                                modifier = Modifier.weight(1f).height(40.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                            ) { Text(formatSom(v), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2) }
                        }
                    }
                    if (receivedInput.isNotEmpty()) {
                        InfoRow(
                            if (cashShort) "Yetmayapti" else "Qaytim",
                            "${formatSom(if (cashShort) totalAmount - received else change)} so'm",
                            bg = if (cashShort) lk.badSoft else lk.okSoft,
                            fg = if (cashShort) lk.bad else lk.ok
                        )
                    }
                }

                PaymentType.CARD -> if (cardTaxRate > 0) {
                    Text(
                        "Karta xizmat haqi ${trimRate(cardTaxRate)}%: ${formatSom(cardTax)} so'm — hisobotda alohida ko'rinadi",
                        fontSize = 12.sp, color = lk.ink3
                    )
                }

                PaymentType.SPLIT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoneyField("Naqd", cashInput, { v ->
                            cashInput = v
                            cardInput = (totalAmount - (v.toDoubleOrNull() ?: 0.0)).coerceAtLeast(0.0).toLong().toString()
                        }, Modifier.weight(1f))
                        MoneyField("Karta", cardInput, { v ->
                            cardInput = v
                            cashInput = (totalAmount - (v.toDoubleOrNull() ?: 0.0)).coerceAtLeast(0.0).toLong().toString()
                        }, Modifier.weight(1f))
                    }
                    if (cardTaxRate > 0) {
                        Text(
                            "Karta qismiga ${trimRate(cardTaxRate)}% xizmat haqi (${formatSom(cardTax)} so'm) hisobotda alohida ko'rinadi",
                            fontSize = 12.sp, color = lk.ink3
                        )
                    }
                }

                PaymentType.DEBT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val c = selectedDebtCustomer
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, if (c == null) lk.accent else lk.line, RoundedCornerShape(14.dp))
                            .clickable { showCustomerPicker = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(lk.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                c?.name?.split(' ')?.filter { it.isNotBlank() }?.take(2)?.joinToString("") { it.take(1).uppercase() } ?: "+",
                                fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.accentInk
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c?.name ?: "Mijozni tanlang", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            if (c != null) {
                                Text(
                                    "Hozirgi qarzi: ${formatSom(c.balanceUz)} so'm",
                                    fontSize = 12.sp, color = if (c.balanceUz > 0) lk.bad else lk.ink3
                                )
                            }
                        }
                        Text(if (c == null) "Tanlash" else "O'zgartirish", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoneyField("Naqd avans", debtCashAdvance.takeIf { it != "0" } ?: "", { onSetDebtCashAdvance(it.ifEmpty { "0" }) }, Modifier.weight(1f))
                        MoneyField("Karta avans", debtCardAdvance.takeIf { it != "0" } ?: "", { onSetDebtCardAdvance(it.ifEmpty { "0" }) }, Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = debtDueDate ?: "",
                        onValueChange = { v -> onSetDebtDueDate(v.ifBlank { null }) },
                        label = { Text("Qaytarish muddati (YYYY-MM-DD, ixtiyoriy)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    InfoRow(
                        if (isOverAdvance) "Avans savdo summasidan katta" else "Nasiyaga qoladi",
                        "${formatSom(remainingDebt)} so'm",
                        bg = if (isOverAdvance) lk.badSoft else lk.warnSoft,
                        fg = if (isOverAdvance) lk.bad else lk.warn
                    )
                }

                else -> Unit
            }

            run {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val printSettings = remember { uz.pos.electro.printing.ReceiptPrinterSettings.get(ctx) }
                val printChanges by printSettings.changes.collectAsState()
                val auto = remember(printChanges) { printSettings.autoPrint }
                val printerName = remember(printChanges) { printSettings.deviceName }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                        .clickable { printSettings.setAutoPrint(!auto) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = auto, onCheckedChange = { printSettings.setAutoPrint(it) },
                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = lk.accent, checkmarkColor = lk.onAccent, uncheckedColor = lk.strong)
                    )
                    Text("Chek chop etish", fontSize = 14.sp, color = lk.ink, modifier = Modifier.weight(1f))
                    Text(printerName ?: "printer tanlanmagan", fontSize = 12.sp, color = if (printerName != null) lk.ink3 else lk.warn,
                        maxLines = 1, modifier = Modifier.padding(end = 4.dp))
                }
            }

            Button(
                enabled = !isSubmitting && (selectedType != PaymentType.DEBT || isDebtValid),
                onClick = {
                    if (selectedType == PaymentType.DEBT) {
                        val cust = selectedDebtCustomer ?: return@Button
                        onConfirmDebtSale(cust.guid, debtDueDate, cashAdvVal, cardAdvVal)
                    } else {
                        val (cash, card) = when (selectedType) {
                            PaymentType.CASH -> totalAmount to 0.0
                            PaymentType.CARD -> 0.0 to totalAmount
                            PaymentType.SPLIT -> {
                                var cashVal = cashInput.toDoubleOrNull() ?: 0.0
                                var cardVal = cardInput.toDoubleOrNull() ?: 0.0
                                if (cashVal + cardVal != totalAmount) {
                                    if (cashVal <= totalAmount) cardVal = totalAmount - cashVal
                                    else { cashVal = totalAmount; cardVal = 0.0 }
                                }
                                cashVal to cardVal
                            }
                            else -> 0.0 to 0.0
                        }
                        onConfirmSale(selectedType, cash, card, card * (cardTaxRate / 100.0), cardTaxRate)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = lk.accent, contentColor = lk.onAccent,
                    disabledContainerColor = lk.soft, disabledContentColor = lk.ink3
                ),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text(
                    when {
                        isSubmitting -> "Saqlanmoqda…"
                        selectedType == PaymentType.DEBT -> "Nasiyaga yozish · ${formatSom(remainingDebt)} so'm"
                        else -> "Tasdiqlash · ${formatSom(totalAmount)} so'm"
                    },
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showCustomerPicker) {
        CustomerPickerSheet(
            customers = activeDebtCustomers,
            onPick = {
                onSelectDebtCustomer(it)
                showCustomerPicker = false
            },
            onNewCustomer = {
                showCustomerPicker = false
                onOpenQuickAddCustomer()
            },
            onDismiss = { showCustomerPicker = false }
        )
    }
}

@Composable
private fun MoneyField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val lk = MaterialTheme.lk
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onChange(v.filter { it.isDigit() }) },
            singleLine = true,
            placeholder = { Text("0", fontSize = 18.sp, color = lk.ink3) },
            textStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = remember { uz.pos.electro.util.ThousandsSeparatorVisualTransformation(' ') },
            shape = RoundedCornerShape(12.dp),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = fg, modifier = Modifier.weight(1f))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

private fun roundUp(v: Double, step: Double): Double = kotlin.math.ceil(v / step) * step

private fun trimRate(r: Double) = if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
