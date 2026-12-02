using System;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Mahsulot rasmini Telegram/brauzer/Paint kabi xatosiz buferga nusxalash (24-bit DIB + PNG + image/png)
    /// va foydalanuvchi tanlagan faylga sifatni buzmasdan saqlash xizmati.
    /// </summary>
    public static class ProductImageClipboard
    {
        public sealed record CopyResult(bool Success, string? Error = null);
        public sealed record SaveResult(bool Saved, bool Cancelled, string? SavedPath = null, string? Error = null);

        /// <summary>
        /// Rasmni umumiy o'qish ruxsati bilan ochadi, EXIF burilishini qo'llaydi, shaffof/alfa=0 piksellarni
        /// oq fonga tekislab muzlatilgan Bgr24 BitmapSource ko'rinishida qaytaradi.
        /// </summary>
        public static BitmapSource LoadNormalizedBgr24(string imagePath)
        {
            using var fs = new FileStream(imagePath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
            var decoder = BitmapDecoder.Create(
                fs,
                BitmapCreateOptions.PreservePixelFormat | BitmapCreateOptions.IgnoreColorProfile,
                BitmapCacheOption.OnLoad);
            var frame = decoder.Frames[0];

            BitmapSource src = frame;
            var rotation = ProductImageFiles.ReadRotation(frame);
            if (rotation != 0)
            {
                src = new TransformedBitmap(src, new RotateTransform(rotation));
            }

            src = ProductImageFiles.DropEmptyAlpha(src);
            var bgra = src.Format == PixelFormats.Bgra32
                ? src
                : new FormatConvertedBitmap(src, PixelFormats.Bgra32, null, 0);

            int w = bgra.PixelWidth;
            int h = bgra.PixelHeight;
            if (w <= 0 || h <= 0)
            {
                throw new InvalidOperationException("Rasm o'lchami noto'g'ri.");
            }

            int stride = w * 4;
            var px = new byte[stride * h];
            bgra.CopyPixels(px, stride, 0);

            var rgb = ProductImageFiles.FlattenBgraOnWhite(px);
            var bgr24 = BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgr24, null, rgb, w * 3);
            bgr24.Freeze();
            return bgr24;
        }

        /// <summary>Bgr24 BitmapSource'ni yo'qotishsiz PNG baytlariga kodlaydi.</summary>
        public static byte[] EncodePng(BitmapSource bgr24)
        {
            var encoder = new PngBitmapEncoder();
            encoder.Frames.Add(BitmapFrame.Create(bgr24));
            using var ms = new MemoryStream();
            encoder.Save(ms);
            return ms.ToArray();
        }

        private static System.Drawing.Bitmap CreateDrawingBitmap(BitmapSource bgr24)
        {
            var src = bgr24.Format == PixelFormats.Bgr24
                ? bgr24
                : new FormatConvertedBitmap(bgr24, PixelFormats.Bgr24, null, 0);

            int w = src.PixelWidth;
            int h = src.PixelHeight;
            int srcStride = w * 3;
            var rgb = new byte[srcStride * h];
            src.CopyPixels(rgb, srcStride, 0);

            var bmp = new System.Drawing.Bitmap(w, h, System.Drawing.Imaging.PixelFormat.Format24bppRgb);
            try
            {
                bmp.SetResolution(96f, 96f);
                var data = bmp.LockBits(
                    new System.Drawing.Rectangle(0, 0, w, h),
                    System.Drawing.Imaging.ImageLockMode.WriteOnly,
                    System.Drawing.Imaging.PixelFormat.Format24bppRgb);
                try
                {
                    for (int y = 0; y < h; y++)
                    {
                        Marshal.Copy(rgb, y * srcStride, IntPtr.Add(data.Scan0, y * data.Stride), srcStride);
                    }
                }
                finally
                {
                    bmp.UnlockBits(data);
                }
                return bmp;
            }
            catch
            {
                bmp.Dispose();
                throw;
            }
        }

        /// <summary>
        /// Rasmni Windows buferiga (Clipboard) 24-bit Bitmap/DIB + PNG + image/png formatlarida joylaydi.
        /// FileDrop qo'yilmaydi — aks holda Telegram rasmni rasm sifatida emas, fayl ko'rinishida yuboradi.
        /// </summary>
        public static CopyResult CopyImageToClipboard(string? imagePath)
        {
            if (string.IsNullOrWhiteSpace(imagePath) || !File.Exists(imagePath))
            {
                return new CopyResult(false, "Rasm fayli topilmadi.");
            }

            try
            {
                var bgr24 = LoadNormalizedBgr24(imagePath);
                var pngBytes = EncodePng(bgr24);

                using var drawingBitmap = CreateDrawingBitmap(bgr24);
                using var pngStream = new MemoryStream(pngBytes, writable: false);
                using var mimePngStream = new MemoryStream(pngBytes, writable: false);

                var data = new System.Windows.Forms.DataObject();
                data.SetData(System.Windows.Forms.DataFormats.Bitmap, autoConvert: true, drawingBitmap);
                data.SetData("PNG", autoConvert: false, pngStream);
                data.SetData("image/png", autoConvert: false, mimePngStream);

                System.Windows.Forms.Clipboard.SetDataObject(data, copy: true, retryTimes: 10, retryDelay: 35);
                return new CopyResult(true);
            }
            catch (ExternalException)
            {
                return new CopyResult(false, "Xotira (bufer) band. Qayta urinib ko'ring.");
            }
            catch
            {
                return new CopyResult(false, "Rasmni nusxalab bo'lmadi.");
            }
        }

        /// <summary>Tovar nomidan Windows uchun xavfsiz fayl nomi yasaydi.</summary>
        public static string BuildSafeFileName(string? productName)
        {
            var raw = productName ?? string.Empty;
            var invalid = Path.GetInvalidFileNameChars();
            var filtered = new string(raw.Select(c => invalid.Contains(c) ? ' ' : c).ToArray());
            var collapsed = Regex.Replace(filtered, @"\s+", " ").Trim().Trim('.');
            if (collapsed.Length > 80)
            {
                collapsed = collapsed[..80].Trim().Trim('.');
            }
            return string.IsNullOrWhiteSpace(collapsed) ? "mahsulot_rasmi" : collapsed;
        }

        /// <summary>Rasmni ko'rsatilgan manzilga kengaytmasiga mos ravishda sifatli saqlaydi.</summary>
        public static void SaveImageToPath(string sourcePath, string targetPath)
        {
            var dir = Path.GetDirectoryName(targetPath);
            if (!string.IsNullOrWhiteSpace(dir))
            {
                Directory.CreateDirectory(dir);
            }

            var sourceExt = Path.GetExtension(sourcePath).ToLowerInvariant();
            var targetExt = Path.GetExtension(targetPath).ToLowerInvariant();

            if (targetExt == ".png")
            {
                var pngBytes = EncodePng(LoadNormalizedBgr24(sourcePath));
                File.WriteAllBytes(targetPath, pngBytes);
                return;
            }

            if (targetExt is ".jpg" or ".jpeg")
            {
                if (sourceExt is ".jpg" or ".jpeg")
                {
                    double rotation = 0;
                    try
                    {
                        using var checkStream = new FileStream(sourcePath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
                        var decoder = BitmapDecoder.Create(
                            checkStream,
                            BitmapCreateOptions.PreservePixelFormat | BitmapCreateOptions.IgnoreColorProfile,
                            BitmapCacheOption.None);
                        if (decoder.Frames.Count > 0)
                        {
                            rotation = ProductImageFiles.ReadRotation(decoder.Frames[0]);
                        }
                    }
                    catch { }

                    if (rotation == 0)
                    {
                        CopyFileSharedRead(sourcePath, targetPath);
                        return;
                    }
                }

                var bgr24 = LoadNormalizedBgr24(sourcePath);
                var encoder = new JpegBitmapEncoder { QualityLevel = 92 };
                encoder.Frames.Add(BitmapFrame.Create(bgr24));
                using var outStream = File.Create(targetPath);
                encoder.Save(outStream);
                return;
            }

            CopyFileSharedRead(sourcePath, targetPath);
        }

        private static void CopyFileSharedRead(string sourcePath, string targetPath)
        {
            using var src = new FileStream(sourcePath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
            using var dst = File.Create(targetPath);
            src.CopyTo(dst);
        }

        /// <summary>"Saqlab olish…" oynasini ochib rasmni foydalanuvchi tanlagan joyga saqlaydi.</summary>
        public static SaveResult SaveImageWithDialog(string? imagePath, string? productName, System.Windows.Window? owner = null)
        {
            if (string.IsNullOrWhiteSpace(imagePath) || !File.Exists(imagePath))
            {
                return new SaveResult(false, false, null, "Rasm fayli topilmadi.");
            }

            var sourceExt = Path.GetExtension(imagePath).ToLowerInvariant();
            var defaultExt = sourceExt == ".png" ? ".png" : ".jpg";

            var dlg = new Microsoft.Win32.SaveFileDialog
            {
                Title = "Mahsulot rasmini saqlash",
                Filter = "JPEG rasm (*.jpg)|*.jpg|PNG rasm (*.png)|*.png|Barcha fayllar (*.*)|*.*",
                FilterIndex = defaultExt == ".png" ? 2 : 1,
                DefaultExt = defaultExt,
                FileName = BuildSafeFileName(productName) + defaultExt,
                AddExtension = true,
                OverwritePrompt = true
            };

            bool? ok = owner != null ? dlg.ShowDialog(owner) : dlg.ShowDialog();
            if (ok != true)
            {
                return new SaveResult(false, Cancelled: true);
            }

            try
            {
                SaveImageToPath(imagePath, dlg.FileName);
                return new SaveResult(true, false, dlg.FileName);
            }
            catch
            {
                return new SaveResult(false, false, null, "Rasmni saqlab bo'lmadi.");
            }
        }
    }
}
