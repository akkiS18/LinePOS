using System;
using System.Globalization;
using System.Windows.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>Stored dates are "yyyy-MM-dd"; show them as "28 Nov 2026".</summary>
    public sealed class IsoDateConverter : IValueConverter
    {
        public static string Format(string? iso)
        {
            if (string.IsNullOrWhiteSpace(iso)) return string.Empty;
            return DateTime.TryParseExact(iso.Trim(), "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out var d)
                ? d.ToString("d MMM yyyy", CultureInfo.GetCultureInfo("en-US"))
                : iso;
        }

        public object? Convert(object? value, Type targetType, object? parameter, CultureInfo culture) =>
            value is string s && !string.IsNullOrWhiteSpace(s) ? Format(s) : value;

        public object ConvertBack(object value, Type targetType, object? parameter, CultureInfo culture) => Binding.DoNothing;
    }
}
