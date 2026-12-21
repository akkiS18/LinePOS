using System;
using System.Globalization;
using System.Security.Cryptography;
using System.Text;

namespace PosElectro.Desktop.Services
{
    /// <summary>Dastur nima uchun yopiq ekanligi (None = ishlayapti).</summary>
    public enum LockReason
    {
        None,
        NotActivated,
        RemoteBlocked,
        ClockTampered,
        PaymentExpired,
        OfflineTooLong
    }

    /// <summary>Litsenziyaning lokal saqlangan holati (hammasi Unix ms, 0 = yo'q).</summary>
    public sealed class LicenseState
    {
        public bool Activated { get; set; }
        public bool RemoteBlocked { get; set; }
        /// <summary>To'langan muddat oxiri. 0 = cheksiz (to'liq to'langan) — eski xatti-harakat.</summary>
        public long PaidUntilMs { get; set; }
        /// <summary>Oxirgi marta Firebase bilan muvaffaqiyatli tekshirilgan vaqt.</summary>
        public long LastOnlineOkMs { get; set; }
        /// <summary>Dastur ko'rgan eng katta vaqt (soatni orqaga surishga qarshi).</summary>
        public long MaxSeenMs { get; set; }
        /// <summary>Telefon kodi bilan berilgan ruxsat oxiri.</summary>
        public long CodeUntilMs { get; set; }
        public int OfflineDays { get; set; } = LicenseRules.DefaultOfflineDays;
    }

    /// <summary>
    /// Bo'lib to'lash litsenziyasi qoidalari. Toza funksiyalar — test qilish oson.
    /// Muddat (PaidUntil) qo'yilmagan qurilmalarda faqat eski qoida ishlaydi:
    /// aktivatsiya + masofaviy blok. Oflayn limit va soat tekshiruvi faqat muddatli mijozlarga.
    /// </summary>
    public static class LicenseRules
    {
        public const int DefaultOfflineDays = 7;
        /// <summary>Soat shuncha orqaga ketsa — sana noto'g'ri deb hisoblanadi.</summary>
        public static readonly TimeSpan ClockSlack = TimeSpan.FromHours(24);
        /// <summary>Telefon kodi necha kunga berilishi mumkin (admin ilovada ham shu ro'yxat).</summary>
        public static readonly int[] CodeDayOptions = { 3, 7, 15, 30 };
        public const int CodeLength = 8;

        // Toshkent vaqti (UTC+5, yozgi vaqt yo'q) — admin telefon bilan bir xil kun hisoblanishi uchun.
        private const long TashkentOffsetMs = 5L * 60 * 60 * 1000;
        private const long DayMs = 24L * 60 * 60 * 1000;

        // Admin ilova (admin/.../UnlockCode.kt) bilan bir xil bo'lishi SHART.
        private static readonly byte[] CodeKey = Encoding.UTF8.GetBytes("LK-unlock-ef42bd5479a86a71940a2c7e4b8554b6a735fe54bfc6b33b");

        /// <summary>Tizim soatini orqaga surib bo'lmaydigan "ishonchli hozir".</summary>
        public static long TrustedNow(long systemNowMs, long maxSeenMs) => Math.Max(systemNowMs, maxSeenMs);

        public static LockReason Evaluate(LicenseState s, long systemNowMs)
        {
            if (s.RemoteBlocked) return LockReason.RemoteBlocked;
            if (!s.Activated) return LockReason.NotActivated;
            if (s.PaidUntilMs <= 0) return LockReason.None; // cheksiz litsenziya

            if (systemNowMs < s.MaxSeenMs - (long)ClockSlack.TotalMilliseconds)
                return LockReason.ClockTampered;

            long now = TrustedNow(systemNowMs, s.MaxSeenMs);
            if (s.CodeUntilMs >= now) return LockReason.None;
            if (now > s.PaidUntilMs) return LockReason.PaymentExpired;

            int days = s.OfflineDays > 0 ? s.OfflineDays : DefaultOfflineDays;
            if (now - s.LastOnlineOkMs > days * DayMs) return LockReason.OfflineTooLong;

            return LockReason.None;
        }

