using System;
using System.ComponentModel;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using PosElectro.Desktop.ViewModels;

namespace PosElectro.Desktop
{
    public partial class MainWindow : Window
    {
        private readonly MainViewModel _viewModel;
        private const int WM_MOUSEHWHEEL = 0x020E;

        public MainWindow()
        {
            InitializeComponent();
            Services.WindowStyleHelper.ApplyDarkTheme(this);
            _viewModel = new MainViewModel();
            if (Data.DatabaseContext.IsTestEnvironment)
            {
                Title = "[TEST] " + Title;
            }
            _viewModel.PropertyChanged += ViewModel_PropertyChanged;
            DataContext = _viewModel;
            ContentRendered += (_, _) =>
            {
                // First run: the store currency must be chosen before the first sale.
                if (!Services.StoreCurrency.Current.IsConfigured && !Data.DatabaseContext.IsTestEnvironment)
                    _viewModel.OpenStoreSetup(firstRun: true);
                // Staff sign-in (only when the owner turned it on)
                if (Staff.StaffSession.Current.IsStaffMode && !Staff.StaffSession.Current.ShowSignIn(this)) Close();
            };
        }

        // Menyuni ⚙ tugmasining o'ng chetiga tekislaydi (Windows'ning "menyu tekislash" sozlamasidan qat'i nazar)
        private System.Windows.Controls.Primitives.CustomPopupPlacement[] SettingsPopup_Placement(Size popupSize, Size targetSize, Point offset)
        {
            return new[]
            {
                new System.Windows.Controls.Primitives.CustomPopupPlacement(
                    new Point(targetSize.Width - popupSize.Width + 24, targetSize.Height - 4),
                    System.Windows.Controls.Primitives.PopupPrimaryAxis.None)
            };
        }

        /// <summary>Shift chip menu: open, pay in/out, report so far, close.</summary>
        private void ShiftChip_Click(object sender, RoutedEventArgs e)
        {
            if (sender is not Button b) return;
            var s = Staff.StaffSession.Current;
            var menu = new ContextMenu { PlacementTarget = b, Placement = System.Windows.Controls.Primitives.PlacementMode.Bottom };
            MenuItem Item(string text, System.Windows.Input.ICommand cmd) => new() { Header = text, Command = cmd, FontSize = 14, Padding = new Thickness(6, 6, 18, 6) };
            if (!s.HasOpenShift) menu.Items.Add(Item("Open shift...", _viewModel.OpenShiftCommand));
            else
            {
                menu.Items.Add(Item("Pay in / pay out...", _viewModel.PayInOutCommand));
                menu.Items.Add(Item("Shift so far (X-report)", _viewModel.ShiftReportCommand));
                menu.Items.Add(new Separator());
                menu.Items.Add(Item("Close shift...", _viewModel.CloseShiftCommand));
            }
            menu.IsOpen = true;
        }

        private void SettingsMenuItem_Click(object sender, RoutedEventArgs e)
        {
            SettingsToggle.IsChecked = false;
        }

        private void ViewModel_PropertyChanged(object? sender, PropertyChangedEventArgs e)
        {
        }

        /// <summary>Karta solig'i oynasidagi tayyor foiz tugmalari: maydonga qiymat yozadi (saqlash — "Saqlash" tugmasida).</summary>
        private void CardTaxPreset_Click(object sender, RoutedEventArgs e)
        {
            if (sender is Button b && b.Tag is string v) _viewModel.CardTaxRateInput = v;
        }

        private void Window_Activated(object? sender, EventArgs e)
        {
            // LinePOS: the keyboard layout is the user's own choice (QWERTZ, AZERTY, ...) — never force en-US.
        }

        private void Window_PreviewTextInput(object sender, TextCompositionEventArgs e)
        {
            // Faqat shtrix-kod maydonida: ruscha harf (masalan 'Ф') kelsa inglizcha ekvivalentiga ('A') almashtiramiz.
            // Qidiruv maydonlari buni SmartSearchHelper orqali o'zi hal qiladi, nom/izoh maydonlarida esa
            // kirill harflari yozilishi kerak — ilgari ular ham buzilib ketardi.
            if (Keyboard.FocusedElement is TextBox tb && Services.KeyboardLayoutHelper.GetIsScannerField(tb))
            {
                var original = e.Text;
                var converted = Services.KeyboardLayoutHelper.ConvertRuToEn(original);
                if (converted != original)
                {
                    int caret = tb.CaretIndex;
                    tb.SelectedText = converted;
                    tb.CaretIndex = caret + converted.Length;
                    e.Handled = true;
                }
            }
        }

