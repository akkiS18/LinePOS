using System;
using System.IO;
using System.Linq;
using System.Threading;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Models;
using PosElectro.Desktop.Services;
using PosElectro.Desktop.ViewModels;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    public sealed class ProductImageClipboardTests : IDisposable
    {
        private readonly string _dir = Path.Combine(Path.GetTempPath(), "linepos-imgcopy-" + Guid.NewGuid().ToString("N"));

        public ProductImageClipboardTests()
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

        private string WritePng(string name, int w, int h, byte b, byte g, byte r, byte a, byte? firstAlpha = null)
        {
            int stride = w * 4;
            var px = new byte[stride * h];
            for (int i = 0; i < px.Length; i += 4)
            {
                px[i] = b;
                px[i + 1] = g;
                px[i + 2] = r;
                px[i + 3] = a;
            }
            if (firstAlpha is byte fa) px[3] = fa;

            var src = BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgra32, null, px, stride);
            var enc = new PngBitmapEncoder();
            enc.Frames.Add(BitmapFrame.Create(src));
            var path = Path.Combine(_dir, name);
            using (var fs = File.Create(path)) enc.Save(fs);
            return path;
        }

        private string WriteJpeg(string name, int w, int h, byte b, byte g, byte r, ushort? exifOrientation = null)
        {
            int stride = w * 3;
            var px = new byte[stride * h];
            for (int i = 0; i < px.Length; i += 3)
            {
                px[i] = b;
                px[i + 1] = g;
                px[i + 2] = r;
            }

            var src = BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgr24, null, px, stride);
            BitmapMetadata? md = null;
            if (exifOrientation is ushort ori)
            {
                md = new BitmapMetadata("jpg");
                md.SetQuery("System.Photo.Orientation", ori);
            }

            var enc = new JpegBitmapEncoder { QualityLevel = 92 };
            enc.Frames.Add(BitmapFrame.Create(src, null, md, null));
            var path = Path.Combine(_dir, name);
            using (var fs = File.Create(path)) enc.Save(fs);
            return path;
        }

        private static (byte b, byte g, byte r) ReadPixel(BitmapSource src, int x, int y)
        {
            var bgr = new FormatConvertedBitmap(src, PixelFormats.Bgr32, null, 0);
            var px = new byte[4];
            bgr.CopyPixels(new Int32Rect(x, y, 1, 1), px, 4, 0);
            return (px[0], px[1], px[2]);
        }

        [Fact]
        public void LoadNormalizedBgr24_and_EncodePng_roundtrip_via_PastedImageReader()
        {
            var jpg = WriteJpeg("sample.jpg", 24, 16, 40, 130, 220);

            var normalized = ProductImageClipboard.LoadNormalizedBgr24(jpg);
            Assert.Equal(PixelFormats.Bgr24, normalized.Format);
            Assert.Equal(24, normalized.PixelWidth);
            Assert.Equal(16, normalized.PixelHeight);

            var pngBytes = ProductImageClipboard.EncodePng(normalized);
            var decoded = PastedImageReader.Decode(pngBytes);
            Assert.NotNull(decoded);
            Assert.Equal(24, decoded!.PixelWidth);
            Assert.Equal(16, decoded.PixelHeight);

            var (b, g, r) = ReadPixel(decoded, 12, 8);
            Assert.InRange(b, 25, 55);
            Assert.InRange(g, 115, 145);
            Assert.InRange(r, 205, 235);
        }

        [Fact]
        public void LoadNormalizedBgr24_flattens_true_transparency_on_white()
        {
            // Birinchi piksel shaffof emas (alfa=255), qolganlari to'liq shaffof (alfa=0) -> oq fonga tekislanadi
            var png = WritePng("transparent.png", 12, 12, 10, 20, 30, a: 0, firstAlpha: 255);

            var normalized = ProductImageClipboard.LoadNormalizedBgr24(png);
            var (b, g, r) = ReadPixel(normalized, 6, 6);
            Assert.Equal(255, b);
            Assert.Equal(255, g);
            Assert.Equal(255, r);
        }

        [Fact]
        public void LoadNormalizedBgr24_applies_exif_orientation_rotation()
        {
            // Orientation 6 (90 deg) -> 30x12 rasm 12x30 ko'rinishga buriladi
            var jpg = WriteJpeg("rotated.jpg", 30, 12, 50, 100, 180, exifOrientation: 6);

            var normalized = ProductImageClipboard.LoadNormalizedBgr24(jpg);
            Assert.Equal(12, normalized.PixelWidth);
            Assert.Equal(30, normalized.PixelHeight);
        }

        [Fact]
        public void BuildSafeFileName_strips_invalid_chars_collapses_spaces_and_handles_empty()
        {
            Assert.Equal("Kabel VVG 3x2.5", ProductImageClipboard.BuildSafeFileName("Kabel: VVG* / 3x2.5?  "));
            Assert.Equal("mahsulot_rasmi", ProductImageClipboard.BuildSafeFileName("   ***///...   "));
            Assert.Equal(80, ProductImageClipboard.BuildSafeFileName(new string('A', 120)).Length);
        }

        [Fact]
        public void SaveImageToPath_copies_unrotated_jpg_losslessly_and_converts_formats()
        {
            var srcJpg = WriteJpeg("orig.jpg", 20, 14, 30, 140, 210);
            var copyJpg = Path.Combine(_dir, "out", "copy.jpg");
            ProductImageClipboard.SaveImageToPath(srcJpg, copyJpg);
            Assert.Equal(File.ReadAllBytes(srcJpg), File.ReadAllBytes(copyJpg));

            var copyPng = Path.Combine(_dir, "out", "copy.png");
            ProductImageClipboard.SaveImageToPath(srcJpg, copyPng);
            var decodedPng = PastedImageReader.Decode(File.ReadAllBytes(copyPng));
            Assert.NotNull(decodedPng);
            Assert.Equal(20, decodedPng!.PixelWidth);

            var srcPng = WritePng("alpha.png", 10, 10, 0, 0, 0, a: 0, firstAlpha: 255);
            var outJpg = Path.Combine(_dir, "out", "from_png.jpg");
            ProductImageClipboard.SaveImageToPath(srcPng, outJpg);
            var decodedJpg = PastedImageReader.Decode(File.ReadAllBytes(outJpg));
            Assert.NotNull(decodedJpg);
            var (b, g, r) = ReadPixel(decodedJpg!, 5, 5);
            Assert.True(b > 240 && g > 240 && r > 240);
        }

        [Fact]
        public void Missing_file_returns_clear_error_for_copy_and_save()
        {
            var missing = Path.Combine(_dir, "does_not_exist.jpg");

            var copyRes = ProductImageClipboard.CopyImageToClipboard(missing);
            Assert.False(copyRes.Success);
            Assert.False(string.IsNullOrWhiteSpace(copyRes.Error));

            var saveRes = ProductImageClipboard.SaveImageWithDialog(missing, "Test");
            Assert.False(saveRes.Saved);
            Assert.False(saveRes.Cancelled);
            Assert.False(string.IsNullOrWhiteSpace(saveRes.Error));
        }

        [Fact]
        public void Cashier_add_to_cart_preserves_search_and_clear_search_restores_immediately()
        {
            OnSta(() =>
            {
                var db = new DatabaseContext(Path.Combine(_dir, "cashier.db"));
                db.SaveProduct(new Product { Name = "Kabel VVG 3x2.5", Category = "Kabel", SellingPrice = 12000, StockQuantity = 50 });
                db.SaveProduct(new Product { Name = "Kabel PVS 2x1.5", Category = "Kabel", SellingPrice = 9000, StockQuantity = 40 });
                db.SaveProduct(new Product { Name = "Rozetka Legrand", Category = "Rozetka", SellingPrice = 25000, StockQuantity = 20 });

                var vm = new CashierViewModel(db, new ProductService(db), new CurrencyService(db));
                vm.SearchQuery = "Kabel";
                vm.ApplyFilter();

                Assert.True(vm.HasSearchQuery);
                Assert.Equal(2, vm.DisplayProducts.Count);

                var first = vm.DisplayProducts[0];
                vm.AddToCartCommand.Execute(first);

                Assert.Single(vm.CartItems);
                Assert.Equal("Kabel", vm.SearchQuery);
                Assert.True(vm.HasSearchQuery);
                Assert.Equal(2, vm.DisplayProducts.Count);

                // Bo'sh joy ham x tugmasini ko'rsatishi kerak
                vm.SearchQuery = "   ";
                Assert.True(vm.HasSearchQuery);

                // ClearSearchCommand debounce kutmasdan darhol tozalashi kerak
                vm.ClearSearchCommand.Execute(null);
                Assert.Equal(string.Empty, vm.SearchQuery);
                Assert.False(vm.HasSearchQuery);
                Assert.True(vm.IsShowingTopSellers);
            });
        }
    }
}
