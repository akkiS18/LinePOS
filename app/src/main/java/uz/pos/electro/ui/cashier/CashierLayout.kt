package uz.pos.electro.ui.cashier

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.data.model.CartItemModel
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom

/** Maket "Kassa" (Main.dc.html): qidiruv + skaner, chiplar, savat kartochkalari, jami va tugmalar. */
@Composable
internal fun CashierMainLayout(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    searchResults: List<CashierViewModel.CashierSearchResult>,
    onPickResult: (CashierViewModel.CashierSearchResult) -> Unit,
    onOpenScanner: () -> Unit,
    heldCount: Int,
    onOpenHeld: () -> Unit,
    customer: DebtCustomerItemDto?,
    onPickCustomer: () -> Unit,
    onClearCustomer: () -> Unit,
    onOpenDiscount: () -> Unit,
    onClearCart: () -> Unit,
    cartItems: List<CartItemModel>,
    onEditItem: (Int) -> Unit,
    onIncrease: (Int) -> Unit,
    onDecrease: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onTogglePrice: (Int) -> Unit,
    subtotal: Double,
    discount: Double,
    total: Double,
    onHold: () -> Unit,
    onBrak: () -> Unit,
    onPay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lk = MaterialTheme.lk
    Column(modifier.fillMaxSize().background(lk.bg)) {
        // ---- Qidiruv + kamera skaneri ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(lk.surface)
                    .border(1.dp, if (searchQuery.isNotEmpty()) lk.accent else lk.strong, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = lk.ink3, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Tovar nomi yoki shtrix-kod", fontSize = 15.sp, color = lk.ink3, maxLines = 1)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = lk.ink),
                        cursorBrush = SolidColor(lk.accentInk),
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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(lk.accent)
                    .clickable(onClickLabel = "Kamera bilan skanerlash", onClick = onOpenScanner),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Kamera bilan skanerlash", tint = lk.onAccent, modifier = Modifier.size(22.dp))
            }
        }

        // ---- Chiplar ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(
                    text = "Kutishda: $heldCount",
                    icon = Icons.Outlined.Pause,
                    iconTint = lk.warn,
                    onClick = onOpenHeld
                )
                if (customer != null) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .background(lk.warnSoft)
                            .clickable(onClick = onPickCustomer)
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(customer.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.warn, maxLines = 1)
                        Icon(
                            Icons.Outlined.Close, contentDescription = "Mijozni olib tashlash", tint = lk.warn,
                            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClearCustomer).padding(8.dp)
                        )
                    }
                } else {
                    Chip(text = "Mijoz", icon = Icons.Outlined.PersonAdd, iconTint = lk.ink2, onClick = onPickCustomer)
                }
                Chip(
                    text = if (discount > 0.5) "Chegirma −${formatSom(discount)}" else "% Chegirma",
                    icon = null,
                    iconTint = lk.ok,
                    highlighted = discount > 0.5,
                    onClick = onOpenDiscount
                )
            }
            if (cartItems.isNotEmpty()) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Savatni tozalash", onClick = onClearCart),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.DeleteSweep, contentDescription = "Savatni tozalash", tint = lk.bad, modifier = Modifier.size(20.dp)) }
            }
        }

        // ---- Savat / qidiruv natijalari ----
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (cartItems.isEmpty()) {
                EmptyCart()
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp)
                ) {
                    itemsIndexed(cartItems, key = { i, it -> "${it.product.id}-${it.warehouseGuid}-$i" }) { index, item ->
                        CartCard(
                            item = item,
                            onEdit = { onEditItem(index) },
                            onIncrease = { onIncrease(index) },
                            onDecrease = { onDecrease(index) },
                            onRemove = { onRemove(index) },
                            onTogglePrice = { onTogglePrice(index) }
                        )
                    }
                }
            }
            if (searchQuery.isNotBlank() && searchResults.isNotEmpty()) {
                SearchResultsPanel(searchResults, onPickResult)
            }
        }

        // ---- Jami va tugmalar ----
        Column(Modifier.fillMaxWidth().background(lk.surface)) {
            HorizontalDivider(thickness = 1.dp, color = lk.line)
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (discount > 0.5) {
                    Row {
                        Text("${cartItems.size} xil tovar · oraliq jami", fontSize = 13.sp, color = lk.ink3, modifier = Modifier.weight(1f))
                        Text(formatSom(subtotal), fontSize = 13.sp, color = lk.ink3)
                    }
                    Row {
                        Text("Chegirma", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ok, modifier = Modifier.weight(1f))
                        Text("−${formatSom(discount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ok)
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (discount > 0.5) "Jami" else "Jami · ${cartItems.size} xil tovar",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f).padding(bottom = 4.dp)
                    )
                    Text(formatSom(total), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink)
                    Text(" so'm", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2, modifier = Modifier.padding(bottom = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onHold,
                        enabled = cartItems.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, lk.strong),
                        modifier = Modifier.height(52.dp)
                    ) { Text("Kutish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink) }
                    OutlinedButton(
                        onClick = onBrak,
                        enabled = cartItems.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, lk.badLine),
                        modifier = Modifier.height(52.dp)
                    ) { Text("Brak", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad) }
                    Button(
                        onClick = onPay,
                        enabled = cartItems.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = lk.accent, contentColor = lk.onAccent,
                            disabledContainerColor = lk.soft, disabledContentColor = lk.ink3
                        ),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) { Text("To'lov", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun Chip(
    text: String,
    icon: ImageVector?,
    iconTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    val lk = MaterialTheme.lk
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) lk.okSoft else lk.surface)
            .border(1.dp, if (highlighted) lk.okLine else lk.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (highlighted) lk.ok else lk.ink2, maxLines = 1)
    }
}

@Composable
private fun EmptyCart() {
    val lk = MaterialTheme.lk
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(lk.accentSoft),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.ShoppingCart, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(12.dp))
        Text("Savat bo'sh", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = lk.ink)
        Spacer(Modifier.height(4.dp))
        Text("Shtrix-kodni skanerlang yoki qidiruvdan qo'shing", fontSize = 13.sp, color = lk.ink3)
    }
}

