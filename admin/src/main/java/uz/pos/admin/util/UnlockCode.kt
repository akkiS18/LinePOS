package uz.pos.admin.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Kassa (desktop) qulfini internetsiz ochadigan 8 xonali telefon kodi.
 * Desktop: desktop/PosElectro.Desktop/Services/LicenseRules.cs — kalit va algoritm bir xil bo'lishi SHART.
 * Kod faqat bitta kompyuter (ID) uchun, berilgan kuni va ertasi kiritilishi mumkin, bir marta ishlaydi.
 */
object UnlockCode {
    val DAY_OPTIONS = intArrayOf(3, 7, 15, 30)

    private val KEY = "LK-unlock-ef42bd5479a86a71940a2c7e4b8554b6a735fe54bfc6b33b".toByteArray(Charsets.UTF_8)
    private const val TASHKENT_OFFSET_MS = 5L * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun dayIndex(ms: Long): Long = Math.floorDiv(ms + TASHKENT_OFFSET_MS, DAY_MS)

    fun endOfTashkentDay(dayIndex: Long): Long = (dayIndex + 1) * DAY_MS - TASHKENT_OFFSET_MS - 1

    fun compute(deviceId: String, issueDay: Long, days: Int): String {
        val msg = "${deviceId.trim().lowercase()}|$issueDay|$days".toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(KEY, "HmacSHA256")) }.doFinal(msg)
        val n = ((mac[0].toLong() and 0x7F) shl 24) or ((mac[1].toLong() and 0xFF) shl 16) or
                ((mac[2].toLong() and 0xFF) shl 8) or (mac[3].toLong() and 0xFF)
        return String.format(Locale.US, "%08d", n % 100_000_000L)
    }

    /** Bugungi (Toshkent) kod. */
    fun forToday(deviceId: String, days: Int, nowMs: Long = System.currentTimeMillis()): String =
        compute(deviceId, dayIndex(nowMs), days)

    /** Kod qaysi sanagacha ochadi. */
    fun untilForToday(days: Int, nowMs: Long = System.currentTimeMillis()): Long =
        endOfTashkentDay(dayIndex(nowMs) + days)

    fun formatDate(ms: Long): String =
        SimpleDateFormat("dd.MM.yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT+05:00") }.format(Date(ms))
}
