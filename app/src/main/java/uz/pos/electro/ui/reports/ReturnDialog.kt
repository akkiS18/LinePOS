package uz.pos.electro.ui.reports

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import uz.pos.electro.data.local.relation.SaleWithItems
import uz.pos.electro.data.model.PaymentType
import uz.pos.electro.data.debt.DebtAccounting
import java.math.BigDecimal
import java.math.RoundingMode

private fun returnNumber(value: String): BigDecimal {
    val text = value.trim().replace(',', '.')
    require(text.length <= 40 && text.matches(Regex("[0-9]+(?:\\.[0-9]+)?"))) {
        "Musbat son yoki 0 kiriting (masalan: 10000 yoki 10000.00)"
    }
    return text.toBigDecimal()
}

private fun validateReturnQuote(value: JSONObject, saleGuid: String, isDebt: Boolean): JSONObject {
    require(value.getString("SaleGuid") == saleGuid) { "Qaytarish cheki mos emas" }
    val lines = value.getJSONArray("Lines")
    require(lines.length() > 0) { "Chek qatorlari topilmadi" }
    val ids = mutableSetOf<String>()
    for (i in 0 until lines.length()) {
        val line = lines.getJSONObject(i)
        require(line.getString("Guid").isNotBlank() && ids.add(line.getString("Guid")))
        line.getString("ProductName"); line.getString("WarehouseGuid")
        // JSON doubles may use scientific notation; normalize transport numbers,
        // while keeping user input strict and bounded.
        for (field in listOf("Sold", "Returned", "Revenue", "Refunded")) {
            val raw = line.get(field).toString()
            require(raw.length <= 64)
            val decimal = raw.toBigDecimal()
            require(decimal.scale() in -16..16 && decimal.precision() <= 32)
            line.put(field, decimal.toPlainString())
        }
        val sold = returnNumber(line.get("Sold").toString())
        val returned = returnNumber(line.get("Returned").toString())
        val revenue = returnNumber(line.get("Revenue").toString())
        val refunded = returnNumber(line.get("Refunded").toString())
        require(sold.signum() > 0 && returned <= sold && refunded <= revenue) { "Qaytarish tarixi mos emas" }
    }
    if (isDebt) {
        require(!value.isNull("DebtAccountGuid") && value.getString("DebtAccountGuid").isNotBlank()) {
            "Nasiya hisobining ma’lumoti topilmadi. Avval qarz sinxronini yakunlang."
        }
        // Strict integer parsing: missing/invalid balances must never turn into zero.
        value.get("AccountBalanceMinor").toString().toLong()
        require(value.getString("CustomerGuid").isNotBlank())
    }
    val remainingFee = value.get("RemainingFee").toString().toBigDecimal()
    require(remainingFee.scale() in -16..16 && remainingFee.precision() <= 32 && remainingFee.signum() >= 0) {
        "Qaytariladigan komissiya ma’lumoti noto‘g‘ri"
    }
    value.put("RemainingFee", remainingFee.toPlainString())
    return value
}

// Compare financial values, not JSON field order or decimal formatting.
private fun sameReturnCalculation(a: JSONObject, b: JSONObject, isDebt: Boolean): Boolean {
    fun signature(q: JSONObject): List<String> {
        fun decimal(value: Any) = value.toString().toBigDecimal().stripTrailingZeros().toPlainString()
        val fields = mutableListOf(q.getString("SaleGuid"), decimal(q.get("RemainingFee")))
        if (isDebt) fields.addAll(listOf(q.getString("DebtAccountGuid"), q.getString("CustomerGuid"), q.get("AccountBalanceMinor").toString()))
        val lines = q.getJSONArray("Lines")
        val sorted = (0 until lines.length()).map { lines.getJSONObject(it) }.sortedBy { it.getString("Guid") }
        for (line in sorted) {
            fields.add(line.getString("Guid"))
            fields.add(line.getString("WarehouseGuid"))
            for (key in listOf("Sold", "Returned", "Revenue", "Refunded")) fields.add(decimal(line.get(key)))
        }
        return fields
    }
    return signature(a) == signature(b)
}

