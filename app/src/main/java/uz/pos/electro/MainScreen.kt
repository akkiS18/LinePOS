package uz.pos.electro

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import uz.pos.electro.ui.theme.lk
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import uz.pos.electro.data.licensing.DeviceLicensingManager
import uz.pos.electro.data.sync.LiveSyncStatus
import uz.pos.electro.scanner.HardwareScannerManager
import uz.pos.electro.ui.cashier.CashierScreen
import uz.pos.electro.ui.cashier.CashierViewModel
import uz.pos.electro.ui.licensing.ActivationScreen
import uz.pos.electro.ui.products.AddEditProductDialog
import uz.pos.electro.ui.products.ProductViewModel
import uz.pos.electro.ui.products.ProductsScreen
import uz.pos.electro.ui.debt.DebtsScreen
import uz.pos.electro.ui.debt.DebtsViewModel
import uz.pos.electro.ui.reports.ReportsScreen
import uz.pos.electro.ui.reports.ReportsViewModel
import uz.pos.electro.ui.settings.SettingsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    scannerManager: HardwareScannerManager? = null,
    licensingManager: DeviceLicensingManager,
    syncManager: uz.pos.electro.data.sync.LocalSyncManager,
    taxSettingsRepository: uz.pos.electro.data.repository.TaxSettingsRepository,
    cashierViewModel: CashierViewModel = hiltViewModel(),
    productViewModel: ProductViewModel = hiltViewModel(),
    debtsViewModel: DebtsViewModel = hiltViewModel(),
    reportsViewModel: ReportsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isActivated by licensingManager.isActivated.collectAsState()

    var selectedTab by remember { mutableStateOf(MainTab.CASHIER) }
    val isAddEditOpen by productViewModel.isAddEditOpen.collectAsState()
    val haptic = LocalHapticFeedback.current

    // Wi-Fi lokal sinxronizatsiya dialogi holati
    var isWifiSyncOpen by remember { mutableStateOf(false) }

    // 1. Agar qurilma hali faollashtirilmagan bo'lsa -> Faqat Aktivatsiya ekrani ko'rsatiladi
    if (!isActivated) {
        ActivationScreen(
            licensingManager = licensingManager,
            onActivated = {}
        )
        return
    }

    // BackHandler: Agar foydalanuvchi boshqa tabda bo'lsa, Back bosganda Kassaga qaytadi
    BackHandler(enabled = selectedTab != MainTab.CASHIER && !isAddEditOpen) {
        selectedTab = MainTab.CASHIER
    }

    // 2. Agar qurilma faollashtirilgan bo'lsa -> To'liq SMART POS ilovasi ishlaydi
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val liveSyncStatus by syncManager.liveSyncStatus.collectAsState()
            LkTopBar(
                title = selectedTab.title,
                syncStatus = liveSyncStatus,
                onSyncClick = { isWifiSyncOpen = true }
            )
        },
        bottomBar = {
            if (!isAddEditOpen) {
                LkBottomNav(
                    tabs = VISIBLE_TABS,
                    selected = selectedTab,
                    onSelect = { tab ->
                        if (selectedTab != tab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedTab = tab
                        }
                    }
                )
            }
        }
    ) { paddingValues ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Tezkor va 0ms kechikishsiz bir lahzali almashuv
            when (selectedTab) {
                MainTab.CASHIER -> CashierScreen(
                    viewModel = cashierViewModel,
                    scannerManager = scannerManager,
                    onAddUnknownProduct = { barcode ->
                        productViewModel.openAddProductDialog(barcode)
                    }
                )
                MainTab.PRODUCTS -> ProductsScreen(
                    viewModel = productViewModel
                )
                MainTab.DEBTS -> DebtsScreen(
                    viewModel = debtsViewModel,
                    onOpenCustomerInCashier = { customer ->
                        cashierViewModel.selectDebtCustomer(customer)
                        selectedTab = MainTab.CASHIER
                    }
                )
                MainTab.REPORTS -> ReportsScreen(
                    viewModel = reportsViewModel
                )
                MainTab.SETTINGS -> {
                    val productList by productViewModel.products.collectAsState()
                    SettingsScreen(
                        taxSettingsRepository = taxSettingsRepository,
                        licensingManager = licensingManager,
                        syncManager = syncManager,
                        appDatabase = productViewModel.appDatabase,
                        products = productList,
                        debtsViewModel = debtsViewModel,
                        onOpenCustomerInCashier = { customer ->
                            cashierViewModel.selectDebtCustomer(customer)
                            selectedTab = MainTab.CASHIER
                        }
                    )
                }
            }
        }

        // Global Mahsulot qo'shish / tahrirlash sahifasi (to'liq ekran)
        if (isAddEditOpen) {
            BackHandler {
                productViewModel.closeDialog()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(100f)
            ) {
                AddEditProductDialog(
                    viewModel = productViewModel,
                    onDismissRequest = { productViewModel.closeDialog() }
                )
            }
        }

        // Tovar saqlangach stiker chop etish ("Saqlagach stiker chop etish" belgisi)
        val stickerRequest by productViewModel.stickerRequest.collectAsState()
        stickerRequest?.let { req ->
            uz.pos.electro.ui.printing.StickerPrintDialog(req, onDismiss = { productViewModel.stickerRequest.value = null })
        }

        // Wi-Fi Lokal Sinxronizatsiya Dialogi (Navbar pill orqali ochilganda)
        if (isWifiSyncOpen) {
            uz.pos.electro.ui.sync.WifiSyncDialog(
                syncManager = syncManager,
                onDismiss = { isWifiSyncOpen = false }
            )
        }
    }
}


