package uz.pos.electro.ui.licensing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.pos.electro.R
import uz.pos.electro.data.licensing.DeviceLicensingManager
import uz.pos.electro.ui.theme.lk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Maket "26 · Faollashtirish". Ilova nomi yozilmaydi — faqat logo.
 * Mavjud yo'llar o'zgarmagan: logoga 3 marta bosish / "Parol bilan ochish" → do'kon paroli yoki admin PIN
 * (`activateWithAdminPin`). Yangi: "So'rov yuborish" — do'kon nomi va telefon bulutga yoziladi,
 * admin qurilmani yoqsa mavjud tinglovchi ilovani o'zi ochadi.
 */
@Composable
fun ActivationScreen(
    licensingManager: DeviceLicensingManager,
    onActivated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lk = MaterialTheme.lk
    val deviceId = remember { licensingManager.getDeviceId() }
    val deviceModel = remember { licensingManager.getDeviceModel() }
    val savedRequest = remember { licensingManager.getActivationRequest() }

    var isPinDialogOpen by remember { mutableStateOf(false) }
    var isContactDialogOpen by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var pinBusy by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }

    var storeName by remember { mutableStateOf(savedRequest.first) }
    var phone by remember { mutableStateOf(savedRequest.second.ifBlank { "+998 " }) }
    var requestAt by remember { mutableLongStateOf(savedRequest.third) }
    var sending by remember { mutableStateOf(false) }
    var requestNote by remember { mutableStateOf<String?>(null) }

    // Logoga 3 marta tez bosish detektori
    var clickCount by remember { mutableIntStateOf(0) }
    var lastClickTime by remember { mutableLongStateOf(0L) }

    val phoneDigits = phone.count { it.isDigit() }
    val canSend = storeName.isNotBlank() && phoneDigits >= 9 && !sending

    fun openPin() {
        pin = ""
        pinError = null
        isPinDialogOpen = true
    }

    Column(
        Modifier.fillMaxSize().background(lk.surface).statusBarsPadding().navigationBarsPadding()
            .imePadding().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Logo (3 marta bosilganda parol oynasi ochiladi)
            Image(
                painter = painterResource(id = R.drawable.ic_line_logo),
                contentDescription = "Logo",
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - lastClickTime < 600) {
                            clickCount++
                            if (clickCount >= 3) {
                                clickCount = 0
                                openPin()
                            }
                        } else {
                            clickCount = 1
                        }
                        lastClickTime = now
                    }
            )
            Text(
                "Qurilmani faollashtiring",
                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = lk.accentInk, textAlign = TextAlign.Center
            )
            Text(
                "So'rov dasturchiga yuboriladi, tasdiqlangach ilova o'zi ochiladi.",
                fontSize = 15.sp, lineHeight = 22.sp, color = lk.ink2, textAlign = TextAlign.Center
            )
        }

        // Qurilma ID
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(lk.soft)
                .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Qurilma ID · $deviceModel", fontSize = 12.sp, color = lk.ink3, maxLines = 1)
                Text(
                    deviceId, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = lk.ink,
                    fontFamily = FontFamily.Monospace, letterSpacing = 0.6.sp
                )
            }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(lk.surface)
                    .border(1.dp, lk.line, RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Qurilma ID ni nusxalash") {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Device ID", deviceId)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "ID nusxalandi!", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Nusxalash", tint = lk.ink2, modifier = Modifier.size(18.dp)) }
        }

        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = lk.accent, unfocusedBorderColor = lk.strong,
            focusedContainerColor = lk.surface, unfocusedContainerColor = lk.surface,
            cursorColor = lk.accent, focusedTextColor = lk.ink, unfocusedTextColor = lk.ink
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Do'kon nomi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
            OutlinedTextField(
                value = storeName, onValueChange = { storeName = it.take(60) },
                singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Telefon raqam", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = lk.ink2)
            OutlinedTextField(
                value = phone,
                onValueChange = { v -> phone = v.filter { it.isDigit() || it == '+' || it == ' ' }.take(20) },
                singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            )
        }

        if (requestAt > 0 || requestNote != null) {
            val isWarn = requestNote != null
            val text = requestNote ?: ("So'rov yuborildi · " +
                SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(requestAt)) +
                ". Tasdiqlangach ilova o'zi ochiladi.")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (isWarn) lk.warnSoft else lk.okSoft).padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    if (isWarn) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                    contentDescription = null, tint = if (isWarn) lk.warn else lk.ok, modifier = Modifier.size(20.dp)
                )
                Text(text, fontSize = 14.sp, lineHeight = 21.sp, color = lk.ink2, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.weight(1f))

        Button(
            onClick = {
                sending = true
                requestNote = null
                var answered = false
                licensingManager.sendActivationRequest(storeName.trim(), phone.trim()) { ok, err ->
                    answered = true
                    sending = false
                    if (ok) {
                        requestAt = licensingManager.getActivationRequest().third
                    } else {
                        requestNote = err ?: "So'rovni yuborib bo'lmadi"
                    }
                }
                scope.launch {
                    delay(10_000)
                    if (!answered && sending) {
                        sending = false
                        requestNote = "Internet sekin yoki yo'q — so'rov ulanish tiklanganda yuboriladi."
                    }
                }
            },
            enabled = canSend,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            if (sending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = lk.onAccent)
            else Text(if (requestAt > 0) "Qayta yuborish" else "So'rov yuborish", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { openPin() }, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Parol bilan ochish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk)
            }
            TextButton(onClick = { isContactDialogOpen = true }, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Dasturchi bilan bog'lanish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = lk.accentInk)
            }
        }
    }

    // Do'kon paroli yoki admin PIN (maket 25 uslubidagi raqam paneli)
    if (isPinDialogOpen) {
        PinPadScreen(
            pin = pin,
            onPinChange = { pin = it; pinError = null },
            title = "Parolni kiriting",
            subtitle = "Do'kon paroli yoki admin PIN — qurilma darhol faollashadi",
            busy = pinBusy,
            error = pinError,
            onSubmit = {
                pinBusy = true
                licensingManager.activateWithAdminPin(pin) { success ->
                    pinBusy = false
                    if (success) {
                        Toast.makeText(context, "Qurilma muvaffaqiyatli faollashtirildi!", Toast.LENGTH_LONG).show()
                        isPinDialogOpen = false
                        onActivated()
                    } else {
                        pinError = "Kiritilgan PIN kod noto'g'ri"
                        pin = ""
                    }
                }
            },
            onBack = { isPinDialogOpen = false },
            onForgot = { isContactDialogOpen = true }
        )
    }

    // Ishlab chiqaruvchi bilan bog'lanish dialogi
    if (isContactDialogOpen) {
        ContactDeveloperDialog(onDismiss = { isContactDialogOpen = false })
    }
}
