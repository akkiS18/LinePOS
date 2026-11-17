using System;
using System.ComponentModel;
using System.Windows;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Services;

namespace PosElectro.Desktop.Staff;

/// <summary>
/// Who is at the register and which shift is open.
/// Staff mode and shifts are optional: both off = the app behaves exactly as before.
/// XAML: {Binding X, Source={x:Static staff:StaffSession.Current}}
/// </summary>
public sealed class StaffSession : INotifyPropertyChanged
{
    public static StaffSession Current { get; } = new();

    private StaffStore? _store;
    private string? _dbPath;
    private StaffMember? _staff;
    private ShiftRecord? _shift;
    private bool _staffMode;
    private bool _shiftsEnabled;

    public event PropertyChangedEventHandler? PropertyChanged;
    public event Action? Changed;

    public StaffStore Store => _store ?? throw new InvalidOperationException("StaffSession is not initialised.");

    public void Initialize(DatabaseContext db)
    {
        _dbPath = db.DatabaseFilePath;
        Reload();
    }

    /// <summary>Re-reads settings after a restore. Signs everyone out.</summary>
    public void Reload()
    {
        if (_dbPath == null) return;
        _store = new StaffStore(_dbPath); // also creates the tables in a restored database
        _staffMode = _store.GetFlag(StaffStore.StaffModeKey) && _store.ActiveOwnerCount() > 0;
        _shiftsEnabled = _store.GetFlag(StaffStore.ShiftsKey);
        _staff = null;
        _shift = _store.GetOpenShift();
        Notify();
    }

    public bool IsStaffMode => _staffMode;
    public bool ShiftsEnabled => _shiftsEnabled;
    public StaffMember? CurrentStaff => _staff;
    public bool IsSignedIn => _staff != null;
    public ShiftRecord? OpenShift => _shift;
    public bool HasOpenShift => _shift != null;

    /// <summary>Owner/Manager signed in (or staff mode off).</summary>
    public bool IsManagerOrOwner => !_staffMode || (_staff?.IsManagerOrOwner ?? false);
    public bool IsOwner => !_staffMode || _staff?.Role == StaffRole.Owner;

    public bool ShowStaffChip => _staffMode && _staff != null;
    public string StaffChipText => _staff == null ? string.Empty : $"{_staff.Name} · {_staff.RoleDisplay}";
    public bool ShowShiftChip => _shiftsEnabled;
    public string ShiftChipText => _shift == null
        ? "Shift closed"
        : $"Shift #{_shift.Number} · since {DateTimeOffset.FromUnixTimeMilliseconds(_shift.OpenedAt).LocalDateTime:HH:mm}";

    // ---------- sign in ----------

    public bool TrySignIn(string pin)
    {
        var s = _store?.FindByPin(pin);
        if (s == null) return false;
        _staff = s;
        AdminGate.Current.Lock(); // a previous manager approval does not carry over to the next person
        Notify();
        return true;
    }

    /// <summary>Signs in the owner who has just been created while turning staff mode on.</summary>
    internal void SignInAs(StaffMember member)
    {
        _staff = member;
        AdminGate.Current.Lock();
        Notify();
    }

    public void SignOut()
    {
        _staff = null;
        AdminGate.Current.Lock();
        Notify();
    }

    /// <summary>Shows the sign-in screen until someone enters a valid PIN. Returns false if the app should close.</summary>
    public bool ShowSignIn(Window? owner)
    {
        if (!_staffMode) return true;
        SignOut();
        var dlg = new Views.AdminPinPromptDialog(
            "Enter your 4-digit PIN to start", "Sign in", TrySignIn, lockScreen: true,
            note: "Forgot your PIN? Ask the store owner to set a new one in Settings → Staff and shifts.")
        { Owner = owner };
        return dlg.ShowDialog() == true && IsSignedIn;
    }

    /// <summary>Checks a PIN of an active owner/manager (used for one-off approvals of a cashier's action).</summary>
    public StaffMember? FindManager(string pin)
    {
        var s = _store?.FindByPin(pin);
        return s != null && s.IsManagerOrOwner ? s : null;
    }