        /// <summary>Ogohlantirish matni (muddat yoki oflayn limit yaqinlashganda), aks holda null.</summary>
        public static string? Warning(LicenseState s, long systemNowMs)
        {
            if (s.PaidUntilMs <= 0 || Evaluate(s, systemNowMs) != LockReason.None) return null;
            long now = TrustedNow(systemNowMs, s.MaxSeenMs);
            if (s.CodeUntilMs >= now)
            {
                return $"Vaqtinchalik ruxsat: {FormatDate(s.CodeUntilMs)} gacha";
            }

            int paidLeft = DaysLeft(now, s.PaidUntilMs);
            if (paidLeft <= 3)
                return paidLeft <= 0 ? "To'lov muddati bugun tugaydi" : $"To'lov muddatiga {paidLeft} kun qoldi";

            int days = s.OfflineDays > 0 ? s.OfflineDays : DefaultOfflineDays;
            int offlineLeft = DaysLeft(now, s.LastOnlineOkMs + days * DayMs);
            if (offlineLeft <= 2)
                return offlineLeft <= 0 ? "Bugun internetga ulaning" : $"Internetga ulaning: {offlineLeft} kun qoldi";

            return null;
        }

        private static int DaysLeft(long now, long until) => (int)Math.Floor((until - now) / (double)DayMs);

        public static string FormatDate(long ms) =>
            DateTimeOffset.FromUnixTimeMilliseconds(ms).ToOffset(TimeSpan.FromHours(5)).ToString("dd.MM.yyyy", CultureInfo.InvariantCulture);

        /// <summary>Firebase'dagi paidUntil: son (ms) yoki "yyyy-MM-dd" (shu kun oxirigacha). Bo'sh = cheksiz.</summary>
        public static long ParsePaidUntil(string? raw)
        {
            if (string.IsNullOrWhiteSpace(raw)) return 0;
            raw = raw.Trim().Trim('"');
            if (raw == "null" || raw == "0") return 0;
            if (long.TryParse(raw, NumberStyles.Integer, CultureInfo.InvariantCulture, out var ms)) return ms;
            if (double.TryParse(raw, NumberStyles.Float, CultureInfo.InvariantCulture, out var dms)) return (long)dms;
            if (DateTime.TryParseExact(raw, new[] { "yyyy-MM-dd", "dd.MM.yyyy" }, CultureInfo.InvariantCulture, DateTimeStyles.None, out var d))
                return EndOfTashkentDay(DayIndex(new DateTimeOffset(d, TimeSpan.FromHours(5)).ToUnixTimeMilliseconds()));
            return 0;
        }

        /// <summary>Toshkent bo'yicha kun raqami.</summary>
        public static long DayIndex(long ms) => (long)Math.Floor((ms + TashkentOffsetMs) / (double)DayMs);

        public static long EndOfTashkentDay(long dayIndex) => (dayIndex + 1) * DayMs - TashkentOffsetMs - 1;

        /// <summary>8 xonali telefon kodi: qurilma + berilgan kun + necha kunga.</summary>
        public static string ComputeCode(string deviceId, long issueDay, int days)
        {
            var msg = Encoding.UTF8.GetBytes($"{deviceId.Trim().ToLowerInvariant()}|{issueDay}|{days}");
            using var h = new HMACSHA256(CodeKey);
            var mac = h.ComputeHash(msg);
            uint n = ((uint)(mac[0] & 0x7F) << 24) | ((uint)mac[1] << 16) | ((uint)mac[2] << 8) | mac[3];
            return (n % 100_000_000u).ToString("D8", CultureInfo.InvariantCulture);
        }

        /// <summary>Kod to'g'ri bo'lsa ruxsat oxirini (ms) qaytaradi, aks holda null. Kod kecha/bugun/ertaga berilgan bo'lishi mumkin.</summary>
        public static long? VerifyCode(string deviceId, string code, long nowMs)
        {
            code = (code ?? "").Trim().Replace(" ", "").Replace("-", "");
            if (code.Length != CodeLength) return null;
            long today = DayIndex(nowMs);
            for (long day = today - 1; day <= today + 1; day++)
            {
                foreach (var d in CodeDayOptions)
                {
                    if (CryptographicOperations.FixedTimeEquals(
                            Encoding.ASCII.GetBytes(ComputeCode(deviceId, day, d)),
                            Encoding.ASCII.GetBytes(code)))
                    {
                        return EndOfTashkentDay(day + d);
                    }
                }
            }
            return null;
        }
    }
}
