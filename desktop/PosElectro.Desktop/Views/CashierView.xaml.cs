using System;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using PosElectro.Desktop.ViewModels;

namespace PosElectro.Desktop.Views
{
    public partial class CashierView : UserControl
    {
        public CashierView()
        {
            InitializeComponent();
            DataContextChanged += (_, e) =>
            {
                if (e.OldValue is CashierViewModel oldVm) oldVm.CartItems.CollectionChanged -= CartItems_CollectionChanged;
                if (e.NewValue is CashierViewModel newVm) newVm.CartItems.CollectionChanged += CartItems_CollectionChanged;
            };
        }

        public const double CartWheelStepPixels = 34.0;

        /// <summary>Savat ro'yxatida sichqoncha g'ildiragi bir qadamda qancha piksel siljishini hisoblaydi.</summary>
        public static double ComputeCartScrollOffset(double currentOffset, double scrollableHeight, int wheelDelta, double pixelsPerNotch = CartWheelStepPixels)
        {
            if (scrollableHeight <= 0 || wheelDelta == 0) return Math.Clamp(currentOffset, 0, Math.Max(0, scrollableHeight));
            double step = -(wheelDelta / 120.0) * pixelsPerNotch;
            return Math.Clamp(currentOffset + step, 0, scrollableHeight);
        }

        private static T? FindVisualChild<T>(DependencyObject? parent) where T : DependencyObject
        {
            if (parent == null) return null;
            int count = VisualTreeHelper.GetChildrenCount(parent);
            for (int i = 0; i < count; i++)
            {
                var child = VisualTreeHelper.GetChild(parent, i);
                if (child is T match) return match;
                var nested = FindVisualChild<T>(child);
                if (nested != null) return nested;
            }
            return null;
        }

        private void CartListBox_PreviewMouseWheel(object sender, MouseWheelEventArgs e)
        {
            var sv = FindVisualChild<ScrollViewer>(CartListBox);
            if (sv != null && sv.ScrollableHeight > 0)
            {
                sv.ScrollToVerticalOffset(ComputeCartScrollOffset(sv.VerticalOffset, sv.ScrollableHeight, e.Delta));
                e.Handled = true;
            }
        }

        /// <summary>Yangi qo'shilgan tovar tepaga tushadi — savat ro'yxatini tepaga aylantiramiz.</summary>
        private void CartItems_CollectionChanged(object? sender, System.Collections.Specialized.NotifyCollectionChangedEventArgs e)
        {
            if ((e.Action == System.Collections.Specialized.NotifyCollectionChangedAction.Add
                 || e.Action == System.Collections.Specialized.NotifyCollectionChangedAction.Move)
                && e.NewStartingIndex == 0 && CartListBox.Items.Count > 0)
            {
                Dispatcher.BeginInvoke(new Action(() =>
                {
                    if (CartListBox.Items.Count == 0) return;
                    var sv = FindVisualChild<ScrollViewer>(CartListBox);
                    if (sv != null) sv.ScrollToTop();
                    else CartListBox.ScrollIntoView(CartListBox.Items[0]);
                }), System.Windows.Threading.DispatcherPriority.Background);
            }
        }

        private void ProductList_ScrollChanged(object sender, ScrollChangedEventArgs e)
        {
            // Ro'yxat rejimi: aylantirish chizig'i chiqqanda sarlavha ustunlari qatorlar bilan bir tekisda qolsin
            if (ReferenceEquals(sender, ProductRowsListBox) && e.OriginalSource is ScrollViewer sv)
            {
                double extra = sv.ComputedVerticalScrollBarVisibility == Visibility.Visible ? SystemParameters.VerticalScrollBarWidth : 0;
                ProductRowsHeader.Padding = new Thickness(12, 0, 6 + extra, 0);
            }

            if (e.VerticalChange > 0 && e.VerticalOffset >= e.ExtentHeight - e.ViewportHeight - 120)
            {
                if (DataContext is CashierViewModel vm)
                {
                    vm.LoadNextBatch();
                }
            }
        }

