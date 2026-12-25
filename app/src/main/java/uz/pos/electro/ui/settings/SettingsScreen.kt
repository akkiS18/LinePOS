package uz.pos.electro.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.PhoneAndroid
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pos.electro.data.backup.BackupPreferences
import uz.pos.electro.data.backup.DatabaseAutoBackupWorker
import uz.pos.electro.data.backup.TelegramBackupService
import uz.pos.electro.data.licensing.DeviceLicensingManager
import uz.pos.electro.data.local.AppDatabase
import uz.pos.electro.data.local.entity.ProductEntity
import uz.pos.electro.data.repository.TaxSettingsRepository
import uz.pos.electro.data.sync.LiveSyncStatus
import uz.pos.electro.data.sync.LocalSyncManager
import uz.pos.electro.ui.licensing.ContactDeveloperDialog
import uz.pos.electro.ui.sync.WifiSyncDialog
import uz.pos.electro.ui.theme.LinePrimary
import uz.pos.electro.ui.theme.lk
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.automirrored.outlined.Send
import uz.pos.electro.ui.theme.LineSecondary
import uz.pos.electro.util.DatabaseBackupExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun SettingsScreen(
    taxSettingsRepository: TaxSettingsRepository,
    licensingManager: DeviceLicensingManager,
    syncManager: LocalSyncManager,
    appDatabase: AppDatabase,
    products: List<ProductEntity> = emptyList(),
    debtsViewModel: uz.pos.electro.ui.debt.DebtsViewModel? = null,
    onOpenCustomerInCashier: (uz.pos.electro.data.debt.DebtCustomerItemDto) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isTaxDialogOpen by remember { mutableStateOf(false) }
    var isUsdSheetOpen by remember { mutableStateOf(false) }
    var isLabelPrinterOpen by remember { mutableStateOf(false) }
    var isReceiptPrinterOpen by remember { mutableStateOf(false) }
    val receiptPrinter = remember { uz.pos.electro.printing.ReceiptPrinterSettings.get(context) }
    val receiptPrinterChanges by receiptPrinter.changes.collectAsState()
    val labelPrinter = remember { uz.pos.electro.printing.LabelPrinterSettings.get(context) }
    val labelPrinterChanges by labelPrinter.changes.collectAsState()
    val usdRateShown = remember(isUsdSheetOpen) { uz.pos.electro.data.repository.CurrencyRepository(context.applicationContext).getCachedUsdRate() }
    var isContactDialogOpen by remember { mutableStateOf(false) }
    var isWifiSyncOpen by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(SettingsPage.HOME) }

    // Do'kon global paroli va Firebase holati
    val globalCode by licensingManager.getGlobalCodeFlow().collectAsState(initial = licensingManager.getCachedGlobalCode())
    val isFirebaseConnected by licensingManager.getFirebaseConnectedFlow().collectAsState(initial = false)
    var isPasswordRevealed by remember { mutableStateOf(false) }
    var isChangePasswordDialogOpen by remember { mutableStateOf(false) }

    // Telegram zaxira holatlari
    var telegramChatId by remember { mutableStateOf(BackupPreferences.getChatId(context)) }
    var telegramChatName by remember { mutableStateOf(BackupPreferences.getChatName(context)) }
    var isAutoBackupEnabled by remember { mutableStateOf(BackupPreferences.isAutoBackupEnabled(context)) }
    var backupHour by remember { mutableIntStateOf(BackupPreferences.getBackupHour(context)) }
    var backupMinute by remember { mutableIntStateOf(BackupPreferences.getBackupMinute(context)) }

    var lastBackupStatus by remember { mutableStateOf(BackupPreferences.getLastBackupStatus(context)) }
    var lastBackupTime by remember { mutableLongStateOf(BackupPreferences.getLastBackupTime(context)) }
    var lastBackupFile by remember { mutableStateOf(BackupPreferences.getLastBackupFile(context)) }

    var isBackupLoading by remember { mutableStateOf(false) }
    var backupLoadingText by remember { mutableStateOf("") }
    var isDetectingChat by remember { mutableStateOf(false) }

    // Karta solig'i foizi
    var currentTaxRate by remember { mutableDoubleStateOf(taxSettingsRepository.getCardTaxRate()) }

    // Bazani tiklash dialogi holati
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }

    val dbPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pendingRestoreUri = uri
            showRestoreConfirmDialog = true
        }
    }

    val liveSyncStatus by syncManager.liveSyncStatus.collectAsState()
    val isConnected = telegramChatId.isNotBlank()

    BackHandler(enabled = page != SettingsPage.HOME) { page = SettingsPage.HOME }

    if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET && debtsViewModel != null) {
        LaunchedEffect(Unit) { debtsViewModel.loadData() }
    }

    when (page) {
    SettingsPage.HOME -> Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.lk.bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ==================== 1. QURILMA VA PROFIL KARTASI ====================
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = LinePrimary.copy(alpha = 0.12f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Devices,
                            contentDescription = null,
                            tint = LinePrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "Faol",
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "${Build.MANUFACTURER} ${Build.MODEL} • v${uz.pos.electro.BuildConfig.VERSION_NAME}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "ID: ${licensingManager.getDeviceId().take(16)}...",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        val tgSub = when {
            !isConnected -> "Ulanmagan"
            isAutoBackupEnabled -> "Har kuni " + String.format(java.util.Locale.US, "%02d:%02d", backupHour, backupMinute)
            else -> "Ulangan · avtomatik o'chiq"
        }
        if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET && debtsViewModel != null) {
            val debtSummary by debtsViewModel.summary.collectAsState()
            val debtSub = if (debtSummary.debtorsCount > 0) {
                "${debtSummary.debtorsCount} mijoz · ${uz.pos.electro.util.formatSom(debtSummary.totalActiveDebtUz)} so'm"
            } else {
                "Mijozlar qarzlari va to'lovlar"
            }
            SettingsGroup("Mijozlar") {
                SettingsRow(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    label = "Qarz daftari",
                    sub = debtSub,
                    subColor = if (debtSummary.overdueDebtMinor > 0) MaterialTheme.lk.bad else MaterialTheme.lk.ink3
                ) {
                    debtsViewModel.loadData()
                    page = SettingsPage.DEBTS
                }
            }
        }
        SettingsGroup("Do'kon") {
            SettingsRow(
                Icons.Outlined.AttachMoney, "Dollar kursi",
                "1$ = " + String.format(java.util.Locale.US, "%,.0f", usdRateShown).replace(',', ' ')
            ) { isUsdSheetOpen = true }
            SettingsRow(
                Icons.Outlined.CreditCard, "Karta xizmat haqi",
                (if (currentTaxRate % 1.0 == 0.0) currentTaxRate.toLong().toString() else currentTaxRate.toString()) + "%"
            ) { isTaxDialogOpen = true }
        }
        SettingsGroup("Printerlar") {
            val receiptName = remember(receiptPrinterChanges) { receiptPrinter.deviceName }
            SettingsRow(
                Icons.Outlined.Print, "Chek printeri",
                (receiptName ?: "Tanlanmagan") + " · " + receiptPrinter.paperMm + " mm",
                subColor = if (receiptName != null) MaterialTheme.lk.ok else MaterialTheme.lk.warn
            ) { isReceiptPrinterOpen = true }
            val labelName = remember(labelPrinterChanges) { labelPrinter.deviceName }
            SettingsRow(
                Icons.Outlined.Print, "Stiker printeri",
                (labelName ?: "Tanlanmagan") + " · " + uz.pos.electro.printing.LabelSize.of(labelPrinter.sizeId).title,
                subColor = if (labelName != null) MaterialTheme.lk.ok else MaterialTheme.lk.warn
            ) { isLabelPrinterOpen = true }
        }
        SettingsGroup("Ma'lumotlar") {
            if (!uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
                SettingsRow(
                    Icons.Outlined.Wifi, "Wi‑Fi sinxron",
                    when (liveSyncStatus) {
                        LiveSyncStatus.CONNECTED -> "Ulangan · jonli"
                        LiveSyncStatus.CONNECTING -> "Ulanmoqda…"
                        LiveSyncStatus.CONFLICT -> "Tahrirni tanlang"
                        LiveSyncStatus.OFFLINE -> "Oflayn"
                    },
                    subColor = when (liveSyncStatus) {
                        LiveSyncStatus.CONNECTED -> MaterialTheme.lk.ok
                        LiveSyncStatus.CONFLICT, LiveSyncStatus.CONNECTING -> MaterialTheme.lk.warn
                        LiveSyncStatus.OFFLINE -> MaterialTheme.lk.ink3
                    }
                ) { page = SettingsPage.SYNC }
            }
            SettingsRow(
                Icons.AutoMirrored.Outlined.Send, "Telegram zaxira", tgSub,
                subColor = if (isConnected) MaterialTheme.lk.ink3 else MaterialTheme.lk.warn
            ) { page = SettingsPage.TELEGRAM }
        }
        if (!uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
            SettingsGroup("Xavfsizlik") {
                SettingsRow(Icons.Outlined.Key, "Do'kon paroli", "Boshqa telefonlarni ulash kodi") { page = SettingsPage.PASSWORD }
            }
        }
        SettingsGroup("Yordam") {
            SettingsRow(Icons.Outlined.SupportAgent, "Bog'lanish va texnik yordam", "Savol, taklif, litsenziya") { page = SettingsPage.HELP }
        }

        // ==================== KO'RINISH: Tizim / Yorug' / Qorong'i ====================
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            uz.pos.electro.ui.components.LkSectionTitle("Ko'rinish")
            val themeMode by uz.pos.electro.ui.theme.ThemeModeStore.mode.collectAsState()
            uz.pos.electro.ui.components.LkSegmented(
                options = uz.pos.electro.ui.theme.ThemeMode.entries,
                selected = themeMode,
                label = { it.label },
                onSelect = { uz.pos.electro.ui.theme.ThemeModeStore.set(it) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
    SettingsPage.PASSWORD -> SettingsSubPage(
        "Do'kon paroli", onBack = { page = SettingsPage.HOME },
        bottomBar = {
            OutlinedButton(
                onClick = { isChangePasswordDialogOpen = true },
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.lk.strong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.lk.ink),
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("Parolni o'zgartirish", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
    ) {
        val lk = MaterialTheme.lk
        val code = globalCode.ifBlank { "1984" }
        // Maket "33 · Do'kon paroli": hero karta
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(lk.hero).padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aktivatsiya paroli", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (isFirebaseConnected) Color(0xFF5BD38A) else Color(0xFFF2B35A)))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFirebaseConnected) "Bulutga ulangan" else "Oflayn", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
            Text(
                if (isPasswordRevealed) code else "••••",
                fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White,
                fontFamily = FontFamily.Monospace, letterSpacing = 6.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { isPasswordRevealed = !isPasswordRevealed },
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(if (isPasswordRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isPasswordRevealed) "Yashirish" else "Ko'rsatish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Global PIN", code))
                        Toast.makeText(context, "Parol nusxalandi: $code", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = lk.hero),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nusxalash", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Parolni ulashish") {
                            try {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "🔑 Kassa aktivatsiya paroli: $code\n\nUshbu parolni yangi telefonda kassa ilovasini ochish uchun kiriting.")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Parolni ulashish"))
                            } catch (_: Throwable) {}
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Share, contentDescription = "Ulashish", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
        }
        SettingsNote(
            Icons.Outlined.PhoneAndroid,
            "Yangi telefon yoki kassirga ilovani o'rnatganda shu parolni teradi — telefon do'konga faollashadi.",
            lk.accentInk, lk.surface, lk.line
        )
        SettingsNote(
            Icons.Outlined.WarningAmber,
            "Parolni faqat ishonchli xodimga bering. O'zgartirilgan parol bulutda darhol yangilanadi va keyingi yangi telefonlarni ulashda shu kiritiladi.",
            lk.warn, lk.warnSoft
        )
    }
    SettingsPage.TELEGRAM -> {
        // ---- Amallar (avvalgi kod, o'zgarishsiz) ----
        fun openBot() {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BackupPreferences.getBotDeepLink()))
                context.startActivity(intent)
            } catch (_: Throwable) {
                Toast.makeText(context, "Telegram ilovasi topilmadi", Toast.LENGTH_SHORT).show()
            }
        }
        fun detectChat() {
            scope.launch {
                isDetectingChat = true
                val token = BackupPreferences.getBotToken(context)
                val result = TelegramBackupService.fetchLatestChat(token)
                isDetectingChat = false

                result.onSuccess { info ->
                    telegramChatId = info.chatId
                    telegramChatName = info.name
                    BackupPreferences.setChatId(context, info.chatId)
                    BackupPreferences.setChatName(context, info.name)
                    BackupPreferences.setAutoBackupEnabled(context, true)
                    isAutoBackupEnabled = true
                    DatabaseAutoBackupWorker.schedule(context)

                    // Foydalanuvchiga Telegramda xush kelibsiz xabari yuborish
                    val welcomeMsg = """
                        🎉 <b>SMART Kassa — Telegramga Muvaffaqiyatli Ulandi!</b>

                        Assalomu alaykum, <b>${info.name}</b>!
                        Kassa qurilmangiz (${Build.MODEL}) ushbu chatga muvaffaqiyatli bog'landi.

                        ✅ Har kuni soat ${"%02d:%02d".format(backupHour, backupMinute)} da (Toshkent vaqti) kassa bazasining xavfsiz zaxira nusxasi ushbu chatga avtomatik tarzda kelib turadi.
                    """.trimIndent()
                    TelegramBackupService.sendTextMessage(token, info.chatId, welcomeMsg)

                    Toast.makeText(context, "🎉 Muvaffaqiyatli ulandi: ${info.name}! Botga tasdiq xabari bordi.", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Chat topilmadi. Botga START bosing.", Toast.LENGTH_LONG).show()
                }
            }
        }
        fun onChatIdChange(it: String) {
            val clean = it.trim()
            telegramChatId = clean
            BackupPreferences.setChatId(context, clean)
            if (isAutoBackupEnabled && clean.isNotBlank()) {
                DatabaseAutoBackupWorker.schedule(context)
            }
        }
        fun pasteChatId() {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val item = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""
            if (item.isNotBlank()) {
                telegramChatId = item
                BackupPreferences.setChatId(context, item)
                if (isAutoBackupEnabled) {
                    DatabaseAutoBackupWorker.schedule(context)
                }
                Toast.makeText(context, "Chat ID qo'yildi: $item", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Xotirada (Clipboard) matn topilmadi", Toast.LENGTH_SHORT).show()
            }
        }
        fun setAuto(checked: Boolean) {
            if (checked && telegramChatId.isBlank()) {
                Toast.makeText(context, "Avval yuqoridagi 1-2 qadam orqali botni ulang!", Toast.LENGTH_SHORT).show()
                return
            }
            isAutoBackupEnabled = checked
            BackupPreferences.setAutoBackupEnabled(context, checked)
            if (checked) {
                DatabaseAutoBackupWorker.schedule(context)
                Toast.makeText(context, "Avtomatik zaxiralash yoqildi (%02d:%02d da) ✅".format(backupHour, backupMinute), Toast.LENGTH_SHORT).show()
            } else {
                DatabaseAutoBackupWorker.cancel(context)
                Toast.makeText(context, "Avtomatik zaxiralash to'xtatildi", Toast.LENGTH_SHORT).show()
            }
        }
        fun pickTime() {
            TimePickerDialog(
                context,
                { _, selectedHour: Int, selectedMinute: Int ->
                    backupHour = selectedHour
                    backupMinute = selectedMinute
                    BackupPreferences.setBackupTime(context, selectedHour, selectedMinute)
                    if (isAutoBackupEnabled) {
                        DatabaseAutoBackupWorker.schedule(context)
                    }
                    Toast.makeText(context, "Vaqt saqlandi: %02d:%02d (Toshkent vaqti)".format(selectedHour, selectedMinute), Toast.LENGTH_SHORT).show()
                },
                backupHour,
                backupMinute,
                true
            ).show()
        }
        fun backupNow() {
            if (telegramChatId.isBlank()) {
                Toast.makeText(context, "Avval botni ulang!", Toast.LENGTH_SHORT).show()
                return
            }
            scope.launch {
                isBackupLoading = true
                backupLoadingText = "Baza tayyorlanmoqda va Telegramga yuklanmoqda..."
                withContext(Dispatchers.IO) {
                    val fileResult = DatabaseBackupExporter.backupDatabaseFile(context, appDatabase)
                    val file = fileResult.getOrThrow()
                    val token = BackupPreferences.getBotToken(context)
                    val sendResult = TelegramBackupService.sendDatabaseBackup(
                        botToken = token,
                        chatId = telegramChatId,
                        databaseFile = file,
                        storeName = "SMART Kassa",
                        extraInfo = "Joriy tovarlar: ${products.size} ta"
                    )
                    try { file.delete() } catch (_: Throwable) {}
                    sendResult
                }.onSuccess {
                    isBackupLoading = false
                    val now = System.currentTimeMillis()
                    lastBackupTime = now
                    lastBackupStatus = "Muvaffaqiyatli saqlandi ✅"
                    val fileName = "SMART_POS_Baza_${SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date(now))}.db"
                    lastBackupFile = fileName
                    BackupPreferences.recordBackupSuccess(context, fileName)
                    Toast.makeText(context, "Baza Telegramga muvaffaqiyatli yuklandi! 🎉", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    isBackupLoading = false
                    lastBackupStatus = "Xatolik: ${err.localizedMessage} ⚠️"
                    BackupPreferences.recordBackupFailure(context, err.localizedMessage ?: "Noma'lum xatolik")
                    Toast.makeText(context, "Xatolik: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
        fun sendTest() {
            if (telegramChatId.isBlank()) {
                Toast.makeText(context, "Avval botni ulang!", Toast.LENGTH_SHORT).show()
                return
            }
            scope.launch {
                isBackupLoading = true
                backupLoadingText = "Sinov xabari yuborilmoqda..."
                val token = BackupPreferences.getBotToken(context)
                val result = TelegramBackupService.sendTestMessage(
                    botToken = token,
                    chatId = telegramChatId,
                    storeName = "SMART Kassa"
                )
                isBackupLoading = false
                result.onSuccess { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(context, "Xatolik: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
        }
        fun shareFile() {
            scope.launch {
                isBackupLoading = true
                backupLoadingText = "Baza fayli tayyorlanmoqda..."
                withContext(Dispatchers.IO) {
                    DatabaseBackupExporter.backupDatabaseFile(context, appDatabase)
                }.onSuccess { file ->
                    isBackupLoading = false
                    DatabaseBackupExporter.shareBackupFile(
                        context = context,
                        file = file,
                        mimeType = "application/octet-stream",
                        chooserTitle = "SMART POS Baza (.db) faylini ulashish"
                    )
                }.onFailure { err ->
                    isBackupLoading = false
                    Toast.makeText(context, "Xato: ${err.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // ---- Maket "24 · Telegram zaxira" ----
        SettingsSubPage(
            "Telegram zaxira", onBack = { page = SettingsPage.HOME },
            bottomBar = {
                OutlinedButton(
                    onClick = { dbPickerLauncher.launch("*/*") },
                    enabled = !isBackupLoading,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.lk.strong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.lk.ink),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.height(52.dp)
                ) { Text("Fayldan tiklash", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = { backupNow() },
                    enabled = !isBackupLoading,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.lk.accent, contentColor = MaterialTheme.lk.onAccent),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    if (isBackupLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.lk.onAccent)
                    else Text("Hozir zaxiralash", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            val lk = MaterialTheme.lk
            SettingsNote(
                Icons.AutoMirrored.Filled.Send,
                "Baza nusxasi sizning Telegramingizga fayl bo'lib keladi. Telefon yo'qolsa ham ma'lumot saqlanib qoladi.",
                lk.accentInk, lk.accentSoft
            )

            // Chat ID + Sinov xabari
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Telegram Chat ID", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = telegramChatId,
                        onValueChange = { onChatIdChange(it) },
                        placeholder = { Text("Masalan: 123456789", color = lk.ink3) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { pasteChatId() }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Qo'yish", tint = lk.accentInk, modifier = Modifier.size(20.dp))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
                            focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface,
                            cursorColor = lk.accent, focusedTextColor = lk.ink, unfocusedTextColor = lk.ink
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { sendTest() },
                        enabled = !isBackupLoading,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, lk.strong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.accentInk),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(56.dp)
                    ) { Text("Sinov xabari", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
                Text(
                    if (isConnected) "Ulangan · " + telegramChatName.ifBlank { "Foydalanuvchi" } else "Ulanmagan · pastdagi 2 qadam orqali ulang",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (isConnected) lk.ok else lk.warn
                )
                if (isBackupLoading) Text(backupLoadingText, fontSize = 12.sp, color = lk.ink2)
            }

            SettingsGroup("Botga ulanish") {
                SettingsRow(
                    Icons.AutoMirrored.Filled.OpenInNew, "Telegram botni ochish",
                    if (isConnected) "Zaxira fayllari shu botdan keladi" else "1-qadam: botda START ni bosing"
                ) { openBot() }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
                SettingsRow(
                    Icons.Default.Refresh,
                    if (isConnected) "Ulanishni qayta tekshirish" else "Ulanishni aniqlash",
                    if (isDetectingChat) "Telegramdan tekshirilmoqda…" else "2-qadam: ilova Chat ID ni o'zi topadi",
                    subColor = if (isDetectingChat) lk.accentInk else lk.ink3
                ) { if (!isDetectingChat) detectChat() }
            }

            // Har kuni avtomatik + vaqt
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(lk.surface).border(1.dp, lk.line, RoundedCornerShape(16.dp))) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Har kuni avtomatik", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        Text("Internet bo'lganda yuboriladi", fontSize = 12.sp, color = lk.ink3)
                    }
                    Switch(
                        checked = isAutoBackupEnabled, onCheckedChange = { setAuto(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = lk.accent, checkedThumbColor = lk.onAccent)
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Vaqt", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        Text("Toshkent vaqti", fontSize = 12.sp, color = lk.ink3)
                    }
                    OutlinedButton(
                        onClick = { pickTime() },
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, lk.strong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                        modifier = Modifier.height(40.dp)
                    ) { Text("%02d:%02d".format(backupHour, backupMinute), fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                }
            }

            // Oxirgi zaxira
            val lastTimeStr = if (lastBackupTime > 0) {
                SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Tashkent")
                }.format(Date(lastBackupTime))
            } else {
                "Hali olinmagan"
            }
            val okBackup = lastBackupStatus.contains("Muvaffaqiyatli")
            val badBackup = lastBackupStatus.contains("Xato")
            SettingsGroup("Oxirgi zaxira") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when { okBackup -> Icons.Default.CheckCircle; badBackup -> Icons.Outlined.WarningAmber; else -> Icons.Default.AccessTime },
                        contentDescription = null,
                        tint = when { okBackup -> lk.ok; badBackup -> lk.bad; else -> lk.ink3 },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(lastTimeStr, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                        if (lastBackupFile.isNotBlank()) Text(lastBackupFile, fontSize = 12.sp, color = lk.ink3)
                        if (lastBackupStatus.isNotBlank()) Text(
                            lastBackupStatus.replace(" ✅", "").replace(" ⚠️", ""), fontSize = 12.sp,
                            color = when { okBackup -> lk.ok; badBackup -> lk.bad; else -> lk.ink3 }
                        )
                    }
                }
            }

            SettingsGroup("Boshqa") {
                SettingsRow(Icons.Default.Share, "Baza faylini ulashish", ".db faylni boshqa ilova orqali yuborish") {
                    if (!isBackupLoading) shareFile()
                }
            }
        }
    }
    SettingsPage.SYNC -> SettingsSubPage("Wi‑Fi sinxron", onBack = { page = SettingsPage.HOME }) {
        val imageSummary by syncManager.imageSyncSummary.collectAsState()
        val journal by syncManager.journal.collectAsState()
        val photoCount = remember(products, imageSummary) { products.count { uz.pos.electro.data.image.ProductImages.exists(it.guid) } }
        val syncScope = rememberCoroutineScope()
        var syncingNow by remember { mutableStateOf(false) }

        uz.pos.electro.ui.sync.SyncConflictCard(syncManager)
        uz.pos.electro.ui.sync.SyncStatusCard(
            syncManager = syncManager,
            productCount = products.size,
            photoCount = photoCount,
            syncing = syncingNow,
            onSyncNow = {
                syncingNow = true
                syncScope.launch {
                    val r = syncManager.syncWithDesktop()
                    syncingNow = false
                    Toast.makeText(context, if (r.isSuccess) "Sinxronlandi" else (r.exceptionOrNull()?.message ?: "Sinxron xatosi"), Toast.LENGTH_SHORT).show()
                }
            },
            onConnect = { isWifiSyncOpen = true }
        )
        SettingsGroup("Ulanish") {
            SettingsRow(
                Icons.Outlined.Wifi, "Kompyuterga ulash",
                if (syncManager.getServerUrl().isNullOrBlank()) "QR kod yoki IP va kod orqali" else "QR, IP manzil, aloqani uzish"
            ) { isWifiSyncOpen = true }
        }
        uz.pos.electro.ui.components.LkSectionTitle("Jurnal")
        uz.pos.electro.ui.sync.SyncJournalCard(journal)
        Text(
            "Telefon va kompyuter bitta Wi‑Fi tarmog'ida bo'lishi kerak. Internet shart emas. Ulangan paytda sinxron har 2 soniyada o'zi ishlaydi.",
            fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.lk.ink3
        )
    }
    SettingsPage.HELP -> SettingsSubPage("Yordam", onBack = { page = SettingsPage.HOME }) {
        val lk = MaterialTheme.lk
        SettingsNote(
            Icons.Default.SupportAgent,
            "Savol, taklif yoki litsenziya bo'yicha bog'laning. Qatorni bossangiz qo'ng'iroq yoki Telegram ochiladi.",
            lk.accentInk, lk.accentSoft
        )
        SettingsGroup("Bog'lanish") {
            SettingsContactRow(
                Icons.Default.Phone, "Telefon", "+998 95 720 88 33",
                onOpen = {
                    try {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+998957208833"))
                        context.startActivity(intent)
                    } catch (_: Throwable) {}
                },
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Telefon", "+998957208833")
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(context, "Telefon nusxalandi!", Toast.LENGTH_SHORT).show()
                }
            )
            HorizontalDivider(thickness = 1.dp, color = lk.soft)
            SettingsContactRow(
                Icons.AutoMirrored.Filled.Send, "Telegram", "@S18_2003",
                onOpen = {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/S18_2003"))
                        context.startActivity(intent)
                    } catch (_: Throwable) {}
                },
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("Telegram", "@S18_2003")
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(context, "Telegram nusxalandi!", Toast.LENGTH_SHORT).show()
                }
            )
        }
        SettingsGroup("Ma'lumot") {
            SettingsRow(Icons.Outlined.Info, "Batafsil ma'lumot", "Litsenziya va qurilma") { isContactDialogOpen = true }
        }
    }
    SettingsPage.DEBTS -> {
        val vm = debtsViewModel
        if (vm == null) {
            page = SettingsPage.HOME
        } else {
            val lk = MaterialTheme.lk
            val selectedCustomer by vm.selectedCustomer.collectAsState()
            val isCustomerFormOpen by vm.isCustomerDialogOpen.collectAsState()
            Column(Modifier.fillMaxSize().background(lk.bg)) {
                if (selectedCustomer == null && !isCustomerFormOpen) {
                    Row(
                        Modifier.fillMaxWidth().background(lk.surface).padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                                .clickable(onClickLabel = "Orqaga") { page = SettingsPage.HOME },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink)
                        }
                        Text("Qarz daftari", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                    }
                    HorizontalDivider(thickness = 1.dp, color = lk.line)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    uz.pos.electro.ui.debt.DebtsScreen(
                        viewModel = vm,
                        onOpenCustomerInCashier = { customer ->
                            page = SettingsPage.HOME
                            onOpenCustomerInCashier(customer)
                        }
                    )
                }
            }
        }
    }
    }

    // Karta solig'i foizini tahrirlash dialogi
    if (isTaxDialogOpen) {
        CardFeeSheet(
            taxSettingsRepository = taxSettingsRepository,
            onDismiss = {
                isTaxDialogOpen = false
                currentTaxRate = taxSettingsRepository.getCardTaxRate()
            }
        )
    }

    if (isUsdSheetOpen) {
        DollarKursiSheet(onDismiss = { isUsdSheetOpen = false })
    }

    if (isReceiptPrinterOpen) {
        uz.pos.electro.ui.printing.ReceiptPrinterDialog(onDismiss = { isReceiptPrinterOpen = false })
    }
    if (isLabelPrinterOpen) {
        uz.pos.electro.ui.printing.LabelPrinterDialog(onDismiss = { isLabelPrinterOpen = false })
    }

    // Bog'lanish dialogi
    if (isContactDialogOpen) {
        ContactDeveloperDialog(
            onDismiss = { isContactDialogOpen = false }
        )
    }

    // Wi-Fi Sinxronizatsiya dialogi
    if (isWifiSyncOpen) {
        WifiSyncDialog(
            syncManager = syncManager,
            onDismiss = { isWifiSyncOpen = false }
        )
    }

    // Baza faylidan tiklash tasdiqlash dialogi
    if (showRestoreConfirmDialog && pendingRestoreUri != null) {
        val uri = pendingRestoreUri!!
        AlertDialog(
            onDismissRequest = {
                if (!isBackupLoading) {
                    showRestoreConfirmDialog = false
                    pendingRestoreUri = null
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.lk.warn)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Bazani tiklashni tasdiqlang")
                }
            },
            text = {
                Text(
                    "⚠️ DIQQAT! Tanlangan fayldagi baza amaldagi baza o'rniga to'liq o'rnatiladi.\n\n" +
                    "Hozirgi barcha tovarlar va savdolar ushbu zaxira bazasi bilan almashadi. Davom etasizmi?"
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.lk.bad, contentColor = Color.White),
                    onClick = {
                        showRestoreConfirmDialog = false
                        scope.launch {
                            isBackupLoading = true
                            backupLoadingText = "Baza tekshirilmoqda va tiklanmoqda..."
                            withContext(Dispatchers.IO) {
                                DatabaseBackupExporter.restoreDatabaseFromUri(context, uri, appDatabase)
                            }.onSuccess { successMsg ->
                                isBackupLoading = false
                                Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show()
                                DatabaseBackupExporter.restartApp(context)
                            }.onFailure { err ->
                                isBackupLoading = false
                                Toast.makeText(context, "Xatolik: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Ha, tiklansin", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestoreConfirmDialog = false
                    pendingRestoreUri = null
                }) {
                    Text("Bekor qilish")
                }
            }
        )
    }

    // Global parolni o'zgartirish dialogi
    if (isChangePasswordDialogOpen) {
        ChangeGlobalPasswordDialog(
            currentCode = globalCode.ifBlank { "1984" },
            licensingManager = licensingManager,
            onDismiss = { isChangePasswordDialogOpen = false },
            onSuccess = {
                isChangePasswordDialogOpen = false
            }
        )
    }
}
