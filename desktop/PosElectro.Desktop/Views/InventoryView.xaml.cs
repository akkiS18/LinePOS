using System;
using System.Globalization;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using PosElectro.Desktop.ViewModels;

namespace PosElectro.Desktop.Views
{
    public partial class InventoryView : UserControl
    {
        private static readonly NumberFormatInfo SpaceGroupFormat = new()
        {
            NumberGroupSeparator = " ",
            NumberGroupSizes = new[] { 3 },
            NumberDecimalDigits = 0
        };

        public InventoryView()
        {
            InitializeComponent();
        }

        /// <summary>Modal ochilganda birinchi maydonga fokus (faqat qulaylik).</summary>
        private void FocusWhenShown(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (sender is TextBox tb && tb.IsVisible)
                Dispatcher.BeginInvoke(new Action(() => { tb.Focus(); tb.SelectAll(); }), System.Windows.Threading.DispatcherPriority.Input);
        }

        private void InventoryView_PreviewKeyDown(object sender, System.Windows.Input.KeyEventArgs e)
        {
            if (DataContext is not InventoryViewModel vm) return;

            // 0. Tovarni o'chirish tasdig'i (maket 2.4)
            if (vm.IsDeleteConfirmOpen)
            {
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    vm.CancelDeleteProductCommand.Execute(null);
                    e.Handled = true;
                }
                else if (e.Key == System.Windows.Input.Key.Enter && !(e.OriginalSource is System.Windows.Controls.Button))
                {
                    e.Handled = true;
                }
                return;
            }

            // 1. Yangi ombor qo'shish modali
            if (vm.IsAddWarehouseModalOpen)
            {
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    vm.CloseAddWarehouseModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
                else if (e.Key == System.Windows.Input.Key.Enter)
                {
                    if (vm.SaveNewWarehouseCommand.CanExecute(null))
                    {
                        vm.SaveNewWarehouseCommand.Execute(null);
                        e.Handled = true;
                    }
                    return;
                }
            }

            // 2. Omborlararo o'tkazma (Transfer) modali
            if (vm.IsTransferModalOpen)
            {
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    vm.CloseTransferModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
                else if (e.Key == System.Windows.Input.Key.Enter)
                {
                    if (vm.ExecuteTransferCommand.CanExecute(null))
                    {
                        vm.ExecuteTransferCommand.Execute(null);
                        e.Handled = true;
                    }
                    return;
                }
            }

            // 3. Kategoriya qo'shish modali
            if (vm.IsAddCategoryModalOpen)
            {
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    vm.CloseAddCategoryModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
                else if (e.Key == System.Windows.Input.Key.Enter)
                {
                    if (vm.SaveNewCategoryCommand.CanExecute(null))
                    {
                        vm.SaveNewCategoryCommand.Execute(null);
                        e.Handled = true;
                    }
                    return;
                }
            }

            // 4. Kategoriya tahrirlash modali
            if (vm.IsEditCategoryModalOpen)
            {
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    vm.CloseEditCategoryModalCommand.Execute(null);
                    e.Handled = true;
                    return;
                }
                else if (e.Key == System.Windows.Input.Key.Enter)
                {
                    if (vm.SaveEditCategoryCommand.CanExecute(null))
                    {
                        vm.SaveEditCategoryCommand.Execute(null);
                        e.Handled = true;
                    }
                    return;
                }
            }

