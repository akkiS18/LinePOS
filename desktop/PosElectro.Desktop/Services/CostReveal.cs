using System;
using System.ComponentModel;
using System.Globalization;
using System.Windows.Data;
using System.Windows.Threading;
using PosElectro.Desktop.Models;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Kassada yashirin tannarx: ekranda hech qanday tugma yo'q, faqat F12 bosilganda tovar plitkasi, ro'yxat
    /// va savat qatorida narx ostida kichik kulrang "T: …" chiqadi. Yana F12, 30 soniya o'tishi yoki to'lov oynasi
    /// ochilishi uni yashiradi (xaridor ekranga qaraganda ko'rinib qolmasin).
    /// Admin PIN yoqilgan bo'lsa, qulf ochiq bo'lmaguncha PIN so'raladi.
    /// XAML: Visibility="{Binding IsOn, Source={x:Static services:CostReveal.Current}, Converter=...}"
    /// </summary>
    public sealed class CostReveal : INotifyPropertyChanged
    {
        public static CostReveal Current { get; } = new CostReveal();
        // Xossa, maydon emas: statik maydon Current'dan keyin e'lon qilinsa, konstruktorda hali 0 bo'ladi
        // va taymer tannarxni darhol yopib qo'yadi.
        public static TimeSpan AutoHide => TimeSpan.FromSeconds(30);

        private readonly DispatcherTimer _timer;
        private bool _isOn;
        private double _usdRate;

        public event PropertyChangedEventHandler? PropertyChanged;

        private CostReveal()
        {
            _timer = new DispatcherTimer { Interval = AutoHide };
            _timer.Tick += (_, _) => Hide();
            AdminGate.Current.Changed += () => { if (!AdminGate.Current.CanSeeSecrets) Hide(); };
        }

        public bool IsOn => _isOn;

        /// <summary>USD tannarxni so'mga aylantirish uchun (ko'rsatilgan paytdagi kurs).</summary>
        public double UsdRate
        {
            get => _usdRate;
            private set { _usdRate = value; PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(UsdRate))); }
        }

        public void Toggle(double usdRate)
        {
            if (_isOn) { Hide(); return; }
            if (!AdminGate.Current.EnsureUnlocked("Tannarxni ko'rish uchun Admin PIN kerak.")) return;
            UsdRate = usdRate;
            _isOn = true;
            _timer.Stop();
            _timer.Start();
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(IsOn)));
        }

        public void Hide()
        {
            _timer.Stop();
            if (!_isOn) return;
            _isOn = false;
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(IsOn)));
        }

        /// <summary>"T: 150 000" yoki USD bo'lsa "T: $12.50 · 150 000".</summary>
        public static string Format(Product? p, double usdRate)
        {
            if (p == null) return string.Empty;
            var uz = CultureInfo.CurrentCulture; // boshqa narxlar bilan bir xil format
            if (string.Equals(p.CostCurrency, "USD", StringComparison.OrdinalIgnoreCase))
                return usdRate > 0
                    ? $"T: ${p.CostPrice.ToString("N2", CultureInfo.InvariantCulture)} · {(p.CostPrice * usdRate).ToString("N0", uz)}"
                    : $"T: ${p.CostPrice.ToString("N2", CultureInfo.InvariantCulture)}";
            return $"T: {p.CostPrice.ToString("N0", uz)}";
        }
    }

    /// <summary>MultiBinding: [0] Product, [1] CostReveal.UsdRate → "T: …".</summary>
    public sealed class CostHintConverter : IMultiValueConverter
    {
        public object Convert(object[] values, Type targetType, object parameter, CultureInfo culture)
            => CostReveal.Format(values.Length > 0 ? values[0] as Product : null,
                                 values.Length > 1 && values[1] is double r ? r : 0);

        public object[] ConvertBack(object value, Type[] targetTypes, object parameter, CultureInfo culture)
            => throw new NotSupportedException();
    }
}
