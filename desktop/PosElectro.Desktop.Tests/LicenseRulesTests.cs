using System;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    public class LicenseRulesTests
    {
        private const long Day = 24L * 60 * 60 * 1000;
        // 2026-12-21 12:00 Toshkent
        private static readonly long Now = new DateTimeOffset(2026, 12, 21, 12, 0, 0, TimeSpan.FromHours(5)).ToUnixTimeMilliseconds();

        private static LicenseState Paid(long paidUntil) => new()
        {
            Activated = true,
            PaidUntilMs = paidUntil,
            LastOnlineOkMs = Now,
            MaxSeenMs = Now
        };

        [Fact]
        public void Unlimited_licence_never_locks_even_offline_or_wrong_clock()
        {
            var s = new LicenseState { Activated = true, PaidUntilMs = 0, LastOnlineOkMs = 0, MaxSeenMs = Now + 400 * Day };
            Assert.Equal(LockReason.None, LicenseRules.Evaluate(s, Now));
            Assert.Null(LicenseRules.Warning(s, Now));
        }

        [Fact]
        public void Not_activated_and_remote_blocked()
        {
            Assert.Equal(LockReason.NotActivated, LicenseRules.Evaluate(new LicenseState(), Now));
            Assert.Equal(LockReason.RemoteBlocked, LicenseRules.Evaluate(new LicenseState { Activated = true, RemoteBlocked = true }, Now));
        }

        [Fact]
        public void Expired_payment_locks_without_internet()
        {
            var s = Paid(Now + 2 * Day);
            Assert.Equal(LockReason.None, LicenseRules.Evaluate(s, Now));
            Assert.Equal(LockReason.PaymentExpired, LicenseRules.Evaluate(s, Now + 3 * Day));
        }

        [Fact]
        public void Offline_too_long_locks()
        {
            var s = Paid(Now + 60 * Day);
            Assert.Equal(LockReason.None, LicenseRules.Evaluate(s, Now + 6 * Day));
            Assert.Equal(LockReason.OfflineTooLong, LicenseRules.Evaluate(s, Now + 8 * Day));
            s.OfflineDays = 10;
            Assert.Equal(LockReason.None, LicenseRules.Evaluate(s, Now + 8 * Day));
        }

        [Fact]
        public void Clock_rolled_back_is_detected()
        {
            var s = Paid(Now + 60 * Day);
            s.MaxSeenMs = Now + 20 * Day; // dastur 20 kun keyingi sanani ko'rgan
            Assert.Equal(LockReason.ClockTampered, LicenseRules.Evaluate(s, Now));
            // Bir necha soatlik farq (vaqt mintaqasi va h.k.) — qulf emas
            Assert.NotEqual(LockReason.ClockTampered, LicenseRules.Evaluate(s, s.MaxSeenMs - 3 * 60 * 60 * 1000));
        }

        [Fact]
        public void Phone_code_overrides_expiry_and_offline_but_not_clock()
        {
            var s = Paid(Now - Day);
            s.LastOnlineOkMs = Now - 30 * Day;
            s.CodeUntilMs = Now + 5 * Day;
            Assert.Equal(LockReason.None, LicenseRules.Evaluate(s, Now));
            Assert.Equal(LockReason.PaymentExpired, LicenseRules.Evaluate(s, Now + 6 * Day));

            s.MaxSeenMs = Now + 3 * Day;
            Assert.Equal(LockReason.ClockTampered, LicenseRules.Evaluate(s, Now));
        }

        [Fact]
        public void Warning_shows_last_days()
        {
            Assert.Null(LicenseRules.Warning(Paid(Now + 10 * Day), Now));
            Assert.Equal("To'lov muddatiga 2 kun qoldi", LicenseRules.Warning(Paid(Now + 2 * Day + 1000), Now));
            var offline = Paid(Now + 60 * Day);
            offline.LastOnlineOkMs = Now - 6 * Day;
            Assert.Equal("Internetga ulaning: 1 kun qoldi", LicenseRules.Warning(offline, Now));
            offline.LastOnlineOkMs = Now - 7 * Day + 1000;
            Assert.Equal("Bugun internetga ulaning", LicenseRules.Warning(offline, Now));
        }

        [Fact]
        public void PaidUntil_parses_ms_and_dates()
        {
            Assert.Equal(0, LicenseRules.ParsePaidUntil(null));
            Assert.Equal(0, LicenseRules.ParsePaidUntil("null"));
            Assert.Equal(1798000000000, LicenseRules.ParsePaidUntil("1798000000000"));
            var end = LicenseRules.ParsePaidUntil("\"2027-01-20\"");
            Assert.Equal("20.01.2027", LicenseRules.FormatDate(end));
            Assert.Equal("21.01.2027", LicenseRules.FormatDate(end + 1));
            Assert.Equal(end, LicenseRules.ParsePaidUntil("20.01.2027"));
        }

        [Fact]
        public void Phone_code_roundtrip_and_device_binding()
        {
            const string dev = "a1b2c3d4e5f60718";
            long today = LicenseRules.DayIndex(Now);
            var code = LicenseRules.ComputeCode(dev, today, 7);
            Assert.Equal(8, code.Length);

            var until = LicenseRules.VerifyCode(dev, code, Now);
            Assert.NotNull(until);
            Assert.Equal("28.12.2026", LicenseRules.FormatDate(until!.Value));

            Assert.Null(LicenseRules.VerifyCode("ffffffffffffffff", code, Now)); // boshqa kompyuter
            Assert.Null(LicenseRules.VerifyCode(dev, code, Now + 3 * Day));      // eskirgan kod
            Assert.NotNull(LicenseRules.VerifyCode(dev, code, Now + Day));       // ertasi kuni ham ishlaydi
            Assert.Null(LicenseRules.VerifyCode(dev, "12345678", Now));
        }

        /// <summary>Admin ilova (Kotlin UnlockCode.kt) bilan bir xil natija — UnlockCodeTest.kt da ham shu qiymat.</summary>
        [Fact]
        public void Phone_code_matches_admin_app_vector()
        {
            Assert.Equal(KnownVector, LicenseRules.ComputeCode("a1b2c3d4e5f60718", 20808, 7));
        }

        private const string KnownVector = "77278095";
    }
}
