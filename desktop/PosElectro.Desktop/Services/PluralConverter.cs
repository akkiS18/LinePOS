using System;
using System.Globalization;
using System.Windows.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>XAML: {Binding Count, Converter={StaticResource Plural}, ConverterParameter=product} → "1 product" / "5 products".</summary>
    public sealed class PluralConverter : IValueConverter
    {
        public object Convert(object value, Type targetType, object? parameter, CultureInfo culture)
        {
            double n;
            try { n = System.Convert.ToDouble(value ?? 0, CultureInfo.InvariantCulture); }
            catch { return value?.ToString() ?? string.Empty; }
            return Cur.P(n, parameter as string ?? "item");
        }

        public object ConvertBack(object value, Type targetType, object? parameter, CultureInfo culture) => Binding.DoNothing;
    }
}
