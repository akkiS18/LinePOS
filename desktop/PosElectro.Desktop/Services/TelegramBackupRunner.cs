using System;
using System.Globalization;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Data.Sqlite;
using PosElectro.Desktop.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Kompyuterdan Telegramga kunlik zaxira: baza + tovar rasmlari (<see cref="BackupPackage"/>).
    /// Sozlamalar bazaning app_settings jadvalida (tg_*). Belgilangan soatda kompyuter o'chiq bo'lsa,
    /// keyingi ishga tushganda o'tkazib yuborilgan zaxira yuboriladi.
    /// </summary>
    public sealed class TelegramBackupRunner
    {
        private const string KChatId = "tg_chat_id", KChatName = "tg_chat_name", KAuto = "tg_auto_enabled",
            KHour = "tg_hour", KMinute = "tg_minute", KLastSuccess = "tg_last_success", KLastAttempt = "tg_last_attempt",
            KStatus = "tg_last_status", KLinkCode = "tg_link_code";
        public const int DefaultHour = 23, DefaultMinute = 0;
        /// <summary>Xato bo'lsa avtomatik qayta urinish oralig'i.</summary>
        public static readonly TimeSpan RetryAfter = TimeSpan.FromMinutes(30);

        private readonly DatabaseContext _db;
        private readonly TelegramBackupService _tg;

        private readonly SemaphoreSlim _gate = new(1, 1);

        public TelegramBackupRunner(DatabaseContext db, TelegramBackupService? tg = null)
        {
            _db = db;
            _tg = tg ?? new TelegramBackupService();
        }

        /// <summary>Holat o'zgardi (yuborish boshlandi/tugadi) — oyna yangilanishi uchun.</summary>
        public event Action? StatusChanged;
        public bool IsBusy { get; private set; }

        // ---- Sozlamalar ----
        public string ChatId => _db.GetSetting(KChatId);
        public string ChatName => _db.GetSetting(KChatName);
        public bool IsConnected => !string.IsNullOrWhiteSpace(ChatId);
        public bool AutoEnabled
        {
            get => _db.GetSetting(KAuto) == "1";
            set => _db.SetSetting(KAuto, value ? "1" : "0");
        }
        public int Hour => int.TryParse(_db.GetSetting(KHour), out var h) && h is >= 0 and <= 23 ? h : DefaultHour;
        public int Minute => int.TryParse(_db.GetSetting(KMinute), out var m) && m is >= 0 and <= 59 ? m : DefaultMinute;
        public void SetTime(int hour, int minute)
        {
            _db.SetSetting(KHour, Math.Clamp(hour, 0, 23).ToString(CultureInfo.InvariantCulture));
            _db.SetSetting(KMinute, Math.Clamp(minute, 0, 59).ToString(CultureInfo.InvariantCulture));
        }
        public DateTime? LastSuccess => ReadTime(KLastSuccess);
        public string LastStatus => _db.GetSetting(KStatus, "Hali yuborilmagan");

        /// <summary>Bog'lash kodi: bir marta yaratiladi va saqlanadi (havola qayta ochilsa ham o'sha kod).</summary>
        public string LinkCode
        {
            get
            {
                var c = _db.GetSetting(KLinkCode);
                if (c.Length >= 8) return c;
                c = "pc" + Guid.NewGuid().ToString("N")[..16];
                _db.SetSetting(KLinkCode, c);
                return c;
            }
        }

        public string StartLink => TelegramBackupService.StartLink(LinkCode);

        /// <summary>Foydalanuvchi botda START bosganini tekshiradi; topilsa chatni saqlaydi va salom xabarini yuboradi.</summary>
        public async Task<TelegramChat?> TryConnectAsync(CancellationToken ct = default)
        {
            var chat = await _tg.FindChatByStartCodeAsync(LinkCode, ct).ConfigureAwait(false);
            if (chat == null) return null;
            _db.SetSetting(KChatId, chat.ChatId);
            _db.SetSetting(KChatName, chat.Name);
            if (string.IsNullOrEmpty(_db.GetSetting(KAuto))) AutoEnabled = true; // birinchi ulanishda avtomatik yoqiladi
            try
            {
                await _tg.SendTextAsync(chat.ChatId,
                    "✅ <b>Line kassa (kompyuter) ulandi</b>\n\n" +
                    $"🖥 <b>Kompyuter:</b> {Html(Environment.MachineName)}\n" +
                    $"⏰ Har kuni <b>{Hour:00}:{Minute:00}</b> da baza va tovar rasmlari shu chatga yuboriladi.", ct).ConfigureAwait(false);
            }
            catch { /* ulanish saqlandi; salom xabari muhim emas */ }
            StatusChanged?.Invoke();
            return chat;
        }

        public void Disconnect()
        {
            _db.SetSetting(KChatId, "");
            _db.SetSetting(KChatName, "");
            _db.SetSetting(KLinkCode, ""); // eski havola boshqa birovga tushib qolsa ham endi ishlamaydi
            StatusChanged?.Invoke();
        }

        /// <summary>
        /// Avtomatik yuborish vaqti keldimi: oxirgi rejalashtirilgan vaqt (bugungi yoki, hali kelmagan bo'lsa, kechagi)
        /// dan keyin muvaffaqiyatli zaxira bo'lmagan bo'lsa — ha. Xatodan keyin <see cref="RetryAfter"/> kutiladi.
        /// </summary>
        public static bool IsDue(DateTime now, int hour, int minute, DateTime? lastSuccess, DateTime? lastAttempt)
        {
            var slot = now.Date.AddHours(hour).AddMinutes(minute);
            if (now < slot) slot = slot.AddDays(-1);
            if (lastSuccess.HasValue && lastSuccess.Value >= slot) return false;
            if (lastAttempt.HasValue && now - lastAttempt.Value < RetryAfter) return false;
            return true;
        }

        /// <summary>Taymerdan chaqiriladi: yoqilgan, ulangan va vaqti kelgan bo'lsa yuboradi.</summary>
        public async Task RunIfDueAsync()
        {
            if (!AutoEnabled || !IsConnected) return;
            if (!IsDue(DateTime.Now, Hour, Minute, LastSuccess, ReadTime(KLastAttempt))) return;
            await SendNowAsync(automatic: true).ConfigureAwait(false);
        }

        public sealed record SendResult(bool Ok, string Message);

        /// <summary>Zaxirani hozir yuboradi. Bir vaqtda faqat bittasi ishlaydi.</summary>
        public async Task<SendResult> SendNowAsync(bool automatic = false, CancellationToken ct = default)
        {
            if (!IsConnected) return new SendResult(false, "Avval Telegram botga ulaning.");
            if (!await _gate.WaitAsync(0, ct).ConfigureAwait(false)) return new SendResult(false, "Zaxira allaqachon yuborilmoqda…");
            IsBusy = true; StatusChanged?.Invoke();
            var workDir = Path.Combine(_db.BackupsDirectory, "telegram_tmp");
            BackupPackage.Result? pkg = null;
            try
            {
                WriteTime(KLastAttempt, DateTime.Now);
                var chatId = ChatId;
                var stamp = DateTime.Now;
                pkg = await Task.Run(() => BackupPackage.Build(_db, workDir, $"LineKassa_{stamp:yyyy-MM-dd_HHmm}"), ct).ConfigureAwait(false);
                var (sales, products) = Counts();
                int total = pkg.Parts.Count;
                for (int i = 0; i < total; i++)
                {
                    var size = new FileInfo(pkg.Parts[i]).Length / (1024.0 * 1024.0);
                    string caption = i == 0
                        ? "📦 <b>Line kassa — baza zaxirasi</b>" + (automatic ? "" : " (qo'lda)") + "\n\n" +
                          $"🖥 <b>Kompyuter:</b> {Html(Environment.MachineName)}\n" +
                          $"📅 <b>Vaqt:</b> {stamp:dd.MM.yyyy HH:mm}\n" +
                          $"🧾 Savdolar: {sales} ta · Tovarlar: {products} ta\n" +
                          $"🖼 Rasmlar: {pkg.ImageCount} ta" + (pkg.MissingImages > 0 ? $" ({pkg.MissingImages} tasining fayli topilmadi)" : "") + "\n" +
                          $"📁 Hajmi: {size:0.00} MB" + (total > 1 ? $" · {i + 1}/{total}-qism" : "") + "\n\n" +
                          "♻️ Tiklash: ⚙ → Bazani zaxiradan tiklash → shu .zip faylni tanlang." +
                          (total > 1 ? " Keyin qolgan qismlarni ham xuddi shunday tiklang (ularda faqat rasmlar)." : "")
                        : $"🖼 <b>Line kassa — tovar rasmlari</b> · {i + 1}/{total}-qism\n📅 {stamp:dd.MM.yyyy HH:mm} · {size:0.00} MB";
                    await _tg.SendDocumentAsync(chatId, pkg.Parts[i], caption, ct).ConfigureAwait(false);
                }
                WriteTime(KLastSuccess, DateTime.Now);
                var msg = $"Yuborildi ✅ {DateTime.Now:dd.MM.yyyy HH:mm} · {pkg.ImageCount} ta rasm" + (total > 1 ? $", {total} qism" : "");
                _db.SetSetting(KStatus, msg);
                return new SendResult(true, msg);
            }
            catch (Exception ex)
            {
                var msg = "Xatolik ⚠️ " + ex.Message;
                try { _db.SetSetting(KStatus, msg); } catch { }
                return new SendResult(false, ex.Message);
            }
            finally
            {
                if (pkg != null) foreach (var p in pkg.Parts) try { File.Delete(p); } catch { }
                try { if (Directory.Exists(workDir)) foreach (var f in Directory.GetFiles(workDir)) File.Delete(f); } catch { }
                IsBusy = false;
                _gate.Release();
                StatusChanged?.Invoke();
            }
        }

        private (long sales, long products) Counts()
        {
            try
            {
                using var c = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = _db.DatabaseFilePath, Mode = SqliteOpenMode.ReadOnly }.ToString());
                c.Open();
                using var cmd = c.CreateCommand();
                cmd.CommandText = "SELECT (SELECT COUNT(*) FROM sales), (SELECT COUNT(*) FROM products WHERE is_deleted=0)";
                using var r = cmd.ExecuteReader();
                r.Read();
                return (r.GetInt64(0), r.GetInt64(1));
            }
            catch { return (0, 0); }
        }

        private DateTime? ReadTime(string key) =>
            long.TryParse(_db.GetSetting(key), out var ms) && ms > 0 ? DateTimeOffset.FromUnixTimeMilliseconds(ms).LocalDateTime : null;

        private void WriteTime(string key, DateTime t) =>
            _db.SetSetting(key, new DateTimeOffset(t).ToUnixTimeMilliseconds().ToString(CultureInfo.InvariantCulture));

        private static string Html(string s) => s.Replace("&", "&amp;").Replace("<", "&lt;").Replace(">", "&gt;");
    }
}
