using System;
using System.IO;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using PosElectro.Desktop.Services;
using PosElectro.Desktop.ViewModels;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>
    /// Buferdan qo'yilgan rasm: 32-bitli DIB alfa baytini 0 qoldiradi (Telegram, brauzer, "Qirqish").
    /// Avval bunday rasm oq varaq bo'lib saqlanardi.
    /// </summary>
    public sealed class PastedImageAlphaTests
    {
        [Fact]
        public void Dib_with_zero_alpha_keeps_its_colors()
        {
            // 2 piksel BGRA: qizil va ko'k, alfa = 0
            var px = new byte[] { 0, 0, 255, 0, 255, 0, 0, 0 };
            Assert.Equal(new byte[] { 0, 0, 255, 255, 0, 0 }, InventoryViewModel.FlattenBgraOnWhite(px));
        }

        [Fact]
        public void Real_transparency_is_blended_on_white()
        {
            // 1-piksel to'liq shaffof (oq bo'ladi), 2-piksel to'liq qora
            var px = new byte[] { 0, 0, 255, 0, 0, 0, 0, 255 };
            Assert.Equal(new byte[] { 255, 255, 255, 0, 0, 0 }, InventoryViewModel.FlattenBgraOnWhite(px));
        }

        /// <summary>Katta (kichraytiriladigan) alfa=0 rasm avval butunlay qora bo'lib saqlanardi.</summary>
        [Theory]
        [InlineData(300)]   // kichraytirilmaydi
        [InlineData(2400)]  // 1280 gacha kichraytiriladi
        public void Large_dib_with_zero_alpha_is_not_black_after_save(int width)
        {
            var (b, g, r) = SaveAndReadCenter(width, 50, 120, 250, alpha: 0);
            Assert.InRange(b, 35, 65);
            Assert.InRange(g, 105, 135);
            Assert.InRange(r, 235, 255);
        }

        [Fact]
        public void Large_fully_transparent_png_still_turns_white()
        {
            // Bitta piksel ko'rinadi (alfa != 0), qolgani shaffof — oq fonga aralashadi.
            var (b, g, r) = SaveAndReadCenter(2400, 0, 0, 0, alpha: 0, firstPixelAlpha: 255);
            Assert.True(b > 240 && g > 240 && r > 240, $"{b},{g},{r}");
        }

        private static (byte b, byte g, byte r) SaveAndReadCenter(int w, byte b, byte g, byte r, byte alpha, byte? firstPixelAlpha = null)
        {
            int h = 40, stride = w * 4;
            var px = new byte[stride * h];
            for (int i = 0; i < px.Length; i += 4) { px[i] = b; px[i + 1] = g; px[i + 2] = r; px[i + 3] = alpha; }
            if (firstPixelAlpha is byte fa) px[3] = fa;
            var src = BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgra32, null, px, stride);
            var dest = Path.Combine(Path.GetTempPath(), "pos_paste_test_" + Guid.NewGuid().ToString("N"));
            var saved = ProductImageFiles.SaveFromBitmap(src, dest);
            try
            {
                using var fs = File.OpenRead(saved);
                var frame = BitmapDecoder.Create(fs, BitmapCreateOptions.None, BitmapCacheOption.OnLoad).Frames[0];
                var bgr = new FormatConvertedBitmap(frame, PixelFormats.Bgr32, null, 0);
                var outPx = new byte[4];
                bgr.CopyPixels(new System.Windows.Int32Rect(bgr.PixelWidth / 2, bgr.PixelHeight / 2, 1, 1), outPx, 4, 0);
                return (outPx[0], outPx[1], outPx[2]);
            }
            finally { File.Delete(saved); }
        }
    }
}
