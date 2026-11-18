package uz.pos.electro.ui.reports

import android.app.DatePickerDialog
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.local.relation.SaleWithItems
import uz.pos.electro.data.model.PaymentType
import uz.pos.electro.data.model.SaleAccounting
import uz.pos.electro.data.model.TimeRangeFilter
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Maket "Hisobot" guruhi: davr segmenti, savdo/foyda bloki, 6 ta ko'rsatkich, cheklar ro'yxati,
 * "Chek" sahifasi va "Sana oralig'i / Eksport" varag'i. Hisob-kitob ReportsViewModel'da.
 */
private enum class Period(val label: String) { TODAY("Bugun"), WEEK("Hafta"), MONTH("Oy"), RANGE("Oraliq") }

private fun TimeRangeFilter.toPeriod() = when (this) {
    TimeRangeFilter.TODAY -> Period.TODAY
    TimeRangeFilter.LAST_7_DAYS -> Period.WEEK
    TimeRangeFilter.THIS_MONTH -> Period.MONTH
    else -> Period.RANGE
}

@Composable
fun ReportsScreen(viewModel: ReportsViewModel) {
    val context = LocalContext.current
    val lk = MaterialTheme.lk
    val filter by viewModel.selectedFilter.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val warehouses by viewModel.warehouses.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val selectedWarehouse by viewModel.selectedWarehouseGuid.collectAsState()
    val summary by viewModel.summary.collectAsState()
    val sales by viewModel.salesList.collectAsState()
    val receiptProfits by viewModel.receiptProfits.collectAsState()
    val profitError by viewModel.profitError.collectAsState()
    val selectedSale by viewModel.selectedSaleForDetail.collectAsState()
    val customStart by viewModel.customStartDate.collectAsState()
    val customEnd by viewModel.customEndDate.collectAsState()
    val usdRate by viewModel.usdRate.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchMatchedCount by viewModel.searchMatchedCount.collectAsState()
    val recordKind by viewModel.recordKind.collectAsState()

    LaunchedEffect(Unit) { viewModel.onReportsOpened() }
    var returning by remember { mutableStateOf(false) }
    var returnHistory by remember { mutableStateOf("") }
    LaunchedEffect(selectedSale?.sale?.guid) {
        returnHistory = selectedSale?.let { viewModel.returnSync.returnHistory(it.sale.guid) } ?: ""
    }
    var rangeSheetOpen by remember { mutableStateOf(false) }
    var filtersOpen by remember { mutableStateOf(false) }
    val dayFmt = remember { SimpleDateFormat("dd.MM.yyyy", Locale.US) }
    val periodText = when (filter) {
        TimeRangeFilter.CUSTOM -> "${dayFmt.format(Date(customStart))} – ${dayFmt.format(Date(customEnd))}"
        else -> filter.displayName
    }
    val filtersActive = selectedCategory != "Barchasi" || selectedWarehouse != "Barchasi"

    BackHandler(enabled = selectedSale != null && !returning) { viewModel.closeSaleDetail() }

    Box(Modifier.fillMaxSize().background(lk.bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LkSegmented(
                        options = Period.entries.toList(), selected = filter.toPeriod(), label = { it.label },
                        onSelect = { p ->
                            when (p) {
                                Period.TODAY -> viewModel.setFilter(TimeRangeFilter.TODAY)
                                Period.WEEK -> viewModel.setFilter(TimeRangeFilter.LAST_7_DAYS)
                                Period.MONTH -> viewModel.setFilter(TimeRangeFilter.THIS_MONTH)
                                Period.RANGE -> rangeSheetOpen = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Eksport") { rangeSheetOpen = true },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.FileDownload, contentDescription = "Eksport", tint = lk.ink2, modifier = Modifier.size(20.dp)) }
                }
                if (filter.toPeriod() == Period.RANGE) {
                    Text(periodText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk, modifier = Modifier.padding(top = 6.dp).clickable { rangeSheetOpen = true })
                }
            }

            item { ReportHero(summary.salesCount, summary.totalRevenue, summary.netProfit, profitError) }

            item {
                val cells = listOf(
                    Triple("Naqd", formatSom(summary.totalCashAmount), lk.ink),
                    Triple("Karta", formatSom(summary.totalCardAmount), lk.ink),
                    Triple("Nasiyaga", formatSom(summary.totalDebtAmount), if (summary.totalDebtAmount > 0) lk.bad else lk.ink),
                    Triple("Qarzdan tushdi", formatSom(summary.debtCollected), if (summary.debtCollected > 0) lk.ok else lk.ink),
                    Triple("Qaytarish", (if (summary.refundedAmount > 0) "−" else "") + formatSom(summary.refundedAmount), if (summary.refundedAmount > 0) lk.warn else lk.ink),
                    Triple("Brak", (if (summary.brakCost > 0) "−" else "") + formatSom(summary.brakCost), if (summary.brakCost > 0) lk.warn else lk.ink)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cells.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (l, v, c) -> MiniKpi(l, v, c, Modifier.weight(1f)) }
                        }
                    }
                }
                Row(
                    Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Kursni yangilash") { viewModel.refreshReportData(context) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, tint = lk.ink3, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        (if (isRefreshing) "Yangilanmoqda… " else "") + "1$ = ${formatSom(usdRate)} so'm" +
                            if (summary.totalTaxAmount > 0) " · karta solig'i −${formatSom(summary.totalTaxAmount)}" else "",
                        fontSize = 12.sp, color = lk.ink3
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery, onValueChange = viewModel::setSearchQuery, singleLine = true,
                        placeholder = { Text("Chek, tovar yoki shtrix-kod", color = lk.ink3) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = lk.ink3) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            { Box(Modifier.size(44.dp).clickable { viewModel.setSearchQuery("") }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Tozalash", tint = lk.ink3) } }
                        } else null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong, focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface, cursorColor = lk.accentInk),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(if (filtersActive) lk.accentSoft else lk.surface)
                            .border(1.dp, if (filtersActive) lk.accent else lk.strong, RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Filtr") { filtersOpen = !filtersOpen },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Tune, contentDescription = "Ombor va kategoriya filtri", tint = if (filtersActive) lk.accentInk else lk.ink2) }
                }
                if (filtersOpen || filtersActive) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { ReportChoice("Ombor", selectedWarehouse, listOf("Barchasi" to "Barcha omborlar") + warehouses.map { it.guid to it.name }, viewModel::setWarehouseFilter) }
                        Box(Modifier.weight(1f)) { ReportChoice("Kategoriya", selectedCategory, categories.map { it to it }, viewModel::setCategoryFilter) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Barchasi", "Savdo", "Qaytarish", "Brak")) { k -> KindChip(if (k == "Barchasi") "Hammasi" else k, recordKind == k) { viewModel.setRecordKind(k) } }
                }
            }

            if (sales.isEmpty()) {
                item {
                    Text(
                        when {
                            searchQuery.isNotBlank() && searchMatchedCount > 0 -> "$searchMatchedCount ta chek topildi, lekin filtr tufayli yashirilgan"
                            searchQuery.isNotBlank() -> "«${searchQuery.trim()}» topilmadi"
                            else -> "Bu davrda chek yo'q"
                        },
                        fontSize = 14.sp, color = lk.ink3, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                    )
                }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))) {
                        sales.forEachIndexed { i, s ->
                            SaleRow(s, showDate = filter != TimeRangeFilter.TODAY && filter != TimeRangeFilter.YESTERDAY || searchQuery.isNotBlank()) { viewModel.selectSaleForDetail(s) }
                            if (i < sales.lastIndex) HorizontalDivider(thickness = 1.dp, color = lk.soft)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        val sel = selectedSale
        if (sel != null && !returning) {
            ReceiptPage(
                s = sel,
                recognisedProfit = receiptProfits[sel.sale.id],
                returnHistory = returnHistory,
                onBack = { viewModel.closeSaleDetail() },
                onReturn = { returning = true }
            )
        }
    }

    selectedSale?.let { s ->
        if (returning) ReturnDialog(s, viewModel) { returning = false; viewModel.closeSaleDetail() }
    }

    if (rangeSheetOpen) {
        RangeExportSheet(
            filter = filter,
            start = customStart,
            end = customEnd,
            onPreset = { viewModel.setFilter(it) },
            onCustom = { a, b -> viewModel.setCustomRange(a, b) },
            onExport = { viewModel.exportToExcel(context) },
            onDismiss = { rangeSheetOpen = false }
        )
    }
}