            // 5. Tovar qo'shish / tahrirlash formasi
            if (vm.IsAddEditFormVisible)
            {
                // Ctrl+V (rasm qo'yish) — MainWindow.Window_PreviewKeyDown → HandleImagePasteKey: fokus forma ichida bo'lmasa ham ishlaydi.
                if (e.Key == System.Windows.Input.Key.Escape)
                {
                    if (vm.CancelAddEditCommand.CanExecute(null))
                    {
                        vm.CancelAddEditCommand.Execute(null);
                        e.Handled = true;
                    }
                }
                else if (e.Key == System.Windows.Input.Key.Enter)
                {
                    // Agar fokus ko'p qatorli Izoh maydonida bo'lsa, foydalanuvchiga qator tashlashga imkon berish
                    if (System.Windows.Input.Keyboard.FocusedElement is TextBox tb && tb.AcceptsReturn)
                    {
                        return;
                    }

                    if (vm.SaveProductFormCommand.CanExecute(null))
                    {
                        vm.SaveProductFormCommand.Execute(null);
                        e.Handled = true;
                    }
                }
            }
        }

        /// <summary>
        /// Tovar formasi ochiq bo'lganda Ctrl+V: buferda rasm bo'lsa — tovar rasmiga qo'yiladi.
        /// Oyna darajasida chaqiriladi: forma ochilganda klaviatura fokusi ko'pincha forma ichida bo'lmaydi
        /// (bosilgan tugma yashirinadi), shuning uchun avval Ctrl+V faqat "Fayldan tanlash" oynasidan qaytgach ishlardi.
        /// Matn maydonida matn qo'yish avvalgidek ishlaydi.
        /// </summary>
        public static bool HandleImagePasteKey(InventoryViewModel vm, System.Windows.Input.KeyEventArgs e)
        {
            if (!vm.IsAddEditFormVisible || vm.IsAddCategoryModalOpen || vm.IsEditCategoryModalOpen) return false;
            if (e.Key != System.Windows.Input.Key.V
                || (System.Windows.Input.Keyboard.Modifiers & System.Windows.Input.ModifierKeys.Control) == 0) return false;

            if (System.Windows.Input.Keyboard.FocusedElement is TextBox)
            {
                // Matn maydonida: buferda rasm bo'lmagan oddiy matn bo'lsa — matn qo'yiladi.
                var data = Clipboard.GetDataObject();
                if (data != null && data.GetDataPresent(DataFormats.UnicodeText)
                    && Services.PastedImageReader.TextAsImage(data.GetData(DataFormats.UnicodeText) as string) == null
                    && !data.GetDataPresent(DataFormats.Bitmap) && !data.GetDataPresent(DataFormats.FileDrop))
                    return false;
            }
            if (!vm.TryPasteFormImage())
                vm.FormErrorMessage = "Xotirada (bufer) rasm yo'q. Rasmni nusxalab (Copy image), keyin Ctrl+V bosing.";
            e.Handled = true;
            return true;
        }

        /// <summary>Forma ochilganda fokus forma ichiga olinadi (bosilgan tugma yashirinib, fokus hech qayerda qolmasin) — Ctrl+S, Ctrl+V darhol ishlaydi.</summary>
        private void ProductForm_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (e.NewValue is not true) { ImageDropHint.Visibility = Visibility.Collapsed; return; }
            Dispatcher.BeginInvoke(new Action(() =>
            {
                if (ProductForm.IsVisible && !ProductForm.IsKeyboardFocusWithin) ProductForm.Focus();
            }), System.Windows.Threading.DispatcherPriority.Input);
        }

        // Rasmni formaning istalgan joyiga sudrab tashlash mumkin (matn maydonlari ustiga ham — Preview hodisalari).
        private void Form_PreviewDragOver(object sender, DragEventArgs e)
        {
            if (!Services.PastedImageReader.MayContainImage(e.Data)) return; // matn sudralsa — maydon o'zi hal qiladi
            e.Effects = DragDropEffects.Copy;
            ImageDropHint.Visibility = Visibility.Visible;
            e.Handled = true;
        }

        private void Form_PreviewDragLeave(object sender, DragEventArgs e)
        {
            ImageDropHint.Visibility = Visibility.Collapsed;
        }

        private void Form_PreviewDrop(object sender, DragEventArgs e)
        {
            ImageDropHint.Visibility = Visibility.Collapsed;
            if (DataContext is not InventoryViewModel vm || !Services.PastedImageReader.MayContainImage(e.Data)) return;
            if (!vm.SetFormImageFromData(e.Data))
                vm.FormErrorMessage = "Tashlangan narsada rasm topilmadi. Rasmni kompyuterga saqlab, faylni tashlang.";
            e.Handled = true;
        }

        private void PriceTextBox_TextChanged(object sender, TextChangedEventArgs e)
        {
            if (sender is not TextBox tb) return;
            var text = tb.Text;
            if (string.IsNullOrWhiteSpace(text)) return;

            // Barcha bo'shliqlar (\u00A0 non-breaking space, oddiy bo'shliq), vergul va apostroflarni tozalash
            var clean = Regex.Replace(text, @"[\s,\u00A0']", "");
            clean = Regex.Replace(clean, @"[^\d.]", "");

            if (string.IsNullOrEmpty(clean)) return;

            if (clean.Contains('.'))
            {
                var parts = clean.Split('.', 2);
                if (long.TryParse(parts[0], out var intPart))
                {
                    var formatted = $"{intPart.ToString("N0", SpaceGroupFormat)}.{parts[1]}";
                    if (formatted != text)
                    {
                        var caret = tb.CaretIndex;
                        var oldLen = text.Length;
                        tb.Text = formatted;
                        var newLen = formatted.Length;
                        tb.CaretIndex = Math.Max(0, Math.Min(newLen, caret + (newLen - oldLen)));
                    }
                }
            }
            else if (long.TryParse(clean, out var intVal))
            {
                var formatted = intVal.ToString("N0", SpaceGroupFormat);
                if (formatted != text)
                {
                    var caret = tb.CaretIndex;
                    var oldLen = text.Length;
                    tb.Text = formatted;
                    var newLen = formatted.Length;
                    tb.CaretIndex = Math.Max(0, Math.Min(newLen, caret + (newLen - oldLen)));
                }
            }
        }

        // ---- Maket 2.1 / 2.2 (faqat ko'rinish) ----

        // Umumiy ko'rinishdagi qidiruvga yozilsa, ekran tovarlar jadvaliga o'tadi: fokus jadval qidiruviga ko'chadi
        private bool _moveFocusToProductSearch;
        private void OverviewSearch_TextChanged(object sender, TextChangedEventArgs e)
        {
            if (sender is TextBox tb && tb.IsKeyboardFocused && !string.IsNullOrEmpty(tb.Text))
                _moveFocusToProductSearch = true;
        }

        private void ProductSearchBox_IsVisibleChanged(object sender, DependencyPropertyChangedEventArgs e)
        {
            if (e.NewValue is true && _moveFocusToProductSearch)
            {
                _moveFocusToProductSearch = false;
                Dispatcher.BeginInvoke(new Action(() =>
                {
                    ProductSearchBox.Focus();
                    ProductSearchBox.CaretIndex = ProductSearchBox.Text.Length;
                }), System.Windows.Threading.DispatcherPriority.Input);
            }
        }

        // Jadval sarlavhasi aylantirish chizig'i kengligiga moslashadi (ustunlar bir tekis turadi)
        private void ProductRows_ScrollChanged(object sender, ScrollChangedEventArgs e)
        {
            if (e.OriginalSource is ScrollViewer sv)
            {
                double extra = sv.ComputedVerticalScrollBarVisibility == Visibility.Visible ? SystemParameters.VerticalScrollBarWidth : 0;
                ProductTableHeader.Padding = new Thickness(12, 0, 12 + extra, 0);
            }
        }

        // Qatorni 2 marta bosish — tahrirlash (avvalgidek)
        private void ProductRow_MouseLeftButtonDown(object sender, System.Windows.Input.MouseButtonEventArgs e)
        {
            if (e.ClickCount == 2 && sender is FrameworkElement fe && fe.DataContext is PosElectro.Desktop.Models.Product product
                && DataContext is InventoryViewModel vm)
            {
                vm.OpenEditProductCommand.Execute(product);
                e.Handled = true;
            }
        }

        // "Boshqa amallar" menyusidan tanlanganda menyu yopiladi
        private void RowMenuItem_Click(object sender, RoutedEventArgs e)
        {
            DependencyObject? d = sender as DependencyObject;
            while (d != null && d is not System.Windows.Controls.Primitives.Popup)
                d = System.Windows.LogicalTreeHelper.GetParent(d) ?? System.Windows.Media.VisualTreeHelper.GetParent(d);
            if (d is System.Windows.Controls.Primitives.Popup popup) popup.IsOpen = false;
        }

        private void DataGridRow_MouseDoubleClick(object sender, System.Windows.Input.MouseButtonEventArgs e)
        {
            if (sender is DataGridRow row && row.Item is PosElectro.Desktop.Models.Product product && DataContext is InventoryViewModel vm)
            {
                vm.OpenEditProductCommand.Execute(product);
            }
        }

        private void DataGrid_PreviewMouseWheel(object sender, System.Windows.Input.MouseWheelEventArgs e)
        {
            if (System.Windows.Input.Keyboard.Modifiers.HasFlag(System.Windows.Input.ModifierKeys.Shift))
            {
                if (sender is DependencyObject dep)
                {
                    var sv = FindChildScrollViewer(dep);
                    if (sv != null && sv.HorizontalScrollBarVisibility != ScrollBarVisibility.Disabled)
                    {
                        sv.ScrollToHorizontalOffset(sv.HorizontalOffset - e.Delta);
                        e.Handled = true;
                    }
                }
            }
        }

        public static string CapitalizeFirstLetter(string? input)
        {
            if (string.IsNullOrEmpty(input)) return string.Empty;
            for (int i = 0; i < input.Length; i++)
            {
                if (char.IsLetter(input[i]))
                {
                    if (char.IsUpper(input[i])) return input;
                    return input.Substring(0, i) + char.ToUpper(input[i]) + input.Substring(i + 1);
                }
                else if (char.IsDigit(input[i]))
                {
                    // Birinchi belgi raqam bo'lsa (masalan: 2_ombor) o'zgarishsiz qoladi
                    return input;
                }
            }
            return input;
        }

        private void ProductNameTextBox_TextChanged(object sender, TextChangedEventArgs e)
        {
            if (sender is not TextBox tb) return;
            var text = tb.Text;
            if (string.IsNullOrEmpty(text)) return;

            var capitalized = CapitalizeFirstLetter(text);
            if (capitalized != text)
            {
                var caret = tb.CaretIndex;
                tb.Text = capitalized;
                tb.CaretIndex = Math.Min(capitalized.Length, caret);
            }
        }

        private static ScrollViewer? FindChildScrollViewer(DependencyObject? root)
        {
            if (root == null) return null;
            if (root is ScrollViewer sv) return sv;
            for (int i = 0; i < System.Windows.Media.VisualTreeHelper.GetChildrenCount(root); i++)
            {
                var child = System.Windows.Media.VisualTreeHelper.GetChild(root, i);
                var result = FindChildScrollViewer(child);
                if (result != null) return result;
            }
            return null;
        }
    }
}