    /// <summary>
    /// Actions a cashier may not do alone (returns, price changes, product edits). Only checked in staff mode,
    /// so a shop without staff sign-in works as before. A manager/owner PIN approves the action.
    /// </summary>
    public bool EnsureManager(string reason)
    {
        if (!_staffMode || IsManagerOrOwner) return true;
        return AdminGate.Current.EnsureUnlocked(reason);
    }

    /// <summary>Owner-only settings (staff, store setup, restore). Asks for an owner PIN when someone else is signed in.</summary>
    public bool EnsureOwner(string reason)
    {
        if (!_staffMode) return AdminGate.Current.EnsureUnlocked(reason);
        if (_staff?.Role == StaffRole.Owner) return true;
        var dlg = new Views.AdminPinPromptDialog(reason, "Owner PIN",
            pin => _store?.FindByPin(pin)?.Role == StaffRole.Owner,
            note: "Only the store owner can change this.")
        { Owner = Application.Current?.MainWindow };
        return dlg.ShowDialog() == true;
    }

    // ---------- settings ----------

    /// <summary>Turns staff mode on. The first owner must already exist.</summary>
    public string? SetStaffMode(bool on)
    {
        if (_store == null) return "Not ready.";
        if (on && _store.ActiveOwnerCount() == 0) return "Add the owner first.";
        _store.SetFlag(StaffStore.StaffModeKey, on);
        _staffMode = on;
        if (!on) _staff = null;
        AdminGate.Current.Reload();
        Notify();
        return null;
    }

    public void SetShiftsEnabled(bool on)
    {
        if (_store == null) return;
        _store.SetFlag(StaffStore.ShiftsKey, on);
        _shiftsEnabled = on;
        Notify();
    }

    /// <summary>The signed-in person after a staff edit (name or role may have changed).</summary>
    public void RefreshCurrent()
    {
        if (_store == null) return;
        if (_staff != null)
        {
            var me = _store.GetStaff(false).Find(s => s.Guid == _staff.Guid);
            _staff = me;
        }
        if (_staffMode && _store.ActiveOwnerCount() == 0) { _staffMode = false; _store.SetFlag(StaffStore.StaffModeKey, false); }
        AdminGate.Current.Reload();
        Notify();
    }

    // ---------- shifts ----------

    /// <summary>
    /// Called before a sale. With shifts on and none open, asks to open one. Returns false if the sale must wait.
    /// </summary>
    public bool EnsureShiftForSale(Window? owner)
    {
        if (!_shiftsEnabled) return true;
        _shift = _store?.GetOpenShift();
        if (_shift != null) return true;
        var opened = Views.ShiftDialogs.OpenShift(owner);
        return opened;
    }

    public ShiftRecord StartShift(double openingCash)
    {
        _shift = Store.OpenShift(_staff, openingCash);
        Notify();
        return _shift;
    }

    public ShiftSummary EndShift(double countedCash, string note)
    {
        if (_shift == null) throw new InvalidOperationException("No open shift.");
        var summary = Store.CloseShift(_shift.Guid, countedCash, _staff, note);
        _shift = null;
        Notify();
        return summary;
    }

    public void RecordMovement(bool payIn, double amount, string reason)
    {
        if (_shift == null) throw new InvalidOperationException("No open shift.");
        Store.AddMovement(_shift.Guid, payIn, amount, reason, _staff);
    }

    /// <summary>Stamps a just-saved sale with the cashier and shift.</summary>
    public void TagSale(string saleGuid)
    {
        try { _store?.TagSale(saleGuid, _staffMode ? _staff : null, _shift?.Guid); }
        catch (Exception ex) { System.Diagnostics.Debug.WriteLine("Could not tag sale with staff/shift: " + ex.Message); }
    }

    private void Notify()
    {
        foreach (var p in new[] { nameof(IsStaffMode), nameof(ShiftsEnabled), nameof(CurrentStaff), nameof(IsSignedIn), nameof(OpenShift), nameof(HasOpenShift),
                     nameof(IsManagerOrOwner), nameof(IsOwner), nameof(ShowStaffChip), nameof(StaffChipText), nameof(ShowShiftChip), nameof(ShiftChipText) })
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(p));
        Changed?.Invoke();
    }
}