        protected override void OnSourceInitialized(EventArgs e)
        {
            base.OnSourceInitialized(e);
            if (PresentationSource.FromVisual(this) is HwndSource source)
            {
                source.AddHook(WndProc);
            }
        }

        private IntPtr WndProc(IntPtr hwnd, int msg, IntPtr wParam, IntPtr lParam, ref bool handled)
        {
            if (msg == WM_MOUSEHWHEEL)
            {
                short delta = (short)((wParam.ToInt64() >> 16) & 0xFFFF);
                var pos = Mouse.GetPosition(this);
                var hit = InputHitTest(pos) as DependencyObject;
                var sv = FindParentScrollViewer(hit);
                if (sv != null && sv.HorizontalScrollBarVisibility != ScrollBarVisibility.Disabled)
                {
                    sv.ScrollToHorizontalOffset(sv.HorizontalOffset + delta);
                    handled = true;
                }
            }
            return IntPtr.Zero;
        }

        private static ScrollViewer? FindParentScrollViewer(DependencyObject? obj)
        {
            while (obj != null)
            {
                if (obj is ScrollViewer sv) return sv;
                obj = VisualTreeHelper.GetParent(obj);
            }
            return null;
        }

        private void Window_PreviewKeyDown(object sender, KeyEventArgs e)
        {
            // 0. Global rasm ko'rish (Lightbox)
            if (_viewModel.IsImagePreviewOpen)
            {
                if (e.Key == Key.Escape || e.Key == Key.Enter)
                {
                    _viewModel.CloseImagePreviewCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
            }

            if (_viewModel.IsContactModalOpen)
            {
                if (e.Key == Key.Escape || e.Key == Key.Enter)
                {
                    _viewModel.CloseContactModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
            }

            if (_viewModel.IsCardTaxModalOpen)
            {
                if (e.Key == Key.Escape)
                {
                    _viewModel.CloseCardTaxModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
                else if (e.Key == Key.Enter)
                {
                    _viewModel.SaveCardTaxCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
            }

            // Skaner apparat savatga qo'shishi FAQAT KASSA oynasida bo'lgandagina ishlasin!
            // Ombor yoki boshqa ekranda bo'lganda klaviatura kabi faol maydonga yoziladi.
            if (_viewModel.CurrentView == _viewModel.CashierVM)
            {
                var isTextInput = Keyboard.FocusedElement is TextBox || Keyboard.FocusedElement is PasswordBox;

                // Agar foydalanuvchi biror matn maydonida (masalan SearchBox) yozayotgan bo'lsa,
                // skaner xizmati hodisani ushlab qolmasligi va harflar yutilib ketmasligi uchun o'tkazib yuboramiz.
                if (!isTextInput)
                {
                    _viewModel.ScannerService.HandlePreviewKeyDown(e);
                }

                if (!e.Handled && _viewModel.CashierVM != null)
                {
                    var cvm = _viewModel.CashierVM;
                    if (!cvm.IsPaymentModalOpen && !cvm.IsEditModalOpen && !cvm.IsUnrecognizedBarcodeModalOpen && !cvm.IsHoldModalOpen && !cvm.IsBrakModalOpen && cvm.HasCartItems)
                    {
                        var key = e.Key == Key.System ? e.SystemKey : e.Key;
                        
                        // Space = Naqd to'lash (F8 kabi). Kassada qidiruv maydoni doim fokusda turadi, shuning uchun
                        // maydon BO'SH bo'lsa ham Space to'lovni ochadi. Maydonda matn bo'lsa probel odatdagidek yoziladi
                        // ("kabel vvg" kabi ikki so'zli qidiruv buzilmasin).
                        if (key == Key.Space)
                        {
                            if (!Views.CashierView.SpaceShouldPay(Keyboard.FocusedElement))
                            {
                                return;
                            }
                            e.Handled = true;          // ushlab turilgan Space ham maydonga yozilmasin
                            if (!e.IsRepeat) cvm.OpenPaymentModal(0);
                            return;
                        }

                        if (key == Key.F8)
                        {
                            cvm.OpenPaymentModal(0);
                            e.Handled = true;
                            return;
                        }
                        if (key == Key.F9)
                        {
                            cvm.OpenPaymentModal(1);
                            e.Handled = true;
                            return;
                        }
                        if (key == Key.F10)
                        {
                            cvm.OpenPaymentModal(2);
                            e.Handled = true;
                            return;
                        }
                    }
                }
            }
        }

        protected override void OnClosing(CancelEventArgs e)
        {
            base.OnClosing(e);
            _viewModel.SyncServer.Stop();
        }
    }
}
