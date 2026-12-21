using System;
using System.Linq;
using System.Net.Http;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Win32;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;
using PosElectro.Desktop.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>Aktivatsiya natijasi — qulf ekrani shu bo'yicha xabar ko'rsatadi.</summary>
    public enum ActivationResult
    {
        Ok,
        WrongCode,
        NoInternet,
        Blocked,
        CodeAlreadyUsed
    }

    public class DeviceLicensingService : IDisposable
    {
        public const string ADMIN_MASTER_PIN = "2846";
        private const string FIREBASE_BASE_URL = "https://line-pos-56296-default-rtdb.firebaseio.com";
        private const string KEY_IS_ACTIVATED = "is_device_activated";
        private const string KEY_ACTIVATION_DATE = "activation_date";
        private const string KEY_DEVICE_ID = "device_id";
        private const string KEY_CUSTOM_DEVICE_NAME = "custom_device_name";

        // Bo'lib to'lash litsenziyasi (LicenseRules)
        private const string KEY_REMOTE_BLOCKED = "lic_remote_blocked";
        private const string KEY_PAID_UNTIL = "lic_paid_until";
        private const string KEY_LAST_ONLINE_OK = "lic_last_online_ok";
        private const string KEY_MAX_SEEN = "lic_max_seen";
        private const string KEY_CODE_UNTIL = "lic_code_until";
        private const string KEY_OFFLINE_DAYS = "lic_offline_days";
        private const string KEY_USED_CODES = "lic_used_codes";
        private const string KEY_PUSH_ACTIVE_PENDING = "lic_push_active_pending";

        /// <summary>Vaqt belgilari bazaga shundan katta o'zgarganda yoziladi (har 5 soniyada disk yozmaslik uchun).</summary>
        private const long PersistStepMs = 10 * 60 * 1000;

        private readonly DatabaseContext _database;
        private readonly HttpClient _httpClient;
        private readonly CancellationTokenSource _cts = new();
        private readonly object _gate = new();
        private readonly LicenseState _state = new();
        private long _persistedMaxSeen;
        private long _persistedLastOnline;
        private bool _pushActivePending;
        private LockReason _reason;
        private string? _warning;

        public string DeviceId { get; }
        public string DeviceModel { get; }

        /// <summary>Dastur ishlatsa bo'ladimi (qulf yo'q).</summary>
        public bool IsActivated => _reason == LockReason.None;
        public LockReason LockReason => _reason;
        public long PaidUntilMs { get { lock (_gate) return _state.PaidUntilMs; } }
        public long LastOnlineOkMs { get { lock (_gate) return _state.LastOnlineOkMs; } }
        public int OfflineDays { get { lock (_gate) return _state.OfflineDays; } }
        /// <summary>Muddat yoki oflayn limit yaqinlashganda ogohlantirish (yo'q bo'lsa null).</summary>
        public string? Warning => _warning;

        /// <summary>Qulf holati yoki sababi o'zgarganda (true = ochiq).</summary>
        public event Action<bool>? ActivationStateChanged;
        public event Action? WarningChanged;

        public DeviceLicensingService(DatabaseContext database)
        {
            _database = database;
            _httpClient = new HttpClient { Timeout = TimeSpan.FromSeconds(10) };

            DeviceId = ResolveDeviceId();
            DeviceModel = $"{Environment.MachineName} (Windows)";

            LoadState();
            _reason = LicenseRules.Evaluate(_state, NowMs());
            _warning = LicenseRules.Warning(_state, NowMs());

            // Orqa fonda Realtime Sync va Heartbeat boshlash
            _ = StartSyncLoopAsync(_cts.Token);
        }

        private static long NowMs() => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

        private long GetLong(string key)
        {
            var raw = _database.GetSetting(key, "");
            return long.TryParse(raw, out var v) ? v : 0;
        }

        private void LoadState()
        {
            lock (_gate)
            {
                _state.Activated = _database.GetSetting(KEY_IS_ACTIVATED, "") == "true";
                _state.RemoteBlocked = _database.GetSetting(KEY_REMOTE_BLOCKED, "") == "true";
                _state.PaidUntilMs = GetLong(KEY_PAID_UNTIL);
                _state.LastOnlineOkMs = GetLong(KEY_LAST_ONLINE_OK);
                _state.MaxSeenMs = GetLong(KEY_MAX_SEEN);
                _state.CodeUntilMs = GetLong(KEY_CODE_UNTIL);
                var od = (int)GetLong(KEY_OFFLINE_DAYS);
                _state.OfflineDays = od > 0 ? od : LicenseRules.DefaultOfflineDays;
                _persistedMaxSeen = _state.MaxSeenMs;
                _persistedLastOnline = _state.LastOnlineOkMs;
                _pushActivePending = _database.GetSetting(KEY_PUSH_ACTIVE_PENDING, "") == "true";
            }
        }

        /// <summary>Holatni qayta hisoblab, o'zgargan bo'lsa xabar beradi.</summary>
        private void Reevaluate()
        {
            bool reasonChanged, warningChanged, unlocked;
            lock (_gate)
            {
                long now = NowMs();
                // Soat orqaga surilgan bo'lsa MaxSeen'ni oshirmaymiz (aks holda tekshiruv ma'nosiz)
                if (now > _state.MaxSeenMs) _state.MaxSeenMs = now;
                if (_state.MaxSeenMs - _persistedMaxSeen > PersistStepMs)
                {
                    _database.SetSetting(KEY_MAX_SEEN, _state.MaxSeenMs.ToString());
                    _persistedMaxSeen = _state.MaxSeenMs;
                }
                var reason = LicenseRules.Evaluate(_state, now);
                var warning = LicenseRules.Warning(_state, now);
                reasonChanged = reason != _reason;
                warningChanged = warning != _warning;
                _reason = reason;
                _warning = warning;
                unlocked = reason == LockReason.None;
            }

            if (reasonChanged) ActivationStateChanged?.Invoke(unlocked);
            if (warningChanged) WarningChanged?.Invoke();
        }

        private string ResolveDeviceId()
        {
            try
            {
                // 1. Windows MachineGuid ni o'qish (o'zgarmas Windows ID)
                using var key = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64)
                                           .OpenSubKey(@"SOFTWARE\Microsoft\Cryptography");
                var guid = key?.GetValue("MachineGuid")?.ToString();
                if (!string.IsNullOrWhiteSpace(guid))
                {
                    // Toza va ixcham ID (masalan 16 ta belgi yoki qisqartirilgan)
                    var cleaned = guid.Replace("-", "").Trim().ToLowerInvariant();
                    if (cleaned.Length > 16) cleaned = cleaned[..16];
                    return cleaned;
                }
            }
            catch
            {
                // Registryga ruxsat bo'lmasa fallback
            }

            // 2. Bazadagi saqlangan ID ni tekshirish
            var savedId = _database.GetSetting(KEY_DEVICE_ID, "");
            if (!string.IsNullOrWhiteSpace(savedId))
            {
                return savedId;
            }

            // 3. Yangi unikal ID yaratib bazada saqlash
            var newId = Guid.NewGuid().ToString("N")[..16].ToLowerInvariant();
            _database.SetSetting(KEY_DEVICE_ID, newId);
            return newId;
        }

        public string GetCustomName()
        {
            return _database.GetSetting(KEY_CUSTOM_DEVICE_NAME, DeviceModel);
        }

        public void SetCustomName(string name)
        {
            _database.SetSetting(KEY_CUSTOM_DEVICE_NAME, name);
        }

        /// <summary>
        /// Qulf ekranidagi kod: 8 xonali telefon kodi (internetsiz ishlaydi) yoki
        /// dasturchining aktivatsiya paroli (faqat internet orqali, Firebase'dan tekshiriladi).
        /// </summary>
        public async Task<ActivationResult> ActivateAsync(string input)
        {
            var code = (input ?? "").Trim();

            // 1. Telefon kodi (oflayn)
            var digits = code.Replace(" ", "").Replace("-", "");
            if (digits.Length == LicenseRules.CodeLength && digits.All(char.IsDigit))
            {
                long now;
                lock (_gate) now = LicenseRules.TrustedNow(NowMs(), _state.MaxSeenMs);
                var until = LicenseRules.VerifyCode(DeviceId, digits, now);
                if (until == null) return ActivationResult.WrongCode;

                var used = _database.GetSetting(KEY_USED_CODES, "");
                var usedList = used.Split(',', StringSplitOptions.RemoveEmptyEntries).ToList();
                if (usedList.Contains(digits)) return ActivationResult.CodeAlreadyUsed;
                usedList.Add(digits);
                _database.SetSetting(KEY_USED_CODES, string.Join(",", usedList.TakeLast(30)));

                lock (_gate)
                {
                    _state.Activated = true;
                    _state.RemoteBlocked = false;
                    _state.CodeUntilMs = Math.Max(_state.CodeUntilMs, until.Value);
                    _database.SetSetting(KEY_IS_ACTIVATED, "true");
                    _database.SetSetting(KEY_REMOTE_BLOCKED, "false");
                    _database.SetSetting(KEY_CODE_UNTIL, _state.CodeUntilMs.ToString());
                    if (string.IsNullOrEmpty(_database.GetSetting(KEY_ACTIVATION_DATE, "")))
                        _database.SetSetting(KEY_ACTIVATION_DATE, NowMs().ToString());
                    // Internet chiqqanda Firebase'dagi "bloklangan" holatini ham ochamiz (dasturchi kod bergan)
                    SetPushActivePendingLocked(true);
                }
                Reevaluate();
                return ActivationResult.Ok;
            }

            // 2. Aktivatsiya paroli — faqat internet orqali (oflayn zaxira parol olib tashlandi)
            bool blocked;
            lock (_gate) blocked = _state.RemoteBlocked;
            if (blocked) return ActivationResult.Blocked;

            string remotePin;
            long serverNow;
            try
            {
                using var response = await _httpClient.GetAsync($"{FIREBASE_BASE_URL}/settings/globalCode.json");
                if (!response.IsSuccessStatusCode) return ActivationResult.NoInternet;
                serverNow = response.Headers.Date?.ToUnixTimeMilliseconds() ?? NowMs();
                var result = (await response.Content.ReadAsStringAsync()).Trim();
                remotePin = string.IsNullOrEmpty(result) || result == "null" ? "1984" : result.Trim('"');
            }
            catch
            {
                return ActivationResult.NoInternet;
            }

            if (code != remotePin) return ActivationResult.WrongCode;

            var ts = NowMs();
            lock (_gate)
            {
                _state.Activated = true;
                _database.SetSetting(KEY_IS_ACTIVATED, "true");
                _database.SetSetting(KEY_ACTIVATION_DATE, ts.ToString());
                // Hozirgina internet bor edi — oflayn hisobini shu yerdan boshlaymiz
                MarkOnlineOkLocked(serverNow);
                // Firebase'ga "true" yetib borguncha u yerdagi eski "false" bloklamasin
                SetPushActivePendingLocked(true);
            }
            await SyncStatusToFirebaseAsync(true, ts);
            Reevaluate();
            return ActivationResult.Ok;
        }

        /// <summary>
        /// Qurilmani lokal bloklash (Admin yoki test uchun)
        /// </summary>
        public void BlockDevice()
        {
            lock (_gate)
            {
                _state.Activated = false;
                _database.SetSetting(KEY_IS_ACTIVATED, "false");
            }
            Reevaluate();
            _ = SyncStatusToFirebaseAsync(false, NowMs());
        }

        private void SetPushActivePendingLocked(bool value)
        {
            _pushActivePending = value;
            _database.SetSetting(KEY_PUSH_ACTIVE_PENDING, value ? "true" : "false");
        }

        /// <summary>
        /// Internet orqali server vaqti olindi. Server vaqti haqiqat: MaxSeen unga tenglanadi
        /// (kompyuter soati xato oldinga ketib, keyin to'g'rilangan bo'lsa ham qulf yechiladi).
        /// </summary>
        private void MarkOnlineOkLocked(long serverNowMs)
        {
            _state.LastOnlineOkMs = serverNowMs;
            _state.MaxSeenMs = serverNowMs;
            if (Math.Abs(_state.LastOnlineOkMs - _persistedLastOnline) > PersistStepMs)
            {
                _database.SetSetting(KEY_LAST_ONLINE_OK, _state.LastOnlineOkMs.ToString());
                _persistedLastOnline = _state.LastOnlineOkMs;
            }
            if (Math.Abs(_state.MaxSeenMs - _persistedMaxSeen) > PersistStepMs)
            {
                _database.SetSetting(KEY_MAX_SEEN, _state.MaxSeenMs.ToString());
                _persistedMaxSeen = _state.MaxSeenMs;
            }
        }

        private async Task SyncStatusToFirebaseAsync(bool activated, long timestamp)
        {
            try
            {
                var url = $"{FIREBASE_BASE_URL}/devices/{DeviceId}.json";
                var payload = new
                {
                    deviceId = DeviceId,
                    deviceModel = DeviceModel,
                    isActivated = activated,
                    lastActive = timestamp,
                    appVersion = AppVersion
                };

                var json = JsonConvert.SerializeObject(payload);
                using var content = new StringContent(json, Encoding.UTF8, "application/json");
                await _httpClient.PatchAsync(url, content);
            }
            catch
            {
                // Tarmoq bo'lmasa lokalda qoladi
            }
        }

        private static string AppVersion =>
            typeof(DeviceLicensingService).Assembly.GetName().Version?.ToString(3) ?? "1.0.0";

        private async Task StartSyncLoopAsync(CancellationToken ct)
        {
            // Dastlabki kechikish (dastur to'liq yuklanguncha)
            await Task.Delay(1000, ct).ConfigureAwait(false);

            // 0. Boshlang'ich ro'yxatdan o'tish (faqat birinchi marta isActivated: false yuboriladi)
            var localSetting = _database.GetSetting(KEY_IS_ACTIVATED, "");
            if (string.IsNullOrEmpty(localSetting))
            {
                _database.SetSetting(KEY_IS_ACTIVATED, "false");
                await SyncStatusToFirebaseAsync(false, NowMs()).ConfigureAwait(false);
            }

            while (!ct.IsCancellationRequested)
            {
                try
                {
                    await CheckOnlineAsync(ct).ConfigureAwait(false);
                }
                catch (OperationCanceledException) when (ct.IsCancellationRequested)
                {
                    break;
                }
                catch
                {
                    // Tarmoq xatosi bo'lsa indamay keyingi siklni kutamiz (offline ishlash)
                }

                try
                {
                    // Internet bo'lmasa ham muddat/oflayn limit/soat har safar qayta hisoblanadi
                    Reevaluate();
                }
                catch
                {
                }

                try
                {
                    // Har 5 soniyada yangilab turish (Admin telefondan yoqqanda tezda ochilishi uchun)
                    await Task.Delay(5000, ct).ConfigureAwait(false);
                }
                catch (OperationCanceledException)
                {
                    break;
                }
            }
        }

        private async Task CheckOnlineAsync(CancellationToken ct)
        {
            var url = $"{FIREBASE_BASE_URL}/devices/{DeviceId}.json";

            // 0. Telefon kodi bilan ochilgan bo'lsa — Firebase'dagi bloklangan holatni ham ochamiz
            bool pending;
            lock (_gate) pending = _pushActivePending;
            if (pending)
            {
                var body = JsonConvert.SerializeObject(new { isActivated = true });
                using var c = new StringContent(body, Encoding.UTF8, "application/json");
                using var r = await _httpClient.PatchAsync(url, c, ct).ConfigureAwait(false);
                if (!r.IsSuccessStatusCode) return;
                lock (_gate) SetPushActivePendingLocked(false);
            }

            // 1. Heartbeat va qurilma ma'lumotlarini yuborish (isActivated ga tegilmaydi!)
            var payload = new
            {
                deviceId = DeviceId,
                deviceModel = DeviceModel,
                lastActive = NowMs(),
                appVersion = AppVersion,
                lockReason = _reason.ToString()
            };
            using (var content = new StringContent(JsonConvert.SerializeObject(payload), Encoding.UTF8, "application/json"))
            {
                await _httpClient.PatchAsync(url, content, ct).ConfigureAwait(false);
            }

            // 2. Firebase'dan qurilma holati: isActivated, paidUntil, offlineDays
            using var resp = await _httpClient.GetAsync(url, ct).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode) return;
            var text = await resp.Content.ReadAsStringAsync(ct).ConfigureAwait(false);
            if (string.IsNullOrWhiteSpace(text) || text.Trim() == "null") return;
            var node = JObject.Parse(text);

            // Server vaqti (HTTP Date sarlavhasi) — kompyuter soatiga ishonmaymiz
            long serverNow = resp.Headers.Date?.ToUnixTimeMilliseconds() ?? NowMs();

            lock (_gate)
            {
                MarkOnlineOkLocked(serverNow);

                var paidUntil = LicenseRules.ParsePaidUntil(node["paidUntil"]?.ToString());
                if (paidUntil != _state.PaidUntilMs)
                {
                    _state.PaidUntilMs = paidUntil;
                    _database.SetSetting(KEY_PAID_UNTIL, paidUntil.ToString());
                }

                var odToken = node["offlineDays"];
                int offlineDays = odToken != null && int.TryParse(odToken.ToString(), out var od) && od > 0
                    ? od : LicenseRules.DefaultOfflineDays;
                if (offlineDays != _state.OfflineDays)
                {
                    _state.OfflineDays = offlineDays;
                    _database.SetSetting(KEY_OFFLINE_DAYS, offlineDays.ToString());
                }

                var activeToken = node["isActivated"];
                if (activeToken != null && activeToken.Type == JTokenType.Boolean)
                {
                    bool remoteActive = activeToken.Value<bool>();
                    if (remoteActive)
                    {
                        _state.Activated = true;
                        _state.RemoteBlocked = false;
                        _database.SetSetting(KEY_IS_ACTIVATED, "true");
                        _database.SetSetting(KEY_REMOTE_BLOCKED, "false");
                    }
                    else if (_state.Activated && !_state.RemoteBlocked && !_pushActivePending)
                    {
                        // Admin masofadan blokladi — endi aktivatsiya paroli ochmaydi,
                        // faqat admin telefondan yoqsa yoki telefon kodi bersa ochiladi.
                        _state.RemoteBlocked = true;
                        _database.SetSetting(KEY_REMOTE_BLOCKED, "true");
                    }
                }
            }
        }

        public void Dispose()
        {
            _cts.Cancel();
            _cts.Dispose();
            _httpClient.Dispose();
        }
    }
}
