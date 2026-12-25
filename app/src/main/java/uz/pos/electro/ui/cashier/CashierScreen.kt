package uz.pos.electro.ui.cashier

import uz.pos.electro.scanner.ScannerCartFooter
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.flow.collectLatest
import uz.pos.electro.data.model.CartItemModel
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.scanner.CameraScannerDialog
import uz.pos.electro.scanner.HardwareScannerManager
import uz.pos.electro.ui.theme.LinePrimary
import uz.pos.electro.ui.theme.LineSecondary

import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CashierScreen(
    viewModel: CashierViewModel,
    scannerManager: HardwareScannerManager? = null,
    onAddUnknownProduct: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val cartItems by viewModel.cartItems.collectAsState()
    val heldCarts by viewModel.heldCarts.collectAsState()
    val isHoldCartsVisible by viewModel.isHoldCartsDialogVisible.collectAsState()
    val unrecognizedBarcode by viewModel.unrecognizedBarcode.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val selectedItemIndex by viewModel.selectedCartItemIndex.collectAsState()
    val completedSale by viewModel.lastCompletedSale.collectAsState()
    val isCompletingSale by viewModel.isCompletingSale.collectAsState()
    val isCheckoutDialogVisible by viewModel.isCheckoutDialogVisible.collectAsState()
    val cardTaxRate by viewModel.cardTaxRate.collectAsState()

    val activeDebtCustomers by viewModel.activeDebtCustomers.collectAsState()
    val selectedDebtCustomer by viewModel.selectedDebtCustomer.collectAsState()
    val debtDueDate by viewModel.debtDueDate.collectAsState()
    val debtCashAdvance by viewModel.debtCashAdvance.collectAsState()
    val debtCardAdvance by viewModel.debtCardAdvance.collectAsState()
    val isQuickAddCustomerOpen by viewModel.isQuickAddCustomerOpen.collectAsState()

    var isCameraScannerOpen by remember { mutableStateOf(false) }
    var lastScannedBarcode by remember { mutableStateOf<String?>(null) }
    // Ketma-ket skanerda kod topilmasa — skaner yopiladi, "Topilmadi" oynasi ko'rinadi.
    androidx.compose.runtime.LaunchedEffect(unrecognizedBarcode) {
        if (unrecognizedBarcode != null) isCameraScannerOpen = false
    }
    androidx.compose.runtime.LaunchedEffect(isCameraScannerOpen) {
        if (isCameraScannerOpen) lastScannedBarcode = null
    }
    var isClearCartDialogVisible by remember { mutableStateOf(false) }
    var isBrakDialogVisible by remember { mutableStateOf(false) }
    var isCartDiscountOpen by remember { mutableStateOf(false) }
    var isCustomerPickerOpen by remember { mutableStateOf(false) }
    val numberFormat = remember { NumberFormat.getNumberInstance(Locale.US) }
    val isKeyboardOpen = WindowInsets.isImeVisible

    // Back handling: 1st back click clears cashier search query
    BackHandler(enabled = searchQuery.isNotBlank()) {
        viewModel.onSearchQueryChanged("")
    }




    // Tashqi apparat skaneri signallarini tinglash
    LaunchedEffect(scannerManager) {
        scannerManager?.scanEvents?.collectLatest { barcode ->
            uz.pos.electro.util.SoundFeedbackManager.playBeepAndVibrate(context)
            viewModel.onBarcodeScanned(barcode)
        }
    }


    // Toast xabarlari
    LaunchedEffect(Unit) {
        viewModel.toastEvent.collectLatest { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
            ElektromarketCashierLayout(
                modifier = Modifier.padding(paddingValues),
                searchQuery = searchQuery,
                onSearchChange = { viewModel.onSearchQueryChanged(it) },
                searchResults = searchResults,
                onPickResult = { r ->
                    viewModel.addProductToCart(
                        product = r.product,
                        quantity = 1.0,
                        warehouseGuid = r.warehouseGuid,
                        warehouseName = r.warehouseName
                    )
                },
                onOpenScanner = { isCameraScannerOpen = true },
                heldCount = heldCarts.size,
                onOpenHeld = { viewModel.showHoldCartsDialog() },
                customer = selectedDebtCustomer,
                onClearCustomer = { viewModel.selectDebtCustomer(null) },
                onClearCart = { isClearCartDialogVisible = true },
                cartItems = cartItems,
                onEditItem = { viewModel.selectCartItemForEdit(it) },
                onIncrease = { i -> cartItems.getOrNull(i)?.let { viewModel.updateCartItem(i, it.quantity + 1.0, it.priceAtSale) } },
                onDecrease = { i -> cartItems.getOrNull(i)?.let { viewModel.updateCartItem(i, it.quantity - 1.0, it.priceAtSale) } },
                onTogglePrice = { viewModel.toggleCartItemPrice(it) },
                total = viewModel.totalAmount,
                onHoldImmediate = { viewModel.holdCurrentCart() },
                onBrak = { isBrakDialogVisible = true },
                onPay = { viewModel.openCheckoutDialog() }
            )
        } else {
            CashierMainLayout(
                modifier = Modifier.padding(paddingValues),
                searchQuery = searchQuery,
                onSearchChange = { viewModel.onSearchQueryChanged(it) },
                searchResults = searchResults,
                onPickResult = { r ->
                    viewModel.addProductToCart(
                        product = r.product,
                        quantity = 1.0,
                        warehouseGuid = r.warehouseGuid,
                        warehouseName = r.warehouseName
                    )
                },
                onOpenScanner = { isCameraScannerOpen = true },
                heldCount = heldCarts.size,
                onOpenHeld = { viewModel.showHoldCartsDialog() },
                customer = selectedDebtCustomer,
                onPickCustomer = {
                    viewModel.refreshActiveDebtCustomers()
                    isCustomerPickerOpen = true
                },
                onClearCustomer = { viewModel.selectDebtCustomer(null) },
                onOpenDiscount = {
                    if (cartItems.isEmpty()) {
                        Toast.makeText(context, "Savat bo'sh!", Toast.LENGTH_SHORT).show()
                    } else {
                        isCartDiscountOpen = true
                    }
                },
                onClearCart = { isClearCartDialogVisible = true },
                cartItems = cartItems,
                onEditItem = { viewModel.selectCartItemForEdit(it) },
                onIncrease = { i -> cartItems.getOrNull(i)?.let { viewModel.updateCartItem(i, it.quantity + 1.0, it.priceAtSale) } },
                onDecrease = { i -> cartItems.getOrNull(i)?.let { viewModel.updateCartItem(i, it.quantity - 1.0, it.priceAtSale) } },
                onRemove = { viewModel.removeCartItem(it) },
                onTogglePrice = { viewModel.toggleCartItemPrice(it) },
                subtotal = viewModel.subtotalAmount,
                discount = viewModel.discountAmount,
                total = viewModel.totalAmount,
                onHold = { viewModel.showHoldCartsDialog() },
                onBrak = { isBrakDialogVisible = true },
                onPay = { viewModel.openCheckoutDialog() }
            )
        }

        if (isCartDiscountOpen) {
            CartDiscountSheet(
                subtotal = viewModel.subtotalAmount,
                currentDiscount = viewModel.discountAmount,
                onApply = { percent, amount ->
                    viewModel.applyCartDiscount(percent, amount)
                    isCartDiscountOpen = false
                },
                onDismiss = { isCartDiscountOpen = false }
            )
        }

        if (isCustomerPickerOpen) {
            CustomerPickerSheet(
                customers = activeDebtCustomers,
                onPick = {
                    viewModel.selectDebtCustomer(it)
                    isCustomerPickerOpen = false
                },
                onNewCustomer = {
                    isCustomerPickerOpen = false
                    viewModel.openQuickAddCustomer()
                },
                onDismiss = { isCustomerPickerOpen = false }
            )
        }

        // Savatni tozalash tasdiqlash modali
        if (isClearCartDialogVisible) {
            ClearCartConfirmationDialog(
                onConfirm = {
                    viewModel.clearCart()
                    isClearCartDialogVisible = false
                },
                onDismiss = { isClearCartDialogVisible = false }
            )
        }

        // Brak (maket): 0 so'mga hisobdan chiqarish
        if (isBrakDialogVisible) {
            BrakSheet(
                items = cartItems,
                isSubmitting = isCompletingSale,
                onConfirm = {
                    viewModel.writeOffCartAsBrak()
                    isBrakDialogVisible = false
                },
                onDismiss = { isBrakDialogVisible = false }
            )
        }

        // To'lov turini tanlash dialogi (Naqd, Karta, Aralash, Nasiya)
        if (isCheckoutDialogVisible) {
            CheckoutPaymentDialog(
                isSubmitting = isCompletingSale,
                totalAmount = viewModel.totalAmount,
                subtotalAmount = viewModel.subtotalAmount,
                discountAmount = viewModel.discountAmount,
                itemKinds = cartItems.size,
                cardTaxRate = cardTaxRate,
                activeDebtCustomers = activeDebtCustomers,
                selectedDebtCustomer = selectedDebtCustomer,
                onSelectDebtCustomer = { viewModel.selectDebtCustomer(it) },
                debtDueDate = debtDueDate,
                onSetDebtDueDate = { viewModel.setDebtDueDate(it) },
                debtCashAdvance = debtCashAdvance,
                onSetDebtCashAdvance = { viewModel.setDebtCashAdvance(it) },
                debtCardAdvance = debtCardAdvance,
                onSetDebtCardAdvance = { viewModel.setDebtCardAdvance(it) },
                onOpenQuickAddCustomer = { viewModel.openQuickAddCustomer() },
                onDismissRequest = { viewModel.closeCheckoutDialog() },
                onConfirmSale = { paymentType, cash, card, tax, rate ->
                    viewModel.completeSale(paymentType, cash, card, tax, rate)
                },
                onConfirmDebtSale = { customerGuid, dueDate, cashAdv, cardAdv ->
                    viewModel.completeDebtSale(customerGuid, dueDate, cashAdv, cardAdv)
                }
            )
        }

        // Tezkor mijoz qo'shish dialogi
        if (isQuickAddCustomerOpen) {
            QuickAddCustomerDialog(
                onDismiss = { viewModel.closeQuickAddCustomer() },
                onSave = { name, phone, note ->
                    viewModel.saveQuickCustomer(name, phone, note)
                }
            )
        }

        // Kutish (maket): hozirgi savatni izoh bilan qo'yish + kutishdagilar
        if (isHoldCartsVisible) {
            HoldCartsSheet(
                currentItems = cartItems,
                currentTotal = viewModel.totalAmount,
                heldCarts = heldCarts,
                onHoldCurrent = { note ->
                    viewModel.holdCurrentCart(note)
                    viewModel.dismissHoldCartsDialog()
                },
                onResume = { cart -> viewModel.resumeHeldCart(cart) },
                onDelete = { id -> viewModel.deleteHeldCart(id) },
                onDismiss = { viewModel.dismissHoldCartsDialog() }
            )
        }

        // Tahrirlash modali
        selectedItemIndex?.let { index ->
            if (index in cartItems.indices) {
                val item = cartItems[index]
                if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
                    ElektromarketEditCartItemDialog(
                        item = item,
                        onDismissRequest = { viewModel.closeEditCartItemDialog() },
                        onSave = { newQty, newPrice ->
                            viewModel.updateCartItem(index, newQty, newPrice)
                        },
                        onDelete = {
                            viewModel.removeCartItem(index)
                            viewModel.closeEditCartItemDialog()
                        }
                    )
                } else {
                    EditCartItemDialog(
                        item = item,
                        onDismissRequest = { viewModel.closeEditCartItemDialog() },
                        onSave = { newQty, newPrice, listPrice ->
                            viewModel.updateCartItem(index, newQty, newPrice, listPrice)
                        },
                        onDelete = {
                            viewModel.removeCartItem(index)
                            viewModel.closeEditCartItemDialog()
                        }
                    )
                }
            }
        }

        // Topilmagan shtrix-kod ogohlantirish va qo'shish taklifi
        unrecognizedBarcode?.let { barcode ->
            UnrecognizedBarcodeDialog(
                barcode = barcode,
                onDismissRequest = { viewModel.clearUnrecognizedBarcode() },
                onAddProduct = { code ->
                    viewModel.clearUnrecognizedBarcode()
                    onAddUnknownProduct(code)
                }
            )
        }

        // Yakunlangan Savdo Cheki
        if (!uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
            completedSale?.let { saleState ->
                ReceiptDialog(
                    state = saleState,
                    onDismissRequest = { viewModel.dismissCompletedSaleDialog() }
                )
            }
        }

        // Kamera Skaneri
        if (isCameraScannerOpen) {
            CameraScannerDialog(
                onDismissRequest = { isCameraScannerOpen = false },
                onBarcodeScanned = { barcode ->
                    lastScannedBarcode = barcode.trim()
                    viewModel.onBarcodeScanned(barcode)
                },
                continuousFooter = {
                    val last = cartItems.lastOrNull { it.product.barcode?.trim() == lastScannedBarcode }
                    ScannerCartFooter(
                        lastName = last?.product?.name,
                        lastSub = last?.let { "Savatga qo'shildi · ${uz.pos.electro.util.formatSom(it.priceAtSale)} so'm" },
                        lastQty = last?.let { "×" + formatQty(it.quantity) },
                        kinds = cartItems.size,
                        onBack = { isCameraScannerOpen = false }
                    )
                }
            )
        }
    }
}

@Composable
private fun ClearCartConfirmationDialog(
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
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Tozalash",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Savatni tozalash",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Savatdagi barcha tovarlarni o'chirib, savatni bo'shatishni tasdiqlaysizmi?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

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
                        Text("Ha, tozalash", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun QuickAddCustomerDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, note: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.PersonAdd, contentDescription = null, tint = LinePrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Yangi mijoz qo'shish", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Mijoz ismi (majburiy)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Telefon raqami") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Izoh (ixtiyoriy)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(name, phone, note) },
                colors = ButtonDefaults.buttonColors(containerColor = LinePrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Saqlash", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Bekor qilish")
            }
        }
    )
}

