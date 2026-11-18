package uz.pos.electro.printing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import uz.pos.electro.R
import uz.pos.electro.util.formatSom
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Chek ko'rinishi sozlamalari. */
data class ReceiptStyle(
    val paperMm: Int = 58,
    val header: String = "",
    val footer: String = ReceiptPrinterSettings.DEFAULT_FOOTER,
    val logo: Boolean = true,
    val qrLink: String = ""
) {
    /** Printer bosadigan kenglik (nuqta, 203 dpi): 58 mm → 48 mm, 80 mm → 72 mm. */
    val widthDots get() = if (paperMm >= 80) 576 else 384
    /** Oddiy shriftda bir qatordagi belgilar soni. */
    val columns get() = if (paperMm >= 80) 48 else 32
}

data class ReceiptItem(val name: String, val qtyText: String, val unitPrice: Double, val lineTotal: Double)

/** Chekdagi ma'lumot (savdo turidan qat'i nazar). */
data class ReceiptData(
    val number: String?,
    val time: Long,
    val items: List<ReceiptItem>,
    val discount: Double,
    val total: Double,
    val payments: List<Pair<String, Double>>,
    val title: String? = null,
    val notes: List<Pair<String, String>> = emptyList(),
    val totalLabel: String = "JAMI"
)

sealed interface RLine {
    enum class Align { LEFT, CENTER, RIGHT }
    data class Txt(val text: String, val align: Align = Align.LEFT, val bold: Boolean = false, val big: Boolean = false) : RLine
    data class Pair2(val left: String, val right: String, val bold: Boolean = false, val big: Boolean = false) : RLine
    data object Divider : RLine
    data object Logo : RLine
    data class Qr(val content: String) : RLine
}

object ReceiptLayout {
    private val time = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US)

    fun lines(d: ReceiptData, s: ReceiptStyle): List<RLine> = buildList {
        if (s.logo) add(RLine.Logo)
        val head = s.header.lines().map { it.trim() }.filter { it.isNotEmpty() }
        head.forEachIndexed { i, t ->
            add(if (i == 0) RLine.Txt(t, RLine.Align.CENTER, bold = true, big = true) else RLine.Txt(t, RLine.Align.CENTER))
        }
        if (s.logo || head.isNotEmpty()) add(RLine.Divider)
        if (d.title != null) add(RLine.Txt(d.title, RLine.Align.CENTER, bold = true))
        if (d.number != null) add(RLine.Pair2("Chek", d.number))
        add(RLine.Pair2("Sana", synchronized(time) { time.format(Date(d.time)) }))
        d.notes.forEach { (k, v) -> add(RLine.Pair2(k, v)) }
        add(RLine.Divider)
        if (d.items.isNotEmpty()) {
            d.items.forEach { it ->
                add(RLine.Txt(it.name, bold = true))
                add(RLine.Txt("${it.qtyText} x ${formatSom(it.unitPrice)} = ${formatSom(it.lineTotal)}", RLine.Align.RIGHT))
            }
            add(RLine.Divider)
        }
        if (d.discount >= 0.5) add(RLine.Pair2("Chegirma", "-" + formatSom(d.discount)))
        add(RLine.Pair2(d.totalLabel, formatSom(d.total) + " so'm", bold = true, big = true))
        d.payments.forEach { (k, v) -> add(RLine.Pair2(k, formatSom(v))) }
        val foot = s.footer.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (foot.isNotEmpty() || s.qrLink.isNotBlank()) add(RLine.Divider)
        foot.forEach { add(RLine.Txt(it, RLine.Align.CENTER)) }
        if (s.qrLink.isNotBlank()) add(RLine.Qr(s.qrLink))
    }

    /** So'z bo'yicha qatorlarga bo'lish; juda uzun so'z bo'linadi. */
    fun wrap(text: String, max: Int): List<String> {
        if (max <= 0) return listOf(text)
        val out = ArrayList<String>()
        var cur = StringBuilder()
        for (word in text.trim().split(Regex("\\s+"))) {
            var w = word
            while (w.length > max) {
                if (cur.isNotEmpty()) { out += cur.toString(); cur = StringBuilder() }
                out += w.take(max); w = w.drop(max)
            }
            if (cur.isEmpty()) cur.append(w)
            else if (cur.length + 1 + w.length <= max) cur.append(' ').append(w)
            else { out += cur.toString(); cur = StringBuilder(w) }
        }
        if (cur.isNotEmpty() || out.isEmpty()) out += cur.toString()
        return out
    }

    /** Mockup / sinov uchun namuna. */
    fun sample(): ReceiptData = ReceiptData(
        number = "LP-1284", time = System.currentTimeMillis(),
        items = listOf(
            ReceiptItem("Kabel VVG 3x2.5", "15 m", 14000.0, 210000.0),
            ReceiptItem("LED lampa 12W E27", "4", 18000.0, 72000.0),
            ReceiptItem("Rozetka 2 o'rinli", "2", 52000.0, 104000.0)
        ),
        discount = 16000.0, total = 370000.0, payments = listOf("Naqd" to 370000.0)
    )
}

