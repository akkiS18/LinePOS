using System;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Interop;
using PosElectro.Desktop.Data;
using Windows.Services.Store;

namespace PosElectro.Desktop.Services
{
    public enum StoreLicenseState
    {
        /// <summary>License not checked yet.</summary>
        Unknown,
        /// <summary>Paid, full version.</summary>
        Full,
        /// <summary>Free trial is running.</summary>
        Trial,
        /// <summary>Trial ended (or license revoked) — the app is locked until purchase.</summary>
        Expired,
        /// <summary>Not running as an MSIX package (developer build) — no Store license exists, app runs unlocked.</summary>
        Developer
    }

    /// <summary>
    /// LinePOS (Microsoft Store edition) licensing. Replaces the Uzbek edition's DeviceLicensingService
    /// (activation PIN + remote kill switch): the Store owns the license, the free trial and the purchase.
    /// The Store caches licenses on the PC, so the check also works offline.
    /// </summary>
    public sealed class StoreLicenseService
    {
        /// <summary>Store ID from Partner Center (Product identity).</summary>
        public const string StoreProductId = "9P9R55DBH972";
        private const string LastStateSettingKey = "store_license_last_state";

        private readonly DatabaseContext _db;
        private StoreContext? _context;

        public StoreLicenseState State { get; private set; } = StoreLicenseState.Unknown;

        /// <summary>Whole days left in the trial (only meaningful when State == Trial).</summary>
        public int TrialDaysLeft { get; private set; }

        public bool IsLocked => State == StoreLicenseState.Expired;

        public event Action? LicenseChanged;

        public StoreLicenseService(DatabaseContext db)
        {
            _db = db;
            // Until the Store answers, use the last known state so the app never flashes a lock screen
            // (and stays locked across restarts if the trial already ended).
            try { State = ParseState(_db.GetSetting(LastStateSettingKey, "")); } catch { State = StoreLicenseState.Unknown; }
            if (!IsPackaged()) State = StoreLicenseState.Developer;
        }

        public static bool IsPackaged()
        {
            try
            {
                return Windows.ApplicationModel.Package.Current?.Id != null;
            }
            catch
            {
                return false;
            }
        }

        public static StoreLicenseState ParseState(string? value) => value switch
        {
            "full" => StoreLicenseState.Full,
            "trial" => StoreLicenseState.Trial,
            "expired" => StoreLicenseState.Expired,
            _ => StoreLicenseState.Unknown
        };

        public static string ToSetting(StoreLicenseState state) => state switch
        {
            StoreLicenseState.Full => "full",
            StoreLicenseState.Trial => "trial",
            StoreLicenseState.Expired => "expired",
            _ => ""
        };

        /// <summary>Pure decision logic (unit-tested): turns the Store license flags into an app state.</summary>
        public static (StoreLicenseState State, int DaysLeft) Evaluate(bool isActive, bool isTrial, TimeSpan trialTimeRemaining)
        {
            if (!isActive) return (StoreLicenseState.Expired, 0);
            if (!isTrial) return (StoreLicenseState.Full, 0);
            var days = (int)Math.Ceiling(Math.Max(0, trialTimeRemaining.TotalDays));
            return (StoreLicenseState.Trial, days);
        }

        public async Task RefreshAsync()
        {
            if (!IsPackaged())
            {
                SetState(StoreLicenseState.Developer, 0);
                return;
            }

            try
            {
                if (_context == null)
                {
                    _context = StoreContext.GetDefault();
                    _context.OfflineLicensesChanged += (_, __) =>
                        Application.Current?.Dispatcher.BeginInvoke(new Action(async () => await RefreshAsync()));
                }

                var license = await _context.GetAppLicenseAsync();
                var (state, days) = Evaluate(license.IsActive, license.IsTrial, license.TrialTimeRemaining);
                SetState(state, days);
            }
            catch
            {
                // Store not reachable and no cached answer: keep the last known state (never lock a paying shop by mistake).
                if (State == StoreLicenseState.Unknown) SetState(StoreLicenseState.Trial, TrialDaysLeft);
            }
        }

        /// <summary>Opens the Microsoft Store purchase dialog. Returns true when the app is now fully licensed.</summary>
        public async Task<bool> PurchaseAsync(Window owner)
        {
            if (!IsPackaged()) return false;
            try
            {
                _context ??= StoreContext.GetDefault();
                // WPF (desktop) apps must tell the Store dialog which window owns it.
                var hwnd = new WindowInteropHelper(owner).Handle;
                WinRT.Interop.InitializeWithWindow.Initialize(_context, hwnd);

                var result = await _context.RequestPurchaseAsync(StoreProductId);
                await RefreshAsync();
                return result.Status is StorePurchaseStatus.Succeeded or StorePurchaseStatus.AlreadyPurchased
                       || State == StoreLicenseState.Full;
            }
            catch
            {
                return false;
            }
        }

        private void SetState(StoreLicenseState state, int days)
        {
            var changed = state != State || days != TrialDaysLeft;
            State = state;
            TrialDaysLeft = days;
            if (state != StoreLicenseState.Developer)
            {
                try { _db.SetSetting(LastStateSettingKey, ToSetting(state)); } catch { }
            }
            if (changed) LicenseChanged?.Invoke();
        }
    }
}
