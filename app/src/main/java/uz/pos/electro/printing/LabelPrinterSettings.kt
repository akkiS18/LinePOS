package uz.pos.electro.printing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stiker printeri sozlamalari (telefon ichida). Desktopdagi kabi surish, joylashuv va qatorlar
 * har bir stiker o'lchami uchun alohida saqlanadi. Chek printeri sozlamalaridan butunlay alohida.
 */
class LabelPrinterSettings private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("label_printer", Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0L)
    /** Har o'zgarishda oshadi — ekranlar qayta chiziladi. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _changes.value = _changes.value + 1
    }

    val address: String? get() = prefs.getString("address", null)
    val deviceName: String? get() = prefs.getString("name", null)
    fun setDevice(address: String?, name: String?) = edit { putString("address", address); putString("name", name) }

    val sizeId: String get() = prefs.getString("size", "40x30") ?: "40x30"
    fun setSize(id: String) = edit { putString("size", id) }

    fun offset(size: String) = prefs.getFloat("offset_$size", 0f).toDouble()
    fun setOffset(size: String, mm: Double) = edit { putFloat("offset_$size", mm.toFloat()) }
    fun nameOffset(size: String) = prefs.getFloat("name_offset_$size", 0f).toDouble()
    fun setNameOffset(size: String, mm: Double) = edit { putFloat("name_offset_$size", mm.toFloat()) }
    fun nameCenter(size: String) = prefs.getBoolean("name_center_$size", false)
    fun setNameCenter(size: String, center: Boolean) = edit { putBoolean("name_center_$size", center) }
    fun nameLines(size: String) = prefs.getInt("name_lines_$size", 1)
    fun setNameLines(size: String, lines: Int) = edit { putInt("name_lines_$size", lines) }

    val rotate180: Boolean get() = prefs.getBoolean("rotate180", false)
    fun setRotate180(v: Boolean) = edit { putBoolean("rotate180", v) }

    /** Tovar formasidagi "Saqlagach stiker chop etish" belgisi. */
    val printAfterSave: Boolean get() = prefs.getBoolean("after_save", false)
    fun setPrintAfterSave(v: Boolean) = edit { putBoolean("after_save", v) }

    companion object {
        @Volatile private var instance: LabelPrinterSettings? = null
        fun get(context: Context): LabelPrinterSettings =
            instance ?: synchronized(this) { instance ?: LabelPrinterSettings(context).also { instance = it } }
    }
}