@Composable
private fun CartCard(
    item: CartItemModel,
    onEdit: () -> Unit,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onRemove: () -> Unit,
    onTogglePrice: () -> Unit
) {
    val lk = MaterialTheme.lk
    val unit = unitLabel(item.product.unitType)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(lk.surface)
            .border(1.dp, lk.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onEdit)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.product.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, lineHeight = 19.sp)
                Text(
                    buildString {
                        append("${formatSom(item.priceAtSale)} so'm · $unit")
                        if (!item.warehouseName.isNullOrBlank()) append(" · ${item.warehouseName}")
                    },
                    fontSize = 12.sp, color = lk.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.hasSellingPrice2) {
                        Text(
                            if (item.isPrice2Active || (item.listPrice != null && item.listPrice == item.product.sellingPrice2)) "2-narx" else "1-narx",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(lk.accentSoft).clickable(onClick = onTogglePrice).padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (item.isDiscounted) {
                        Text(
                            "Chegirma −${formatSom(item.unitDiscount)} / $unit",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.ok,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(lk.okSoft).padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(formatSom(item.totalPrice), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, lk.strong, RoundedCornerShape(10.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QtyButton("−", "Kamaytirish", onDecrease)
                Text(formatQty(item.quantity), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                QtyButton("+", "Ko'paytirish", onIncrease)
            }
            Spacer(Modifier.weight(1f))
            SquareIcon(Icons.Outlined.Edit, "Narx, miqdor va chegirma", lk.soft, lk.ink2, onEdit)
            SquareIcon(Icons.Outlined.Delete, "Savatdan olib tashlash", lk.badSoft, lk.bad, onRemove)
        }
    }
}

@Composable
private fun QtyButton(symbol: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(width = 44.dp, height = 40.dp).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, fontSize = 20.sp, color = MaterialTheme.lk.ink) }
}

@Composable
private fun SquareIcon(icon: ImageVector, label: String, bg: androidx.compose.ui.graphics.Color, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(bg).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun SearchResultsPanel(results: List<CashierViewModel.CashierSearchResult>, onPick: (CashierViewModel.CashierSearchResult) -> Unit) {
    val lk = MaterialTheme.lk
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(lk.surface)
            .border(1.dp, lk.strong, RoundedCornerShape(14.dp))
    ) {
        LazyColumn {
            itemsIndexed(results) { _, r ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { onPick(r) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (results.any { it.warehouseIndex > 1 }) {
                        Text(
                            "${r.warehouseIndex}",
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(lk.accentSoft).padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    uz.pos.electro.ui.components.ProductThumb(r.product.guid, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.product.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, maxLines = 2)
                        Text(
                            "Qoldiq: ${formatQty(r.stockQuantity)} ${unitLabel(r.product.unitType)}" +
                                if (results.any { it.warehouseIndex > 1 }) " · ${r.warehouseName}" else "",
                            fontSize = 12.sp, color = if (r.stockQuantity <= 0) lk.bad else lk.ink3
                        )
                    }
                    Text(formatSom(r.product.sellingPrice), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.accentInk)
                }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
            }
        }
    }
}
