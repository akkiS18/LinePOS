package uz.pos.electro.printing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import uz.pos.electro.util.formatSom
import kotlin.math.roundToInt

/** Stikerdagi ma'lumot va ko'rinish sozlamalari. */
data class LabelContent(
    val name: String,
    val barcode: String,
    val price: Double,
    val showName: Boolean = true,
    val showBarcode: Boolean = true,
    val showPrice: Boolean = true,
    val nameLines: Int = 1,
    val nameCenter: Boolean = false
)

/**
 * Stikerni printer nuqtalarida (203 dpi) chizadi — desktop `PrinterService.CreateLabelVisual` bilan bir xil joylashuv.
 * Jonli ko'rinish ham aynan shu rasm, shuning uchun ekranda nima bo'lsa, qog'ozda ham shu.
 */
object LabelRenderer {
    fun render(size: LabelSize, c: LabelContent, offsetMm: Double, nameOffsetMm: Double): Bitmap {
        val k = LabelSize.DOTS_PER_DIP
        val w = size.widthDots
        val h = size.heightDots
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.clipRect(0, 0, w, h)

        val offset = (offsetMm * LabelSize.DOTS_PER_MM).toFloat()
        val nameShift = (nameOffsetMm * LabelSize.DOTS_PER_MM).toFloat()
        val centerX = w / 2f + offset
        var curY = 4f * k

        if (c.showName && c.name.isNotBlank()) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.DEFAULT_BOLD
                textSize = (if (c.nameLines == 1) size.nameFont + 2f else size.nameFont + 0.5f) * k
            }
            val padX = 8f * k + offset
            val avail = maxOf(20f * k, w - 16f * k)
            if (c.nameLines > 1) {
                val layout = StaticLayout.Builder.obtain(c.name, 0, c.name.length, paint, avail.roundToInt())
                    .setAlignment(if (c.nameCenter) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
                    .setMaxLines(2)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build()
                val x = if (c.nameCenter) (w - avail) / 2f + offset + nameShift else padX + nameShift
                canvas.save()
                canvas.translate(x, curY)
                layout.draw(canvas)
                canvas.restore()
                curY += layout.height + 2f * k
            } else {
                val textW = paint.measureText(c.name)
                val x = if (c.nameCenter) centerX - textW / 2f + nameShift else padX + nameShift
                val fm = paint.fontMetrics
                canvas.drawText(c.name, x, curY - fm.ascent, paint)
                curY += (fm.descent - fm.ascent) + 2f * k
            }
        }

        if (c.showBarcode && c.barcode.isNotBlank()) {
            val pattern = BarcodePattern.of(c.barcode)
            val target = size.barcodeWidth * k
            // Butun nuqtali modul — chiziqlar bir xil qalinlikda, skaner oson o'qiydi.
            var module = maxOf(1, (target / pattern.length).roundToInt())
            while (module > 1 && module * pattern.length > w - 8) module--
            val barsW = module * pattern.length
            val left = (centerX - barsW / 2f).roundToInt()
            val barH = size.barcodeHeight * k
            val bar = Paint().apply { color = Color.BLACK; isAntiAlias = false }
            for (i in pattern.indices) if (pattern[i] == '1') {
                val x = left + i * module
                canvas.drawRect(x.toFloat(), curY, (x + module).toFloat(), curY + barH, bar)
            }
            curY += barH + 2f * k

            val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = size.barcodeFont * k
            }
            val fm = codePaint.fontMetrics
            canvas.drawText(c.barcode, centerX - codePaint.measureText(c.barcode) / 2f, curY - fm.ascent, codePaint)
            curY += (fm.descent - fm.ascent) + 2f * k
        }

        if (c.showPrice) {
            val pricePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.DEFAULT_BOLD
                textSize = size.priceFont * k
            }
            val text = formatSom(c.price) + " SO'M"
            val fm = pricePaint.fontMetrics
            canvas.drawText(text, centerX - pricePaint.measureText(text) / 2f, curY - fm.ascent, pricePaint)
        }
        return bmp
    }

    /** Qora/oq niqob (yorug'lik < 50% → qora) — TSPL BITMAP uchun. */
    fun toBlackMask(bmp: Bitmap): BooleanArray {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        return BooleanArray(px.size) { i ->
            val p = px[i]
            val lum = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
            lum < 128
        }
    }

    fun tspl(size: LabelSize, c: LabelContent, s: LabelPrinterSettings, copies: Int): ByteArray {
        val bmp = render(size, c, s.offset(size.id), s.nameOffset(size.id))
        return Tspl.label(size, toBlackMask(bmp), bmp.width, bmp.height, copies, s.rotate180)
    }
}
