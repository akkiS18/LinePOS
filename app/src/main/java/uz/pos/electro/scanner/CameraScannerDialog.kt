package uz.pos.electro.scanner

import android.Manifest
import android.content.Context
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import uz.pos.electro.ui.theme.LkDark
import java.util.concurrent.Executors

/**
 * Maket "Kamera skaner". Kamera ustida doim qorong'i ranglar (LkDark).
 *
 * [continuousFooter] berilsa (kassada) "Ketma-ket / Bittadan" tanlovi chiqadi:
 * ketma-ket rejimda har bir kod [onBarcodeScanned] ga beriladi va oyna ochiq qoladi,
 * pastki kartani chaqiruvchi chizadi. Bittadan rejim — avvalgidek: kod → yopiladi.
 * Boshqa joylarda (ombor, tovar formasi, Wi‑Fi QR) xatti-harakat o'zgarmagan.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraScannerDialog(
    onDismissRequest: () -> Unit,
    onBarcodeScanned: (String) -> Unit,
    continuousFooter: (@Composable ColumnScope.() -> Unit)? = null
) {
    val cameraPermissionState = rememberPermissionState(permission = Manifest.permission.CAMERA)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(Modifier.fillMaxSize().background(LkDark.bg)) {
            if (cameraPermissionState.status.isGranted) {
                CameraScannerContent(
                    onDismissRequest = onDismissRequest,
                    onBarcodeScanned = onBarcodeScanned,
                    continuousFooter = continuousFooter
                )
            } else {
                CameraPermissionRequestView(
                    onRequestPermission = {
                        cameraPermissionState.launchPermissionRequest()
                    },
                    onDismissRequest = onDismissRequest
                )
            }
        }
    }
}

private const val PREFS = "camera_scanner"
private const val KEY_CONTINUOUS = "continuous"

@Composable
private fun CameraScannerContent(
    onDismissRequest: () -> Unit,
    onBarcodeScanned: (String) -> Unit,
    continuousFooter: (@Composable ColumnScope.() -> Unit)?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isFlashOn by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var continuousPref by remember { mutableStateOf(prefs.getBoolean(KEY_CONTINUOUS, true)) }
    val continuous = continuousFooter != null && continuousPref
    // Analizator bir marta yaratiladi — joriy rejim va callback'ni State orqali o'qiydi.
    val continuousState = rememberUpdatedState(continuous)
    val onScannedState = rememberUpdatedState(onBarcodeScanned)
    val onDismissState = rememberUpdatedState(onDismissRequest)

    val infiniteTransition = rememberInfiniteTransition(label = "LaserTransition")
    val laserPosition by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LaserPosition"
    )

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    val accentInk = LkDark.accentInk
    val ok = LkDark.ok

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Camera Preview
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    val analyzer = CameraBarcodeAnalyzer { barcode ->
                        uz.pos.electro.util.SoundFeedbackManager.playBeepAndVibrate(context)
                        onScannedState.value(barcode)
                        if (!continuousState.value) onDismissState.value()
                    }

                    imageAnalysis.setAnalyzer(cameraExecutor, analyzer)

                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                    try {
                        cameraProvider.unbindAll()
                        camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            cameraSelector,
                            preview,
                            imageAnalysis
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            }
        )

        // Ramka: tashqarisi xiralashgan, burchak chiziqlari, yashil lazer
        val frameW = minOf(maxWidth - 48.dp, 320.dp)
        val frameH = 170.dp
        val frameTop = maxHeight * 0.42f - frameH / 2
        Canvas(Modifier.fillMaxSize()) {
            val w = frameW.toPx(); val h = frameH.toPx()
            val left = (size.width - w) / 2; val top = frameTop.toPx()
            val r = 20.dp.toPx(); val arm = 36.dp.toPx(); val sw = 4.dp.toPx()
            val hole = Path().apply { addRoundRect(RoundRect(Rect(left, top, left + w, top + h), CornerRadius(r))) }
            clipPath(hole, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.45f)) }

            fun corner(x: Float, y: Float, sx: Float, sy: Float) {
                val p = Path().apply {
                    moveTo(x, y + sy * arm)
                    lineTo(x, y + sy * r)
                    quadraticTo(x, y, x + sx * r, y)
                    lineTo(x + sx * arm, y)
                }
                drawPath(p, accentInk, style = Stroke(width = sw, cap = StrokeCap.Round))
            }
            corner(left, top, 1f, 1f)
            corner(left + w, top, -1f, 1f)
            corner(left, top + h, 1f, -1f)
            corner(left + w, top + h, -1f, -1f)

            val ly = top + h * laserPosition
            val inset = 20.dp.toPx()
            drawLine(ok.copy(alpha = 0.25f), Offset(left + inset, ly), Offset(left + w - inset, ly), strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
            drawLine(ok, Offset(left + inset, ly), Offset(left + w - inset, ly), strokeWidth = 2.dp.toPx())
        }

        // Yuqori panel: yopish, sarlavha, chiroq
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundButton(Icons.Outlined.Close, "Yopish", onClick = onDismissRequest)
            Text(
                "Shtrix-kodni ramkaga keltiring",
                color = LkDark.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            RoundButton(
                if (isFlashOn) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                if (isFlashOn) "Chiroqni o'chirish" else "Chiroqni yoqish",
                tint = if (isFlashOn) LkDark.warn else Color.White
            ) {
                val currentCamera = camera
                if (currentCamera != null && currentCamera.cameraInfo.hasFlashUnit()) {
                    isFlashOn = !isFlashOn
                    currentCamera.cameraControl.enableTorch(isFlashOn)
                }
            }
        }

        // Rejim tanlovi (faqat kassada)
        if (continuousFooter != null) {
            Row(
                Modifier.align(Alignment.TopCenter).offset(y = frameTop + frameH + 30.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(true to "Ketma-ket", false to "Bittadan").forEach { (value, label) ->
                    val on = continuousPref == value
                    Box(
                        Modifier.height(40.dp).clip(CircleShape)
                            .background(if (on) Color.White else Color.Transparent)
                            .semantics { role = Role.RadioButton; selected = on }
                            .clickable {
                                continuousPref = value
                                prefs.edit().putBoolean(KEY_CONTINUOUS, value).apply()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) LkDark.accent else LkDark.ink)
                    }
                }
            }
        }

        // Pastki karta: oxirgi skanerlangan tovar (chaqiruvchi chizadi)
        if (continuous) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                    .clip(RoundedCornerShape(18.dp)).background(LkDark.surface)
                    .border(1.dp, LkDark.line, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = continuousFooter!!
            )
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
            .semantics { contentDescription = label; role = Role.Button }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
}

/** Kassadagi ketma-ket skaner uchun pastki karta mazmuni. */
@Composable
fun ColumnScope.ScannerCartFooter(lastName: String?, lastSub: String?, lastQty: String?, kinds: Int, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (lastName != null) LkDark.okSoft else LkDark.soft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (lastName != null) Icons.Outlined.Check else Icons.Outlined.CameraAlt,
                contentDescription = null, tint = if (lastName != null) LkDark.ok else LkDark.ink2, modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(lastName ?: "Kodni ko'rsating", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = LkDark.ink, maxLines = 1)
            Text(lastSub ?: "Tovar savatga o'zi qo'shiladi", fontSize = 12.sp, color = LkDark.ink2, maxLines = 1)
        }
        if (lastQty != null) Text(lastQty, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = LkDark.ok)
    }
    Button(
        onClick = onBack,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LkDark.accent, contentColor = LkDark.onAccent),
        modifier = Modifier.fillMaxWidth().height(48.dp)
    ) {
        Text(if (kinds > 0) "Savatga qaytish · $kinds xil" else "Savatga qaytish", fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CameraPermissionRequestView(
    onRequestPermission: () -> Unit,
    onDismissRequest: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LkDark.surface)
                .border(1.dp, LkDark.line, RoundedCornerShape(20.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(LkDark.accentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = LkDark.accentInk, modifier = Modifier.size(30.dp))
            }
            Text("Kamera ruxsati kerak", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LkDark.ink)
            Text(
                "Shtrix-kodni telefon kamerasi bilan o'qish uchun kameraga ruxsat bering.",
                fontSize = 14.sp, lineHeight = 21.sp, color = LkDark.ink2, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismissRequest,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LkDark.strong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LkDark.ink),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Bekor qilish", fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LkDark.accent, contentColor = LkDark.onAccent),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Ruxsat berish", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
