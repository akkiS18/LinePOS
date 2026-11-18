package uz.pos.electro.ui.products

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.local.entity.ProductEntity
import uz.pos.electro.data.local.entity.WarehouseEntity
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.data.repository.WarehouseWithStats
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom

internal fun unitShort(t: UnitType) = when (t) {
    UnitType.METR -> "metr"
    UnitType.KG -> "kg"
    UnitType.DONA -> "dona"
}

internal fun qtyText(v: Double): String =
    if (v % 1.0 == 0.0) formatSom(v) else "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')

private enum class StockLevel { OK, LOW, OUT }

private fun ProductEntity.level(stock: Double) = when {
    stock <= 0.0 -> StockLevel.OUT
    stock <= minStockAlert -> StockLevel.LOW
    else -> StockLevel.OK
}

/** Maket "Ombor": ombor tanlovi, KPI kartalari, qidiruv, kategoriya chiplari, tovar qatorlari. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OmborLayout(
    warehouseLabel: String,
    onOpenWarehouses: () -> Unit,
    onOpenTransfer: () -> Unit,
    onAddProduct: () -> Unit,
    scoped: List<ProductEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenScanner: () -> Unit,
    categoryChips: List<CategoryItem>,
    currentCategory: String?,
    onPickCategory: (String?) -> Unit,
    products: List<ProductEntity>,
    stockOf: (ProductEntity) -> Double,
    isLowStockMode: Boolean,
    selectedGuids: Set<String>,
    onToggleSelect: (ProductEntity) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onOpenOrder: () -> Unit,
    onEdit: (ProductEntity) -> Unit,
    onQuickKirim: (ProductEntity) -> Unit,
    onDelete: (ProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val lk = MaterialTheme.lk
    val lowCount = categoryChips.firstOrNull { it.name == CATEGORY_LOW_STOCK }?.productCount ?: 0

    Column(modifier.fillMaxSize().background(lk.bg)) {
        // ---- Ombor tanlovi va amallar ----
        Row(
            Modifier.fillMaxWidth().background(lk.surface).padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenWarehouses).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Warehouse, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(warehouseLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Outlined.ExpandMore, contentDescription = "Omborni tanlash", tint = lk.accentInk, modifier = Modifier.size(20.dp))
            }
            OutlineIconBox(Icons.Outlined.ListAlt, "Buyurtma ro'yxati (kam qolganlar)", onClick = { onPickCategory(CATEGORY_LOW_STOCK) })
            OutlineIconBox(Icons.Outlined.SwapHoriz, "Omborlar o'rtasida ko'chirish", onOpenTransfer)
            Button(
                onClick = onAddProduct,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(44.dp)
            ) { Text("+ Tovar", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)

        // ---- KPI ----
        if (!isLowStockMode) {
            val totalQty = scoped.sumOf { stockOf(it).coerceAtLeast(0.0) }
            val uzsValue = scoped.filter { it.costCurrency != "USD" }.sumOf { it.costPrice * stockOf(it).coerceAtLeast(0.0) }
            val usdValue = scoped.filter { it.costCurrency == "USD" }.sumOf { it.costPrice * stockOf(it).coerceAtLeast(0.0) }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Tovarlar", "${scoped.size} xil", "Qoldiq: ${qtyText(totalQty)}", Modifier.weight(1f))
                KpiCard(
                    "Tannarx qiymati", formatSom(uzsValue),
                    if (usdValue > 0.005) "so'm · + ${"%,.0f".format(java.util.Locale.US, usdValue).replace(',', ' ')} $" else "so'm",
                    Modifier.weight(1f)
                )
            }
        }

        // ---- Qidiruv ----
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)).background(lk.surface)
                    .border(1.dp, if (searchQuery.isNotEmpty()) lk.accent else lk.strong, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = lk.ink3, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) Text("Nomi, kategoriya yoki shtrix-kod", fontSize = 15.sp, color = lk.ink3, maxLines = 1)
                    BasicTextField(
                        value = searchQuery, onValueChange = onSearchChange, singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = lk.ink), cursorBrush = SolidColor(lk.accentInk),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Outlined.Close, contentDescription = "Tozalash", tint = lk.ink3,
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).clickable { onSearchChange("") }.padding(6.dp)
                    )
                }
            }
            OutlineIconBox(Icons.Outlined.QrCodeScanner, "Kamera bilan skanerlash", onOpenScanner, size = 48)
        }

        // ---- Kategoriya chiplari ----
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChipLk("Hammasi", currentCategory == null || currentCategory == "Barchasi") { onPickCategory(null) }
            FilterChipLk("Kam qolgan · $lowCount", currentCategory == CATEGORY_LOW_STOCK, warn = lowCount > 0) { onPickCategory(CATEGORY_LOW_STOCK) }
            categoryChips.filter { it.name != "Barchasi" && it.name != CATEGORY_LOW_STOCK }.forEach { c ->
                FilterChipLk(c.name, currentCategory == c.name) { onPickCategory(c.name) }
            }
        }

        // ---- Kam qolgan: tanlash paneli ----
        if (isLowStockMode) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Buyurtma uchun belgilang", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2, modifier = Modifier.weight(1f))
                Text(
                    "Hammasi", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSelectAll).padding(horizontal = 8.dp, vertical = 8.dp)
                )
                if (selectedGuids.isNotEmpty()) {
                    Text(
                        "Tozalash", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.bad,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClearSelection).padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // ---- Ro'yxat ----
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (products.isEmpty()) {
                Text(
                    when {
                        searchQuery.isNotBlank() -> "Tovar topilmadi"
                        isLowStockMode -> "Kam qolgan tovar yo'q — ombor to'liq"
                        else -> "Bu yerda hali tovar yo'q"
                    },
                    fontSize = 14.sp, color = lk.ink3, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(products, key = { it.id }) { p ->
                        val stock = stockOf(p)
                        val level = p.level(stock)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.surface)
                                .border(1.dp, if (isLowStockMode && p.guid in selectedGuids) lk.accent else lk.line, RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = { if (isLowStockMode) onToggleSelect(p) else onEdit(p) },
                                    onLongClick = { onDelete(p) },
                                    onLongClickLabel = "O'chirish"
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLowStockMode) {
                                val on = p.guid in selectedGuids
                                Box(
                                    Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(if (on) lk.accent else Color.Transparent)
                                        .border(2.dp, if (on) lk.accent else lk.strong, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) { if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = lk.onAccent, modifier = Modifier.size(16.dp)) }
                                Spacer(Modifier.width(12.dp))
                            }
                            uz.pos.electro.ui.components.ProductThumb(p.guid, 52.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(p.category.takeIf { it.isNotBlank() && it != "Barchasi" }, p.barcode?.takeIf { it.isNotBlank() }).joinToString(" · ")
                                        .ifEmpty { "Kategoriyasiz" } + if (isLowStockMode) " · chegara ${qtyText(p.minStockAlert)}" else "",
                                    fontSize = 12.sp, color = lk.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val (bg, fg) = when (level) {
                                        StockLevel.OK -> lk.okSoft to lk.ok
                                        StockLevel.LOW -> lk.warnSoft to lk.warn
                                        StockLevel.OUT -> lk.badSoft to lk.bad
                                    }
                                    Text(
                                        if (level == StockLevel.OUT) "Tugagan" else "${qtyText(stock)} ${unitShort(p.unitType)}",
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg,
                                        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                    Text("${formatSom(p.sellingPrice)} so'm", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp))
                                    .clickable(onClickLabel = "Tezkor kirim") { onQuickKirim(p) },
                                contentAlignment = Alignment.Center
                            ) { Text("+", fontSize = 22.sp, color = lk.accentInk) }
                        }
                    }
                }
            }
        }

        if (isLowStockMode && selectedGuids.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(lk.surface)) {
                HorizontalDivider(thickness = 1.dp, color = lk.line)
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selectedGuids.size} xil belgilangan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f))
                    Button(
                        onClick = onOpenOrder,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Buyurtma ro'yxati", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun OutlineIconBox(icon: ImageVector, label: String, onClick: () -> Unit, size: Int = 44) {
    val lk = MaterialTheme.lk
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(12.dp))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = lk.ink2, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun KpiCard(title: String, value: String, sub: String, modifier: Modifier) {
    val lk = MaterialTheme.lk
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, fontSize = 12.sp, color = lk.ink3)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink, maxLines = 1)
        Text(sub, fontSize = 12.sp, color = lk.ink2, maxLines = 1)
    }
}

@Composable
internal fun FilterChipLk(label: String, selected: Boolean, warn: Boolean = false, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(50))
            .background(if (selected) lk.accent else lk.surface)
            .border(1.dp, if (selected) lk.accent else lk.line, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            color = when { selected -> lk.onAccent; warn -> lk.warn; else -> lk.ink2 }
        )
    }
}

/** Ombor tanlovi: tanlash, asosiy qilish, o'chirish, yangi ombor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WarehousePickerSheet(
    warehouses: List<WarehouseWithStats>,
    selected: WarehouseEntity?,
    onSelect: (WarehouseEntity?) -> Unit,
    onSetPrimary: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Omborlar", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, lk.line, RoundedCornerShape(14.dp))) {
                WarehouseRow("Barcha omborlar", "${warehouses.sumOf { it.productCount }} pozitsiya", selected == null, null, null, null) { onSelect(null) }
                warehouses.forEach { w ->
                    HorizontalDivider(thickness = 1.dp, color = lk.soft)
                    WarehouseRow(
                        title = w.warehouse.name,
                        sub = "${w.productCount} xil · qoldiq ${qtyText(w.totalQuantity)}",
                        isSelected = selected?.guid == w.warehouse.guid,
                        isPrimary = w.warehouse.isPrimary,
                        onSetPrimary = { onSetPrimary(w.warehouse.guid) },
                        onDelete = if (!w.warehouse.isPrimary) ({ onDelete(w.warehouse.guid) }) else null
                    ) { onSelect(w.warehouse) }
                }
            }
            OutlinedButton(
                onClick = onAddNew,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, lk.strong),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yangi ombor", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk)
            }
        }
    }
}

@Composable
private fun WarehouseRow(
    title: String,
    sub: String,
    isSelected: Boolean,
    isPrimary: Boolean?,
    onSetPrimary: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onClick: () -> Unit
) {
    val lk = MaterialTheme.lk
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).background(if (isSelected) lk.accentSoft else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (isSelected) lk.accentInk else lk.ink)
                if (isPrimary == true) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Asosiy", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.warn,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(lk.warnSoft).padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Text(sub, fontSize = 12.sp, color = lk.ink3)
        }
        if (onSetPrimary != null && isPrimary == false) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Asosiy qilish", onClick = onSetPrimary), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.StarOutline, contentDescription = "Asosiy qilish", tint = lk.ink3, modifier = Modifier.size(20.dp))
            }
        } else if (isPrimary == true) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Star, contentDescription = null, tint = lk.warn, modifier = Modifier.size(20.dp))
            }
        }
        if (onDelete != null) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "O'chirish", onClick = onDelete), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Delete, contentDescription = "O'chirish", tint = lk.bad, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Maket "Kirim": tezkor kelgan miqdor (+10/+20/+50/+100) va kirimdan keyingi qoldiq. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KirimSheet(
    product: ProductEntity,
    warehouseName: String,
    currentStock: Double,
    quantityInput: String,
    errorMessage: String?,
    onQuantityChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val lk = MaterialTheme.lk
    val unit = unitShort(product.unitType)
    val qty = quantityInput.replace(',', '.').toDoubleOrNull() ?: 0.0
    val fractional = product.unitType != UnitType.DONA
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
            Column {
                Text("Kirim · ${product.name}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text("$warehouseName · hozir ${qtyText(currentStock)} $unit", fontSize = 13.sp, color = lk.ink3)
            }
            Text("Kelgan miqdor", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepBox("−") { onQuantityChange(qtyText((qty - 1).coerceAtLeast(0.0)).replace(" ", "")) }
                OutlinedTextField(
                    value = quantityInput,
                    onValueChange = { v -> onQuantityChange(v.filter { it.isDigit() || (fractional && (it == '.' || it == ',')) }) },
                    singleLine = true,
                    isError = errorMessage != null,
                    textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = lk.ink),
                    keyboardOptions = KeyboardOptions(keyboardType = if (fractional) KeyboardType.Decimal else KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong, cursorColor = lk.accentInk),
                    modifier = Modifier.weight(1f)
                )
                StepBox("+") { onQuantityChange(qtyText(qty + 1).replace(" ", "")) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 50, 100).forEach { n ->
                    OutlinedButton(
                        onClick = { onQuantityChange(qtyText(qty + n).replace(" ", "")) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, lk.line),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) { Text("+$n", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2) }
                }
            }
            if (errorMessage != null) Text(errorMessage, fontSize = 13.sp, color = lk.bad, fontWeight = FontWeight.SemiBold)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.okSoft).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kirimdan keyin", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ok, modifier = Modifier.weight(1f))
                Text("${qtyText(currentStock + qty)} $unit", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = lk.ok)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, lk.strong),
                    modifier = Modifier.height(52.dp)
                ) { Text("Bekor", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
                Button(
                    onClick = onConfirm, enabled = qty > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Kirim qilish", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun StepBox(symbol: String, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, fontSize = 24.sp, color = lk.ink) }
}