// ───────────────────────────── Bo'laklar ─────────────────────────────

@Composable
private fun ReportHero(count: Int, revenue: Double, profit: Double, profitError: String?) {
    val lk = MaterialTheme.lk
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(lk.hero).padding(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Savdo · $count chek", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub)
            Text(formatSom(revenue), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("Sof foyda", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub)
            Text(
                if (profitError != null) "—" else (if (profit < 0) "−" else "") + formatSom(kotlin.math.abs(profit)),
                fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1
            )
            if (profitError != null) Text(profitError, fontSize = 11.sp, color = lk.heroSub, maxLines = 2)
        }
    }
}

@Composable
private fun MiniKpi(label: String, value: String, color: Color, modifier: Modifier) {
    val lk = MaterialTheme.lk
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = lk.ink3, maxLines = 1)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (selected) lk.accentSoft else lk.surface)
            .border(1.dp, if (selected) Color.Transparent else lk.strong, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) lk.accentInk else lk.ink2) }
}

private enum class SaleKind { SALE, DEBT, RETURN, BRAK }

private fun SaleWithItems.kind() = when (sale.paymentType) {
    PaymentType.RETURN, PaymentType.RETURN_REVERSAL -> SaleKind.RETURN
    PaymentType.BRAK -> SaleKind.BRAK
    PaymentType.DEBT -> SaleKind.DEBT
    else -> SaleKind.SALE
}

