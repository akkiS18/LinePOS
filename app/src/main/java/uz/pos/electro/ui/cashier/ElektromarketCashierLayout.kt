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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.data.image.ProductImages
import uz.pos.electro.data.model.CartItemModel
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.ui.components.PosNumpad
import uz.pos.electro.ui.components.ProductThumb
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom
import kotlin.math.abs

/**
 * Elektromarket uchun eski Kassa UX ko'rinishi, yangi MaterialTheme.lk ranglari bilan.
 */
@Composable
internal fun ElektromarketCashierLayout(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    searchResults: List<CashierViewModel.CashierSearchResult>,
    onPickResult: (CashierViewModel.CashierSearchResult) -> Unit,
    onOpenScanner: () -> Unit,
    heldCount: Int,
    onOpenHeld: () -> Unit,
    customer: DebtCustomerItemDto?,
    onClearCustomer: () -> Unit,
    onClearCart: () -> Unit,
    cartItems: List<CartItemModel>,
    onEditItem: (Int) -> Unit,
    onIncrease: (Int) -> Unit,
    onDecrease: (Int) -> Unit,
    onTogglePrice: (Int) -> Unit,
    total: Double,
    onHoldImmediate: () -> Unit,
    onBrak: () -> Unit,
    onPay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lk = MaterialTheme.lk
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(lk.bg)
            .padding(12.dp)
    ) {
        // 1. Yuqori qism: Qidiruv paneli va Muzlatilganlar (Hold) tugmasi
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(lk.surface)
                    .border(
                        1.dp,
                        if (searchQuery.isNotEmpty()) lk.accent else lk.strong,
                        RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Qidiruv",
                    tint = lk.accentInk,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Qidirish...", fontSize = 15.sp, color = lk.ink3, maxLines = 1)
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
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Tozalash",
                        tint = lk.ink3,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { onSearchChange("") }
                            .padding(6.dp)
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            // Muzlatilgan savatlar ro'yxati tugmasi
            Surface(
                onClick = onOpenHeld,
                shape = CircleShape,
                color = lk.surface,
                border = BorderStroke(1.dp, lk.line),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BadgedBox(
                        badge = {
                            if (heldCount > 0) {
                                Badge(
                                    containerColor = lk.bad,
                                    contentColor = Color.White
                                ) { Text(heldCount.toString(), fontWeight = FontWeight.Bold) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.PauseCircle,
                            contentDescription = "Muzlatilganlar",
                            tint = lk.accentInk,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // 1b. Jonli qidiruv natijalari (ro'yxat darhol qidiruv ostida)
        if (searchResults.isNotEmpty() && searchQuery.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(lk.surface)
                    .border(1.dp, lk.strong, RoundedCornerShape(16.dp))
            ) {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(searchResults) { result ->
                        val hasPhoto = remember(result.product.guid) { ProductImages.exists(result.product.guid) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickResult(result) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                val isPrimaryWh = result.warehouseIndex == 1
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isPrimaryWh) lk.accentSoft else lk.okSoft)
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${result.warehouseIndex}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPrimaryWh) lk.accentInk else lk.ok
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                if (hasPhoto) {
                                    ProductThumb(result.product.guid, 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = result.product.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = lk.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Qoldiq: ${formatQty(result.stockQuantity)} ${unitLabel(result.product.unitType)}",
                                        fontSize = 12.sp,
                                        color = if (result.stockQuantity <= 0) lk.bad else lk.ink3
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${formatSom(result.product.sellingPrice)} so'm",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = lk.accentInk
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = lk.soft)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 2. Savat / Chek kartasi
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(lk.surface)
                .border(1.dp, lk.line, RoundedCornerShape(20.dp))
        ) {
            if (cartItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(lk.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ShoppingCart,
                                contentDescription = "Savat",
                                modifier = Modifier.size(30.dp),
                                tint = lk.accentInk
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Savat bo'sh",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = lk.ink
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Shtrix-kodni skanerlang yoki qidiruvdan qo'shing",
                            fontSize = 13.sp,
                            color = lk.ink3,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SAVAT (${cartItems.size} xil tovar)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = lk.accentInk
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Brak (0 so'm)
                            Surface(
                                onClick = onBrak,
                                shape = CircleShape,
                                color = lk.badSoft,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = "Brak (0 so'm)",
                                        tint = lk.bad,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Savatni tozalash
                            Surface(
                                onClick = onClearCart,
                                shape = CircleShape,
                                color = lk.badSoft,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = "Tozalash",
                                        tint = lk.bad,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // 1-bosishda Savatni muzlatish (Hold)
                            Surface(
                                onClick = onHoldImmediate,
                                shape = CircleShape,
                                color = lk.accentSoft,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PauseCircle,
                                        contentDescription = "Hold",
                                        tint = lk.accentInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    customer?.let { cust ->
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(lk.warnSoft)
                                .border(1.dp, lk.warn.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text("Nasiya: ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.warn)
                                Text(cust.name, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(" (${formatSom(cust.balanceUz)} so'm)", fontSize = 11.sp, color = lk.warn)
                            }
                            IconButton(
                                onClick = onClearCustomer,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Bekor qilish",
                                    tint = lk.warn,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(cartItems, key = { i, it -> "${it.product.id}-${it.warehouseGuid}-$i" }) { index, item ->
                            ElektromarketCartRow(
                                item = item,
                                onItemClick = { onEditItem(index) },
                                onTogglePrice = { onTogglePrice(index) },
                                onIncrease = { onIncrease(index) },
                                onDecrease = { onDecrease(index) }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3. Pastki Hero panel: Jami to'lov, Skaner va SOTISH tugmasi
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(lk.hero)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "JAMI TO'LOV:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = lk.heroSub
                    )
                    Text(
                        text = "${formatSom(total)} SO'M",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                // Oq doira skaner tugmasi
                Surface(
                    onClick = onOpenScanner,
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = "Skaner",
                            tint = lk.accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = onPay,
                enabled = cartItems.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = lk.okSolid,
                    contentColor = Color.White,
                    disabledContainerColor = Color.White.copy(alpha = 0.22f),
                    disabledContentColor = Color.White.copy(alpha = 0.55f)
                )
            ) {
                Icon(
                    imageVector = Icons.Default.PointOfSale,
                    contentDescription = "Sotish"
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "SOTISH",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun ElektromarketCartRow(
    item: CartItemModel,
    onItemClick: () -> Unit,
    onTogglePrice: () -> Unit,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit
) {
    val lk = MaterialTheme.lk
    val unit = when (item.product.unitType) {
        UnitType.METR -> "m"
        UnitType.KG -> "kg"
        UnitType.DONA -> "ta"
    }
    val qtyText = formatQty(item.quantity)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(lk.soft)
            .border(1.dp, lk.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onItemClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // 1-qator: 1/2-narx chipi + Tovar nomi + Jami narx
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (item.hasSellingPrice2) {
                    Surface(
                        onClick = onTogglePrice,
                        shape = RoundedCornerShape(8.dp),
                        color = if (item.isPrice2Active) lk.okSolid else lk.accentSoft,
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Narxni almashtirish",
                                modifier = Modifier.size(13.dp),
                                tint = if (item.isPrice2Active) Color.White else lk.accentInk
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (item.isPrice2Active) "2-narx" else "1-narx",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (item.isPrice2Active) Color.White else lk.accentInk
                            )
                        }
                    }
                }

                Text(
                    text = item.product.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = lk.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Text(
                text = "${formatSom(item.totalPrice)} so'm",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = lk.accentInk
            )
        }

        Spacer(Modifier.height(6.dp))

        // 2-qator: Birlik narxi + ombor badge + [-] miqdor [+]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = "$qtyText $unit × ${formatSom(item.priceAtSale)} so'm",
                    fontSize = 12.sp,
                    color = lk.ink2
                )

                if (item.hasWarehouse) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(lk.accentSoft)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = item.warehouseName ?: "",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lk.accentInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onDecrease,
                    shape = CircleShape,
                    color = lk.surface,
                    border = BorderStroke(1.dp, lk.line),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Kamaytirish",
                            modifier = Modifier.size(14.dp),
                            tint = lk.accentInk
                        )
                    }
                }

                Text(
                    text = qtyText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    color = lk.ink
                )

                Surface(
                    onClick = onIncrease,
                    shape = CircleShape,
                    color = lk.surface,
                    border = BorderStroke(1.dp, lk.line),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Oshirish",
                            modifier = Modifier.size(14.dp),
                            tint = lk.accentInk
                        )
                    }
                }
            }
        }
    }
}

private enum class ElektromarketEditTarget { QUANTITY, PRICE }

/**
 * Elektromarket uchun eski PosNumpad savat qatorini tahrirlash dialogi (MaterialTheme.lk uslubida).
 */
@Composable
internal fun ElektromarketEditCartItemDialog(
    item: CartItemModel,
    onDismissRequest: () -> Unit,
    onSave: (newQuantity: Double, newPrice: Double) -> Unit,
    onDelete: () -> Unit
) {
    val lk = MaterialTheme.lk
    var quantityText by remember {
        val qty = item.quantity
        mutableStateOf(if (qty % 1.0 == 0.0) qty.toLong().toString() else qty.toString())
    }
    var priceText by remember {
        val pr = item.priceAtSale
        mutableStateOf(if (pr % 1.0 == 0.0) pr.toLong().toString() else pr.toString())
    }
    var activeField by remember { mutableStateOf(ElektromarketEditTarget.QUANTITY) }
    val unitText = when (item.product.unitType) {
        UnitType.METR -> "Metr"
        UnitType.KG -> "Kg"
        UnitType.DONA -> "Dona"
    }

    fun handleNumberInput(char: String) {
        if (activeField == ElektromarketEditTarget.QUANTITY) {
            if (char == "." && quantityText.contains(".")) return
            if (quantityText == "0" && char != ".") quantityText = char
            else quantityText += char
        } else {
            if (char == "." && priceText.contains(".")) return
            if (priceText == "0" && char != ".") priceText = char
            else priceText += char
        }
    }

    fun handleBackspace() {
        if (activeField == ElektromarketEditTarget.QUANTITY) {
            if (quantityText.isNotEmpty()) {
                quantityText = quantityText.dropLast(1)
                if (quantityText.isEmpty()) quantityText = "0"
            }
        } else {
            if (priceText.isNotEmpty()) {
                priceText = priceText.dropLast(1)
                if (priceText.isEmpty()) priceText = "0"
            }
        }
    }

    fun handleClear() {
        if (activeField == ElektromarketEditTarget.QUANTITY) quantityText = "0" else priceText = "0"
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 12.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(lk.surface)
                .border(1.dp, lk.line, RoundedCornerShape(24.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.product.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = lk.ink
                    )
                    Text(
                        text = "Asl narxi: ${formatSom(item.product.sellingPrice)} so'm",
                        fontSize = 12.sp,
                        color = lk.ink3
                    )
                }
                IconButton(onClick = onDismissRequest, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Yopish", tint = lk.ink3)
                }
            }

            if (item.hasSellingPrice2) {
                Spacer(Modifier.height(10.dp))
                val p1 = item.product.sellingPrice
                val p2 = item.product.sellingPrice2 ?: 0.0
                val curPrice = priceText.toDoubleOrNull() ?: 0.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { priceText = if (p1 % 1.0 == 0.0) p1.toLong().toString() else p1.toString() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (abs(curPrice - p1) < 0.01) lk.accentSoft else lk.soft,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "1-narx: ${formatSom(p1)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (abs(curPrice - p1) < 0.01) lk.accentInk else lk.ink2,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                    Surface(
                        onClick = { priceText = if (p2 % 1.0 == 0.0) p2.toLong().toString() else p2.toString() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (abs(curPrice - p2) < 0.01) lk.okSoft else lk.soft,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "2-narx: ${formatSom(p2)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (abs(curPrice - p2) < 0.01) lk.ok else lk.ink2,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val qtySelected = activeField == ElektromarketEditTarget.QUANTITY
                Surface(
                    onClick = { activeField = ElektromarketEditTarget.QUANTITY },
                    shape = RoundedCornerShape(16.dp),
                    color = if (qtySelected) lk.accentSoft else lk.soft,
                    border = BorderStroke(if (qtySelected) 2.dp else 1.dp, if (qtySelected) lk.accent else lk.line),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = "Miqdor ($unitText)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (qtySelected) lk.accentInk else lk.ink3
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = quantityText.ifEmpty { "0" },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = lk.ink
                        )
                    }
                }

                val priceSelected = activeField == ElektromarketEditTarget.PRICE
                Surface(
                    onClick = { activeField = ElektromarketEditTarget.PRICE },
                    shape = RoundedCornerShape(16.dp),
                    color = if (priceSelected) lk.accentSoft else lk.soft,
                    border = BorderStroke(if (priceSelected) 2.dp else 1.dp, if (priceSelected) lk.accent else lk.line),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = "Narx (so'm)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (priceSelected) lk.accentInk else lk.ink3
                        )
                        Spacer(Modifier.height(4.dp))
                        val prVal = priceText.toDoubleOrNull() ?: 0.0
                        Text(
                            text = formatSom(prVal),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = lk.ink
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            PosNumpad(
                onNumberClick = { handleNumberInput(it) },
                onBackspaceClick = { handleBackspace() },
                onClearClick = { handleClear() },
                showDecimal = activeField == ElektromarketEditTarget.QUANTITY
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onDelete,
                    shape = CircleShape,
                    color = lk.badSoft,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "O'chirish",
                            tint = lk.bad,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        val finalQty = quantityText.toDoubleOrNull() ?: item.quantity
                        val finalPrice = priceText.toDoubleOrNull() ?: item.priceAtSale
                        if (finalQty > 0) {
                            onSave(finalQty, finalPrice)
                            onDismissRequest()
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = lk.accent,
                        contentColor = lk.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Saqlash", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    }
}
