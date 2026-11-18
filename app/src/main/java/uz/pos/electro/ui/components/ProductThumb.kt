package uz.pos.electro.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.pos.electro.data.image.ProductImages
import uz.pos.electro.ui.theme.lk

/** Tovar rasmi (maket: Ombor 52 dp, kassa qidiruvi 44 dp). Rasm yo'q bo'lsa — kulrang chiziqli belgi. */
@Composable
fun ProductThumb(guid: String, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val lk = MaterialTheme.lk
    val version by ProductImages.version.collectAsState()
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image: ImageBitmap? by produceState<ImageBitmap?>(null, guid, version) {
        value = withContext(Dispatchers.IO) { ProductImages.thumb(guid, px)?.asImageBitmap() }
    }
    val shape = RoundedCornerShape(12.dp)
    val img = image
    if (img != null) {
        Image(
            bitmap = img, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape).background(lk.accentSoft)
        )
    } else {
        Box(
            modifier.size(size).clip(shape).background(lk.soft).border(1.5.dp, lk.strong, shape),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.PhotoCamera, null, tint = lk.ink3, modifier = Modifier.size(size * 0.42f)) }
    }
}
