using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Security.Cryptography;
using Microsoft.Data.Sqlite;

namespace PosElectro.Desktop.Staff;

public enum StaffRole { Owner, Manager, Cashier }

public sealed record StaffMember(string Guid, string Name, StaffRole Role, bool IsActive)
{
    public string RoleDisplay => Role switch { StaffRole.Owner => "Owner", StaffRole.Manager => "Manager", _ => "Cashier" };
    /// <summary>Owner and Manager may see profit/cost, do returns, change prices and approve a cashier.</summary>
    public bool IsManagerOrOwner => Role != StaffRole.Cashier;
}

public sealed record CashMovement(string Guid, string ShiftGuid, bool IsPayIn, double Amount, string Reason, string StaffName, long CreatedAt);

public sealed record ShiftRecord(
    string Guid, long Number, long OpenedAt, string OpenedByName, double OpeningCash,
    long? ClosedAt, string? ClosedByName, double? CountedCash, double? ExpectedCash, string Note)
{
    public bool IsOpen => ClosedAt == null;
    public double? Difference => CountedCash.HasValue && ExpectedCash.HasValue ? Math.Round(CountedCash.Value - ExpectedCash.Value, 2) : null;
}

/// <summary>Everything that happened in one shift, as printed on the Z-report.</summary>
public sealed class ShiftSummary
{
    public ShiftRecord Shift { get; init; } = null!;
    public long PeriodEnd { get; init; }
    public int SalesCount { get; init; }
    public double GrossSales { get; init; }
    public double CashSales { get; init; }
    public double CardSales { get; init; }
    /// <summary>Part of the sales put on customer credit (total − cash − card).</summary>
    public double CreditSales { get; init; }
    public double CashRefunds { get; init; }
    public double CardRefunds { get; init; }
    public double CreditPaymentsCash { get; init; }
    public double CreditPaymentsCard { get; init; }
    public double PayIns { get; init; }
    public double PayOuts { get; init; }
    public IReadOnlyList<CashMovement> Movements { get; init; } = Array.Empty<CashMovement>();

    public double NetSales => Math.Round(GrossSales - CashRefunds - CardRefunds, 2);

    /// <summary>Cash that should be in the drawer: float + cash in − cash out.</summary>
    public double ExpectedCash => ExpectedCashOf(Shift.OpeningCash, CashSales, CashRefunds, CreditPaymentsCash, PayIns, PayOuts);

    public static double ExpectedCashOf(double opening, double cashSales, double cashRefunds, double creditPaymentsCash, double payIns, double payOuts)
        => Math.Round(opening + cashSales - cashRefunds + creditPaymentsCash + payIns - payOuts, 2);
}

/// <summary>
/// Staff accounts (PIN sign-in, roles) and register shifts with cash movements.
/// Lives in the main kassa database; tables are created on first use.
/// </summary>
public sealed class StaffStore
{
    public const string StaffModeKey = "staff_mode";
    public const string ShiftsKey = "shifts_enabled";

    private readonly string _connectionString;

    public StaffStore(string databasePath)
    {
        _connectionString = new SqliteConnectionStringBuilder { DataSource = databasePath }.ToString();
        EnsureSchema();
    }

    private SqliteConnection Open()
    {
        var c = new SqliteConnection(_connectionString);
        c.Open();
        using var busy = c.CreateCommand();
        busy.CommandText = "PRAGMA busy_timeout=5000;";
        busy.ExecuteNonQuery();
        return c;
    }

    private static SqliteCommand Cmd(SqliteConnection c, string sql, params object?[] args)
    {
        var cmd = c.CreateCommand();
        cmd.CommandText = sql;
        for (int i = 0; i < args.Length; i++) cmd.Parameters.AddWithValue("@p" + i, args[i] ?? DBNull.Value);
        return cmd;
    }

