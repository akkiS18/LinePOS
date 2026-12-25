package uz.pos.electro.ui.products

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.pos.electro.data.image.ProductImages
import uz.pos.electro.ui.components.ProductThumb
import uz.pos.electro.ui.theme.lk
import java.io.File
import kotlin.math.max
import kotlin.math.min

private enum class PhotoSource { CAMERA, GALLERY }

/**
 * Maket "Tovar rasmi" (RasmManba + RasmKesish): tovar formasidagi 76 dp rasm tugmasi.
 * Bosilsa — manba tanlash varag'i; kamera/galereyadan keyin 1:1 kesish ekrani.
 * Tayyor rasm [onPicked] orqali beriladi (≤600 px kvadrat), saqlashni forma bajaradi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductPhotoTile(
    guid: String,
    pending: Bitmap?,
    removed: Boolean,
    onPicked: (Bitmap) -> Unit,
    onRemove: () -> Unit
) {
    val lk = MaterialTheme.lk
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheetOpen by remember { mutableStateOf(false) }
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var lastSource by remember { mutableStateOf(PhotoSource.GALLERY) }
    val hasPhoto = pending != null || (!removed && ProductImages.exists(guid))

    fun decodeAndCrop(uri: Uri) {
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { ProductImages.decodeForCrop(context, uri) }
            if (bmp != null) cropSource = bmp
        }
    }

    val cameraFile = remember { File(context.cacheDir, "rasm_olish.jpg") }
    val cameraUri = remember { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cameraFile) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) decodeAndCrop(cameraUri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePicture.launch(cameraUri)
    }
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) decodeAndCrop(uri)
    }

    fun openCamera() {
        lastSource = PhotoSource.CAMERA
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            takePicture.launch(cameraUri)
        } else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    fun openGallery() {
        lastSource = PhotoSource.GALLERY
        pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Box(Modifier.size(76.dp).clickable(onClickLabel = "Tovar rasmini o'zgartirish") { sheetOpen = true }) {
        when {
            pending != null -> Image(
                pending.asImageBitmap(), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp))
            )
            removed -> NoPhotoBox(76)
            else -> ProductThumb(guid, 76.dp)
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(26.dp).clip(CircleShape).background(lk.accent)
                .border(2.dp, lk.surface, CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.PhotoCamera, null, tint = lk.onAccent, modifier = Modifier.size(13.dp)) }
    }

    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lk.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (pending != null) Image(pending.asImageBitmap(), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                    else if (removed) NoPhotoBox(52) else ProductThumb(guid, 52.dp)
                    Text("Tovar rasmi", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = lk.ink)
                }
                SourceRow(Icons.Outlined.PhotoCamera, "Kamera bilan olish") { sheetOpen = false; openCamera() }
                SourceRow(Icons.Outlined.PhotoLibrary, "Galereyadan tanlash") { sheetOpen = false; openGallery() }
                if (hasPhoto) SourceRow(Icons.Outlined.DeleteOutline, "Rasmni olib tashlash", danger = true) {
                    sheetOpen = false; onRemove()
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(lk.accentSoft).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Info, null, tint = lk.accentInk, modifier = Modifier.size(18.dp))
                    Text(
                        if (uz.pos.electro.BuildConfig.IS_ELEKTROMARKET) {
                            "Rasm kvadrat qilib kesiladi va ~600 px gacha kichraytiriladi (~80 KB)."
                        } else {
                            "Rasm kvadrat qilib kesiladi va ~600 px gacha kichraytiriladi (~80 KB). Keyingi Wi‑Fi sinxronda kompyuterga ham o'tadi."
                        },
                        fontSize = 13.sp, lineHeight = 19.sp, color = lk.ink2
                    )
                }
                OutlinedButton(
                    onClick = { sheetOpen = false },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = lk.ink),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text("Bekor qilish", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    cropSource?.let { src ->
        PhotoCropDialog(
            source = src,
            onDone = { cropSource = null; onPicked(it) },
            onRetake = { cropSource = null; if (lastSource == PhotoSource.CAMERA) openCamera() else openGallery() },
            onCancel = { cropSource = null }
        )
    }
}

@Composable
private fun NoPhotoBox(sizeDp: Int) {
    val lk = MaterialTheme.lk
    val shape = RoundedCornerShape(if (sizeDp > 60) 16.dp else 12.dp)
    Box(
        Modifier.size(sizeDp.dp).clip(shape).background(lk.soft).border(1.5.dp, lk.strong, shape),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.PhotoCamera, null, tint = lk.ink3, modifier = Modifier.size((sizeDp * 0.42f).dp)) }
}

@Composable
private fun SourceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val lk = MaterialTheme.lk
    val tone = if (danger) lk.bad else lk.ink
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(14.dp))
            .background(if (danger) lk.badSoft else lk.soft).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (danger) lk.surface else lk.accentSoft),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = if (danger) lk.bad else lk.accentInk, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tone)
    }
}

/** Maket "Rasmni kesish": qorong'i ekran, 1:1 ramka, siljitish va yaqinlashtirish, Burish / Qayta olish / Tayyor. */
@Composable
private fun PhotoCropDialog(source: Bitmap, onDone: (Bitmap) -> Unit, onRetake: () -> Unit, onCancel: () -> Unit) {
    var rot by remember { mutableIntStateOf(0) }
    val bmp = remember(source, rot) {
        if (rot == 0) source
        else Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(rot * 90f) }, true)
    }
    var zoom by remember(bmp) { mutableFloatStateOf(1f) }
    var pan by remember(bmp) { mutableStateOf(Offset.Zero) }
    var framePx by remember { mutableFloatStateOf(0f) }

    // Ramkaga nisbatan rasmning joylashuvi: (masshtab, chap, yuqori) — ramka koordinatalarida.
    fun placement(): Triple<Float, Float, Float> {
        val base = framePx / min(bmp.width, bmp.height)
        val s = base * zoom
        val dw = bmp.width * s
        val dh = bmp.height * s
        val maxX = max(0f, (dw - framePx) / 2f)
        val maxY = max(0f, (dh - framePx) / 2f)
        val ox = pan.x.coerceIn(-maxX, maxX)
        val oy = pan.y.coerceIn(-maxY, maxY)
        return Triple(s, framePx / 2f + ox - dw / 2f, framePx / 2f + oy - dh / 2f)
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0B1215)).statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Bekor qilish", onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Close, "Bekor qilish", tint = Color.White) }
                Text("Rasmni kesish", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(
                "Barmoq bilan siljiting, ikki barmoq bilan kattalashtiring",
                fontSize = 13.sp, color = Color(0xFFA1B1BA), modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.weight(1f))
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val frameDp = min(maxWidth.value - 48f, 360f).dp
                Canvas(
                    Modifier.size(frameDp)
                        .pointerInput(bmp) {
                            detectTransformGestures { _, p, z, _ ->
                                zoom = (zoom * z).coerceIn(1f, 6f)
                                pan += p
                            }
                        }
                ) {
                    framePx = size.width
                    val (s, left, top) = placement()
                    drawImage(
                        bmp.asImageBitmap(),
                        dstOffset = IntOffset(left.toInt(), top.toInt()),
                        dstSize = IntSize((bmp.width * s).toInt() + 1, (bmp.height * s).toInt() + 1)
                    )
                    val line = Color.White.copy(alpha = 0.35f)
                    for (i in 1..2) {
                        val p = size.width * i / 3f
                        drawLine(line, Offset(p, 0f), Offset(p, size.height), 1.dp.toPx())
                        drawLine(line, Offset(0f, p), Offset(size.width, p), 1.dp.toPx())
                    }
                    drawRect(Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { rot = (rot + 1) % 4 },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34454E)),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Icon(Icons.Outlined.RotateRight, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Burish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onRetake,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34454E)),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("Qayta olish", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
            Button(
                onClick = {
                    val out = ProductImages.MAX_SIDE
                    val (s, left, top) = placement()
                    val k = out / framePx
                    val result = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
                    val m = Matrix().apply { postScale(s * k, s * k); postTranslate(left * k, top * k) }
                    AndroidCanvas(result).drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG))
                    onDone(result)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7A8F), contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).height(52.dp)
            ) { Text("Tayyor", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