@Composable
fun ReturnDialog(receipt: SaleWithItems, viewModel: ReportsViewModel, onDismiss: () -> Unit) {
    if (receipt.sale.paymentType == uz.pos.electro.data.model.PaymentType.RETURN) {
        ReturnReversalDialog(receipt, viewModel, onDismiss); return
    }
    val scope = rememberCoroutineScope()
    val warehouses by viewModel.warehouses.collectAsState()
    var quote by remember { mutableStateOf<JSONObject?>(null) }
    val quantities = remember { mutableStateMapOf<String, String>() }
    val destinations = remember { mutableStateMapOf<String, String>() }
    val damaged = remember { mutableStateMapOf<String, Boolean>() }
    var reason by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf("0") }
    var card by remember { mutableStateOf("0") }
    var fee by remember { mutableStateOf("0") }
    var requestId by remember { mutableStateOf(java.util.UUID.randomUUID().toString()) }
    var state by remember { mutableStateOf("draft") }
    var message by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(true) }
    var draftLoaded by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<JSONObject?>(null) }
    var confirmationOffset by remember { mutableStateOf(BigDecimal.ZERO) }
    val isDebt = receipt.sale.paymentType == PaymentType.DEBT
    val editable = !busy && confirmation == null && draftLoaded && quote != null && state == "draft"
    fun number(value: String) = returnNumber(value)
    fun paymentNumber(value: String): BigDecimal = number(value).also {
        require(it.stripTrailingZeros().scale() <= 2) { "Pul summasida ko‘pi bilan 2 kasr xona bo‘lsin" }
    }
    fun refund(): BigDecimal {
        var sum = BigDecimal.ZERO
        val lines = requireNotNull(quote) { "Qaytarish ma’lumotlari yuklanmadi" }.getJSONArray("Lines")
        for (i in 0 until lines.length()) {
            val line = lines.getJSONObject(i); val guid = line.getString("Guid")
            val qty = number(quantities[guid] ?: "0")
            if (qty.signum() == 0) continue
            val sold = number(line.get("Sold").toString()); val prior = number(line.get("Returned").toString())
            require(qty > BigDecimal.ZERO && qty <= sold - prior) { "Qaytarish miqdorini tekshiring" }
            sum += number(line.get("Revenue").toString()).multiply(prior + qty).divide(sold, 2, RoundingMode.HALF_UP) - number(line.get("Refunded").toString())
        }
        return sum
    }
    fun debtSplit(amount: BigDecimal) = DebtAccounting.splitReturn(
        amount.movePointRight(2).longValueExact(),
        requireNotNull(quote).get("AccountBalanceMinor").toString().toLong()
    )
    fun payload(): JSONObject {
        require(draftLoaded && quote != null) { "Qaytarish ma’lumotlari yuklanmadi" }
        val items = JSONArray()
        quantities.forEach { (guid, text) -> val qty = number(text); if (qty.signum() != 0) items.put(JSONObject()
            .put("SaleItemGuid", guid).put("Quantity", qty.toPlainString())
            .put("WarehouseGuid", destinations[guid] ?: "").put("Resellable", damaged[guid] != true)) }
        require(items.length() > 0 && reason.isNotBlank()) { "Mahsulot miqdori va sababni kiriting" }
        val totalSum = refund()
        require(totalSum.signum() > 0) { "Qaytariladigan summa 0 dan katta bo‘lsin" }
        val cashValue = paymentNumber(cash)
        val cardValue = paymentNumber(card)
        val feeValue = paymentNumber(fee)
        require(feeValue <= requireNotNull(quote).get("RemainingFee").toString().toBigDecimal()) { "Qaytarilgan komissiya qolgan komissiyadan oshmasin" }
        val expectedRefund = if (isDebt) BigDecimal.valueOf(debtSplit(totalSum).refundMinor).movePointLeft(2) else totalSum
        require((cashValue + cardValue).compareTo(expectedRefund) == 0) { "Naqd va karta yig'indisini tekshiring" }
        return JSONObject().put("RequestGuid", requestId).put("SaleGuid", receipt.sale.guid).put("Reason", reason)
            .put("CashRefund", cashValue.toPlainString()).put("CardRefund", cardValue.toPlainString())
            .put("FeeReversal", feeValue.toPlainString()).put("Items", items)
    }
    LaunchedEffect(receipt.sale.guid) {
        try {
            // Offline preparation uses immutable local amounts; the authority rechecks every quantity.
            quote = try {
                validateReturnQuote(viewModel.returnSync.localReturnQuote(receipt), receipt.sale.guid, isDebt)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                message = "Mahalliy ma’lumot o‘qilmadi: ${e.message}"
                null
            }
            try {
                quote = validateReturnQuote(viewModel.returnSync.quoteReturn(receipt.sale.guid), receipt.sale.guid, isDebt)
                message = ""
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                message = if (quote == null) "Qaytarish ma’lumoti tayyor emas. Oynani yopib, sinxrondan keyin qayta oching. ${e.message}"
                    else "Mahalliy ma’lumot ko‘rsatilmoqda. Yakuniy tasdiq uchun kompyuter bilan aloqa kerak. ${e.message}"
            }
            val lines = quote?.optJSONArray("Lines") ?: JSONArray()
            for (i in 0 until lines.length()) {
                val line = lines.getJSONObject(i)
                val id = line.optString("Guid", "")
                if (id.isNotBlank()) {
                    quantities[id] = "0"
                    destinations[id] = line.optString("WarehouseGuid", "")
                }
            }
            try {
                viewModel.returnSync.getReturnDraft(receipt.sale.guid)?.let { draft ->
                    val body = draft.getJSONObject("payload")
                    if (body != null) {
                        state = draft.getString("state")
                        require(state in listOf("draft", "submitted", "confirmed"))
                        requestId = body.getString("RequestGuid")
                        java.util.UUID.fromString(requestId)
                        reason = body.getString("Reason")
                        cash = body.get("CashRefund").toString()
                        card = body.get("CardRefund").toString()
                        fee = body.get("FeeReversal").toString()
                        val items = body.getJSONArray("Items")
                        for (i in 0 until items.length()) {
                            val row = items.getJSONObject(i)
                            val id = row.getString("SaleItemGuid")
                            require(id.isNotBlank())
                            quantities[id] = row.get("Quantity").toString()
                            destinations[id] = row.getString("WarehouseGuid")
                            damaged[id] = !row.getBoolean("Resellable")
                        }
                    }
                    result = draft.optJSONObject("result")?.also { it.getString("Guid"); it.get("Refund") }
                }
                draftLoaded = true
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                message = e.message ?: "Loyiha ochilmadi"
            }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            message = "Xatolik: ${e.message ?: "Yuklashda muammo bo'ldi"}"
        } finally {
            busy = false
        }
    }
    Dialog(
        onDismissRequest = { if (!busy && confirmation == null) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val lk = MaterialTheme.lk
        val lines = quote?.optJSONArray("Lines") ?: JSONArray()
        val amountCheck = runCatching { refund() }
        val amount = amountCheck.getOrNull()
        // Zero is a valid empty preview, but never a financial return operation.
        val splitCheck = runCatching { if (isDebt && amount != null && amount.signum() > 0) debtSplit(amount) else null }
        val split = splitCheck.getOrNull()
        val expectedRefund = if (isDebt) {
            when {
                amount == null -> null
                amount.signum() == 0 -> BigDecimal.ZERO
                split != null -> BigDecimal.valueOf(split.refundMinor).movePointLeft(2)
                else -> null
            }
        } else amount
        val retUnits = quantities.values.fold(BigDecimal.ZERO) { acc, v -> acc + (runCatching { number(v) }.getOrNull() ?: BigDecimal.ZERO) }
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
            focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface, cursorColor = lk.accentInk
        )
        val decimalKeys = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)

        Column(Modifier.fillMaxSize().background(lk.bg).systemBarsPadding().imePadding()) {
            // Sarlavha
            Row(
                Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy && confirmation == null, onClickLabel = "Orqaga") { onDismiss() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink) }
                Column(Modifier.weight(1f)) {
                    Text("Qaytarish so'rovi", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    Text("Chek #${receipt.sale.id} · ${formatSom(receipt.sale.totalAmount)} so'm", fontSize = 13.sp, color = lk.ink3)
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = lk.accentInk)
            }
            HorizontalDivider(thickness = 1.dp, color = lk.line)

            if (result != null) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.okSoft).border(1.dp, lk.okLine, RoundedCornerShape(16.dp)).padding(16.dp)) {
                        Text("Qaytarish saqlandi", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = lk.ok)
                        Text("RT-" + result!!.getString("Guid").replace("-", "").uppercase().take(12), fontSize = 13.sp, color = lk.ink2)
                        Text("Qaytarilgan summa: " + result!!.get("Refund") + " so'm", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                    }
                    if (message.isNotBlank()) Text(message, fontSize = 13.sp, color = lk.bad)
                    Spacer(Modifier.weight(1f))
                    Button(
                        enabled = !busy,
                        onClick = { busy = true; scope.launch { try { viewModel.returnSync.acknowledgeReturn(receipt.sale.guid); onDismiss() } catch(e: CancellationException) { throw e } catch(e: Exception) { message = e.message ?: "Natija yopilmadi" } finally { busy = false } } },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Tushunarli", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tovarlar", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
                        Text(
                            "Qolganini qaytarish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = if (editable) lk.accentInk else lk.ink3,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = editable) {
                                for (i in 0 until lines.length()) { val line = lines.getJSONObject(i)
                                    quantities[line.getString("Guid")] = (number(line.get("Sold").toString()) - number(line.get("Returned").toString())).toPlainString() }
                            }.padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                    for (i in 0 until lines.length()) {
                        val line = lines.getJSONObject(i); val id = line.getString("Guid")
                        val sold = runCatching { number(line.get("Sold").toString()) }.getOrNull() ?: BigDecimal.ZERO
                        val prior = runCatching { number(line.get("Returned").toString()) }.getOrNull() ?: BigDecimal.ZERO
                        val left = sold - prior
                        val cur = runCatching { number(quantities[id] ?: "0") }.getOrNull()
                        val active = cur != null && cur.signum() > 0
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.surface)
                                .border(1.dp, if (active) lk.accent else lk.line, RoundedCornerShape(14.dp)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.getString("ProductName"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                                    Text(
                                        "Sotilgan: ${sold.stripTrailingZeros().toPlainString()}" + if (prior.signum() > 0) " · qaytgan: ${prior.stripTrailingZeros().toPlainString()}" else "",
                                        fontSize = 12.sp, color = lk.ink3
                                    )
                                }
                                Row(Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, lk.strong, RoundedCornerShape(10.dp)), verticalAlignment = Alignment.CenterVertically) {
                                    val curOrZero = cur ?: BigDecimal.ZERO
                                    Box(
                                        Modifier.size(40.dp).clickable(enabled = editable && curOrZero > BigDecimal.ZERO, onClickLabel = "Kamaytirish") {
                                            quantities[id] = (curOrZero - BigDecimal.ONE).max(BigDecimal.ZERO).stripTrailingZeros().toPlainString()
                                        },
                                        contentAlignment = Alignment.Center
                                    ) { Text("−", fontSize = 20.sp, color = lk.ink) }
                                    androidx.compose.foundation.text.BasicTextField(
                                        value = quantities[id] ?: "0",
                                        onValueChange = { v -> quantities[id] = v.filter { it.isDigit() || it == '.' } },
                                        enabled = editable, singleLine = true,
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                                        keyboardOptions = decimalKeys,
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(lk.accentInk),
                                        modifier = Modifier.width(48.dp)
                                    )
                                    Box(
                                        Modifier.size(40.dp).clickable(enabled = editable && curOrZero + BigDecimal.ONE <= left, onClickLabel = "Ko'paytirish") {
                                            quantities[id] = (curOrZero + BigDecimal.ONE).stripTrailingZeros().toPlainString()
                                        },
                                        contentAlignment = Alignment.Center
                                    ) { Text("+", fontSize = 20.sp, color = lk.ink) }
                                }
                            }
                            if (active) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = editable) { damaged[id] = damaged[id] != true },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(checked = damaged[id] == true, onCheckedChange = { damaged[id] = it }, enabled = editable,
                                            colors = CheckboxDefaults.colors(checkedColor = lk.accent))
                                        Text("Brak (sotuvga qaytmaydi)", fontSize = 13.sp, color = lk.ink2)
                                    }
                                    var expanded by remember(id) { mutableStateOf(false) }
                                    Box {
                                        Text(
                                            "→ " + (warehouses.find { it.guid == destinations[id] }?.name ?: "Ombor"),
                                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk,
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = editable) { expanded = true }.padding(8.dp)
                                        )
                                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                            warehouses.forEach { wh -> DropdownMenuItem(text = { Text(wh.name) }, onClick = { destinations[id] = wh.guid; expanded = false }) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Sabab", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                        OutlinedTextField(reason, { reason = it }, enabled = editable, singleLine = true,
                            placeholder = { Text("Masalan: mos kelmadi, yangi qutida", color = lk.ink3) },
                            shape = RoundedCornerShape(12.dp), colors = fieldColors, modifier = Modifier.fillMaxWidth())
                    }

                    if (isDebt && expectedRefund != null) {
                        val offset = split?.let { BigDecimal.valueOf(it.debtOffsetMinor).movePointLeft(2) } ?: BigDecimal.ZERO
                        Text(
                            "Qarzdan chegiriladi: ${formatSom(offset.toDouble())} so'm · mijozga to'lanadi: ${formatSom(expectedRefund.toDouble())} so'm",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.accentSoft).padding(12.dp)
                        )
                    }

                    val canFillCash = editable && expectedRefund != null && amount != null && amount.signum() > 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pulni qaytarish", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
                        Text(
                            "Barchasi naqd", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = if (canFillCash) lk.accentInk else lk.ink3,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = canFillCash) { expectedRefund?.let { cash = it.toPlainString(); card = "0" } }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Naqd qaytariladi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                            OutlinedTextField(cash, { cash = it }, enabled = editable, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors, keyboardOptions = decimalKeys)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Kartaga", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                            OutlinedTextField(card, { card = it }, enabled = editable, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors, keyboardOptions = decimalKeys)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Qaytgan karta xarajati (odatda 0)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                        OutlinedTextField(fee, { fee = it }, enabled = editable, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors,
                            keyboardOptions = decimalKeys, modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        "Kompyuter tasdiqlamaguncha pul berilmaydi va ombor o'zgarmaydi. Bankdan avtomatik pul o'tkazilmaydi.",
                        fontSize = 13.sp, color = lk.ink3
                    )
                    val previewError = amountCheck.exceptionOrNull() ?: splitCheck.exceptionOrNull()
                    if (!busy && quote != null && previewError != null) Text(previewError.message ?: "Hisobni tekshiring", fontSize = 13.sp, color = lk.bad)
                    if (message.isNotBlank()) Text(message, fontSize = 13.sp, color = lk.bad)
                    Text(
                        "Loyihani saqlash", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = if (editable) lk.accentInk else lk.ink3,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = editable) {
                            busy = true; scope.launch { try { viewModel.returnSync.saveReturnDraft(payload()); onDismiss() } catch(e: CancellationException) { throw e } catch(e: Exception) { message = e.message ?: "Saqlanmadi" } finally { busy = false } }
                        }.padding(vertical = 8.dp)
                    )
                }

                // Pastki panel
                Column(Modifier.fillMaxWidth().background(lk.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Qaytariladi: ${retUnits.stripTrailingZeros().toPlainString()} birlik", fontSize = 14.sp, color = lk.ink2, modifier = Modifier.weight(1f))
                        Text(
                            (expectedRefund ?: amount)?.let { formatSom(it.toDouble()) + " so'm" } ?: "Miqdorni tekshiring",
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (amount == null) lk.bad else lk.ink
                        )
                    }
                    Button(
                        enabled = !busy && draftLoaded && (state != "draft" || (quote != null && expectedRefund != null && amount != null && amount.signum() > 0)),
                        onClick = {
                            busy = true
                            scope.launch { try {
                                if (state == "draft") {
                                    // Refresh only a new request. An uncertain submitted request
                                    // must reach idempotent replay without requiring a new quote.
                                    val fresh = validateReturnQuote(viewModel.returnSync.quoteReturn(receipt.sale.guid), receipt.sale.guid, isDebt)
                                    quote = fresh
                                    val total = refund()
                                    val split2 = if (isDebt) debtSplit(total) else null
                                    val expected = split2?.let { BigDecimal.valueOf(it.refundMinor).movePointLeft(2) } ?: total
                                    if ((paymentNumber(cash) + paymentNumber(card)).compareTo(expected) != 0) {
                                        val keptCard = paymentNumber(card).min(expected)
                                        card = keptCard.toPlainString()
                                        cash = (expected - keptCard).toPlainString()
                                    }
                                    confirmationOffset = split2?.let { BigDecimal.valueOf(it.debtOffsetMinor).movePointLeft(2) } ?: BigDecimal.ZERO
                                    confirmation = payload()
                                    return@launch
                                }
                                state = "submitted"; result = viewModel.returnSync.confirmReturn(receipt.sale.guid); state = "confirmed"
                                viewModel.returnSync.acknowledgeReturn(receipt.sale.guid)
                                onDismiss()
                            } catch (e: CancellationException) { throw e
                            } catch (e: Exception) {
                                message = e.message ?: "Aloqa xatosi — shu so'rovni qayta tekshiring"
                                try { state = viewModel.returnSync.getReturnDraft(receipt.sale.guid)?.getString("state") ?: "draft" }
                                catch (cancel: CancellationException) { throw cancel }
                                catch (readError: Exception) { draftLoaded = false; message = "So‘rov holati o‘qilmadi. Oynani qayta oching. ${readError.message}" }
                            } finally { busy = false } }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent, disabledContainerColor = lk.soft, disabledContentColor = lk.ink3),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text(if (state == "submitted") "Natijani qayta tekshirish" else "Kompyuterga yuborish", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    confirmation?.let { prepared ->
        val refundValue = prepared.getString("CashRefund").toBigDecimal() + prepared.getString("CardRefund").toBigDecimal()
        AlertDialog(
            onDismissRequest = { if (!busy) confirmation = null },
            title = { Text("Qaytarish") },
            text = { Column {
                Text("Mijozga qaytariladi: ${refundValue.toPlainString()} so‘m")
                if (confirmationOffset.signum() > 0) Text("Qarzdan chegiriladi: ${confirmationOffset.toPlainString()} so‘m")
                if (prepared.getString("CardRefund").toBigDecimal().signum() > 0)
                    Text("Naqd: ${prepared.getString("CashRefund")} · Karta: ${prepared.getString("CardRefund")}")
            } },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmation = null }) { Text("Yo‘q") } },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        // Persist exactly the amounts the cashier saw. Server revalidates
                        // atomically; an uncertain request retains its original ID.
                        viewModel.returnSync.saveReturnDraft(prepared)
                        confirmation = null
                        state = "submitted"
                        result = viewModel.returnSync.confirmReturn(receipt.sale.guid)
                        state = "confirmed"
                        viewModel.returnSync.acknowledgeReturn(receipt.sale.guid)
                        onDismiss()
                    } catch (e: CancellationException) { throw e
                    } catch (e: Exception) {
                        confirmation = null
                        message = e.message ?: "Qaytarish natijasini tekshiring"
                        try { state = viewModel.returnSync.getReturnDraft(receipt.sale.guid)?.getString("state") ?: "draft" }
                        catch (cancel: CancellationException) { throw cancel }
                        catch (_: Exception) { draftLoaded = false }
                    } finally { busy = false }
                }
            }) { Text("Ha, qaytarish") } }
        )
    }

}

