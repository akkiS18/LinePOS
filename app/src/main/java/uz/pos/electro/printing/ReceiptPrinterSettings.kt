package uz.pos.electro.printing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Chek printeri sozlamalari (stiker printeridan alohida). */
class ReceiptPrinterSettings private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("receipt_printer", Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _changes.value = _changes.value + 1
    }

    val address: String? get() = prefs.getString("address", null)
    val deviceName: String? get() = prefs.getString("name", null)
    fun setDevice(address: String?, name: String?) = edit { putString("address", address); putString("name", name) }

    /** 58 yoki 80 (mm). */
    val paperMm: Int get() = prefs.getInt("paper", 58)
    fun setPaperMm(v: Int) = edit { putInt("paper", v) }

    /** Do'kon nomi, keyingi qatorlarda manzil/telefon. */
    val header: String get() = prefs.getString("header", "") ?: ""
    fun setHeader(v: String) = edit { putString("header", v) }
    val footer: String get() = prefs.getString("footer", DEFAULT_FOOTER) ?: DEFAULT_FOOTER
    fun setFooter(v: String) = edit { putString("footer", v) }

    val logo: Boolean get() = prefs.getBoolean("logo", true)
    fun setLogo(v: Boolean) = edit { putBoolean("logo", v) }
    val qr: Boolean get() = prefs.getBoolean("qr", false)
    fun setQr(v: Boolean) = edit { putBoolean("qr", v) }
    val qrLink: String get() = prefs.getString("qr_link", "") ?: ""
    fun setQrLink(v: String) = edit { putString("qr_link", v) }

    val autoPrint: Boolean get() = prefs.getBoolean("auto", true)
    fun setAutoPrint(v: Boolean) = edit { putBoolean("auto", v) }
    /** Qarz to'lovidan keyin chek ("To'lov chekini chop etish"). */
    val printDebtPayment: Boolean get() = prefs.getBoolean("debt_payment", true)
    fun setPrintDebtPayment(v: Boolean) = edit { putBoolean("debt_payment", v) }

    val twoCopiesDebt: Boolean get() = prefs.getBoolean("two_debt", false)
    fun setTwoCopiesDebt(v: Boolean) = edit { putBoolean("two_debt", v) }

    fun style() = ReceiptStyle(
        paperMm = paperMm, header = header, footer = footer,
        logo = logo, qrLink = if (qr) qrLink.trim() else ""
    )

    companion object {
        const val DEFAULT_FOOTER = "Xaridingiz uchun rahmat!"
        @Volatile private var instance: ReceiptPrinterSettings? = null
        fun get(context: Context): ReceiptPrinterSettings =
            instance ?: synchronized(this) { instance ?: ReceiptPrinterSettings(context).also { instance = it } }
    }
}
