package uz.pos.electro.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Tovar rasmlari: `files/rasmlar/<tovar guid>.jpg` (kvadrat, ~600 px, ~80 KB).
 * Tovar jadvaliga tegilmaydi — sinxron triggerlari va formati o'zgarmaydi.
 * Rasm o'zgarganda [version] oshadi, ro'yxatlar qayta chiziladi.
 */
object ProductImages {
    const val MAX_SIDE = 600
    private const val JPEG_QUALITY = 82

    private lateinit var dir: File
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun init(context: Context) {
        if (::dir.isInitialized) return
        dir = File(context.applicationContext.filesDir, "rasmlar").apply { mkdirs() }
    }

    fun file(guid: String) = File(dir, "$guid.jpg")

    fun exists(guid: String) = guid.isNotBlank() && file(guid).isFile

    /** Rasm fayli oxirgi o'zgargan vaqti (ms) — sinxronda "kimniki yangi" uchun. */
    fun modifiedAt(guid: String): Long = file(guid).takeIf { it.isFile }?.lastModified() ?: 0L

    private val hashCache = java.util.concurrent.ConcurrentHashMap<String, Triple<Long, Long, String>>()

    fun sha256(guid: String): String? {
        val f = file(guid).takeIf { it.isFile } ?: return null
        val (len, mod) = f.length() to f.lastModified()
        hashCache[guid]?.let { (l, m, h) -> if (l == len && m == mod) return h }
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(8192)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.also { hashCache[guid] = Triple(len, mod, it) }
    }

    fun guids(): List<String> = dir.listFiles { f -> f.extension == "jpg" }?.map { it.nameWithoutExtension } ?: emptyList()

    /** Kvadrat bitmapni 600 px gacha kichraytirib saqlaydi. */
    fun save(guid: String, square: Bitmap): Boolean = try {
        val scaled = if (square.width > MAX_SIDE) Bitmap.createScaledBitmap(square, MAX_SIDE, MAX_SIDE, true) else square
        val tmp = File(dir, "$guid.tmp")
        FileOutputStream(tmp).use { scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        val target = file(guid)
        if (target.exists()) target.delete()
        tmp.renameTo(target).also { if (it) changed(guid) }
    } catch (_: Throwable) { false }

    /** Sinxron: tayyor JPEG baytlarini yozish (o'zgartirish vaqti saqlanadi). */
    fun saveBytes(guid: String, bytes: ByteArray, modifiedAtMs: Long): Boolean = try {
        val tmp = File(dir, "$guid.tmp")
        tmp.writeBytes(bytes)
        val target = file(guid)
        if (target.exists()) target.delete()
        tmp.renameTo(target).also { ok ->
            if (ok) { if (modifiedAtMs > 0) target.setLastModified(modifiedAtMs); changed(guid) }
        }
    } catch (_: Throwable) { false }

    fun delete(guid: String) {
        if (file(guid).delete()) changed(guid)
    }

    private fun changed(guid: String) {
        hashCache.remove(guid)
        cache.snapshot().keys.filter { it.startsWith("$guid|") }.forEach { cache.remove(it) }
        _version.value = _version.value + 1
    }

    /** Ro'yxat uchun kichik nusxa (kesh bilan). */
    fun thumb(guid: String, targetPx: Int): Bitmap? {
        if (!exists(guid)) return null
        val key = "$guid|$targetPx"
        cache.get(key)?.let { return it }
        val f = file(guid)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    /** Kamera/galereyadan olingan rasmni ≤2048 px qilib, EXIF burilishini hisobga olib o'qiydi. */
    fun decodeForCrop(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        val rotation = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (raw != null && rotation != 0f) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation) }, true)
        } else raw
    } catch (_: Throwable) { null }
}