private enum class MainTab(val title: String, val label: String, val icon: ImageVector) {
    CASHIER("Kassa", "Kassa", Icons.Outlined.ShoppingCart),
    PRODUCTS("Ombor", "Ombor", Icons.Outlined.Inventory2),
    DEBTS("Qarz daftari", "Qarzlar", Icons.AutoMirrored.Outlined.MenuBook),
    REPORTS("Hisobot", "Hisobot", Icons.Outlined.QueryStats),
    SETTINGS("Sozlamalar", "Sozlamalar", Icons.Outlined.Tune)
}

private val VISIBLE_TABS = if (BuildConfig.IS_ELEKTROMARKET) {
    listOf(MainTab.CASHIER, MainTab.PRODUCTS, MainTab.REPORTS, MainTab.SETTINGS)
} else {
    listOf(MainTab.CASHIER, MainTab.PRODUCTS, MainTab.DEBTS, MainTab.REPORTS, MainTab.SETTINGS)
}

/** Maket: logo + sarlavha + Wi-Fi sinxron tugmasi, pastida 1dp chiziq. */
@Composable
private fun LkTopBar(
    title: String,
    syncStatus: LiveSyncStatus,
    onSyncClick: () -> Unit
) {
    val lk = MaterialTheme.lk
    Column(Modifier.background(lk.surface).statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_line_logo),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
            }
            if (!BuildConfig.IS_ELEKTROMARKET) {
                val (tint, label) = when (syncStatus) {
                    LiveSyncStatus.CONNECTED -> lk.ok to "Wi-Fi sinxron: ulangan"
                    LiveSyncStatus.CONNECTING -> lk.warn to "Wi-Fi sinxron: ulanmoqda"
                    LiveSyncStatus.CONFLICT -> lk.warn to "Wi-Fi sinxron: tahrirni tanlang"
                    LiveSyncStatus.OFFLINE -> lk.ink3 to "Wi-Fi sinxron: oflayn"
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, lk.line, RoundedCornerShape(12.dp))
                        .clickable(onClick = onSyncClick)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (syncStatus == LiveSyncStatus.OFFLINE) Icons.Outlined.WifiOff else Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                    if (syncStatus == LiveSyncStatus.CONFLICT) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(lk.bad)
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)
    }
}

/** Maket: 4/5 ta bo'lim, ikonka ustida "pill" va ostida yozuv. */
@Composable
private fun LkBottomNav(tabs: List<MainTab>, selected: MainTab, onSelect: (MainTab) -> Unit) {
    val lk = MaterialTheme.lk
    Column(Modifier.background(lk.surface).navigationBarsPadding()) {
        HorizontalDivider(thickness = 1.dp, color = lk.line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 8.dp)
        ) {
            tabs.forEach { tab ->
                val on = tab == selected
                val color = if (on) lk.accentInk else lk.ink2
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (on) lk.accentSoft else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tab.label,
                        fontSize = 12.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                        color = color,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
