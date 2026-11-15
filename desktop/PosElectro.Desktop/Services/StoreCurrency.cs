using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Globalization;
using System.Linq;
using System.Windows.Data;
using PosElectro.Desktop.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>One currency the shop sells in (LinePOS uses a single store currency — no exchange rates).</summary>
    public sealed record CurrencyInfo(string Code, string Symbol, string Name, int Decimals, bool SymbolAfter)
    {
        public string Display => $"{Name} ({Symbol})";
    }

    /// <summary>
    /// LinePOS store currency. Chosen on first run, saved in app_settings ("store_currency").
    /// Numbers use one fixed format everywhere (1,234.56) so typed and printed amounts never disagree.
    /// </summary>
    public sealed class StoreCurrency : INotifyPropertyChanged
    {
        public const string SettingKey = "store_currency";
        public static readonly CultureInfo NumberCulture = CultureInfo.GetCultureInfo("en-US");

        public static IReadOnlyList<CurrencyInfo> All { get; } = new List<CurrencyInfo>
        {
            new("USD", "$", "US Dollar", 2, false),
            new("EUR", "€", "Euro", 2, false),
            new("GBP", "£", "British Pound", 2, false),
            new("CAD", "CA$", "Canadian Dollar", 2, false),
            new("AUD", "A$", "Australian Dollar", 2, false),
            new("NZD", "NZ$", "New Zealand Dollar", 2, false),
            new("CHF", "CHF", "Swiss Franc", 2, false),
            new("SEK", "kr", "Swedish Krona", 2, true),
            new("NOK", "kr", "Norwegian Krone", 2, true),
            new("DKK", "kr", "Danish Krone", 2, true),
            new("PLN", "zł", "Polish Złoty", 2, true),
            new("CZK", "Kč", "Czech Koruna", 2, true),
            new("HUF", "Ft", "Hungarian Forint", 0, true),
            new("RON", "lei", "Romanian Leu", 2, true),
            new("TRY", "₺", "Turkish Lira", 2, false),
            new("AED", "AED", "UAE Dirham", 2, false),
            new("SAR", "SAR", "Saudi Riyal", 2, false),
            new("INR", "₹", "Indian Rupee", 2, false),
            new("PKR", "Rs", "Pakistani Rupee", 0, false),
            new("ZAR", "R", "South African Rand", 2, false),
            new("NGN", "₦", "Nigerian Naira", 2, false),
            new("KES", "KSh", "Kenyan Shilling", 0, false),
            new("EGP", "E£", "Egyptian Pound", 2, false),
            new("MXN", "MX$", "Mexican Peso", 2, false),
            new("BRL", "R$", "Brazilian Real", 2, false),
            new("SGD", "S$", "Singapore Dollar", 2, false),
            new("HKD", "HK$", "Hong Kong Dollar", 2, false),
            new("MYR", "RM", "Malaysian Ringgit", 2, false),
            new("PHP", "₱", "Philippine Peso", 2, false),
            new("IDR", "Rp", "Indonesian Rupiah", 0, false),
            new("JPY", "¥", "Japanese Yen", 0, false),
            new("KRW", "₩", "South Korean Won", 0, false),
        };

        public static StoreCurrency Current { get; } = new();

        private DatabaseContext? _db;
        private CurrencyInfo _info = All[0];

        public CurrencyInfo Info => _info;
        public string Code => _info.Code;
        public string Symbol => _info.Symbol;
        public int Decimals => _info.Decimals;

        /// <summary>True once the owner picked a currency (first-run setup done).</summary>
        public bool IsConfigured { get; private set; }

        public event PropertyChangedEventHandler? PropertyChanged;

        public void Initialize(DatabaseContext db)
        {
            _db = db;
            string saved = "";
            try { saved = db.GetSetting(SettingKey, ""); } catch { }
            IsConfigured = !string.IsNullOrWhiteSpace(saved);
            _info = Find(saved) ?? All[0];
            Raise();
        }

        public void Set(string code)
        {
            _info = Find(code) ?? _info;
            IsConfigured = true;
            try { _db?.SetSetting(SettingKey, _info.Code); } catch { }
            Raise();
        }

        public static CurrencyInfo? Find(string? code) =>
            All.FirstOrDefault(c => string.Equals(c.Code, code?.Trim(), StringComparison.OrdinalIgnoreCase));

        /// <summary>"1,234.56" (no symbol) in the store currency's precision.</summary>
        public string Number(double amount) => FormatNumber(amount, Decimals);

        /// <summary>"$1,234.56" / "1,234.56 kr".</summary>
        public string Format(double amount) => FormatMoney(amount, _info);

        public static string FormatNumber(double amount, int decimals) =>
            amount.ToString("N" + decimals, NumberCulture);

        public static string FormatMoney(double amount, CurrencyInfo info)
        {
            var negative = amount < 0;
            var number = FormatNumber(Math.Abs(amount), info.Decimals);
            var text = info.SymbolAfter ? $"{number} {info.Symbol}" : info.Symbol + number;
            return negative ? "−" + text : text;
        }

        /// <summary>Rounds an amount to the currency precision (cents, or whole units for JPY etc.).</summary>
        public double Round(double amount) =>
            (double)Math.Round((decimal)amount, Decimals, MidpointRounding.AwayFromZero);

        /// <summary>Text for an input box: "8.99" / "1250" (no grouping, invariant dot, currency precision).</summary>
        public string Input(double amount) =>
            Round(amount).ToString(Decimals == 0 ? "0" : "0.##", CultureInfo.InvariantCulture);

        /// <summary>Half of the smallest unit: amounts closer than this are treated as equal.</summary>
        public double Epsilon => Decimals == 0 ? 0.5 : 0.005;

        /// <summary>Banknote steps for the "cash given" quick buttons (5, 10, 20, 50, 100 …).</summary>
        public double[] CashSteps => Decimals == 0
            ? new[] { 500.0, 1000.0, 5000.0, 10000.0 }
            : new[] { 5.0, 10.0, 20.0, 50.0, 100.0 };

        private void Raise()
        {
            // XAML labels use {DynamicResource CurCode} / {DynamicResource CurSymbol}.
            var res = System.Windows.Application.Current?.Resources;
            if (res != null)
            {
                res["CurCode"] = _info.Code;
                res["CurSymbol"] = _info.Symbol;
            }

            foreach (var p in new[] { nameof(Info), nameof(Code), nameof(Symbol), nameof(Decimals), nameof(IsConfigured) })
                PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(p));
        }
    }

    /// <summary>XAML: {Binding Amount, Converter={StaticResource Money}} → "$1,234.56". ConverterParameter="n" → number only.</summary>
    public sealed class MoneyConverter : IValueConverter
    {
        public object Convert(object value, Type targetType, object? parameter, CultureInfo culture)
        {
            double amount;
            try { amount = System.Convert.ToDouble(value ?? 0, CultureInfo.InvariantCulture); }
            catch { return value?.ToString() ?? string.Empty; }
            return (parameter as string) == "n" ? StoreCurrency.Current.Number(amount) : StoreCurrency.Current.Format(amount);
        }

        public object ConvertBack(object value, Type targetType, object? parameter, CultureInfo culture) => Binding.DoNothing;
    }
}
