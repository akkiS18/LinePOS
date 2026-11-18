package uz.pos.electro.printing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

/** Klassik Bluetooth (SPP) orqali chek va stiker printerlariga baytlarni yuborish. Har chop etishda ulanib, so'ng uziladi. */
object BluetoothPrinter {
    private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val lock = Mutex()

    data class Device(val name: String, val address: String)

    /** Android 12+ da "Yaqin qurilmalar" ruxsati kerak; eskilarida o'rnatishda beriladi. */
    val requiredPermission: String? = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null

    fun hasPermission(context: Context) = requiredPermission == null ||
        ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED

    private fun adapter(context: Context) = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isEnabled(context: Context) = adapter(context)?.isEnabled == true

    /** Telefon bilan juftlangan qurilmalar (printerni avval telefon Bluetooth sozlamalarida juftlash kerak). */
    @SuppressLint("MissingPermission")
    fun pairedDevices(context: Context): List<Device> {
        if (!hasPermission(context)) return emptyList()
        val a = adapter(context) ?: return emptyList()
        return try {
            a.bondedDevices.orEmpty().map { Device(it.name ?: it.address, it.address) }.sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) { emptyList() }
    }

    @SuppressLint("MissingPermission")
    suspend fun send(context: Context, address: String, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                if (!hasPermission(context)) throw IOException("Bluetooth ruxsati berilmagan")
                val a = adapter(context) ?: throw IOException("Telefonda Bluetooth yo'q")
                if (!a.isEnabled) throw IOException("Bluetooth o'chiq — yoqing")
                val device = a.getRemoteDevice(address)
                try { a.cancelDiscovery() } catch (_: SecurityException) { }
                var socket: BluetoothSocket? = null
                try {
                    val secure = device.createRfcommSocketToServiceRecord(SPP)
                    socket = secure
                    try {
                        secure.connect()
                    } catch (first: IOException) {
                        // Ba'zi arzon printerlar faqat "insecure" RFCOMM ni qabul qiladi.
                        try { secure.close() } catch (_: IOException) { }
                        val insecure = device.createInsecureRfcommSocketToServiceRecord(SPP)
                        socket = insecure
                        insecure.connect()
                    }
                    val out = socket!!.outputStream
                    var i = 0
                    while (i < bytes.size) {
                        val n = minOf(2048, bytes.size - i)
                        out.write(bytes, i, n)
                        out.flush()
                        i += n
                    }
                    // Printer buferni o'qib ulgurishi uchun — darhol uzilsa oxirgi bo'lak yo'qolishi mumkin.
                    Thread.sleep(400)
                } catch (e: IOException) {
                    throw IOException("Printerga ulanib bo'lmadi: printer yoqilganini va yaqinligini tekshiring", e)
                } finally {
                    try { socket?.close() } catch (_: IOException) { }
                }
            }
        }
    }
}
