package uz.pos.electro.ui.products

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.model.CurrencyType
import uz.pos.electro.data.model.UnitType
import uz.pos.electro.scanner.CameraScannerDialog
import uz.pos.electro.ui.components.LkSegmented
import uz.pos.electro.ui.theme.lk
import uz.pos.electro.util.ThousandsSeparatorVisualTransformation
import uz.pos.electro.util.formatSom

/**
 * Maket "Tovar formasi" (TovarForma): to'liq sahifa — nomi, kategoriya chiplari,
 * shtrix-kod (skaner / yaratish), o'lchov birligi segmenti, tannarx (so'm ⇄ $), qoldiq,
 * 1/2-narx, ustama, kam qolish chegarasi, izoh. Saqlash mantiqi ProductViewModel'da.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditProductDialog(
    viewModel: ProductViewModel,
    onDismissRequest: () -> Unit
) {
    val lk = MaterialTheme.lk
    val barcode by viewModel.barcodeInput.collectAsState()
    val name by viewModel.nameInput.collectAsState()
    val category by viewModel.categoryInput.collectAsState()
    val allCategories by viewModel.categories.collectAsState()
    val costPrice by viewModel.costPriceInput.collectAsState()
    val costCurrency by viewModel.costCurrencyInput.collectAsState()
    val sellingPrice by viewModel.sellingPriceInput.collectAsState()
    val sellingPrice2 by viewModel.sellingPrice2Input.collectAsState()
    val stockQuantity by viewModel.stockQuantityInput.collectAsState()
    val unitType by viewModel.unitTypeInput.collectAsState()
    val minStockAlert by viewModel.minStockAlertInput.collectAsState()
    val note by viewModel.noteInput.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val editingId by viewModel.editingProductId.collectAsState()
    val scoped by viewModel.scopedProducts.collectAsState()
    val isEditing = editingId != null

    var isCameraScannerOpen by remember { mutableStateOf(false) }
    var isNewCategory by remember { mutableStateOf(false) }
    var localValidationMsg by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val money = remember { ThousandsSeparatorVisualTransformation(' ') }

    val categoryOptions = remember(allCategories) { allCategories.filter { it.isNotBlank() && it != "Barchasi" } }

    val labelSettings = remember { uz.pos.electro.printing.LabelPrinterSettings.get(context) }
    val labelChanges by labelSettings.changes.collectAsState()
    var stickerOpen by remember { mutableStateOf(false) }
    var labelPrinterOpen by remember { mutableStateOf(false) }

    fun currentSticker() = uz.pos.electro.ui.printing.StickerRequest(
        name = name.trim(), barcode = barcode.trim(),
        price = sellingPrice.trim().toDoubleOrNull() ?: 0.0,
        stock = stockQuantity.trim().toDoubleOrNull() ?: 0.0
    )

    fun submit() {
        val trimmed = name.trim()
        if (trimmed.isBlank()) { localValidationMsg = "Tovar nomini kiriting"; return }
        val dup = viewModel.findDuplicateProduct(trimmed, editingId)
        if (dup != null) { localValidationMsg = "\"${dup.name}\" nomli tovar omborda allaqachon bor"; return }
        val p1 = sellingPrice.trim().toDoubleOrNull()
        if (p1 == null || p1 <= 0) { localValidationMsg = "1-narxni kiriting"; return }
        localValidationMsg = null
        keyboard?.hide()
        val sticker = currentSticker()
        viewModel.saveProduct {
            if (labelSettings.printAfterSave) viewModel.stickerRequest.value = sticker
        }
    }

    Column(Modifier.fillMaxSize().background(lk.bg).imePadding()) {
        // ---- Sarlavha ----
        Row(
            Modifier.fillMaxWidth().background(lk.surface).statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Orqaga", onClick = onDismissRequest),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Orqaga", tint = lk.ink) }
            Text(
                if (isEditing) "Tovarni tahrirlash" else "Yangi tovar",
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.weight(1f)
            )
            if (isEditing) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Stiker chop etish") { stickerOpen = true },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Print, contentDescription = "Stiker chop etish", tint = lk.ink2, modifier = Modifier.size(20.dp)) }
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "O'chirish") { confirmDelete = true },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Delete, contentDescription = "Tovarni o'chirish", tint = lk.bad, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(4.dp))
            }
            Button(
                onClick = ::submit,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.height(44.dp)
            ) { Text("Saqlash", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        }
        HorizontalDivider(thickness = 1.dp, color = lk.line)

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val msg = localValidationMsg ?: errorMessage
            if (msg != null) {
                Text(
                    msg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.bad,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.badSoft).padding(12.dp)
                )
            }

            val formGuid by viewModel.formGuid.collectAsState()
            val pendingPhoto by viewModel.pendingPhoto.collectAsState()
            val photoRemoved by viewModel.photoRemoved.collectAsState()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ProductPhotoTile(
                    guid = formGuid, pending = pendingPhoto, removed = photoRemoved,
                    onPicked = { viewModel.pendingPhoto.value = it; viewModel.photoRemoved.value = false },
                    onRemove = { viewModel.pendingPhoto.value = null; viewModel.photoRemoved.value = true }
                )
                Field("Nomi", name, { viewModel.onNameChanged(it); localValidationMsg = null }, capitalize = true, modifier = Modifier.weight(1f))
            }

            // ---- Kategoriya ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Kategoriya")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipLk("Kategoriyasiz", !isNewCategory && (category.isBlank() || category == "Barchasi")) {
                        isNewCategory = false; viewModel.onCategoryChanged("Barchasi")
                    }
                    categoryOptions.forEach { c ->
                        FilterChipLk(c, !isNewCategory && category.equals(c, ignoreCase = true)) {
                            isNewCategory = false; viewModel.onCategoryChanged(c)
                        }
                    }
                    FilterChipLk("+ Yangi", isNewCategory) {
                        isNewCategory = true; viewModel.onCategoryChanged("")
                    }
                }
                if (isNewCategory) {
                    Field(null, category, { viewModel.onCategoryChanged(it) }, placeholder = "Yangi kategoriya nomi", capitalize = true)
                }
            }

            // ---- Shtrix-kod ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("Shtrix-kod")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = barcode, onValueChange = { viewModel.onBarcodeChanged(it) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp), colors = lkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Skanerlash") { isCameraScannerOpen = true },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Skanerlash", tint = lk.ink2, modifier = Modifier.size(22.dp)) }
                    Box(
                        Modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).background(lk.soft)
                            .clickable { viewModel.onBarcodeChanged(generateInternalBarcode()) }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Yaratish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .clickable { labelSettings.setPrintAfterSave(!labelSettings.printAfterSave) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = remember(labelChanges) { labelSettings.printAfterSave },
                            onCheckedChange = { labelSettings.setPrintAfterSave(it) },
                            colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = lk.accent, checkmarkColor = lk.onAccent, uncheckedColor = lk.strong)
                        )
                        Text("Saqlagach stiker chop etish", fontSize = 14.sp, color = lk.ink)
                    }
                    Text(
                        remember(labelChanges) { uz.pos.electro.printing.LabelSize.of(labelSettings.sizeId).title } + " · sozlash ›",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { labelPrinterOpen = true }.padding(horizontal = 6.dp, vertical = 10.dp)
                    )
                }
            }

            // ---- O'lchov birligi ----
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("O'lchov birligi")
                LkSegmented(
                    options = listOf(UnitType.DONA, UnitType.METR, UnitType.KG),
                    selected = unitType,
                    label = { when (it) { UnitType.DONA -> "Dona"; UnitType.METR -> "Metr"; UnitType.KG -> "Kg" } },
                    onSelect = { viewModel.onUnitTypeChanged(it) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ---- Tannarx + qoldiq ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label("Tannarx")
                    OutlinedTextField(
                        value = costPrice,
                        onValueChange = { v -> viewModel.onCostPriceChanged(v.filter { it.isDigit() || it == '.' }) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = if (costCurrency == CurrencyType.UZS) money else VisualTransformation.None,
                        trailingIcon = {
                            Text(
                                if (costCurrency == CurrencyType.USD) "$ ⇄" else "so'm ⇄",
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { viewModel.onCostCurrencyToggle() }.padding(horizontal = 8.dp, vertical = 8.dp)
                            )
                        },
                        shape = RoundedCornerShape(12.dp), colors = lkFieldColors(), modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(Modifier.weight(0.7f)) {
                    Field("Qoldiq", stockQuantity, { v -> viewModel.onStockQuantityChanged(v.filter { it.isDigit() || it == '.' }) }, keyboard = KeyboardType.Decimal)
                }
            }

            // ---- Narxlar ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Field("1-narx · chakana", sellingPrice, { v -> viewModel.onSellingPriceChanged(v.filter { it.isDigit() || it == '.' }) }, keyboard = KeyboardType.Number, visual = money)
                }
                Column(Modifier.weight(1f)) {
                    Field("2-narx · ulgurji", sellingPrice2, { v -> viewModel.onSellingPrice2Changed(v.filter { it.isDigit() || it == '.' }) }, keyboard = KeyboardType.Number, visual = money, placeholder = "ixtiyoriy")
                }
            }
            val cost = costPrice.toDoubleOrNull() ?: 0.0
            val p1 = sellingPrice.toDoubleOrNull() ?: 0.0
            if (costCurrency == CurrencyType.UZS && cost > 0 && p1 > 0) {
                val markup = (p1 - cost) / cost * 100.0
                Text(
                    "Ustama: ${markup.toInt()}% · 1 ${unitShort(unitType)} foydasi ≈ ${formatSom(p1 - cost)} so'm",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (p1 < cost) lk.bad else lk.ok
                )
            }

            Field(
                label = "Kam qolish chegarasi (standart: 3)",
                value = minStockAlert,
                onChange = { v -> viewModel.onMinStockAlertChanged(v.filter { it.isDigit() || it == '.' }) },
                keyboard = KeyboardType.Decimal,
                placeholder = "ixtiyoriy"
            )
            Field("Izoh", note, { viewModel.onNoteChanged(it) }, placeholder = "Masalan: rang, model, yetkazib beruvchi", singleLine = false)
            Spacer(Modifier.height(24.dp).navigationBarsPadding())
        }
    }

    if (stickerOpen) {
        uz.pos.electro.ui.printing.StickerPrintDialog(currentSticker(), onDismiss = { stickerOpen = false })
    }
    if (labelPrinterOpen) {
        uz.pos.electro.ui.printing.LabelPrinterDialog(onDismiss = { labelPrinterOpen = false })
    }

    if (isCameraScannerOpen) {
        CameraScannerDialog(
            onDismissRequest = { isCameraScannerOpen = false },
            onBarcodeScanned = { code ->
                viewModel.onBarcodeChanged(code)
                isCameraScannerOpen = false
            }
        )
    }

    if (confirmDelete) {
        val product = scoped.firstOrNull { it.id == editingId }
        if (product == null) {
            confirmDelete = false
        } else {
            DeleteProductConfirmationDialog(
                product = product,
                onConfirm = {
                    viewModel.deleteProduct(product)
                    confirmDelete = false
                    viewModel.closeDialog()
                },
                onDismiss = { confirmDelete = false }
            )
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.lk.ink2)
}

@Composable
private fun lkFieldColors() = MaterialTheme.lk.let { lk ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
        focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface, cursorColor = lk.accentInk
    )
}

@Composable
private fun Field(
    label: String?,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    visual: VisualTransformation = VisualTransformation.None,
    placeholder: String? = null,
    capitalize: Boolean = false,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier
) {
    val lk = MaterialTheme.lk
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) Label(label)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 2,
            placeholder = placeholder?.let { { Text(it, color = lk.ink3) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = if (capitalize) KeyboardCapitalization.Sentences else KeyboardCapitalization.None
            ),
            visualTransformation = visual,
            shape = RoundedCornerShape(12.dp),
            colors = lkFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Ichki EAN-13 shtrix-kod (200… — do'kon ichki diapazoni) + nazorat raqami. */
private fun generateInternalBarcode(): String {
    val body = "200" + (1..9).map { (0..9).random() }.joinToString("")
    val sum = body.mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
    val check = (10 - sum % 10) % 10
    return body + check
}