private fun SaleWithItems.title() = when (sale.paymentType) {
    PaymentType.RETURN -> "Qaytarish #${sale.id}"
    PaymentType.RETURN_REVERSAL -> "Qaytarish bekor #${sale.id}"
    PaymentType.BRAK -> "Brak #${sale.id}"
    else -> "Chek #${sale.id}"
}

private fun payLabel(t: PaymentType) = when (t) {
    PaymentType.CASH -> "Naqd"
    PaymentType.CARD -> "Karta"
    PaymentType.SPLIT -> "Aralash"
    PaymentType.DEBT -> "Nasiya"
    PaymentType.RETURN -> "Qaytarish"
    PaymentType.RETURN_REVERSAL -> "Bekor"
    PaymentType.BRAK -> "Brak"
}

@Composable
private fun SaleRow(s: SaleWithItems, showDate: Boolean, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    val kind = s.kind()
    val fmt = remember(showDate) { SimpleDateFormat(if (showDate) "dd.MM HH:mm" else "HH:mm", Locale.US) }
    val meta = buildList {
        add(fmt.format(Date(s.sale.createdAt)))
        if (kind == SaleKind.BRAK && s.items.size == 1) add(s.items.first().productName) else add("${s.items.size} xil")
        if (kind == SaleKind.SALE) add(payLabel(s.sale.paymentType))
    }.joinToString(" · ")
    val (tag, tagBg, tagFg) = when (kind) {
        SaleKind.SALE -> Triple("Savdo", lk.accentSoft, lk.accentInk)
        SaleKind.DEBT -> Triple("Nasiya", lk.badSoft, lk.bad)
        SaleKind.RETURN -> Triple("Qaytarish", lk.warnSoft, lk.warn)
        SaleKind.BRAK -> Triple("Brak", lk.soft, lk.ink2)
    }
    val negative = kind == SaleKind.RETURN || kind == SaleKind.BRAK
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
            Text(meta, fontSize = 13.sp, color = lk.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (negative) "−" else "") + formatSom(kotlin.math.abs(s.sale.totalAmount)),
                fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (negative) lk.warn else lk.ink
            )
            Text(tag, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tagFg,
                modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(50)).background(tagBg).padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}