        private void SearchTextBox_KeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm)
            {
                if (vm.IsQuickCustomerModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.SaveQuickCustomerModalCommand.Execute(null);
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CloseQuickCustomerModalCommand.Execute(null);
                        e.Handled = true;
                        return;
                    }
                    return;
                }

                if (vm.IsPaymentModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.ConfirmSale();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.IsPaymentModalOpen = false;
                        e.Handled = true;
                        return;
                    }
                }

                if (vm.IsUnrecognizedBarcodeModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.ConfirmAddUnrecognizedBarcode();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CloseUnrecognizedBarcode();
                        e.Handled = true;
                        return;
                    }
                }

                var searchKey = e.Key == Key.System ? e.SystemKey : e.Key;
                if (!vm.IsPaymentModalOpen && !vm.IsEditModalOpen && !vm.IsUnrecognizedBarcodeModalOpen && !vm.IsHoldModalOpen && !vm.IsBrakModalOpen && vm.HasCartItems)
                {
                    if (searchKey == Key.F8)
                    {
                        vm.OpenPaymentModal(0);
                        e.Handled = true;
                        return;
                    }
                    else if (searchKey == Key.F9)
                    {
                        vm.OpenPaymentModal(1);
                        e.Handled = true;
                        return;
                    }
                    else if (searchKey == Key.F10)
                    {
                        vm.OpenPaymentModal(2);
                        e.Handled = true;
                        return;
                    }
                }

                if (e.Key == Key.Enter)
                {
                    vm.HandleSearchQueryEnter();
                    e.Handled = true;
                }
                else if (e.Key == Key.Escape
                         && !vm.IsPaymentModalOpen && !vm.IsEditModalOpen && !vm.IsUnrecognizedBarcodeModalOpen
                         && !vm.IsHoldModalOpen && !vm.IsBrakModalOpen && !vm.IsQuickCustomerModalOpen
                         && vm.HasSearchQuery)
                {
                    vm.ClearSearchCommand.Execute(null);
                    e.Handled = true;
                }
            }
        }

        private void ClearSearchBtn_Click(object sender, RoutedEventArgs e)
        {
            SearchBox?.Focus();
        }

        private void UnrecognizedBarcodeModal_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (sender is Border border && border.Visibility == Visibility.Visible)
            {
                border.Focus(); // "Qo'shish" tugmasiga fokus bermaymiz: skaner Enter'i uni bosib yuborardi
            }
        }

        private void UnrecognizedBarcodeModal_KeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm && vm.IsUnrecognizedBarcodeModalOpen)
            {
                if (e.Key == Key.Enter)
                {
                    vm.ConfirmAddUnrecognizedBarcode();
                    e.Handled = true;
                }
                else if (e.Key == Key.Escape)
                {
                    vm.CloseUnrecognizedBarcode();
                    e.Handled = true;
                }
            }
        }

        // Maket 1.8: "Boshqa…" chegirma — narx maydoniga o'tib, matnni belgilaydi (faqat fokus)
        private void EditOtherDiscount_Click(object sender, RoutedEventArgs e)
        {
            EditPriceBox?.Focus();
            EditPriceBox?.SelectAll();
        }

        private void EditModal_KeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm && vm.IsEditModalOpen)
            {
                if (e.Key == Key.Enter)
                {
                    vm.SaveEditModal();
                    e.Handled = true;
                }
                else if (e.Key == Key.Escape)
                {
                    vm.CancelEditModal();
                    e.Handled = true;
                }
            }
        }

        private void PaymentModal_KeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm && vm.IsPaymentModalOpen)
            {
                // Agar ustidagi Tezkor mijoz qo'shish modali ochiq bo'lsa, to'lov modali tugmalarni qabul qilmasin!
                if (vm.IsQuickCustomerModalOpen) return;

                if (e.Key == Key.Enter)
                {
                    vm.ConfirmSale();
                    e.Handled = true;
                }
                else if (e.Key == Key.Escape)
                {
                    vm.IsPaymentModalOpen = false;
                    e.Handled = true;
                }
            }
        }

        private void PaymentModal_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (sender is Border border)
            {
                if (border.Visibility == Visibility.Visible)
                {
                    Dispatcher.BeginInvoke(new Action(() =>
                    {
                        PaymentConfirmBtn?.Focus();
                    }), System.Windows.Threading.DispatcherPriority.Input);
                }
                else
                {
                    Dispatcher.BeginInvoke(new Action(() =>
                    {
                        SearchBox?.Focus();
                    }), System.Windows.Threading.DispatcherPriority.Input);
                }
            }
        }

        private void BrakModal_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (sender is Border border)
            {
                if (border.Visibility == Visibility.Visible)
                {
                    Dispatcher.BeginInvoke(new Action(() =>
                    {
                        border.Focus(); // tasdiqlash tugmasiga fokus bermaymiz (tasodifiy Enter/Space)
                    }), System.Windows.Threading.DispatcherPriority.Input);
                }
                else
                {
                    Dispatcher.BeginInvoke(new Action(() =>
                    {
                        SearchBox?.Focus();
                    }), System.Windows.Threading.DispatcherPriority.Input);
                }
            }
        }

        private void HoldModal_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (sender is Border border && border.Visibility == Visibility.Visible)
            {
                Dispatcher.BeginInvoke(new Action(() =>
                {
                    TxtHoldCartName?.Focus();
                    TxtHoldCartName?.SelectAll();
                }), System.Windows.Threading.DispatcherPriority.Input);
            }
        }

        private void HoldModal_KeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm && vm.IsHoldModalOpen)
            {
                if (e.Key == Key.Enter)
                {
                    vm.ConfirmHoldCart();
                    e.Handled = true;
                }
                else if (e.Key == Key.Escape)
                {
                    vm.CloseHoldModal();
                    e.Handled = true;
                }
            }
        }

        private void HeldCartsScrollViewer_PreviewMouseWheel(object sender, MouseWheelEventArgs e)
        {
            if (sender is ScrollViewer sv)
            {
                sv.ScrollToHorizontalOffset(sv.HorizontalOffset - e.Delta);
                e.Handled = true;
            }
        }

        private void HeldCartsScrollLeft_Click(object sender, RoutedEventArgs e)
        {
            HeldCartsScrollViewer.ScrollToHorizontalOffset(HeldCartsScrollViewer.HorizontalOffset - 120);
        }

        private void HeldCartsScrollRight_Click(object sender, RoutedEventArgs e)
        {
            HeldCartsScrollViewer.ScrollToHorizontalOffset(HeldCartsScrollViewer.HorizontalOffset + 120);
        }

        /// <summary>
        /// Kassada Space "Naqd to'lash"ni ochishi kerakmi? Matn maydonida bo'lmasa — ha. Bo'sh matn maydonida ham — ha
        /// (qidiruv maydoni doim fokusda turadi, bo'sh maydonga probel yozishning ma'nosi yo'q).
        /// Maydonda matn bo'lsa — yo'q, probel odatdagidek yoziladi. Parol maydonida hech qachon.
        /// </summary>
        public static bool SpaceShouldPay(object? focused)
        {
            if (focused is PasswordBox) return false;
            if (focused is TextBox tb) return string.IsNullOrEmpty(tb.Text);
            return true;
        }

        private void UserControl_PreviewKeyDown(object sender, KeyEventArgs e)
        {
            if (DataContext is CashierViewModel vm)
            {
                // 0. Shtrix-kod topilmadi oynasi: skanerning Enter/Space'i kassani tovar formasiga olib ketmasin.
                //    Faqat Esc yopadi, "Qo'shish" esa sichqoncha bilan bosiladi.
                if (vm.IsUnrecognizedBarcodeModalOpen)
                {
                    if (e.Key == Key.Enter || e.Key == Key.Space)
                    {
                        e.Handled = true;
                        return;
                    }
                    if (e.Key == Key.Escape)
                    {
                        vm.CloseUnrecognizedBarcode();
                        e.Handled = true;
                        return;
                    }
                }

                // 1. Agar Tezkor mijoz qo'shish modali ochiq bo'lsa (To'lov ustida turgan bo'lsa ham eng birinchi bajariladi!):
                if (vm.IsQuickCustomerModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.SaveQuickCustomerModalCommand.Execute(null);
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CloseQuickCustomerModalCommand.Execute(null);
                        e.Handled = true;
                        return;
                    }
                }

                // 2. Agar To'lov tasdiqlash modali ochiq bo'lsa:
                if (vm.IsPaymentModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.ConfirmSale();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.IsPaymentModalOpen = false;
                        e.Handled = true;
                        return;
                    }
                }

                // 3. Agar Savatni kutishga qo'yish (Hold) modali ochiq bo'lsa:
                if (vm.IsHoldModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.ConfirmHoldCart();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CloseHoldModal();
                        e.Handled = true;
                        return;
                    }
                }

                // 4. Agar Brak tasdiqlash modali ochiq bo'lsa:
                if (vm.IsBrakModalOpen)
                {
                    // Brak faqat tugmani sichqoncha bilan bosib tasdiqlanadi: skaner har skanerdan keyin
                    // Enter yuboradi va tasodifan tovarlar 0 so'mga hisobdan chiqib ketishi mumkin edi.
                    if (e.Key == Key.Enter || e.Key == Key.Y || e.Key == Key.Space)
                    {
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape || e.Key == Key.N)
                    {
                        vm.IsBrakModalOpen = false;
                        e.Handled = true;
                        return;
                    }
                }

                // 3c. Agar Tovar tahrirlash modali ochiq bo'lsa:
                if (vm.IsEditModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.SaveEditModal();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CancelEditModal();
                        e.Handled = true;
                        return;
                    }
                }

                // 3d. Agar Noma'lum shtrix-kod modali ochiq bo'lsa:
                if (vm.IsUnrecognizedBarcodeModalOpen)
                {
                    if (e.Key == Key.Enter)
                    {
                        vm.ConfirmAddUnrecognizedBarcode();
                        e.Handled = true;
                        return;
                    }
                    else if (e.Key == Key.Escape)
                    {
                        vm.CloseUnrecognizedBarcode();
                        e.Handled = true;
                        return;
                    }
                }

                // 4. Asosiy kassa ekranida Esc qidiruvni tozalaydi (fokus qayerda bo'lishidan qat'i nazar)
                if (e.Key == Key.Escape
                    && !vm.IsPaymentModalOpen && !vm.IsEditModalOpen && !vm.IsUnrecognizedBarcodeModalOpen
                    && !vm.IsHoldModalOpen && !vm.IsBrakModalOpen && !vm.IsQuickCustomerModalOpen
                    && vm.HasSearchQuery)
                {
                    vm.ClearSearchCommand.Execute(null);
                    SearchBox?.Focus();
                    e.Handled = true;
                    return;
                }

                // 5. Asosiy kassa ekranida tezkor to'lov tugmalari (Space / F8: Naqd, F9: Karta, F10: Aralash):
                if (!vm.IsPaymentModalOpen && !vm.IsEditModalOpen && !vm.IsUnrecognizedBarcodeModalOpen && !vm.IsHoldModalOpen && !vm.IsBrakModalOpen && vm.HasCartItems)
                {
                    var actualKey = e.Key == Key.System ? e.SystemKey : e.Key;

                    // Space: matn maydonida bo'lmasa yoki maydon bo'sh bo'lsa naqd to'lov (F8 kabi)
                    if (actualKey == Key.Space)
                    {
                        if (SpaceShouldPay(Keyboard.FocusedElement))
                        {
                            e.Handled = true;
                            if (!e.IsRepeat) vm.OpenPaymentModal(0);
                            return;
                        }
                    }
                    else if (actualKey == Key.F8)
                    {
                        vm.OpenPaymentModal(0);
                        e.Handled = true;
                        return;
                    }
                    else if (actualKey == Key.F9)
                    {
                        vm.OpenPaymentModal(1);
                        e.Handled = true;
                        return;
                    }
                    else if (actualKey == Key.F10)
                    {
                        vm.OpenPaymentModal(2);
                        e.Handled = true;
                        return;
                    }
                }

                // Brak oynasi endi faqat savat sarlavhasidagi tugma orqali ochiladi (Backspace yorlig'i olib tashlandi).
            }
        }
    }
}
