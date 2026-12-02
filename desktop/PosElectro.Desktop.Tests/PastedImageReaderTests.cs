using System;
using System.IO;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>Ctrl+V / sudrab tashlash: turli dasturlar buferga rasmni turlicha qo'yadi — hammasi qabul qilinishi kerak.</summary>
    public sealed class PastedImageReaderTests
    {
        private static byte[] Png()
        {
            var px = new byte[4 * 4 * 4];
            for (int i = 0; i < px.Length; i += 4) { px[i] = 10; px[i + 1] = 20; px[i + 2] = 200; px[i + 3] = 255; }
            var enc = new PngBitmapEncoder();
            enc.Frames.Add(BitmapFrame.Create(BitmapSource.Create(4, 4, 96, 96, PixelFormats.Bgra32, null, px, 16)));
            using var ms = new MemoryStream();
            enc.Save(ms);
            return ms.ToArray();
        }

        [Theory]
        [InlineData("PNG")]          // Chrome, Edge
        [InlineData("image/png")]    // Firefox, Qt dasturlar
        public void Png_stream_is_read(string format)
        {
            var d = new DataObject();
            d.SetData(format, new MemoryStream(Png()));
            var r = PastedImageReader.Read(d);
            Assert.NotNull(r?.Bitmap);
            Assert.Equal(4, r!.Bitmap!.PixelWidth);
        }

        [Fact]
        public void Html_with_data_uri_image_is_read()
        {
            var d = new DataObject();
            d.SetData(DataFormats.Html, $"<html><body><img alt='x' src=\"data:image/png;base64,{Convert.ToBase64String(Png())}\"></body></html>");
            Assert.NotNull(PastedImageReader.Read(d)?.Bitmap);
        }

        [Fact]
        public void Html_with_web_image_gives_url_to_download()
        {
            var d = new DataObject();
            d.SetData(DataFormats.Html, "<img class=\"a\" src=\"https://example.com/p/e70ubl.webp?w=800&amp;q=1\">");
            Assert.Equal("https://example.com/p/e70ubl.webp?w=800&q=1", PastedImageReader.Read(d)?.Url?.ToString());
        }

        [Fact]
        public void Dropped_file_without_image_extension_is_accepted_if_it_decodes()
        {
            var path = Path.Combine(Path.GetTempPath(), "pos_drop_" + Guid.NewGuid().ToString("N"));
            File.WriteAllBytes(path, Png());
            try
            {
                var d = new DataObject(DataFormats.FileDrop, new[] { path });
                Assert.Equal(path, PastedImageReader.Read(d)?.FilePath);
            }
            finally { File.Delete(path); }
        }

        [Fact]
        public void Copied_file_path_text_is_accepted()
        {
            var path = Path.Combine(Path.GetTempPath(), "pos_path_" + Guid.NewGuid().ToString("N") + ".png");
            File.WriteAllBytes(path, Png());
            try
            {
                var d = new DataObject(DataFormats.UnicodeText, $"\"{path}\"");
                Assert.Equal(path, PastedImageReader.Read(d)?.FilePath);
            }
            finally { File.Delete(path); }
        }

        [Fact]
        public void Plain_text_is_not_an_image()
        {
            var d = new DataObject(DataFormats.UnicodeText, "Kompressor HUAYI E70UBL");
            Assert.Null(PastedImageReader.Read(d));
            Assert.False(PastedImageReader.MayContainImage(d));
        }

        [Fact]
        public void Broken_png_falls_back_to_dib()
        {
            var d = new DataObject();
            d.SetData("PNG", new MemoryStream(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8, 9 }));
            var px = new byte[2 * 2 * 4];
            d.SetData(DataFormats.Bitmap, BitmapSource.Create(2, 2, 96, 96, PixelFormats.Bgra32, null, px, 8));
            Assert.Equal(2, PastedImageReader.Read(d)?.Bitmap?.PixelWidth);
        }
    }
}
