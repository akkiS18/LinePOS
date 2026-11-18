package uz.pos.electro.ui.printing

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import uz.pos.electro.printing.BluetoothPrinter
import uz.pos.electro.ui.theme.lk

/**
 * Juftlangan Bluetooth printerlar ro'yxati (chek va stiker printeri ekranlarida bir xil).
 * [busyAddress] — boshqa vazifaga tanlangan printer: ko'rinadi, lekin bu yerda tanlanmaydi.
 */
@Composable
internal fun PrinterDevicesCard(
    selected: String?,
    role: String,
    busyAddress: String?,
    busyText: String,
    onSelect: (BluetoothPrinter.Device?) -> Unit
) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val granted = remember(refresh) { BluetoothPrinter.hasPermission(context) }
    val enabled = remember(refresh) { BluetoothPrinter.isEnabled(context) }
    val devices = remember(refresh, granted) { BluetoothPrinter.pairedDevices(context) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    // Telefon sozlamalarida juftlab qaytganda ro'yxat yangilansin.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    Card {
        if (!granted) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Printerni topish uchun \"Yaqin qurilmalar\" (Bluetooth) ruxsati kerak.", fontSize = 14.sp, color = lk.ink2)
                Button(
                    onClick = { BluetoothPrinter.requiredPermission?.let { permission.launch(it) } },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Ruxsat berish", fontWeight = FontWeight.Bold) }
            }
        } else {
            if (!enabled) Text("Bluetooth o'chiq. Yoqing va printerni telefon bilan juftlang.",
                fontSize = 14.sp, color = lk.warn, modifier = Modifier.padding(14.dp))
            if (devices.isEmpty() && enabled) Text("Juftlangan qurilma yo'q. Printerni yoqib, pastdagi tugma orqali juftlang (PIN odatda 0000 yoki 1234).",
                fontSize = 14.sp, color = lk.ink2, modifier = Modifier.padding(14.dp))
            devices.forEach { d ->
                val on = d.address == selected
                val busy = !on && d.address == busyAddress
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(if (on) lk.okSoft else lk.soft),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Bluetooth, null, tint = if (on) lk.ok else lk.ink2, modifier = Modifier.size(18.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (busy) lk.ink3 else lk.ink,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when { on -> "Tanlangan · $role"; busy -> busyText; else -> d.address },
                            fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) lk.ok else lk.ink3
                        )
                    }
                    when {
                        on -> OutlinedButton(
                            onClick = { onSelect(null) }, shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, lk.strong), colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink2),
                            contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.height(36.dp)
                        ) { Text("Uzish", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        busy -> Unit
                        else -> Button(
                            onClick = { onSelect(d) }, shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = lk.accent, contentColor = lk.onAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.height(36.dp)
                        ) { Text("Tanlash", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = lk.soft)
            }
        }
        Text(
            "Yangi printerni juftlash…", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = lk.accentInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable {
                try { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) { }
            }.padding(vertical = 14.dp)
        )
    }
}
