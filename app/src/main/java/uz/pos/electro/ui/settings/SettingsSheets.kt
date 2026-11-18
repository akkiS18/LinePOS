package uz.pos.electro.ui.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uz.pos.electro.data.repository.CurrencyRepository
import uz.pos.electro.data.repository.TaxSettingsRepository
import uz.pos.electro.ui.theme.lk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Maket "Dollar kursi": faqat ko'rsatish + Markaziy bankdan yangilash (qo'lda kiritish yo'q). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DollarKursiSheet(onDismiss: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { CurrencyRepository(context.applicationContext) }
    var rate by remember { mutableStateOf(repo.getCachedUsdRate()) }
    var updatedAt by remember { mutableLongStateOf(repo.getLastUpdatedTimestamp()) }
    var loading by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Dollar kursi", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(lk.hero).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("1 AQSh dollari", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        String.format(Locale.US, "%,.0f", rate).replace(',', ' '),
                        fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = androidx.compose.ui.graphics.Color.White
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("so'm", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = lk.heroSub, modifier = Modifier.padding(bottom = 4.dp))
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.soft).padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Yangilangan", fontSize = 14.sp, color = lk.ink2, modifier = Modifier.weight(1f))
                Text(fmt.format(Date(updatedAt)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.ink)
            }

            Text(
                "Kompyuterga ulangan bo'lsa, kurs har sinxronda kompyuterdan olinadi. Qo'lda kiritish yo'q — ikki manba chalkashmasin.",
                fontSize = 13.sp, lineHeight = 19.sp, color = lk.ink2
            )

            Button(
                onClick = {
                    if (loading) return@Button
                    loading = true
                    scope.launch {
                        val result = repo.fetchLatestUsdRate()
                        loading = false
                        result.onSuccess {
                            rate = it
                            updatedAt = repo.getLastUpdatedTimestamp()
                        }.onFailure {
                            Toast.makeText(context, "Markaziy bankga ulanib bo'lmadi", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = !loading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.height(20.dp).width(20.dp), strokeWidth = 2.dp, color = lk.onAccent)
                } else {
                    Icon(Icons.Outlined.Refresh, null, Modifier.height(18.dp).width(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Markaziy bankdan yangilash", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Maket "Karta xizmat haqi": foiz maydoni, tayyor qiymatlar, 1 000 000 so'mlik misol. Saqlash mantig'i eskisi bilan bir xil. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CardFeeSheet(taxSettingsRepository: TaxSettingsRepository, onDismiss: () -> Unit) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val current = remember { taxSettingsRepository.getCardTaxRate() }
    fun text(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
    var input by remember { mutableStateOf(text(current)) }
    var error by remember { mutableStateOf("") }
    val parsed = input.replace(',', '.').trim().toDoubleOrNull()
    val shown = if (parsed != null && parsed in 0.0..100.0) parsed else 0.0
    fun som(v: Double) = String.format(Locale.US, "%,.0f", v).replace(',', ' ')

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = lk.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Karta xizmat haqi", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)

            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = "" },
                label = { Text("Terminal foizi") },
                suffix = { Text("%", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = lk.ink3) },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = lk.ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = error.isNotBlank(),
                supportingText = if (error.isNotBlank()) ({ Text(error, color = lk.bad) }) else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0.0, 0.5, 1.0, 1.5).forEach { v ->
                    val on = parsed == v
                    OutlinedButton(
                        onClick = { input = text(v); error = "" },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (on) lk.accent else lk.line),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (on) lk.accentSoft else lk.surface,
                            contentColor = if (on) lk.accentInk else lk.ink2
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) { Text(text(v).replace('.', ',') + "%", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.soft).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("MISOL · 1 000 000 SO'M KARTADAN", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lk.ink3)
                Row {
                    Text("Xizmat haqi (xarajat)", fontSize = 14.sp, color = lk.ink2, modifier = Modifier.weight(1f))
                    Text("−" + som(1_000_000 * shown / 100) + " so'm", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.bad)
                }
                Row {
                    Text("Hisobga tushadi", fontSize = 14.sp, color = lk.ink2, modifier = Modifier.weight(1f))
                    Text(som(1_000_000 - 1_000_000 * shown / 100) + " so'm", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                }
            }

            Text(
                "Kompyuterga ulangan bo'lsa, sinxronda kompyuterdagi foiz qo'llanadi.",
                fontSize = 12.sp, lineHeight = 18.sp, color = lk.ink3
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss, shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, lk.strong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Bekor qilish", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = {
                        if (parsed != null && parsed >= 0.0 && parsed <= 100.0) {
                            val rounded = Math.round(parsed * 100.0) / 100.0
                            taxSettingsRepository.setCardTaxRate(rounded)
                            Toast.makeText(context, "Karta xizmat haqi saqlandi: $rounded%", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } else {
                            error = "0 dan 100 gacha to'g'ri son kiriting"
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.weight(2f).height(52.dp)
                ) { Text("Saqlash", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
