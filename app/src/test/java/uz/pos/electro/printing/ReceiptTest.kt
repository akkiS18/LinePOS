package uz.pos.electro.printing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptTest {
    @Test fun wrap_by_words_and_breaks_long_words() {
        assertEquals(listOf("Kabel VVG", "3x2.5 mis"), ReceiptLayout.wrap("Kabel VVG 3x2.5 mis", 10))
        assertEquals(listOf("ABCDE", "FGH"), ReceiptLayout.wrap("ABCDEFGH", 5))
        assertEquals(listOf(""), ReceiptLayout.wrap("", 5))
    }

    @Test fun layout_has_header_items_discount_total_footer() {
        val s = ReceiptStyle(header = "ELEKTROMARKET\nChilonzor", logo = false)
        val l = ReceiptLayout.lines(ReceiptLayout.sample(), s)
        assertEquals(RLine.Txt("ELEKTROMARKET", RLine.Align.CENTER, bold = true, big = true), l[0])
        assertTrue(l.contains(RLine.Pair2("Chegirma", "-16 000")))
        assertTrue(l.contains(RLine.Pair2("JAMI", "370 000 so'm", bold = true, big = true)))
        assertTrue(l.contains(RLine.Txt("15 m x 14 000 = 210 000", RLine.Align.RIGHT)))
        assertEquals(RLine.Txt(ReceiptPrinterSettings.DEFAULT_FOOTER, RLine.Align.CENTER), l.last())
        assertFalse(l.any { it is RLine.Logo || it is RLine.Qr })
    }

    @Test fun payment_receipt_without_items_has_single_divider_block() {
        val d = ReceiptData(null, 0L, emptyList(), 0.0, 50000.0, listOf("Naqd" to 50000.0), "QARZ TO'LOVI", totalLabel = "TO'LANDI")
        val l = ReceiptLayout.lines(d, ReceiptStyle(logo = false, footer = ""))
        assertFalse(l.any { it is RLine.Pair2 && it.left == "Chek" })
        assertEquals(1, l.count { it == RLine.Divider })
        assertTrue(l.contains(RLine.Pair2("TO'LANDI", "50 000 so'm", bold = true, big = true)))
    }

    @Test fun paper_widths() {
        assertEquals(384, ReceiptStyle(paperMm = 58).widthDots)
        assertEquals(576, ReceiptStyle(paperMm = 80).widthDots)
        assertEquals(48, ReceiptStyle(paperMm = 80).columns)
    }

    @Test fun escpos_raster_black_is_one_bit_and_bands() {
        val w = 16; val h = 130
        val black = BooleanArray(w * h) { i -> i % w == 0 }
        val b = EscPos.raster(black, w, h, feedLines = 3, cut = false)
        assertEquals(0x1B, b[0].toInt()); assertEquals(0x40, b[1].toInt())
        // 1-bo'lak: GS v 0 0, xL=2, xH=0, yL=128, yH=0
        assertEquals(listOf(0x1D, 0x76, 0x30, 0, 2, 0, 128, 0), (2 until 10).map { b[it].toInt() and 0xFF })
        assertEquals(0x80, b[10].toInt() and 0xFF)
        assertEquals(0x00, b[11].toInt() and 0xFF)
        val second = 10 + 2 * 128
        assertEquals(listOf(0x1D, 0x76, 0x30, 0, 2, 0, 2, 0), (second until second + 8).map { b[it].toInt() and 0xFF })
        assertEquals(listOf(0x1B, 0x64, 3), b.takeLast(3).map { it.toInt() })
    }
}
