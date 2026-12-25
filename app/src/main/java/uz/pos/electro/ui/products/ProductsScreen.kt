package uz.pos.electro.ui.products

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon

import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import uz.pos.electro.data.local.entity.WarehouseEntity
import uz.pos.electro.data.repository.WarehouseWithStats
import uz.pos.electro.data.local.entity.ProductEntity
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.scanner.CameraScannerDialog
import uz.pos.electro.ui.theme.LinePrimary
import uz.pos.electro.ui.theme.LineSecondary
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ProductsScreen(
    viewModel: ProductViewModel
) {
    val products by viewModel.products.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val categoryItems by viewModel.categoryItems.collectAsState()
    val currentCategory by viewModel.currentViewCategory.collectAsState()
    val selectedWarehouse by viewModel.selectedWarehouse.collectAsState()
    val warehousesWithStats by viewModel.warehousesWithStats.collectAsState()
    val stocksInWarehouse by viewModel.stocksInSelectedWarehouse.collectAsState()
    val isAddWarehouseOpen by viewModel.isAddWarehouseOpen.collectAsState()
    val isTransferOpen by viewModel.isTransferOpen.collectAsState()
    val selectedLowStockGuids by viewModel.selectedLowStockGuids.collectAsState()
    val isOnlySelectedFilterActive by viewModel.isOnlySelectedFilterActive.collectAsState()
    val selectedLowStockProducts by viewModel.selectedLowStockProducts.collectAsState()
    val quickStockProduct by viewModel.quickStockProduct.collectAsState()
    val quickStockQuantityInput by viewModel.quickStockQuantityInput.collectAsState()
    val quickStockErrorMessage by viewModel.quickStockErrorMessage.collectAsState()

    var isCameraScannerOpen by remember { mutableStateOf(false) }
    var isReorderSheetOpen by remember { mutableStateOf(false) }
    var productToDelete by remember { mutableStateOf<ProductEntity?>(null) }

    val isSearching = searchQuery.isNotBlank()
    val isInsideCategory = currentCategory != null || isSearching
    val isLowStockCategory = currentCategory == CATEGORY_LOW_STOCK

    // Back handling: 1st back click clears search query
    BackHandler(enabled = searchQuery.isNotBlank()) {
        viewModel.onSearchQueryChanged("")
    }

    // Back handling: 2nd back click exits category to 2-column grid
    BackHandler(enabled = searchQuery.isBlank() && currentCategory != null) {
        viewModel.exitCategory()
    }

    // Back handling (Elektromarket): 3rd back click exits warehouse to warehouse cards list
    if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
        BackHandler(enabled = searchQuery.isBlank() && currentCategory == null && selectedWarehouse != null) {
            viewModel.exitWarehouse()
        }
    }

    val scopedProducts by viewModel.scopedProducts.collectAsState()
    var isWarehousePickerOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
            ElektromarketOmborLayout(
                selectedWarehouse = selectedWarehouse,
                warehousesWithStats = warehousesWithStats,
                stocksInWarehouse = stocksInWarehouse,
                searchQuery = searchQuery,
                onSearchChange = { viewModel.onSearchQueryChanged(it) },
                onOpenScanner = { isCameraScannerOpen = true },
                onOpenAddWarehouse = { viewModel.openAddWarehouseDialog() },
                onOpenTransfer = { viewModel.openTransferDialog() },
                onSelectWarehouse = { viewModel.selectWarehouse(it) },
                onExitWarehouse = { viewModel.exitWarehouse() },
                onSetPrimaryWarehouse = { viewModel.setPrimaryWarehouse(it) },
                onDeleteWarehouse = { viewModel.deleteWarehouse(it) },
                categoryItems = categoryItems,
                currentCategory = currentCategory,
                onEnterCategory = { viewModel.enterCategory(it) },
                onExitCategory = { viewModel.exitCategory() },
                products = products,
                selectedLowStockGuids = selectedLowStockGuids,
                isOnlySelectedFilterActive = isOnlySelectedFilterActive,
                onToggleSelectLowStock = { viewModel.toggleSelectLowStock(it) },
                onSelectAllLowStock = { viewModel.selectAllLowStock(products) },
                onClearSelectedLowStock = { viewModel.clearSelectedLowStock() },
                onToggleOnlySelected = { viewModel.setOnlySelectedFilter(!isOnlySelectedFilterActive) },
                onOpenOrder = { isReorderSheetOpen = true },
                onAddProduct = { viewModel.openAddProductDialog() },
                onEditProduct = { viewModel.openEditProductDialog(it) },
                onQuickKirim = { viewModel.openQuickStockDialog(it) },
                onDeleteProduct = { productToDelete = it }
            )
        } else {
            OmborLayout(
                warehouseLabel = selectedWarehouse?.name ?: "Barcha omborlar",
                onOpenWarehouses = { isWarehousePickerOpen = true },
                onOpenTransfer = { viewModel.openTransferDialog() },
                onAddProduct = { viewModel.openAddProductDialog() },
                scoped = scopedProducts,
                searchQuery = searchQuery,
                onSearchChange = { viewModel.onSearchQueryChanged(it) },
                onOpenScanner = { isCameraScannerOpen = true },
                categoryChips = categoryItems,
                currentCategory = currentCategory,
                onPickCategory = { cat -> if (cat == null) viewModel.exitCategory() else viewModel.enterCategory(cat) },
                products = products,
                stockOf = { it.stockQuantity },
                isLowStockMode = isLowStockCategory,
                selectedGuids = selectedLowStockGuids,
                onToggleSelect = { viewModel.toggleSelectLowStock(it.guid) },
                onSelectAll = { viewModel.selectAllLowStock(products) },
                onClearSelection = { viewModel.clearSelectedLowStock() },
                onOpenOrder = { isReorderSheetOpen = true },
                onEdit = { viewModel.openEditProductDialog(it) },
                onQuickKirim = { viewModel.openQuickStockDialog(it) },
                onDelete = { productToDelete = it }
            )
        }

        if (isWarehousePickerOpen) {
            WarehousePickerSheet(
                warehouses = warehousesWithStats,
                selected = selectedWarehouse,
                onSelect = { wh ->
                    if (wh == null) viewModel.exitWarehouse() else viewModel.selectWarehouse(wh)
                    isWarehousePickerOpen = false
                },
                onSetPrimary = { viewModel.setPrimaryWarehouse(it) },
                onDelete = { viewModel.deleteWarehouse(it) },
                onAddNew = {
                    isWarehousePickerOpen = false
                    viewModel.openAddWarehouseDialog()
                },
                onDismiss = { isWarehousePickerOpen = false }
            )
        }

        // Kamera orqali shtrix-kod o'qish dialogi
        if (isCameraScannerOpen) {
            CameraScannerDialog(
                onDismissRequest = { isCameraScannerOpen = false },
                onBarcodeScanned = { barcode ->
                    isCameraScannerOpen = false
                    viewModel.onSearchQueryChanged(barcode)
                }
            )
        }

        // O'chirishni tasdiqlash modali (Apple Style Confirmation Dialog)
        productToDelete?.let { product ->
            DeleteProductConfirmationDialog(
                product = product,
                onConfirm = {
                    viewModel.deleteProduct(product)
                    productToDelete = null
                },
                onDismiss = { productToDelete = null }
            )
        }

        // Yangi ombor qo'shish modali
        if (isAddWarehouseOpen) {
            AddWarehouseDialog(
                onDismiss = { viewModel.closeAddWarehouseDialog() },
                onSave = { name, isPrimary -> viewModel.saveWarehouse(name, isPrimary) }
            )
        }

        // Omborlararo ko'chirish (maket "Ko'chirish")
        if (isTransferOpen) {
            val allActive by viewModel.allActiveProducts.collectAsState()
            val allStocks by viewModel.allStocks.collectAsState()
            TransferSheet(
                warehouses = warehousesWithStats.map { it.warehouse },
                products = allActive,
                stocks = allStocks,
                onConfirm = { items, from, to -> viewModel.transferMany(items, from, to) },
                onDismiss = { viewModel.closeTransferDialog() }
            )
        }

        // Kam qolgan tovarlar buyurtma ro'yxati (Reorder BottomSheet)
        if (isReorderSheetOpen) {
            ReorderListBottomSheet(
                items = selectedLowStockProducts,
                onDismissRequest = { isReorderSheetOpen = false },
                onRemoveItem = { guid -> viewModel.removeSelectedLowStock(guid) },
                onClearAll = { viewModel.clearSelectedLowStock() }
            )
        }

        // Tezkor qoldiq oshirish (Kirim) modali
        quickStockProduct?.let { product ->
            val whName = selectedWarehouse?.name ?: "Asosiy ombor"
            val currentStock = stocksInWarehouse[product.guid] ?: product.stockQuantity
            KirimSheet(
                product = product,
                warehouseName = whName,
                currentStock = currentStock,
                quantityInput = quickStockQuantityInput,
                errorMessage = quickStockErrorMessage,
                onQuantityChange = { viewModel.onQuickStockQuantityChanged(it) },
                onDismiss = { viewModel.closeQuickStockDialog() },
                onConfirm = { viewModel.confirmQuickStockAdd() }
            )
        }
    }
}


@Composable
fun DeleteProductConfirmationDialog(
    product: ProductEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(16.dp),
            shape = RoundedCornerShape(26.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "O'chirish",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Mahsulotni o'chirish",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "\"${product.name}\" mahsulotini ombordan o'chirishni xohlaysizmi?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Yo'q", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = onConfirm,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Ha, o'chirish", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Yangi Ombor Yaratish Dialogi
 */
@Composable
fun AddWarehouseDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, isPrimary: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isPrimary by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Yangi Ombor Qo'shish",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Ombor nomi *") },
                    placeholder = { Text("Masalan: Uydagi ombor, Filial 2") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Asosiy ombor qilish", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Savdolar birinchi navbatda shu ombordan ayriladi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isPrimary, onCheckedChange = { isPrimary = it })
                }

                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = CircleShape) {
                        Text("Bekor qilish")
                    }
                    Button(
                        onClick = {
                            if (name.trim().isBlank()) {
                                error = "Ombor nomini kiriting!"
                            } else {
                                onSave(name.trim(), isPrimary)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape
                    ) {
                        Text("Saqlash", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Omborlararo tovar ko'chirish (Transfer) dialogi
 */
