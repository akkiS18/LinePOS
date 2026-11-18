package uz.pos.electro.ui.debt

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import uz.pos.electro.data.debt.DebtAccountItemDto
import uz.pos.electro.data.debt.DebtCustomerDetailDto
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.data.debt.DebtEventItemDto
import uz.pos.electro.data.debt.DebtFilter
import uz.pos.electro.data.debt.DebtPaymentAllocationPreview
import uz.pos.electro.data.debt.DebtSummaryDto
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.ThousandsSeparatorVisualTransformation
import uz.pos.electro.util.formatSom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Maket "Qarzlar" guruhi: Qarzlar ro'yxati, Mijoz sahifasi, Mijoz formasi, To'lov qabul qilish.
 * Mantiq DebtsViewModel / DebtService'da — bu fayl faqat ko'rinish.
 */
@Composable
fun DebtsScreen(
    viewModel: DebtsViewModel,
    onOpenCustomerInCashier: (DebtCustomerItemDto) -> Unit = {}
) {
    val context = LocalContext.current
    val lk = MaterialTheme.lk
    val summary by viewModel.summary.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val customers by viewModel.customers.collectAsState()
    val selectedCustomer by viewModel.selectedCustomer.collectAsState()
    val details by viewModel.selectedCustomerDetails.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isCustomerFormOpen by viewModel.isCustomerDialogOpen.collectAsState()
    val editingCustomer by viewModel.editingCustomer.collectAsState()
    val isPaymentOpen by viewModel.isPaymentDialogOpen.collectAsState()
    val paymentTarget by viewModel.paymentTargetAccount.collectAsState()
    val cash by viewModel.paymentCashAmount.collectAsState()
    val card by viewModel.paymentCardAmount.collectAsState()
    val preview by viewModel.paymentAllocationPreview.collectAsState()
    val isSubmitting by viewModel.isSubmittingPayment.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collectLatest { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    val receiptSettings = remember { uz.pos.electro.printing.ReceiptPrinterSettings.get(context) }
    val receiptPrinter = uz.pos.electro.ui.printing.rememberReceiptPrint {
        Toast.makeText(context, "Chek printeri tanlanmagan: Sozlamalar › Printerlar", Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(Unit) {
        viewModel.paymentReceipt.collect { r -> if (receiptSettings.printDebtPayment) receiptPrinter.print(r) }
    }
    BackHandler(enabled = isCustomerFormOpen) { viewModel.closeCustomerDialog() }
    BackHandler(enabled = !isCustomerFormOpen && selectedCustomer != null) { viewModel.selectCustomer(null) }

    Box(Modifier.fillMaxSize().background(lk.bg)) {
        val sel = selectedCustomer
        if (sel != null) {
            CustomerPage(
                customer = sel,
                details = details,
                onBack = { viewModel.selectCustomer(null) },
                onEdit = { viewModel.openEditCustomerDialog(sel) },
                onToggleArchive = { viewModel.toggleArchiveCustomer(sel) },
                onOpenInCashier = { onOpenCustomerInCashier(sel) },
                onPay = { acc -> viewModel.openPaymentDialog(sel, acc) }
            )
        } else {
            DebtListPage(
                summary = summary,
                query = searchQuery,
                filter = selectedFilter,
                customers = customers,
                isLoading = isLoading,
                onQuery = viewModel::onSearchQueryChanged,
                onFilter = viewModel::onFilterChanged,
                onOpen = { viewModel.selectCustomer(it) },
                onNew = { viewModel.openCreateCustomerDialog() }
            )
        }

        if (isCustomerFormOpen) {
            CustomerFormPage(
                editing = editingCustomer,
                onBack = { viewModel.closeCustomerDialog() },
                onSave = { n, p, note -> viewModel.saveCustomer(n, p, note) }
            )
        }
    }

    val payFor = selectedCustomer
    if (isPaymentOpen && payFor != null) {
        PaymentSheet(
            customer = payFor,
            target = paymentTarget,
            cash = cash,
            card = card,
            preview = preview,
            isSubmitting = isSubmitting,
            onCash = viewModel::onPaymentCashChanged,
            onCard = viewModel::onPaymentCardChanged,
            onDismiss = { viewModel.closePaymentDialog() },
            onConfirm = { viewModel.submitPayment() }
        )
    }
}

// ───────────────────────────── Qarzlar ro'yxati ─────────────────────────────

@Composable
private fun DebtListPage(
    summary: DebtSummaryDto,
    query: String,
    filter: DebtFilter,
    customers: List<DebtCustomerItemDto>,
    isLoading: Boolean,
    onQuery: (String) -> Unit,
    onFilter: (DebtFilter) -> Unit,
    onOpen: (DebtCustomerItemDto) -> Unit,
    onNew: () -> Unit
) {
    val lk = MaterialTheme.lk
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SumCard("Mijozlar qarzi", summary.totalActiveDebtUz, "so'm · ${summary.debtorsCount} mijoz", lk.ink, Modifier.weight(1f))
            SumCard(
                "Muddati o'tgan", summary.overdueDebtUz, "so'm · ${summary.overdueDebtorsCount} mijoz",
                if (summary.overdueDebtMinor > 0) lk.bad else lk.ink, Modifier.weight(1f),
                tint = if (summary.overdueDebtMinor > 0) lk.badSoft else null
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                placeholder = { Text("Ism yoki telefon raqam", color = lk.ink3) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = lk.ink3) },
                trailingIcon = if (query.isNotEmpty()) {
                    { Box(Modifier.size(44.dp).clickable { onQuery("") }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Tozalash", tint = lk.ink3) } }
                } else null,
                shape = RoundedCornerShape(12.dp), colors = debtFieldColors(),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onNew, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(56.dp)
            ) { Text("+ Mijoz", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(10.dp))
        val chips = listOf(
            DebtFilter.ALL to "Hammasi",
            DebtFilter.ACTIVE_DEBT to "Qarzdorlar",
            DebtFilter.OVERDUE to "Muddati o'tgan",
            DebtFilter.SETTLED to "To'langan",
            DebtFilter.CREDIT to "Haqdorlar"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips) { (f, label) -> Chip(label, filter == f, warn = f == DebtFilter.OVERDUE) { onFilter(f) } }
        }
        Spacer(Modifier.height(10.dp))

        when {
            isLoading && customers.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = lk.accentInk)
            }
            customers.isEmpty() -> Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("Mijoz topilmadi", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (query.isNotBlank()) "Qidiruv so'zini o'zgartiring" else "«+ Mijoz» tugmasi bilan qo'shing",
                    fontSize = 14.sp, color = lk.ink3
                )
            }
            else -> LazyColumn(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp)),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(customers, key = { it.guid }) { c ->
                    CustomerRow(c) { onOpen(c) }
                    if (c != customers.last()) HorizontalDivider(Modifier.padding(start = 68.dp), thickness = 1.dp, color = lk.soft)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SumCard(title: String, value: Double, sub: String, valueColor: Color, modifier: Modifier, tint: Color? = null) {
    val lk = MaterialTheme.lk
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(tint ?: lk.surface)
            .border(1.dp, if (tint != null) lk.badLine else lk.line, RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
        Spacer(Modifier.height(4.dp))
        Text(formatSom(value), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = valueColor, maxLines = 1)
        Text(sub, fontSize = 12.sp, color = lk.ink3)
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, warn: Boolean = false, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    val bg = when { selected && warn -> lk.badSoft; selected -> lk.accentSoft; else -> lk.surface }
    val fg = when { selected && warn -> lk.bad; selected -> lk.accentInk; else -> lk.ink2 }
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(bg)
            .border(1.dp, if (selected) Color.Transparent else lk.strong, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg) }
}

@Composable
private fun CustomerRow(c: DebtCustomerItemDto, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    val (tag, tagColor) = customerTag(c)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(c.name, overdue = c.isOverdue)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                c.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (c.archived) lk.ink3 else lk.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(if (c.archived) "Bloklangan · ${c.phoneDisplay}" else c.phoneDisplay, fontSize = 13.sp, color = lk.ink3, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                formatSom(kotlin.math.abs(c.balanceUz)), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = when { c.balanceMinor > 0 -> lk.ink; c.balanceMinor < 0 -> lk.ok; else -> lk.ink3 }
            )
            if (tag != null) Text(tag, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tagColor)
        }
    }
}

@Composable
private fun customerTag(c: DebtCustomerItemDto): Pair<String?, Color> {
    val lk = MaterialTheme.lk
    return when {
        c.balanceMinor < 0 -> "Haqdor" to lk.ok
        c.balanceMinor == 0L -> "To'langan" to lk.ink3
        c.isOverdue -> {
            val days = overdueDays(c.earliestDueDate)
            (if (days != null && days > 0) "$days kun o'tdi" else "Muddati o'tgan") to lk.bad
        }
        c.earliestDueDate != null -> "Muddat ${displayDate(c.earliestDueDate)}" to lk.ink3
        else -> null to lk.ink3
    }
}

@Composable
private fun Avatar(name: String, overdue: Boolean, size: Int = 44) {
    val lk = MaterialTheme.lk
    val ini = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (overdue) lk.badSoft else lk.accentSoft),
        contentAlignment = Alignment.Center
    ) { Text(ini.ifEmpty { "?" }, fontSize = (size * 0.36).sp, fontWeight = FontWeight.Bold, color = if (overdue) lk.bad else lk.accentInk) }
}