    private void EnsureSchema()
    {
        using var c = Open();
        using (var cmd = Cmd(c, @"
CREATE TABLE IF NOT EXISTS staff (
  guid TEXT PRIMARY KEY, name TEXT NOT NULL, role TEXT NOT NULL CHECK(role IN ('owner','manager','cashier')),
  pin_hash TEXT NOT NULL, is_active INTEGER NOT NULL DEFAULT 1, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS shifts (
  guid TEXT PRIMARY KEY, number INTEGER NOT NULL, opened_at INTEGER NOT NULL, opened_by_guid TEXT NOT NULL, opened_by_name TEXT NOT NULL,
  opening_cash REAL NOT NULL, closed_at INTEGER, closed_by_guid TEXT, closed_by_name TEXT, counted_cash REAL, expected_cash REAL,
  note TEXT NOT NULL DEFAULT '');
CREATE INDEX IF NOT EXISTS shifts_opened ON shifts(opened_at);
CREATE TABLE IF NOT EXISTS cash_movements (
  guid TEXT PRIMARY KEY, shift_guid TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('in','out')), amount REAL NOT NULL CHECK(amount > 0),
  reason TEXT NOT NULL, staff_guid TEXT NOT NULL, staff_name TEXT NOT NULL, created_at INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS cash_movements_shift ON cash_movements(shift_guid);"))
            cmd.ExecuteNonQuery();

        foreach (var col in new[] { "staff_guid", "staff_name", "shift_guid" })
        {
            using var check = Cmd(c, "SELECT COUNT(*) FROM pragma_table_info('sales') WHERE name=@p0", col);
            if (Convert.ToInt64(check.ExecuteScalar()) == 0)
            {
                using var alter = Cmd(c, $"ALTER TABLE sales ADD COLUMN {col} TEXT NOT NULL DEFAULT ''");
                alter.ExecuteNonQuery();
            }
        }
    }

    // ---------- settings ----------

    public bool GetFlag(string key)
    {
        using var c = Open();
        using var cmd = Cmd(c, "SELECT value FROM app_settings WHERE key=@p0", key);
        return Convert.ToString(cmd.ExecuteScalar()) == "1";
    }

    public void SetFlag(string key, bool on)
    {
        using var c = Open();
        using var cmd = Cmd(c, "INSERT INTO app_settings(key,value) VALUES(@p0,@p1) ON CONFLICT(key) DO UPDATE SET value=excluded.value", key, on ? "1" : "0");
        cmd.ExecuteNonQuery();
    }

    // ---------- staff ----------

    public static bool IsValidPin(string? pin) => pin != null && pin.Length == 4 && pin.All(char.IsAsciiDigit);

    public List<StaffMember> GetStaff(bool includeInactive = true)
    {
        var list = new List<StaffMember>();
        using var c = Open();
        using var cmd = Cmd(c, "SELECT guid,name,role,is_active FROM staff " + (includeInactive ? "" : "WHERE is_active=1 ") +
                               "ORDER BY is_active DESC, CASE role WHEN 'owner' THEN 0 WHEN 'manager' THEN 1 ELSE 2 END, name COLLATE NOCASE");
        using var r = cmd.ExecuteReader();
        while (r.Read()) list.Add(new StaffMember(r.GetString(0), r.GetString(1), ParseRole(r.GetString(2)), r.GetInt64(3) == 1));
        return list;
    }

    public int ActiveOwnerCount()
    {
        using var c = Open();
        using var cmd = Cmd(c, "SELECT COUNT(*) FROM staff WHERE role='owner' AND is_active=1");
        return Convert.ToInt32(cmd.ExecuteScalar());
    }

    /// <summary>The active staff member with this PIN, or null. PINs are unique among active staff.</summary>
    public StaffMember? FindByPin(string pin)
    {
        if (!IsValidPin(pin)) return null;
        using var c = Open();
        using var cmd = Cmd(c, "SELECT guid,name,role,pin_hash FROM staff WHERE is_active=1");
        using var r = cmd.ExecuteReader();
        while (r.Read())
            if (VerifyPin(pin, r.GetString(3)))
                return new StaffMember(r.GetString(0), r.GetString(1), ParseRole(r.GetString(2)), true);
        return null;
    }

    /// <summary>Adds or updates a staff member. Pass a null PIN to keep the current one. Returns an error text or null.</summary>
    public string? Save(string? guid, string name, StaffRole role, string? pin, bool isActive = true)
    {
        name = (name ?? string.Empty).Trim();
        if (name.Length == 0) return "Enter a name.";
        if (name.Length > 40) return "The name is too long (40 characters max).";
        bool isNew = string.IsNullOrEmpty(guid);
        if (isNew && pin == null) return "Enter a 4-digit PIN.";
        if (pin != null && !IsValidPin(pin)) return "The PIN must be exactly 4 digits.";
        if (pin != null)
        {
            var other = FindByPin(pin);
            if (other != null && other.Guid != guid) return "Another person already uses this PIN. Choose a different one.";
        }

        var existing = isNew ? null : GetStaff().Find(s => s.Guid == guid);
        if (!isNew && existing == null) return "This person no longer exists.";
        if (existing != null && existing.Role == StaffRole.Owner && existing.IsActive && (role != StaffRole.Owner || !isActive) && ActiveOwnerCount() <= 1)
            return "The store needs at least one active owner.";

        var now = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        using var c = Open();
        if (isNew)
        {
            using var ins = Cmd(c, "INSERT INTO staff(guid,name,role,pin_hash,is_active,created_at,updated_at) VALUES(@p0,@p1,@p2,@p3,@p4,@p5,@p5)",
                System.Guid.NewGuid().ToString("D"), name, RoleKey(role), HashPin(pin!), isActive ? 1 : 0, now);
            ins.ExecuteNonQuery();
        }
        else if (pin != null)
        {
            using var up = Cmd(c, "UPDATE staff SET name=@p1,role=@p2,pin_hash=@p3,is_active=@p4,updated_at=@p5 WHERE guid=@p0",
                guid, name, RoleKey(role), HashPin(pin), isActive ? 1 : 0, now);
            up.ExecuteNonQuery();
        }
        else
        {
            using var up = Cmd(c, "UPDATE staff SET name=@p1,role=@p2,is_active=@p3,updated_at=@p4 WHERE guid=@p0",
                guid, name, RoleKey(role), isActive ? 1 : 0, now);
            up.ExecuteNonQuery();
        }
        return null;
    }

    public static string RoleKey(StaffRole r) => r switch { StaffRole.Owner => "owner", StaffRole.Manager => "manager", _ => "cashier" };
    private static StaffRole ParseRole(string s) => s switch { "owner" => StaffRole.Owner, "manager" => StaffRole.Manager, _ => StaffRole.Cashier };

    private static string HashPin(string pin)
    {
        var salt = RandomNumberGenerator.GetBytes(16);
        return Convert.ToBase64String(salt) + ":" + Convert.ToBase64String(Rfc2898DeriveBytes.Pbkdf2(pin, salt, 100_000, HashAlgorithmName.SHA256, 32));
    }

    private static bool VerifyPin(string pin, string stored)
    {
        var parts = stored.Split(':');
        if (parts.Length != 2) return false;
        try
        {
            var salt = Convert.FromBase64String(parts[0]);
            var expected = Convert.FromBase64String(parts[1]);
            return CryptographicOperations.FixedTimeEquals(Rfc2898DeriveBytes.Pbkdf2(pin, salt, 100_000, HashAlgorithmName.SHA256, 32), expected);
        }
        catch { return false; }
    }

    // ---------- sales attribution ----------

    public void TagSale(string saleGuid, StaffMember? staff, string? shiftGuid)
    {
        if (string.IsNullOrEmpty(saleGuid) || (staff == null && string.IsNullOrEmpty(shiftGuid))) return;
        using var c = Open();
        using var cmd = Cmd(c, "UPDATE sales SET staff_guid=@p1, staff_name=@p2, shift_guid=@p3 WHERE guid=@p0",
            saleGuid, staff?.Guid ?? string.Empty, staff?.Name ?? string.Empty, shiftGuid ?? string.Empty);
        cmd.ExecuteNonQuery();
    }

    // ---------- shifts ----------

    private static ShiftRecord ReadShift(SqliteDataReader r) => new(
        r.GetString(0), r.GetInt64(1), r.GetInt64(2), r.GetString(3), r.GetDouble(4),
        r.IsDBNull(5) ? null : r.GetInt64(5), r.IsDBNull(6) ? null : r.GetString(6),
        r.IsDBNull(7) ? null : r.GetDouble(7), r.IsDBNull(8) ? null : r.GetDouble(8), r.GetString(9));

    private const string ShiftCols = "guid,number,opened_at,opened_by_name,opening_cash,closed_at,closed_by_name,counted_cash,expected_cash,note";

    public ShiftRecord? GetOpenShift()
    {
        using var c = Open();
        using var cmd = Cmd(c, $"SELECT {ShiftCols} FROM shifts WHERE closed_at IS NULL ORDER BY opened_at DESC LIMIT 1");
        using var r = cmd.ExecuteReader();
        return r.Read() ? ReadShift(r) : null;
    }

    public ShiftRecord? GetShift(string guid)
    {
        using var c = Open();
        using var cmd = Cmd(c, $"SELECT {ShiftCols} FROM shifts WHERE guid=@p0", guid);
        using var r = cmd.ExecuteReader();
        return r.Read() ? ReadShift(r) : null;
    }

    public List<ShiftRecord> GetRecentShifts(int limit = 60)
    {
        var list = new List<ShiftRecord>();
        using var c = Open();
        using var cmd = Cmd(c, $"SELECT {ShiftCols} FROM shifts ORDER BY opened_at DESC LIMIT @p0", limit);
        using var r = cmd.ExecuteReader();
        while (r.Read()) list.Add(ReadShift(r));
        return list;
    }

    public ShiftRecord OpenShift(StaffMember? by, double openingCash, long? at = null)
    {
        if (!double.IsFinite(openingCash) || openingCash < 0) throw new ArgumentOutOfRangeException(nameof(openingCash));
        var existing = GetOpenShift();
        if (existing != null) return existing;
        var now = at ?? DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        var guid = System.Guid.NewGuid().ToString("D");
        using var c = Open();
        using var tx = c.BeginTransaction();
        long number;
        using (var n = Cmd(c, "SELECT COALESCE(MAX(number),0)+1 FROM shifts")) { n.Transaction = tx; number = Convert.ToInt64(n.ExecuteScalar()); }
        using (var ins = Cmd(c, "INSERT INTO shifts(guid,number,opened_at,opened_by_guid,opened_by_name,opening_cash) VALUES(@p0,@p1,@p2,@p3,@p4,@p5)",
                   guid, number, now, by?.Guid ?? string.Empty, by?.Name ?? string.Empty, Math.Round(openingCash, 2)))
        { ins.Transaction = tx; ins.ExecuteNonQuery(); }
        tx.Commit();
        return GetShift(guid)!;
    }

    public void AddMovement(string shiftGuid, bool payIn, double amount, string reason, StaffMember? by, long? at = null)
    {
        if (!double.IsFinite(amount) || amount <= 0) throw new ArgumentOutOfRangeException(nameof(amount));
        using var c = Open();
        using var cmd = Cmd(c, "INSERT INTO cash_movements(guid,shift_guid,kind,amount,reason,staff_guid,staff_name,created_at) VALUES(@p0,@p1,@p2,@p3,@p4,@p5,@p6,@p7)",
            System.Guid.NewGuid().ToString("D"), shiftGuid, payIn ? "in" : "out", Math.Round(amount, 2), (reason ?? string.Empty).Trim(),
            by?.Guid ?? string.Empty, by?.Name ?? string.Empty, at ?? DateTimeOffset.UtcNow.ToUnixTimeMilliseconds());
        cmd.ExecuteNonQuery();
    }

    /// <summary>Closes the shift with the counted cash and stores the expected amount at that moment.</summary>
    public ShiftSummary CloseShift(string shiftGuid, double countedCash, StaffMember? by, string note, long? at = null)
    {
        if (!double.IsFinite(countedCash) || countedCash < 0) throw new ArgumentOutOfRangeException(nameof(countedCash));
        var now = at ?? DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
        var summary = BuildSummary(shiftGuid, now);
        using (var c = Open())
        using (var cmd = Cmd(c, "UPDATE shifts SET closed_at=@p1, closed_by_guid=@p2, closed_by_name=@p3, counted_cash=@p4, expected_cash=@p5, note=@p6 WHERE guid=@p0 AND closed_at IS NULL",
                   shiftGuid, now, by?.Guid ?? string.Empty, by?.Name ?? string.Empty, Math.Round(countedCash, 2), summary.ExpectedCash, (note ?? string.Empty).Trim()))
            cmd.ExecuteNonQuery();
        return BuildSummary(shiftGuid, now);
    }

    /// <summary>
    /// Totals for a shift. An open shift is summarised up to <paramref name="until"/> (default: now).
    /// Sales, returns and credit payments are counted by time: one register, one open shift at a time.
    /// </summary>
    public ShiftSummary BuildSummary(string shiftGuid, long? until = null)
    {
        var shift = GetShift(shiftGuid) ?? throw new InvalidOperationException("Shift not found.");
        long from = shift.OpenedAt;
        long to = shift.ClosedAt ?? until ?? DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

        using var c = Open();
        int count; double gross, cash, card;
        using (var cmd = Cmd(c, "SELECT COUNT(*), COALESCE(SUM(total_amount),0), COALESCE(SUM(cash_amount),0), COALESCE(SUM(card_amount),0) FROM sales WHERE created_at>=@p0 AND created_at<=@p1", from, to))
        using (var r = cmd.ExecuteReader())
        {
            r.Read();
            count = r.GetInt32(0); gross = r.GetDouble(1); cash = r.GetDouble(2); card = r.GetDouble(3);
        }

        double cashRefunds = 0, cardRefunds = 0;
        if (TableExists(c, "returns"))
        {
            using var cmd = Cmd(c, "SELECT COALESCE(SUM(cash_refund),0), COALESCE(SUM(card_refund),0) FROM returns WHERE created_at>=@p0 AND created_at<=@p1", from, to);
            using var r = cmd.ExecuteReader();
            r.Read(); cashRefunds = r.GetDouble(0); cardRefunds = r.GetDouble(1);
        }

        // Credit (customer debt) payments. Return offsets mirror the returns table and sale_open carries no cash.
        double debtCash = 0, debtCard = 0;
        if (TableExists(c, "debt_events"))
        {
            using var cmd = Cmd(c, "SELECT COALESCE(SUM(cash_minor),0), COALESCE(SUM(card_minor),0) FROM debt_events WHERE kind IN ('payment','payment_reversal','credit_refund') AND occurred_at>=@p0 AND occurred_at<=@p1", from, to);
            using var r = cmd.ExecuteReader();
            r.Read(); debtCash = r.GetInt64(0) / 100.0; debtCard = r.GetInt64(1) / 100.0;
        }

        var moves = new List<CashMovement>();
        using (var cmd = Cmd(c, "SELECT guid,shift_guid,kind,amount,reason,staff_name,created_at FROM cash_movements WHERE shift_guid=@p0 ORDER BY created_at", shiftGuid))
        using (var r = cmd.ExecuteReader())
            while (r.Read()) moves.Add(new CashMovement(r.GetString(0), r.GetString(1), r.GetString(2) == "in", r.GetDouble(3), r.GetString(4), r.GetString(5), r.GetInt64(6)));

        double payIn = 0, payOut = 0;
        foreach (var m in moves) { if (m.IsPayIn) payIn += m.Amount; else payOut += m.Amount; }

        return new ShiftSummary
        {
            Shift = shift, PeriodEnd = to, SalesCount = count,
            GrossSales = R(gross), CashSales = R(cash), CardSales = R(card), CreditSales = R(Math.Max(0, gross - cash - card)),
            CashRefunds = R(cashRefunds), CardRefunds = R(cardRefunds),
            CreditPaymentsCash = R(debtCash), CreditPaymentsCard = R(debtCard),
            PayIns = R(payIn), PayOuts = R(payOut), Movements = moves
        };
    }

    private static double R(double v) => Math.Round(v, 2);

    private static bool TableExists(SqliteConnection c, string name)
    {
        using var cmd = Cmd(c, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name=@p0", name);
        return Convert.ToInt64(cmd.ExecuteScalar()) > 0;
    }
}
