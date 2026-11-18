package uz.pos.electro.data.sync

import android.content.Context
import android.util.Log
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import uz.pos.electro.data.image.ProductImages
import java.security.MessageDigest

/**
 * Tovar rasmlari Wi‑Fi sinxroni (ikki tomonlama), tovar/savdo sinxronidan alohida.
 *
 * Har bir tovar uchun "oxirgi kelishilgan" juftlik saqlanadi: (telefondagi xesh, kompyuterdagi xesh).
 * Kim o'zgargani shu juftlik bilan solishtirib topiladi ([decide]); ikkalasi ham o'zgargan bo'lsa —
 * keyinroq o'zgargani yutadi, rasm bor tomon o'chirilgan tomondan ustun.
 * Kompyuterda fayli topilmagan rasmlar ("missing") ga tegilmaydi — telefondagi nusxa o'chmaydi.
 */
class ProductImageSync(context: Context) {
    data class Base(val local: String?, val remote: String?)
    enum class Action { NONE, DOWNLOAD, UPLOAD, DELETE_LOCAL, DELETE_REMOTE }

    private val prefs = context.applicationContext.getSharedPreferences("product_image_sync", Context.MODE_PRIVATE)
    private var nextRunAt = 0L
    private var lastLocalVersion = -1L
    private var moreWork = false

    private val _summary = MutableStateFlow(prefs.getString("summary", null))
    /** Masalan: "3 ta yuborildi, 2 ta olindi · 14:32" (Sinxron sahifasi uchun). */
    val summary: StateFlow<String?> = _summary.asStateFlow()

    /**
     * @param request kompyuterga autentifikatsiyalangan so'rov (GET agar body=null).
     * @param activeGuids telefonda mavjud, o'chirilmagan tovarlar.
     */
    suspend fun run(serverId: String, activeGuids: Set<String>, request: (String, JSONObject?) -> JSONObject) {
        val now = System.currentTimeMillis()
        val version = ProductImages.version.value
        if (!moreWork && version == lastLocalVersion && now < nextRunAt) return
        nextRunAt = now + INTERVAL_MS

        if (prefs.getString("server_id", null) != serverId) {
            prefs.edit().clear().putString("server_id", serverId).apply()
        }

        val manifest = request("/api/v2/images/manifest", null)
        val remote = HashMap<String, Pair<String, Long>>()
        manifest.optJSONArray("images")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                remote[o.getString("guid")] = o.getString("hash") to o.optLong("modifiedAt")
            }
        }
        val missing = HashSet<String>()
        manifest.optJSONArray("missing")?.let { arr -> for (i in 0 until arr.length()) missing += arr.getString(i) }

        val bases = prefs.all.keys.filter { it.startsWith(KEY) }.map { it.removePrefix(KEY) }
        val guids = (remote.keys + ProductImages.guids() + bases).filter { it in activeGuids && it !in missing }.toSortedSet()

        var transfers = 0
        var sent = 0
        var received = 0
        moreWork = false
        for (guid in guids) {
            currentCoroutineContext().ensureActive()
            if (transfers >= MAX_TRANSFERS_PER_RUN) { moreWork = true; break }
            val local = ProductImages.sha256(guid)
            val (remoteHash, remoteTime) = remote[guid] ?: (null to 0L)
            val base = readBase(guid)
            val action = decide(local, remoteHash, base, ProductImages.modifiedAt(guid), remoteTime)
            try {
                when (action) {
                    Action.NONE -> if (local == null && remoteHash == null) removeBase(guid)
                        else if (base == null) writeBase(guid, Base(local, remoteHash))
                    Action.DOWNLOAD -> {
                        val r = request("/api/v2/images/get?guid=$guid", null)
                        val bytes = java.util.Base64.getDecoder().decode(r.getString("data"))
                        if (ProductImages.saveBytes(guid, bytes, r.optLong("modifiedAt"))) {
                            writeBase(guid, Base(sha256(bytes), r.getString("hash")))
                            received++
                        }
                        transfers++
                    }
                    Action.UPLOAD -> {
                        val bytes = ProductImages.file(guid).readBytes()
                        val r = request("/api/v2/images/put", JSONObject()
                            .put("guid", guid)
                            .put("data", java.util.Base64.getEncoder().encodeToString(bytes)))
                        writeBase(guid, Base(sha256(bytes), r.getString("hash")))
                        sent++
                        transfers++
                    }
                    Action.DELETE_LOCAL -> { ProductImages.delete(guid); removeBase(guid) }
                    Action.DELETE_REMOTE -> {
                        request("/api/v2/images/delete", JSONObject().put("guid", guid))
                        removeBase(guid)
                        sent++
                    }
                }
            } catch (e: IllegalArgumentException) {
                // Bitta rasm rad etildi (masalan tovar hali kompyuterda yo'q) — keyingi aylanishda qayta urinadi.
                Log.w("ImageSync", "$guid: ${e.message}")
            }
        }
        lastLocalVersion = ProductImages.version.value
        if (sent + received > 0) {
            val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            val text = listOfNotNull(
                if (sent > 0) "$sent ta yuborildi" else null,
                if (received > 0) "$received ta olindi" else null
            ).joinToString(", ") + " · $time"
            _summary.value = text
            prefs.edit().putString("summary", text).apply()
        }
    }

    private fun readBase(guid: String): Base? {
        val raw = prefs.getString(KEY + guid, null) ?: return null
        val parts = raw.split('|', limit = 2)
        return Base(parts[0].ifEmpty { null }, parts.getOrNull(1)?.ifEmpty { null })
    }
    private fun writeBase(guid: String, b: Base) { prefs.edit().putString(KEY + guid, (b.local ?: "") + "|" + (b.remote ?: "")).apply() }
    private fun removeBase(guid: String) { prefs.edit().remove(KEY + guid).apply() }

    companion object {
        private const val KEY = "b:"
        private const val INTERVAL_MS = 30_000L
        const val MAX_TRANSFERS_PER_RUN = 20
        const val CAPABILITY = "productImagesV1"

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        /** Uch tomonlama qaror: telefon xeshi, kompyuter xeshi, oxirgi kelishilgan juftlik. */
        fun decide(local: String?, remote: String?, base: Base?, localTime: Long, remoteTime: Long): Action {
            if (local == null && remote == null) return Action.NONE
            if (base == null) return when {
                local == null -> Action.DOWNLOAD
                remote == null -> Action.UPLOAD
                remoteTime >= localTime -> Action.DOWNLOAD
                else -> Action.UPLOAD
            }
            val localChanged = local != base.local
            val remoteChanged = remote != base.remote
            return when {
                !localChanged && !remoteChanged -> Action.NONE
                remoteChanged && !localChanged -> if (remote == null) Action.DELETE_LOCAL else Action.DOWNLOAD
                localChanged && !remoteChanged -> if (local == null) Action.DELETE_REMOTE else Action.UPLOAD
                // Ikkala tomonda ham o'zgargan: rasm bor tomon yutadi, ikkalasida bo'lsa — keyingisi.
                local == null -> Action.DOWNLOAD
                remote == null -> Action.UPLOAD
                remoteTime >= localTime -> Action.DOWNLOAD
                else -> Action.UPLOAD
            }
        }
    }
}