// ───────────────────────────── Mijoz sahifasi ─────────────────────────────

@Composable
private fun CustomerPage(
    customer: DebtCustomerItemDto,
    details: DebtCustomerDetailDto?,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onOpenInCashier: () -> Unit,
    onPay: (DebtAccountItemDto?) -> Unit
) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        // Sarlavha
        Row(
            Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBox(Icons.AutoMirrored.Outlined.ArrowBack, "Orqaga", onBack)
            Column(Modifier.weight(1f)) {
                Text(customer.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (customer.phone.isNotBlank()) Text(customer.phone, fontSize = 13.sp, color = lk.ink3)
            }
            if (customer.phone.isNotBlank()) {
                IconBox(Icons.Outlined.Call, "Qo'ng'iroq qilish") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + customer.phone.filter { it.isDigit() || it == '+' }))) }
                }
            }
            IconBox(Icons.Outlined.Edit, "Mijozni tahrirlash", onEdit)
            Box {
                IconBox(Icons.Outlined.MoreVert, "Boshqa amallar") { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Kassada ochish") }, onClick = { menuOpen = false; onOpenInCashier() })
                    DropdownMenuItem(
                        text = { Text(if (customer.archived) "Blokdan chiqarish" else "Bloklash", color = if (customer.archived) lk.ink else lk.bad) },
                        onClick = { menuOpen = false; onToggleArchive() }
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)

        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BalanceHero(customer, details, onPay = { onPay(null) }) }

            val openAccounts = details?.accounts?.filter { it.balanceMinor > 0 }.orEmpty()
            if (openAccounts.size > 1) {
                item { SectionHeader("Ochiq nasiyalar", "${openAccounts.size} ta") }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))) {
                        openAccounts.forEachIndexed { i, a ->
                            AccountRow(a) { onPay(a) }
                            if (i < openAccounts.lastIndex) HorizontalDivider(thickness = 1.dp, color = lk.soft)
                        }
                    }
                }
            }

            item { SectionHeader("Harakatlar", details?.events?.size?.let { "$it ta" } ?: "") }
            when {
                details == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = lk.accentInk) }
                }
                details.events.isEmpty() -> item { Text("Hali harakat yo'q", fontSize = 14.sp, color = lk.ink3) }
                else -> item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))) {
                        details.events.forEachIndexed { i, e ->
                            EventRow(e)
                            if (i < details.events.lastIndex) HorizontalDivider(Modifier.padding(start = 36.dp), thickness = 1.dp, color = lk.soft)
                        }
                    }
                }
            }
            if (customer.note.isNotBlank()) {
                item { Text("Izoh: ${customer.note}", fontSize = 13.sp, color = lk.ink3) }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun BalanceHero(customer: DebtCustomerItemDto, details: DebtCustomerDetailDto?, onPay: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val accounts = details?.accounts.orEmpty()
    val totalSale = accounts.sumOf { it.originalDebtUz }
    val totalPaid = accounts.sumOf { it.totalPaidUz }
    val due = accounts.filter { it.balanceMinor > 0 }.mapNotNull { it.dueDate }.minOrNull()
    val days = if (customer.isOverdue) overdueDays(customer.earliestDueDate) else null

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(lk.hero).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (customer.balanceMinor < 0) "Mijoz haqi" else "Joriy qarz", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub, modifier = Modifier.weight(1f))
            if (customer.isOverdue) {
                Text(
                    if (days != null && days > 0) "Muddati $days kun o'tdi" else "Muddati o'tgan",
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.bad,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(lk.badSoft).padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatSom(kotlin.math.abs(customer.balanceUz)), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("so'm", fontSize = 15.sp, color = lk.heroSub, modifier = Modifier.padding(bottom = 5.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("Jami savdo", formatSom(totalSale), Modifier.weight(1f))
            HeroStat("To'langan", formatSom(totalPaid), Modifier.weight(1f))
            HeroStat("Muddat", due?.let { displayDate(it) } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPay, enabled = customer.balanceMinor > 0,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = lk.hero, disabledContainerColor = Color.White.copy(alpha = 0.12f), disabledContentColor = lk.heroSub),
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("To'lov qabul qilish", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    if (details != null) {
                        val text = uz.pos.electro.data.debt.DebtReceiptFormatter.buildCustomerStatementText(details)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, text); type = "text/plain"
                        }, "Ko'chirmani ulashish"))
                    }
                },
                enabled = details != null,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.height(52.dp)
            ) { Text("Ko'chirma", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    val lk = MaterialTheme.lk
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, fontSize = 12.sp, color = lk.heroSub)
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun SectionHeader(title: String, sub: String) {
    val lk = MaterialTheme.lk
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
        Text(sub, fontSize = 13.sp, color = lk.ink3)
    }
}

