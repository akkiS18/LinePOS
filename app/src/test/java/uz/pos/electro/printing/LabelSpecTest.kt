package uz.pos.electro.printing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelSpecTest {
    @Test fun ean13_has_95_modules_and_guards() {
        val p = BarcodePattern.of("4780012300091")
        assertEquals(95, p.length)
        assertTrue(p.startsWith("101"))
        assertTrue(p.endsWith("101"))
        assertEquals("01010", p.substring(45, 50))
    }

    @Test fun ean13_known_encoding() {
        // 4006381333931: birinchi raqam 4 → paritet LGLLGG; 0 (L) = 0001101
        val p = BarcodePattern.of("4006381333931")
        assertEquals("0001101", p.substring(3, 10))
    }

    @Test fun ean13_checksum() {
        assertEquals(1, BarcodePattern.ean13Checksum("400638133393"))
    }

    @Test fun non13_uses_code128_with_quiet_zones() {
        val p = BarcodePattern.of("ABC-12")
        assertTrue(p.startsWith("0".repeat(10)))
        assertTrue(p.endsWith("0".repeat(10)))
        // start B + 6 belgi + checksum = 8 × 11 modul, stop = 13, sokin zonalar = 20
        assertEquals(8 * 11 + 13 + 20, p.length)
    }

    @Test fun tspl_bitmap_black_is_zero_bit_msb_first() {
        val size = LabelSize.of("30x20")
        val w = 16; val h = 1
        val black = BooleanArray(w) { it == 0 || it == 9 }
        val bytes = Tspl.label(size, black, w, h, copies = 3, rotate180 = false)
        val text = String(bytes, Charsets.ISO_8859_1)
        val head = "BITMAP 0,0,2,1,0,"
        val i = text.indexOf(head) + head.length
        assertEquals(0x7F, bytes[i].toInt() and 0xFF)
        assertEquals(0xBF, bytes[i + 1].toInt() and 0xFF)
        assertTrue(text.contains("SIZE 30 mm,20 mm"))
        assertTrue(text.endsWith("PRINT 3,1\r\n"))
    }

    @Test fun sizes_match_desktop_presets() {
        assertEquals(listOf("40x30", "58x40", "43x25", "30x20"), LabelSize.ALL.map { it.id })
        assertEquals(320, LabelSize.of("40x30").widthDots)
        assertEquals("40x30", LabelSize.of("yoq").id)
    }
}
