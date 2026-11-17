package uz.pos.electro.ui.products

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.pos.electro.data.local.entity.ProductEntity
import uz.pos.electro.data.local.entity.ProductStockEntity
import uz.pos.electro.data.local.entity.WarehouseEntity
import uz.pos.electro.util.SmartSearchHelper
import uz.pos.electro.ui.theme.lk

/**
 * Maket "Ko'chirish": Qayerdan ⇅ Qayerga, tovar qidirib qo'shish, har biriga miqdor,
 * bitta tugma bilan hammasini ko'chirish.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferSheet(
    warehouses: List<WarehouseEntity>,
    products: List<ProductEntity>,
    stocks: List<ProductStockEntity>,
    onConfirm: (items: List<Pair<String, Double>>, fromWh: String, toWh: String) -> Unit,
    onDismiss: () -> Unit
) {
    val lk = MaterialTheme.lk
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        if (warehouses.size < 2) {
            Column(Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Ko'chirish uchun kamida 2 ta ombor kerak", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Spacer(Modifier.height(6.dp))
                Text("Ombor tanlovidan «Yangi ombor» qo'shing.", fontSize = 14.sp, color = lk.ink3)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onDismiss, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text("Tushunarli", fontWeight = FontWeight.Bold) }
            }
            return@ModalBottomSheet
        }

        val primary = warehouses.firstOrNull { it.isPrimary } ?: warehouses.first()
        var fromGuid by remember { mutableStateOf(primary.guid) }
        var toGuid by remember { mutableStateOf(warehouses.first { it.guid != primary.guid }.guid) }
        var query by remember { mutableStateOf("") }
        val picked = remember { mutableStateMapOf<String, Double>() } // productGuid -> qty

        fun stockIn(guid: String, wh: String) = stocks.firstOrNull { it.productGuid == guid && it.warehouseGuid == wh }?.quantity ?: 0.0
        fun countIn(wh: String) = stocks.count { it.warehouseGuid == wh && it.quantity > 0 }

        val byGuid = remember(products) { products.associateBy { it.guid } }
        val suggestions = remember(query, products, fromGuid, stocks) {
            if (query.trim().length < 2) emptyList()
            else SmartSearchHelper.filterAndRank(
                source = products.filter { stockIn(it.guid, fromGuid) > 0 },
                query = query.trim(),
                nameSelector = { it.name }, barcodeSelector = { it.barcode }, noteSelector = { it.note }
            ).take(6)
        }

        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Ko'chirish", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)

            Box {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhPicker("Qayerdan", fromGuid, warehouses, { "${countIn(it)} xil tovar" }) { g ->
                        if (g == toGuid) toGuid = fromGuid
                        fromGuid = g; picked.clear()
                    }
                    WhPicker("Qayerga", toGuid, warehouses, { "${countIn(it)} xil tovar" }) { g ->
                        if (g == fromGuid) { fromGuid = toGuid; picked.clear() }
                        toGuid = g
                    }
                }
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(40.dp).clip(RoundedCornerShape(50))
                        .background(lk.surface).border(1.dp, lk.strong, RoundedCornerShape(50))
                        .clickable(onClickLabel = "Almashtirish") { val t = fromGuid; fromGuid = toGuid; toGuid = t; picked.clear() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.SwapVert, contentDescription = "Almashtirish", tint = lk.accentInk, modifier = Modifier.size(20.dp)) }
            }

            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Ko'chiriladigan tovarni qidiring", color = lk.ink3) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong, cursorColor = lk.accentInk),
                modifier = Modifier.fillMaxWidth()
            )
            if (suggestions.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, lk.strong, RoundedCornerShape(12.dp))) {
                    suggestions.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                picked[p.guid] = (picked[p.guid] ?: 0.0) + 1.0
                                query = ""
                            }.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink, modifier = Modifier.weight(1f))
                            Text("${qtyText(stockIn(p.guid, fromGuid))} ${unitShort(p.unitType)}", fontSize = 12.sp, color = lk.ink3)
                        }
                        HorizontalDivider(thickness = 1.dp, color = lk.soft)
                    }
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (picked.isEmpty()) {
                    item {
                        Text("Hali tovar tanlanmadi. Yuqoridan qidirib qo'shing.", fontSize = 14.sp, color = lk.ink3, modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
                items(picked.keys.toList(), key = { it }) { guid ->
                    val p = byGuid[guid] ?: return@items
                    val have = stockIn(guid, fromGuid)
                    val qty = picked[guid] ?: 0.0
                    val over = qty > have
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, if (over) lk.badLine else lk.line, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
                            Text(
                                "${warehouses.firstOrNull { it.guid == fromGuid }?.name}da: ${qtyText(have)} ${unitShort(p.unitType)}",
                                fontSize = 12.sp, color = if (over) lk.bad else lk.ink3
                            )
                        }
                        Row(Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, lk.strong, RoundedCornerShape(10.dp)), verticalAlignment = Alignment.CenterVertically) {
                            Stepper("−") { val n = qty - 1; if (n <= 0) picked.remove(guid) else picked[guid] = n }
                            Text(qtyText(qty), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink, modifier = Modifier.width(44.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Stepper("+") { picked[guid] = qty + 1 }
                        }
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Olib tashlash") { picked.remove(guid) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, contentDescription = "Olib tashlash", tint = lk.ink3, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            val total = picked.values.sum()
            val invalid = picked.any { (g, q) -> q > stockIn(g, fromGuid) }
            Text(
                if (invalid) "Ba'zi tovarlar qoldiqdan ko'p" else "${picked.size} xil · ${qtyText(total)} birlik ko'chiriladi",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (invalid) lk.bad else lk.ink2
            )
            Button(
                onClick = { onConfirm(picked.map { it.key to it.value }, fromGuid, toGuid) },
                enabled = picked.isNotEmpty() && !invalid,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent, disabledContainerColor = lk.soft, disabledContentColor = lk.ink3),
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(bottom = 0.dp)
            ) { Text("Ko'chirishni tasdiqlash", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Stepper(symbol: String, onClick: () -> Unit) {
    Box(Modifier.size(width = 40.dp, height = 40.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(symbol, fontSize = 20.sp, color = MaterialTheme.lk.ink)
    }
}

@Composable
private fun WhPicker(label: String, guid: String, warehouses: List<WarehouseEntity>, sub: (String) -> String, onPick: (String) -> Unit) {
    val lk = MaterialTheme.lk
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, lk.line, RoundedCornerShape(14.dp))
                .clickable { open = true }.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = lk.ink3, modifier = Modifier.width(72.dp))
            Column(Modifier.weight(1f)) {
                Text(warehouses.firstOrNull { it.guid == guid }?.name ?: "—", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                Text(sub(guid), fontSize = 12.sp, color = lk.ink3)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            warehouses.forEach { w ->
                DropdownMenuItem(text = { Text(w.name) }, onClick = { onPick(w.guid); open = false })
            }
        }
    }
}