@Composable
private fun AccountRow(a: DebtAccountItemDto, onPay: () -> Unit) {
    val lk = MaterialTheme.lk
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Chek ${a.receiptNumber}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
            Text(
                "${dateTime(a.createdAt)}" + (a.dueDate?.let { " · muddat ${displayDate(it)}" } ?: ""),
                fontSize = 12.sp, color = if (a.isOverdue) lk.bad else lk.ink3
            )
        }
        Text(formatSom(a.balanceUz), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(lk.accentSoft).clickable(onClick = onPay).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) { Text("To'lash", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk) }
    }
}

@Composable
private fun EventRow(e: DebtEventItemDto) {
    val lk = MaterialTheme.lk
    val isSale = e.kind == "sale_open"
    val isPayment = e.kind == "payment"
    val dot = when { e.isReversed -> lk.ink3; isSale -> lk.bad; isPayment -> lk.ok; else -> lk.accentInk }
    val amount = when {
        isSale -> e.lines.sumOf { it.debtDeltaMinor }.takeIf { it != 0L }?.div(100.0) ?: e.totalPaymentUz
        else -> e.totalPaymentUz
    }
    val sign = when { isSale -> "+"; isPayment -> "−"; else -> "" }
    val how = buildList {
        if (e.cashMinor > 0) add("naqd")
        if (e.cardMinor > 0) add("karta")
    }.joinToString(" + ")
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.kindDisplay + if (e.isReversed) " (bekor qilingan)" else "",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (e.isReversed) lk.ink3 else lk.ink
            )
            Text(dateTime(e.occurredAt) + if (isPayment && how.isNotEmpty()) " · $how" else "", fontSize = 12.sp, color = lk.ink3)
        }
        Text(
            "$sign${formatSom(kotlin.math.abs(amount))}", fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = when { e.isReversed -> lk.ink3; isSale -> lk.bad; isPayment -> lk.ok; else -> lk.ink },
            textDecoration = if (e.isReversed) TextDecoration.LineThrough else null
        )
    }
}

