package uz.pos.electro.ui.products

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.local.entity.ProductEntity
import uz.pos.electro.data.local.entity.WarehouseEntity
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.data.repository.WarehouseWithStats
import uz.pos.electro.ui.components.ProductThumb
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.formatSom

/**
 * Elektromarket uchun eski 3 bosqichli Ombor UX (Omborlar -> Kategoriyalar -> Tovarlar),
 * yangi MaterialTheme.lk ranglari va tovar rasmlari (ProductThumb) bilan.
 */
@Composable
internal fun ElektromarketOmborLayout(
    selectedWarehouse: WarehouseEntity?,
    warehousesWithStats: List<WarehouseWithStats>,
    stocksInWarehouse: Map<String, Double>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenAddWarehouse: () -> Unit,
    onOpenTransfer: () -> Unit,
    onSelectWarehouse: (WarehouseEntity) -> Unit,
    onExitWarehouse: () -> Unit,
    onSetPrimaryWarehouse: (String) -> Unit,
    onDeleteWarehouse: (String) -> Unit,
    categoryItems: List<CategoryItem>,
    currentCategory: String?,
    onEnterCategory: (String) -> Unit,
    onExitCategory: () -> Unit,
    products: List<ProductEntity>,
    selectedLowStockGuids: Set<String>,
    isOnlySelectedFilterActive: Boolean,
    onToggleSelectLowStock: (String) -> Unit,
    onSelectAllLowStock: () -> Unit,
    onClearSelectedLowStock: () -> Unit,
    onToggleOnlySelected: () -> Unit,
    onOpenOrder: () -> Unit,
    onAddProduct: () -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onQuickKirim: (ProductEntity) -> Unit,
    onDeleteProduct: (ProductEntity) -> Unit
) {
    val lk = MaterialTheme.lk
    val isSearching = searchQuery.isNotBlank()
    val isInsideCategory = currentCategory != null || isSearching
    val isLowStockCategory = currentCategory == CATEGORY_LOW_STOCK

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = lk.bg,
        floatingActionButton = {
            if (isLowStockCategory && selectedLowStockGuids.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onOpenOrder,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.ShoppingCart,
                            contentDescription = "Buyurtma",
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    text = {
                        Text(
                            text = "Buyurtma (${selectedLowStockGuids.size} ta)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    },
                    shape = CircleShape,
                    containerColor = lk.accent,
                    contentColor = lk.onAccent,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
                )
            } else if (selectedWarehouse != null) {
                FloatingActionButton(
                    onClick = onAddProduct,
                    shape = CircleShape,
                    containerColor = lk.accent,
                    contentColor = lk.onAccent,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Yangi mahsulot",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // 1. Qidiruv va Skaner tugmasi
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

                Surface(
                    onClick = onOpenScanner,
                    shape = CircleShape,
                    color = lk.surface,
                    border = BorderStroke(1.dp, lk.line),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = "Skaner",
                            tint = lk.accentInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (selectedWarehouse == null && !isSearching) {
                // LEVEL 0: OMBORLAR KARTALARI
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OMBORLAR (${warehousesWithStats.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = lk.accentInk
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onOpenAddWarehouse,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, lk.strong),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Yangi", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.accentInk)
                        }

                        OutlinedButton(
                            onClick = onOpenTransfer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, lk.strong),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ko'chirish", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.accentInk)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (warehousesWithStats.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Omborlar mavjud emas", color = lk.ink3)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(warehousesWithStats, key = { it.warehouse.guid }) { stats ->
                            ElektromarketWarehouseCard(
                                stats = stats,
                                onSelect = { onSelectWarehouse(stats.warehouse) },
                                onSetPrimary = { onSetPrimaryWarehouse(stats.warehouse.guid) },
                                onDelete = { onDeleteWarehouse(stats.warehouse.guid) }
                            )
                        }
                    }
                }
            } else {
                // LEVEL 1 / 2: TANLANGAN OMBOR ICHIDA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onExitWarehouse,
                        shape = CircleShape,
                        color = lk.accentSoft,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Omborlar",
                                tint = lk.accentInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Text(
                        text = selectedWarehouse?.name ?: "Barcha omborlar",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = lk.accentInk
                    )

                    if (selectedWarehouse?.isPrimary == true) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(lk.warnSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Asosiy",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = lk.warn
                            )
                        }
                    }
                }

                if (isInsideCategory) {
                    // LEVEL 2: KATEGORIYA YOKI QIDIRUV NATIJALARI RO'YXATI
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onExitCategory,
                            shape = CircleShape,
                            color = lk.soft,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Ortga",
                                    tint = lk.accentInk,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Text(
                            text = if (isSearching) "Qidiruv natijalari" else (currentCategory ?: "Barchasi"),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = lk.ink
                        )

                        Spacer(Modifier.width(6.dp))

                        Text(
                            text = "(${products.size} ta tovar)",
                            fontSize = 12.sp,
                            color = lk.ink3
                        )
                    }

                    if (isLowStockCategory) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onSelectAllLowStock,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, lk.strong),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = lk.accentInk, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Barchasi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            }

                            if (selectedLowStockGuids.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onClearSelectedLowStock,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, lk.badLine),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = lk.bad, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tozalash", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = lk.bad)
                                }
                            }

                            Surface(
                                onClick = onToggleOnlySelected,
                                shape = CircleShape,
                                color = if (isOnlySelectedFilterActive) lk.accent else lk.surface,
                                border = if (!isOnlySelectedFilterActive) BorderStroke(1.dp, lk.strong) else null,
                                modifier = Modifier.height(32.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = if (selectedLowStockGuids.isNotEmpty()) "Tanlanganlar (${selectedLowStockGuids.size})" else "Tanlanganlar",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isOnlySelectedFilterActive) lk.onAccent else lk.ink
                                    )
                                }
                            }

                            if (selectedLowStockGuids.isNotEmpty()) {
                                Button(
                                    onClick = onOpenOrder,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = lk.okSolid, contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(Icons.Outlined.ShoppingCart, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Zakaz (${selectedLowStockGuids.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (products.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    isSearching -> "Mahsulot topilmadi"
                                    currentCategory == CATEGORY_LOW_STOCK -> "Kam qolgan tovarlar mavjud emas (Ombor to'liq)"
                                    else -> "Ushbu kategoriyada mahsulotlar mavjud emas"
                                },
                                color = lk.ink3,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(products, key = { it.id }) { product ->
                                val isSelected = selectedLowStockGuids.contains(product.guid)
                                ElektromarketProductCard(
                                    product = product,
                                    stockOverride = stocksInWarehouse[product.guid],
                                    isSelectable = isLowStockCategory,
                                    isSelected = isSelected,
                                    onToggleSelect = { onToggleSelectLowStock(product.guid) },
                                    onEditClick = { onEditProduct(product) },
                                    onQuickStockClick = { onQuickKirim(product) },
                                    onDeleteClick = { onDeleteProduct(product) }
                                )
                            }
                        }
                    }
                } else {
                    // LEVEL 1: 2 USTUNLI KATEGORIYA KARTALARI
                    Text(
                        text = "KATEGORIYALAR (${categoryItems.size})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = lk.accentInk
                    )

                    Spacer(Modifier.height(10.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(categoryItems, key = { it.name }) { categoryItem ->
                            ElektromarketCategoryCard(
                                categoryItem = categoryItem,
                                onClick = { onEnterCategory(categoryItem.name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ElektromarketWarehouseCard(
    stats: WarehouseWithStats,
    onSelect: () -> Unit,
    onSetPrimary: () -> Unit,
    onDelete: () -> Unit
) {
    val lk = MaterialTheme.lk
    val isPrimary = stats.warehouse.isPrimary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(lk.surface)
            .border(
                width = if (isPrimary) 1.5.dp else 1.dp,
                color = if (isPrimary) lk.accent else lk.line,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onSelect)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isPrimary) lk.accent else lk.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Inventory2,
                        contentDescription = null,
                        tint = if (isPrimary) lk.onAccent else lk.accentInk,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column {
                    Text(
                        text = stats.warehouse.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = lk.ink
                    )
                    Text(
                        text = if (isPrimary) "Asosiy ombor (sotuv uchun)" else "Qo'shimcha ombor",
                        fontSize = 11.sp,
                        fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isPrimary) lk.accentInk else lk.ink3
                    )
                }
            }

            if (!isPrimary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onSetPrimary,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Asosiy qilish", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lk.accentInk)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "O'chirish",
                            tint = lk.bad,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 3 ta statistika ko'rsatkichi
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(lk.soft)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Tovar turlari", fontSize = 10.sp, color = lk.ink3)
                Text("${stats.productCount} ta", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Jami qoldiq", fontSize = 10.sp, color = lk.ink3)
                Text("${qtyText(stats.totalQuantity)} ta", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Jami qiymati", fontSize = 10.sp, color = lk.ink3)
                Text("${formatSom(stats.totalStockValue)} so'm", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.ok)
            }
        }

        Button(
            onClick = onSelect,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isPrimary) lk.accent else lk.okSolid,
                contentColor = Color.White
            )
        ) {
            Text("${stats.warehouse.name}ga kirish", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ElektromarketCategoryCard(
    categoryItem: CategoryItem,
    onClick: () -> Unit
) {
    val lk = MaterialTheme.lk
    val isAll = categoryItem.name == "Barchasi"
    val isLowStock = categoryItem.name == CATEGORY_LOW_STOCK
    val hasLowStock = isLowStock && categoryItem.productCount > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isAll) lk.hero else lk.surface)
            .then(
                when {
                    isAll -> Modifier
                    hasLowStock -> Modifier.border(1.5.dp, lk.badLine, RoundedCornerShape(18.dp))
                    else -> Modifier.border(1.dp, lk.line, RoundedCornerShape(18.dp))
                }
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isAll -> Color.White.copy(alpha = 0.18f)
                            hasLowStock -> lk.badSoft
                            else -> lk.accentSoft
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isAll -> Icons.Outlined.Inventory2
                        isLowStock -> Icons.Outlined.WarningAmber
                        else -> Icons.Outlined.Folder
                    },
                    contentDescription = null,
                    tint = when {
                        isAll -> Color.White
                        hasLowStock -> lk.bad
                        else -> lk.accentInk
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = if (isAll) Color.White.copy(alpha = 0.7f) else lk.ink3.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }

        Column {
            Text(
                text = categoryItem.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    isAll -> Color.White
                    hasLowStock -> lk.bad
                    else -> lk.ink
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isLowStock && hasLowStock) "${categoryItem.productCount} ta kam qolgan" else "${categoryItem.productCount} ta mahsulot",
                fontSize = 12.sp,
                fontWeight = if (hasLowStock) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    isAll -> lk.heroSub
                    hasLowStock -> lk.bad
                    else -> lk.ink3
                }
            )
        }
    }
}

@Composable
private fun ElektromarketProductCard(
    product: ProductEntity,
    stockOverride: Double? = null,
    isSelectable: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit,
    onEditClick: () -> Unit,
    onQuickStockClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val lk = MaterialTheme.lk
    val currentStock = stockOverride ?: product.stockQuantity
    val isLowStock = currentStock <= product.minStockAlert
    val isNegativeStock = currentStock < 0
    val isOut = currentStock == 0.0

    val unit = when (product.unitType) {
        UnitType.METR -> "m"
        UnitType.KG -> "kg"
        UnitType.DONA -> "ta"
    }
    val stockText = if (currentStock % 1.0 == 0.0) currentStock.toLong().toString() else qtyText(currentStock)
    val costPriceText = if (product.costCurrency == "USD") "$${qtyText(product.costPrice)}" else "${formatSom(product.costPrice)} so'm"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) lk.accentSoft.copy(alpha = 0.4f) else lk.surface)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = when {
                    isSelected -> lk.accent
                    isLowStock -> lk.badLine
                    else -> lk.line
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable {
                if (isSelectable) onToggleSelect() else onEditClick()
            }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectable) {
            Surface(
                onClick = onToggleSelect,
                shape = CircleShape,
                color = if (isSelected) lk.accent else Color.Transparent,
                border = BorderStroke(1.5.dp, if (isSelected) lk.accent else lk.strong),
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Tanlangan",
                            tint = lk.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
        }

        // Yangi versiyadagi rasm qismi saqlanib qoladi
        ProductThumb(guid = product.guid, size = 48.dp)
        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = product.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = lk.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isLowStock) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = "Kam qolgan",
                        tint = lk.bad,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "Sotish: ${formatSom(product.sellingPrice)} so'm",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = lk.ink2
            )
            Text(
                text = "Tan: $costPriceText",
                fontSize = 11.sp,
                color = lk.ink3
            )

            if (!product.barcode.isNullOrBlank()) {
                Text(
                    text = "Barkod: ${product.barcode}",
                    fontSize = 11.sp,
                    color = lk.accentInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (product.note.isNotBlank()) {
                Text(
                    text = product.note,
                    fontSize = 11.sp,
                    color = lk.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            val (pillBg, pillFg) = when {
                isNegativeStock || isOut -> lk.badSoft to lk.bad
                isLowStock -> lk.warnSoft to lk.warn
                else -> lk.accentSoft to lk.accentInk
            }
            Surface(
                onClick = onQuickStockClick,
                shape = CircleShape,
                color = pillBg,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isNegativeStock) "⚠ $stockText $unit +" else "$stockText $unit +",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillFg
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onEditClick,
                    shape = CircleShape,
                    color = lk.accentSoft,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Tahrirlash",
                            tint = lk.accentInk,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    onClick = onDeleteClick,
                    shape = CircleShape,
                    color = lk.badSoft,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "O'chirish",
                            tint = lk.bad,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
