using System;
using System.IO;
using System.Threading;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Models;
using PosElectro.Desktop.Services;
using PosElectro.Desktop.ViewModels;
using PosElectro.Desktop.Views;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    public sealed class CartScrollAndDiscountTests : IDisposable
    {
        private readonly string _dir = Path.Combine(Path.GetTempPath(), "linepos-cartscroll-" + Guid.NewGuid().ToString("N"));

        public CartScrollAndDiscountTests()
        {
            Directory.CreateDirectory(_dir);
        }

        public void Dispose()
        {
            Microsoft.Data.Sqlite.SqliteConnection.ClearAllPools();
            try { Directory.Delete(_dir, true); } catch { }
        }

        private static void OnSta(Action action)
        {
            Exception? error = null;
            var t = new Thread(() =>
            {
                try { action(); }
                catch (Exception ex) { error = ex; }
            });
            t.SetApartmentState(ApartmentState.STA);
            t.Start();
            t.Join();
            if (error != null) throw new Xunit.Sdk.XunitException(error.ToString());
        }

        [Fact]
        public void Wheel_scroll_steps_smoothly_in_pixels_and_clamps()
        {
            // Pastga 1 qadam (-120 delta) -> +34 px
            Assert.Equal(34.0, CashierView.ComputeCartScrollOffset(0, 400, -120), 3);
            // Tepaga 1 qadam (+120 delta) -> -34 px
            Assert.Equal(66.0, CashierView.ComputeCartScrollOffset(100, 400, 120), 3);
            // Aniq touchpad qadami (-30 delta) -> +8.5 px
            Assert.Equal(8.5, CashierView.ComputeCartScrollOffset(0, 400, -30), 3);
            // Chegaralardan chiqib ketmaydi
            Assert.Equal(0.0, CashierView.ComputeCartScrollOffset(10, 400, 120), 3);
            Assert.Equal(400.0, CashierView.ComputeCartScrollOffset(390, 400, -120), 3);
            // Scroll yo'q bo'lsa 0 qaytaradi
            Assert.Equal(0.0, CashierView.ComputeCartScrollOffset(0, 0, -120), 3);
        }

        [Fact]
        public void HasDiscount_flips_true_when_cart_item_price_is_discounted()
        {
            OnSta(() =>
            {
                var db = new DatabaseContext(Path.Combine(_dir, "cart.db"));
                var product = new Product
                {
                    Name = "Kabel 2x1.5",
                    Category = "Kabel",
                    SellingPrice = 15000,
                    StockQuantity = 20
                };
                db.SaveProduct(product);

                var vm = new CashierViewModel(db, new ProductService(db), new CurrencyService(db));
                vm.AddToCart(product);

                Assert.False(vm.HasDiscount);

                vm.OpenEditModal(vm.CartItems[0]);
                vm.EditPriceText = "12000";
                vm.SaveEditModal();

                Assert.True(vm.HasDiscount);
            });
        }
    }
}