@Composable
private fun IconBox(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = MaterialTheme.lk.ink2, modifier = Modifier.size(22.dp)) }
}

// ───────────────────────────── Mijoz formasi ─────────────────────────────

@Composable
private fun CustomerFormPage(
    editing: DebtCustomerItemDto?,
    onBack: () -> Unit,
    onSave: (name: String, phone: String, note: String) -> Unit
) {
    val lk = MaterialTheme.lk
    var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
    var phone by remember(editing) { mutableStateOf(editing?.phone?.ifBlank { null } ?: "+998 ") }
    var note by remember(editing) { mutableStateOf(editing?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (name.isBlank()) { error = "Ism familiyani kiriting"; return }
        val cleanPhone = phone.trim().let { if (it == "+998") "" else it }
        onSave(name.trim(), cleanPhone, note.trim())
    }

    Column(Modifier.fillMaxSize().background(lk.bg).imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBox(Icons.AutoMirrored.Outlined.ArrowBack, "Orqaga", onBack)
            Text(if (editing != null) "Mijozni tahrirlash" else "Yangi mijoz", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f))
            Button(
                onClick = ::save, shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.height(44.dp)
            ) { Text("Saqlash", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (error != null) {
                Text(error!!, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.badSoft).padding(12.dp))
            }
            FormField("Ism familiya", name, { name = it; error = null }, capitalize = KeyboardCapitalization.Words)
            FormField("Telefon raqam", phone, { v -> phone = v.filter { it.isDigit() || it == '+' || it == ' ' } }, keyboard = KeyboardType.Phone)
            FormField("Izoh", note, { note = it }, placeholder = "Masalan: usta, manzil", singleLine = false, capitalize = KeyboardCapitalization.Sentences)
            Text(
                "Nasiya muddati har bir savdoda To'lov oynasida belgilanadi.",
                fontSize = 13.sp, color = lk.ink3
            )
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
    singleLine: Boolean = true,
    capitalize: KeyboardCapitalization = KeyboardCapitalization.None,
    visual: VisualTransformation = VisualTransformation.None
) {
    val lk = MaterialTheme.lk
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
        OutlinedTextField(
            value = value, onValueChange = onChange, singleLine = singleLine, minLines = if (singleLine) 1 else 3,
            placeholder = placeholder?.let { { Text(it, color = lk.ink3) } },
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalize),
            visualTransformation = visual,
            shape = RoundedCornerShape(12.dp), colors = debtFieldColors(), modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun debtFieldColors() = MaterialTheme.lk.let { lk ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
        focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface, cursorColor = lk.accentInk
    )
}

// ───────────────────────────── To'lov qabul qilish ─────────────────────────────

private enum class PayWay(val label: String) { CASH("Naqd"), CARD("Karta"), MIXED("Aralash") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentSheet(
    customer: DebtCustomerItemDto,
    target: DebtAccountItemDto?,
    cash: String,
    card: String,
    preview: DebtPaymentAllocationPreview?,
    isSubmitting: Boolean,
    onCash: (String) -> Unit,
    onCard: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val lk = MaterialTheme.lk
    val money = remember { ThousandsSeparatorVisualTransformation(' ') }
    var way by remember { mutableStateOf(if ((card.toLongOrNull() ?: 0) > 0 && (cash.toLongOrNull() ?: 0) == 0L) PayWay.CARD else PayWay.CASH) }
    val cashV = cash.toLongOrNull() ?: 0L
    val cardV = card.toLongOrNull() ?: 0L
    val total = cashV + cardV
    val maxMinor = target?.balanceMinor ?: customer.balanceMinor
    val max = maxMinor / 100
    val over = total > max
    val after = (preview?.remainingBalanceMinor?.div(100.0)) ?: (max - total).coerceAtLeast(0).toDouble()

    fun setTotal(v: Long) {
        val s = if (v <= 0) "" else v.toString()
        when (way) {
            PayWay.CARD -> { onCash(""); onCard(s) }
            else -> { onCard(""); onCash(s) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("To'lov qabul qilish", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text(
                    "${customer.name} · ${if (target != null) "chek ${target.receiptNumber} · " else ""}qarzi ${formatSom(max.toDouble())} so'm",
                    fontSize = 14.sp, color = lk.ink3
                )
            }

            LkSegmented(
                options = PayWay.entries.toList(), selected = way, label = { it.label },
                onSelect = { w ->
                    val t = total
                    way = w
                    when (w) {
                        PayWay.CASH -> { onCard(""); onCash(if (t > 0) t.toString() else "") }
                        PayWay.CARD -> { onCash(""); onCard(if (t > 0) t.toString() else "") }
                        PayWay.MIXED -> Unit
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (way == PayWay.MIXED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { FormField("Naqd", cash, onCash, keyboard = KeyboardType.Number, visual = money) }
                    Column(Modifier.weight(1f)) { FormField("Karta", card, onCard, keyboard = KeyboardType.Number, visual = money) }
                }
            } else {
                FormField("Summa", total.takeIf { it > 0 }?.toString() ?: "", { v -> setTotal(v.filter { it.isDigit() }.toLongOrNull() ?: 0) }, keyboard = KeyboardType.Number, visual = money)
                val quick = listOf(500_000L, 1_000_000L).filter { it < max }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.forEach { q -> QuickBtn(formatSom(q.toDouble()), Modifier.weight(1f)) { setTotal(q) } }
                    QuickBtn("To'liq", Modifier.weight(1f)) { setTotal(max) }
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (over) lk.badSoft else lk.soft).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (over) "Summa qarzdan ko'p" else "To'lovdan keyin qarz", fontSize = 14.sp, color = if (over) lk.bad else lk.ink2, modifier = Modifier.weight(1f))
                Text(
                    if (over) formatSom(max.toDouble()) + " so'm" else formatSom(after) + " so'm",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (over) lk.bad else if (after <= 0.0) lk.ok else lk.ink
                )
            }
            if (!over && preview != null && preview.lines.size > 1) {
                Text("${preview.lines.size} ta chekka taqsimlanadi (eskisidan boshlab)", fontSize = 13.sp, color = lk.ink3)
            }

            val context = LocalContext.current
            val receiptSettings = remember { uz.pos.electro.printing.ReceiptPrinterSettings.get(context) }
            val receiptChanges by receiptSettings.changes.collectAsState()
            val printPayment = remember(receiptChanges) { receiptSettings.printDebtPayment }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
                    .clickable { receiptSettings.setPrintDebtPayment(!printPayment) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Checkbox(
                    checked = printPayment, onCheckedChange = { receiptSettings.setPrintDebtPayment(it) },
                    colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = lk.accent, checkmarkColor = lk.onAccent, uncheckedColor = lk.strong)
                )
                Text("To'lov chekini chop etish", fontSize = 14.sp, color = lk.ink)
            }

            Button(
                onClick = onConfirm,
                enabled = total > 0 && !over && !isSubmitting,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.okSolid, contentColor = Color.White, disabledContainerColor = lk.soft, disabledContentColor = lk.ink3),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text(
                    if (isSubmitting) "Saqlanmoqda…" else "Qabul qilish" + if (total > 0) " · ${formatSom(total.toDouble())}" else "",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun QuickBtn(text: String, modifier: Modifier, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, lk.strong, RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2) }
}

// ───────────────────────────── Yordamchilar ─────────────────────────────

private val dueFormats = listOf("yyyy-MM-dd", "dd.MM.yyyy")

private fun parseDue(s: String?): Long? {
    if (s.isNullOrBlank()) return null
    for (f in dueFormats) {
        runCatching { SimpleDateFormat(f, Locale.US).apply { isLenient = false }.parse(s.take(10)) }.getOrNull()?.let { return it.time }
    }
    return null
}

private fun overdueDays(due: String?): Long? =
    parseDue(due)?.let { TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - it) }

private fun displayDate(s: String): String =
    parseDue(s)?.let { SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(it)) } ?: s

private fun dateTime(ms: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(Date(ms))
