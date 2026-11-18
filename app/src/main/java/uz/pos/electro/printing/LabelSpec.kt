package uz.pos.electro.printing

import java.util.Locale

/**
 * Stiker o'lchamlari — desktopdagi `LabelSizeConfig` bilan bir xil (DIP = 1/96 dyuym).
 * Telefon printerga 203 dpi (8 nuqta/mm) rasm yuboradi; DIP → nuqta: × 203/96.
 */
data class LabelSize(
    val id: String,
    val title: String,
    val widthMm: Int,
    val heightMm: Int,
    val nameFont: Float,
    val barcodeWidth: Float,
    val barcodeHeight: Float,
    val barcodeFont: Float,
    val priceFont: Float
) {
    val widthDots get() = widthMm * DOTS_PER_MM
    val heightDots get() = heightMm * DOTS_PER_MM

    companion object {
        const val DOTS_PER_MM = 8
        const val DOTS_PER_DIP = 203f / 96f

        val ALL = listOf(
            LabelSize("40x30", "40×30", 40, 30, 9.5f, 126f, 34f, 12f, 11.5f),
            LabelSize("58x40", "58×40", 58, 40, 12f, 175f, 44f, 14f, 14f),
            LabelSize("43x25", "43×25", 43, 25, 8.5f, 126f, 24f, 11f, 9.5f),
            LabelSize("30x20", "30×20", 30, 20, 7.5f, 92f, 18f, 9f, 8.5f)
        )

        fun of(id: String?) = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}

/** Desktop `BarcodeGeneratorHelper.GetBarcodePattern` ning aynan nusxasi: 13 raqam → EAN‑13, boshqasi → Code‑128B. */
object BarcodePattern {
    fun of(text: String): String {
        val t = text.ifBlank { "2000000000000" }
        return if (t.length == 13 && t.all { it.isDigit() }) ean13(t) else code128B(t)
    }

    fun ean13Checksum(first12: String): Int {
        val s = first12.padEnd(12, '0')
        var sum = 0
        for (i in 0 until 12) { val v = s[i] - '0'; sum += if (i % 2 == 0) v else v * 3 }
        return (10 - sum % 10) % 10
    }

    private val PARITY = arrayOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")
    private val L = arrayOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
    private val G = arrayOf("0100111", "0110011", "0011011", "0100001", "0011101", "0111001", "0000101", "0010001", "0001001", "0010111")
    private val R = arrayOf("1110010", "1100110", "1101100", "1000010", "1011100", "1001110", "1010000", "1000100", "1001000", "1110100")

    private fun ean13(t: String): String = buildString {
        val parity = PARITY[t[0] - '0']
        append("101")
        for (i in 1..6) { val d = t[i] - '0'; append(if (parity[i - 1] == 'L') L[d] else G[d]) }
        append("01010")
        for (i in 7..12) append(R[t[i] - '0'])
        append("101")
    }

    private val C128 = arrayOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
    )

    private fun code128B(t: String): String {
        val codes = ArrayList<Int>()
        codes += 104
        var checksum = 104
        t.forEachIndexed { i, ch ->
            var code = ch.code - 32
            if (code < 0 || code > 95) code = 0
            codes += code
            checksum += code * (i + 1)
        }
        codes += checksum % 103
        codes += 106
        return buildString {
            append("0".repeat(10))
            for (c in codes) {
                val p = C128[c]
                for (i in p.indices) append((if (i % 2 == 0) '1' else '0').toString().repeat(p[i] - '0'))
            }
            append("0".repeat(10))
        }
    }
}

/**
 * TSPL (Xprinter / TSC stiker printerlari) buyruqlari.
 * Rasm `BITMAP` bilan yuboriladi: har qatorda (kenglik+7)/8 bayt, chapdagi nuqta — eng katta bit,
 * TSPL qoidasiga ko'ra 0 bit = qora (bosiladi), 1 bit = oq.
 */
object Tspl {
    fun label(
        size: LabelSize,
        black: BooleanArray,
        widthDots: Int,
        heightDots: Int,
        copies: Int,
        rotate180: Boolean,
        gapMm: Int = 2
    ): ByteArray {
        require(black.size == widthDots * heightDots) { "Rasm o'lchami mos emas" }
        require(copies in 1..9999) { "Nusxa soni 1–9999" }
        val rowBytes = (widthDots + 7) / 8
        val data = ByteArray(rowBytes * heightDots) { 0xFF.toByte() }
        for (y in 0 until heightDots) for (x in 0 until widthDots) {
            if (black[y * widthDots + x]) {
                val i = y * rowBytes + x / 8
                data[i] = (data[i].toInt() and (0x80 ushr (x % 8)).inv()).toByte()
            }
        }
        val head = String.format(
            Locale.US,
            "SIZE %d mm,%d mm\r\nGAP %d mm,0 mm\r\nDIRECTION %d,0\r\nREFERENCE 0,0\r\nCLS\r\nBITMAP 0,0,%d,%d,0,",
            size.widthMm, size.heightMm, gapMm, if (rotate180) 0 else 1, rowBytes, heightDots
        ).toByteArray(Charsets.US_ASCII)
        val tail = String.format(Locale.US, "\r\nPRINT %d,1\r\n", copies).toByteArray(Charsets.US_ASCII)
        return head + data + tail
    }

    /** Printer stiker uzunligi va oralig'ini o'zi o'lchaydi. */
    val GAP_DETECT: ByteArray = "GAPDETECT\r\n".toByteArray(Charsets.US_ASCII)
}