/** Chekni printer nuqtalarida chizadi (ekrandagi ko'rinish ham shu rasm). Har qanday yozuv (lotin/kirill) chiqadi. */
object ReceiptRenderer {
    fun render(context: Context, lines: List<RLine>, s: ReceiptStyle): Bitmap {
        val w = s.widthDots
        val probe = Paint().apply { typeface = Typeface.MONOSPACE; textSize = 100f }
        val base = w / (s.columns * probe.measureText("0") / 100f)
        val h = draw(context, null, lines, s, base)
        val bmp = Bitmap.createBitmap(w, maxOf(1, h), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        draw(context, canvas, lines, s, base)
        return bmp
    }

    private fun draw(context: Context, c: Canvas?, lines: List<RLine>, s: ReceiptStyle, base: Float): Int {
        val w = s.widthDots.toFloat()
        var y = 4f
        fun paint(bold: Boolean, big: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
            textSize = if (big) base * 1.35f else base
        }
        fun cols(big: Boolean) = if (big) (s.columns / 1.35f).toInt() else s.columns
        fun lineH(p: Paint) = p.fontMetrics.let { it.descent - it.ascent } * 1.08f
        fun text(t: String, p: Paint, align: RLine.Align) {
            val x = when (align) {
                RLine.Align.LEFT -> 0f
                RLine.Align.CENTER -> (w - p.measureText(t)) / 2f
                RLine.Align.RIGHT -> w - p.measureText(t)
            }
            c?.drawText(t, x, y - p.fontMetrics.ascent, p)
        }
        for (line in lines) when (line) {
            is RLine.Txt -> {
                val p = paint(line.bold, line.big)
                ReceiptLayout.wrap(line.text, cols(line.big)).forEach { text(it, p, line.align); y += lineH(p) }
            }
            is RLine.Pair2 -> {
                val p = paint(line.bold, line.big)
                val max = cols(line.big)
                if (line.left.length + line.right.length + 1 <= max) {
                    text(line.left, p, RLine.Align.LEFT); text(line.right, p, RLine.Align.RIGHT); y += lineH(p)
                } else {
                    ReceiptLayout.wrap(line.left, max).forEach { text(it, p, RLine.Align.LEFT); y += lineH(p) }
                    text(line.right, p, RLine.Align.RIGHT); y += lineH(p)
                }
            }
            RLine.Divider -> {
                val mid = y + base * 0.55f
                c?.drawRect(0f, mid, w, mid + 2f, Paint().apply { color = Color.BLACK })
                y += base * 1.1f
            }
            RLine.Logo -> {
                val size = (w * 0.22f).toInt()
                val d = ContextCompat.getDrawable(context, R.drawable.ic_line_logo)
                if (d != null) {
                    c?.drawBitmap(d.toBitmap(size, size), (w - size) / 2f, y, null)
                    y += size + 8f
                }
            }
            is RLine.Qr -> {
                val m = QRCodeWriter().encode(line.content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
                val module = (w * 0.42f / m.width).toInt().coerceIn(2, 8)
                val left = (w - m.width * module) / 2f
                y += 6f
                if (c != null) {
                    val black = Paint().apply { color = Color.BLACK }
                    for (yy in 0 until m.height) for (xx in 0 until m.width) if (m[xx, yy]) {
                        val x0 = left + xx * module
                        val y0 = y + yy * module
                        c.drawRect(x0, y0, x0 + module, y0 + module, black)
                    }
                }
                y += m.height * module + 6f
            }
        }
        return (y + 8f).toInt()
    }

    fun escPos(context: Context, lines: List<RLine>, s: ReceiptStyle, copies: Int = 1): ByteArray {
        val bmp = render(context, lines, s)
        val one = EscPos.raster(LabelRenderer.toBlackMask(bmp), bmp.width, bmp.height)
        return ByteArrayOutputStream().apply { repeat(copies.coerceIn(1, 5)) { write(one) } }.toByteArray()
    }
}

/** ESC/POS chek printerlari (XP-58, MPT-II va h.k.): rasm `GS v 0` bilan bo'laklab yuboriladi; 1 bit = qora. */
object EscPos {
    fun raster(black: BooleanArray, width: Int, height: Int, feedLines: Int = 4, cut: Boolean = true): ByteArray {
        require(black.size == width * height) { "Rasm o'lchami mos emas" }
        val rowBytes = (width + 7) / 8
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @ — boshlash
        var y0 = 0
        while (y0 < height) {
            val rows = minOf(128, height - y0)
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00,
                (rowBytes and 0xFF).toByte(), (rowBytes shr 8).toByte(),
                (rows and 0xFF).toByte(), (rows shr 8).toByte()))
            val band = ByteArray(rowBytes * rows)
            for (y in 0 until rows) for (x in 0 until width) {
                if (black[(y0 + y) * width + x]) {
                    val i = y * rowBytes + x / 8
                    band[i] = (band[i].toInt() or (0x80 ushr (x % 8))).toByte()
                }
            }
            out.write(band)
            y0 += rows
        }
        out.write(byteArrayOf(0x1B, 0x64, feedLines.toByte())) // ESC d n — qog'ozni chiqarish
        if (cut) out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00)) // GS V B 0 — kesish (pichog'i bor printerlarda)
        return out.toByteArray()
    }
}