@Composable
private fun ReturnReversalDialog(receipt: SaleWithItems, viewModel: ReportsViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    var submitted by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var message by remember { mutableStateOf("") }
    var id by remember { mutableStateOf(java.util.UUID.randomUUID().toString()) }
    var draftLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(receipt.sale.guid) {
        try { viewModel.returnSync.getReturnDraft(receipt.sale.guid)?.let {
            reason = it.getJSONObject("payload").getString("Reason"); id = it.getJSONObject("payload").getString("RequestGuid")
            submitted = it.getString("state") != "draft"; result = it.optJSONObject("result")?.also { value -> value.getString("Guid") }
        }; draftLoaded = true
        } catch(e: CancellationException) { throw e }
        catch(e: Exception) { message = "So‘rov holati o‘qilmadi. Oynani qayta oching. ${e.message}" }
        finally { busy = false }
    }
    AlertDialog(onDismissRequest = { if(!busy) onDismiss() }, title = { Text("Qaytarishni bekor qilish") },
        text = { Column {
            Text("Asl qaytarish o‘chirilmaydi. Pul va ombor ta’siri qarama-qarshi yozuv bilan tiklanadi. Bankdan avtomatik pul olinmaydi.")
            Text(receipt.sale.receiptNumber)
            if(result != null) Text("Saqlandi: RV-" + result!!.getString("Guid").replace("-", "").uppercase())
            else OutlinedTextField(reason, { reason = it }, enabled = !busy && !submitted, label = { Text("Bekor qilish sababi") })
            Text(message)
        } },
        confirmButton = { TextButton(enabled = !busy && draftLoaded, onClick = {
            busy = true
            scope.launch { try {
                if(result != null) { viewModel.returnSync.acknowledgeReturn(receipt.sale.guid); onDismiss() }
                else {
                    require(reason.isNotBlank()) { "Sababni kiriting" }
                    if(!submitted) viewModel.returnSync.saveReturnDraft(JSONObject().put("RequestGuid", id).put("SaleGuid",receipt.sale.guid).put("ReturnGuid",receipt.sale.guid).put("Reason",reason))
                    submitted = true; result = viewModel.returnSync.confirmReturn(receipt.sale.guid)
                    viewModel.returnSync.acknowledgeReturn(receipt.sale.guid)
                    onDismiss()
                }
            } catch(e: CancellationException) { throw e
            } catch(e: Exception) {
                message = e.message ?: "Natijani qayta tekshiring"
                try { submitted = viewModel.returnSync.getReturnDraft(receipt.sale.guid)?.getString("state") == "submitted" }
                catch(cancel: CancellationException) { throw cancel }
                catch(readError: Exception) { draftLoaded = false; message = "So‘rov holati o‘qilmadi. Oynani qayta oching. ${readError.message}" }
            }
            finally { busy = false } }
        }) { Text(if(result != null) "Tushunarli" else if(submitted) "Natijani tekshirish" else "Bekor qilishni tasdiqlash") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Yopish") } })
}
