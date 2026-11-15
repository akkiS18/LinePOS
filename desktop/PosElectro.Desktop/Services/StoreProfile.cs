using System;
using PosElectro.Desktop.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Shop details printed on receipts and the simple sales tax / VAT setting.
    /// Prices are entered tax-inclusive: the tax only shows as a breakdown line on receipts and reports,
    /// so sale, payment, return and customer-balance math is unchanged.
    /// </summary>
    public sealed class StoreProfile
    {
        public const string NameKey = "store_name";
        public const string AddressKey = "store_address";
        public const string TaxNameKey = "store_tax_name";
        public const string TaxRateKey = "store_tax_rate";

        public static StoreProfile Current { get; } = new();

        private DatabaseContext? _db;

        public string StoreName { get; private set; } = string.Empty;
        public string Address { get; private set; } = string.Empty;
        public string TaxName { get; private set; } = "Sales tax";
        public double TaxRate { get; private set; }

        public bool HasTax => TaxRate > 0;

        /// <summary>Receipt header: the shop name, or the product name when none is set.</summary>
        public string HeaderName => string.IsNullOrWhiteSpace(StoreName) ? Edition.ProductName : StoreName.Trim();

        public event EventHandler? Changed;

        public void Initialize(DatabaseContext db)
        {
            _db = db;
            StoreName = Read(NameKey, string.Empty);
            Address = Read(AddressKey, string.Empty);
            var taxName = Read(TaxNameKey, string.Empty);
            TaxName = string.IsNullOrWhiteSpace(taxName) ? "Sales tax" : taxName;
            TaxRate = double.TryParse(Read(TaxRateKey, "0"), System.Globalization.NumberStyles.Any,
                System.Globalization.CultureInfo.InvariantCulture, out var r) ? Math.Clamp(r, 0, 100) : 0;
        }

        public void Save(string storeName, string address, string taxName, double taxRate)
        {
            StoreName = (storeName ?? string.Empty).Trim();
            Address = (address ?? string.Empty).Trim();
            TaxName = string.IsNullOrWhiteSpace(taxName) ? "Sales tax" : taxName.Trim();
            TaxRate = Math.Clamp(Math.Round(taxRate, 3), 0, 100);
            Write(NameKey, StoreName);
            Write(AddressKey, Address);
            Write(TaxNameKey, TaxName);
            Write(TaxRateKey, TaxRate.ToString(System.Globalization.CultureInfo.InvariantCulture));
            Changed?.Invoke(this, EventArgs.Empty);
        }

        /// <summary>Tax contained in a tax-inclusive amount: total × rate / (100 + rate).</summary>
        public double IncludedTax(double grossAmount) =>
            TaxRate <= 0 ? 0 : StoreCurrency.Current.Round(grossAmount * TaxRate / (100.0 + TaxRate));

        /// <summary>"Incl. Sales tax 8.25%"</summary>
        public string TaxLabel => $"Incl. {TaxName} {TaxRate.ToString("0.###", System.Globalization.CultureInfo.InvariantCulture)}%";

        private string Read(string key, string fallback)
        {
            try { return _db?.GetSetting(key, fallback) ?? fallback; } catch { return fallback; }
        }

        private void Write(string key, string value)
        {
            try { _db?.SetSetting(key, value); } catch { }
        }
    }
}