private fun qty(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

// ───────────────────────────── Chek sahifasi ─────────────────────────────

@Composable
private fun ReceiptPage(
    s: SaleWithItems,
    recognisedProfit: Double?,
    returnHistory: String,
    onBack: () -> Unit,
    onReturn: () -> Unit
) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val sale = s.sale
    val profit = recognisedProfit ?: SaleAccounting.lines(s).sumOf { it.profit }
    val isReturn = sale.paymentType == PaymentType.RETURN || sale.paymentType == PaymentType.RETURN_REVERSAL
    val dt = remember { SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.US) }
    val subtotal = s.items.sumOf { it.priceAtSale * it.quantity }

    var printerSetupOpen by remember { mutableStateOf(false) }
    val printer = uz.pos.electro.ui.printing.rememberReceiptPrint { printerSetupOpen = true }
    fun receiptData(): uz.pos.electro.printing.ReceiptData {
        val rows = s.items.map {
            uz.pos.electro.printing.ReceiptItem(it.productName.ifBlank { "Tovar #${it.productId}" }, qty(it.quantity), it.priceAtSale, it.priceAtSale * it.quantity)
        }
        val pays = when (sale.paymentType) {
            PaymentType.SPLIT -> listOf("Naqd" to sale.cashAmount, "Karta" to sale.cardAmount)
            PaymentType.RETURN, PaymentType.RETURN_REVERSAL, PaymentType.BRAK -> emptyList()
            else -> listOf(payLabel(sale.paymentType) to sale.totalAmount)
        } + if (sale.taxAmount >= 0.5) listOf("Karta xizmat haqi" to sale.taxAmount) else emptyList()
        val discount = if (isReturn) 0.0 else (subtotal - sale.totalAmount).coerceAtLeast(0.0)
        return uz.pos.electro.printing.ReceiptData(
            number = sale.receiptNumber.take(14), time = sale.createdAt, items = rows,
            discount = if (discount >= 1.0) discount else 0.0, total = sale.totalAmount, payments = pays,
            title = when (sale.paymentType) {
                PaymentType.RETURN -> "QAYTARISH"; PaymentType.RETURN_REVERSAL -> "QAYTARISH BEKOR"
                PaymentType.BRAK -> "BRAK"; PaymentType.DEBT -> "NASIYA"; else -> "NUSXA"
            }
        )
    }
    if (printerSetupOpen) uz.pos.electro.ui.printing.ReceiptPrinterDialog(onDismiss = { printerSetupOpen = false })

    fun shareText(): String = buildString {
        appendLine(s.title())
        appendLine(dt.format(Date(sale.createdAt)))
        appendLine("--------------------------")
        s.items.forEach { appendLine("${it.productName}\n  ${qty(it.quantity)} × ${formatSom(it.priceAtSale)} = ${formatSom(it.priceAtSale * it.quantity)}") }
        appendLine("--------------------------")
        appendLine("Jami: ${formatSom(sale.totalAmount)} so'm (${payLabel(sale.paymentType)})")
        append("Hujjat: ${sale.receiptNumber}")
    }

    Column(Modifier.fillMaxSize().background(lk.bg)) {
        Row(
            Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Orqaga", onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink)
            }
            Column(Modifier.weight(1f)) {
                Text(s.title(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text(dt.format(Date(sale.createdAt)), fontSize = 13.sp, color = lk.ink3)
            }
            Text(payLabel(sale.paymentType), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(lk.accentSoft).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))) {
                s.items.forEachIndexed { i, it ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it.productName.ifBlank { "Tovar #${it.productId}" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            Text("${qty(it.quantity)} × ${formatSom(it.priceAtSale)}", fontSize = 13.sp, color = lk.ink3)
                        }
                        Text(formatSom(it.priceAtSale * it.quantity), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    }
                    if (i < s.items.lastIndex) HorizontalDivider(thickness = 1.dp, color = lk.soft)
                }
                HorizontalDivider(thickness = 1.dp, color = lk.line)
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (kotlin.math.abs(subtotal - sale.totalAmount) >= 1.0 && !isReturn) {
                        TotalLine("Oraliq jami", formatSom(subtotal))
                        TotalLine("Chegirma", "−" + formatSom(subtotal - sale.totalAmount), lk.ok)
                    }
                    if (sale.paymentType == PaymentType.SPLIT) {
                        TotalLine("Naqd · karta", "${formatSom(sale.cashAmount)} · ${formatSom(sale.cardAmount)}")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Jami", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
                        Text("${formatSom(sale.totalAmount)} so'm", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink)
                    }
                }
            }

            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TotalLine(if (isReturn) "Foydaga ta'siri" else "Foyda", (if (profit < 0) "−" else "") + formatSom(kotlin.math.abs(profit)), if (profit < 0) lk.bad else lk.ok)
                if (sale.taxAmount > 0) TotalLine("Karta solig'i", "−" + formatSom(sale.taxAmount))
                TotalLine("Hujjat", sale.receiptNumber.take(14))
            }

            if (returnHistory.isNotBlank()) {
                Text(returnHistory, fontSize = 13.sp, color = lk.ink2,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.warnSoft).padding(12.dp))
            }
            val canReturn = sale.paymentType != PaymentType.BRAK && sale.paymentType != PaymentType.RETURN_REVERSAL
            if (canReturn && sale.paymentType != PaymentType.RETURN) {
                Text("Qaytarish so'rovi kompyuterdagi kassaga yuboriladi va o'sha yerda tasdiqlanadi.", fontSize = 13.sp, color = lk.ink3)
            }
        }

        Row(Modifier.fillMaxWidth().background(lk.surface).padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val canReturn = sale.paymentType != PaymentType.BRAK && sale.paymentType != PaymentType.RETURN_REVERSAL
            if (canReturn) {
                Button(
                    onClick = onReturn, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.warnSoft, contentColor = lk.warn),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text(if (sale.paymentType == PaymentType.RETURN) "Qaytarishni bekor qilish" else "Qaytarish", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        putExtra(Intent.EXTRA_TEXT, shareText()); type = "text/plain"
                    }, "Chekni ulashish"))
                },
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, lk.strong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                modifier = Modifier.height(52.dp).then(if (canReturn) Modifier else Modifier.weight(1f))
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ulashish", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = { printer.print(receiptData()) },
                enabled = !printer.busy,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, lk.strong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = Modifier.size(52.dp)
            ) {
                if (printer.busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = lk.ink)
                else Icon(Icons.Outlined.Print, contentDescription = "Chekni chop etish", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun TotalLine(label: String, value: String, color: Color = MaterialTheme.lk.ink) {
    val lk = MaterialTheme.lk
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = lk.ink2, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

// ───────────────────────────── Sana oralig'i / Eksport ─────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeExportSheet(
    filter: TimeRangeFilter,
    start: Long,
    end: Long,
    onPreset: (TimeRangeFilter) -> Unit,
    onCustom: (Long, Long) -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("dd.MM.yyyy", Locale.US) }
    var a by remember { mutableStateOf(if (filter == TimeRangeFilter.CUSTOM) start else dayStart(System.currentTimeMillis())) }
    var b by remember { mutableStateOf(if (filter == TimeRangeFilter.CUSTOM) end else dayEnd(System.currentTimeMillis())) }

    fun pick(initial: Long, onPicked: (Long) -> Unit) {
        val c = Calendar.getInstance().apply { timeInMillis = initial }
        DatePickerDialog(context, { _, y, m, d ->
            onPicked(Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Sana oralig'i", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateBox("Boshlanish", fmt.format(Date(a)), Modifier.weight(1f)) { pick(a) { v -> a = v; if (b < v) b = dayEnd(v) } }
                DateBox("Tugash", fmt.format(Date(b)), Modifier.weight(1f)) { pick(b) { v -> b = dayEnd(v); if (a > v) a = v } }
            }
            Button(
                onClick = { onCustom(a, b); onDismiss() }, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accentSoft, contentColor = lk.accentInk),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Shu oraliqni ko'rsatish", fontWeight = FontWeight.Bold) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetBtn("Kecha", filter == TimeRangeFilter.YESTERDAY, Modifier.weight(1f)) { onPreset(TimeRangeFilter.YESTERDAY); onDismiss() }
                PresetBtn("O'tgan hafta", false, Modifier.weight(1f)) {
                    val (s0, e0) = lastWeek(); onCustom(s0, e0); onDismiss()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetBtn("Shu oy", filter == TimeRangeFilter.THIS_MONTH, Modifier.weight(1f)) { onPreset(TimeRangeFilter.THIS_MONTH); onDismiss() }
                PresetBtn("O'tgan oy", filter == TimeRangeFilter.LAST_MONTH, Modifier.weight(1f)) { onPreset(TimeRangeFilter.LAST_MONTH); onDismiss() }
            }
            HorizontalDivider(thickness = 1.dp, color = lk.line)
            Text("Eksport", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            Text("Hozirgi davr, ombor/kategoriya va qidiruv bo'yicha cheklar Excel faylga yoziladi.", fontSize = 13.sp, color = lk.ink3)
            Button(
                onClick = { onExport(); onDismiss() }, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Excel faylni saqlash", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DateBox(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Column(modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(12.dp)) {
        Text(label, fontSize = 12.sp, color = lk.ink3)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
    }
}

@Composable
private fun PresetBtn(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) lk.accentSoft else lk.surface)
            .border(1.dp, if (selected) lk.accent else lk.strong, RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) lk.accentInk else lk.ink2) }
}

@Composable
private fun ReportChoice(label: String, selected: String, choices: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    val lk = MaterialTheme.lk
    var expanded by remember { mutableStateOf(false) }
    val text = choices.firstOrNull { it.first == selected }?.second ?: selected
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.surface).border(1.dp, lk.strong, RoundedCornerShape(12.dp))
                .clickable { expanded = true }.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(label, fontSize = 11.sp, color = lk.ink3)
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (v, t) ->
                DropdownMenuItem(
                    text = { Text(t, fontWeight = if (v == selected) FontWeight.Bold else FontWeight.Normal, color = if (v == selected) lk.accentInk else lk.ink) },
                    onClick = { expanded = false; onSelect(v) }
                )
            }
        }
    }
}

private fun dayStart(ms: Long) = Calendar.getInstance().apply {
    timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayEnd(ms: Long) = Calendar.getInstance().apply {
    timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
}.timeInMillis

/** O'tgan hafta: dushanbadan yakshanbagacha. */
private fun lastWeek(): Pair<Long, Long> {
    val c = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; timeInMillis = dayStart(System.currentTimeMillis()) }
    val dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // dushanba = 0
    c.add(Calendar.DAY_OF_MONTH, -dow - 7)
    val s = c.timeInMillis
    c.add(Calendar.DAY_OF_MONTH, 6)
    return s to dayEnd(c.timeInMillis)
}
