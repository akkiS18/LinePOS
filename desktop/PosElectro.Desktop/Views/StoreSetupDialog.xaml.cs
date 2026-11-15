using System;
using System.Globalization;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using PosElectro.Desktop.Services;

namespace PosElectro.Desktop.Views
{
    /// <summary>
    /// First-run store setup (and Settings → Store setup): currency, receipt header, sales tax / VAT.
    /// On first run there is no Cancel: a currency must be chosen before selling.
    /// </summary>
    public partial class StoreSetupDialog : Window
    {
        private readonly bool _firstRun;
        private readonly string _initialCurrency;

        public StoreSetupDialog(bool firstRun)
        {
            InitializeComponent();
            _firstRun = firstRun;

            CmbCurrency.ItemsSource = StoreCurrency.All;
            var current = StoreCurrency.Current.IsConfigured
                ? StoreCurrency.Current.Info
                : StoreCurrency.Find(GuessCurrencyCode()) ?? StoreCurrency.All[0];
            _initialCurrency = StoreCurrency.Current.IsConfigured ? StoreCurrency.Current.Code : string.Empty;
            CmbCurrency.SelectedItem = current;

            var profile = StoreProfile.Current;
            TxtStoreName.Text = profile.StoreName;
            TxtAddress.Text = profile.Address;
            TxtTaxName.Text = profile.TaxName;
            TxtTaxRate.Text = profile.TaxRate.ToString("0.###", CultureInfo.InvariantCulture);

            if (!firstRun)
            {
                TxtTitle.Text = "Store setup";
                TxtSubtitle.Text = "Currency, receipt header and sales tax.";
                TxtSave.Text = "Save";
            }
            else
            {
                BtnCancel.Visibility = Visibility.Collapsed;
                Grid.SetColumn(BtnSave, 0);
                Grid.SetColumnSpan(BtnSave, 3);
            }

            Loaded += (_, _) =>
            {
                if (Owner != null && Owner.IsLoaded)
                {
                    SizeToContent = SizeToContent.Manual;
                    if (Owner.WindowState == WindowState.Maximized)
                    {
                        Left = Owner.Left; Top = Owner.Top;
                        WindowState = WindowState.Maximized;
                    }
                    else if (Owner.ActualWidth > ActualWidth && Owner.ActualHeight > ActualHeight)
                    {
                        Left = Owner.Left; Top = Owner.Top;
                        Width = Owner.ActualWidth; Height = Owner.ActualHeight;
                    }
                }
                TxtStoreName.Focus();
            };
        }

        /// <summary>Pre-selects the currency of the PC's region (falls back to USD).</summary>
        private static string GuessCurrencyCode()
        {
            try { return new RegionInfo(CultureInfo.InstalledUICulture.Name).ISOCurrencySymbol; }
            catch { return "USD"; }
        }

        private void CmbCurrency_SelectionChanged(object sender, SelectionChangedEventArgs e)
        {
            if (CmbCurrency.SelectedItem is not CurrencyInfo c) return;
            var example = StoreCurrency.FormatMoney(1234.5, c);
            TxtCurrencyHint.Text = !string.IsNullOrEmpty(_initialCurrency) && c.Code != _initialCurrency
                ? $"Example: {example}. Changing the currency does not convert prices you already entered."
                : $"Example: {example}. All prices, receipts and reports use this currency.";
        }

        private void BtnSave_Click(object sender, RoutedEventArgs e)
        {
            if (CmbCurrency.SelectedItem is not CurrencyInfo currency)
            {
                ShowError("Choose a currency.");
                return;
            }
            var rateText = Cur.Clean(TxtTaxRate.Text);
            if (string.IsNullOrEmpty(rateText)) rateText = "0";
            if (!double.TryParse(rateText, NumberStyles.Float, CultureInfo.InvariantCulture, out var rate) || rate < 0 || rate >= 100)
            {
                ShowError("Enter a tax rate from 0 to 99.99 (for example 8.25).");
                return;
            }

            StoreCurrency.Current.Set(currency.Code);
            StoreProfile.Current.Save(TxtStoreName.Text, TxtAddress.Text, TxtTaxName.Text, rate);
            DialogResult = true;
        }

        private void BtnCancel_Click(object sender, RoutedEventArgs e)
        {
            if (_firstRun) return;
            DialogResult = false;
        }

        private void Window_PreviewKeyDown(object sender, KeyEventArgs e)
        {
            if (e.Key == Key.Escape)
            {
                e.Handled = true;
                if (!_firstRun) DialogResult = false;
            }
        }

        private void ShowError(string message)
        {
            TxtError.Text = message;
            TxtError.Visibility = Visibility.Visible;
        }
    }
}
