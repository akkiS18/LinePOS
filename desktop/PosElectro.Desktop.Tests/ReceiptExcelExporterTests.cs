using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Xml.Linq;
using PosElectro.Desktop.Models;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>Chek → .xlsx: mijozga yuboriladigan fayl to'g'ri tuzilgan va rasmlar fayl ichida bo'lishi kerak.</summary>
    public sealed class ReceiptExcelExporterTests
    {
        private static string TempPng(int w, int h)
        {
            var px = new byte[w * h * 4];
            for (int i = 0; i < px.Length; i += 4) { px[i] = 30; px[i + 1] = 140; px[i + 2] = 240; px[i + 3] = 255; }
            var enc = new PngBitmapEncoder();
            enc.Frames.Add(BitmapFrame.Create(BitmapSource.Create(w, h, 96, 96, PixelFormats.Bgra32, null, px, w * 4)));
            var path = Path.Combine(Path.GetTempPath(), "pos_xlsx_img_" + Guid.NewGuid().ToString("N") + ".png");
            using (var fs = File.Create(path)) enc.Save(fs);
            return path;
        }

        private static Sale SampleSale() => new()
        {
            TotalAmount = 318000,
            PaymentType = PaymentType.CASH,
            Items = new List<SaleItem>
            {
                new() { ProductGuid = "a", ProductName = "Avtomat 16A <&> \"test\"", Quantity = 2, PriceAtSale = 25000, UnitAtSale = "DONA" },
                new() { ProductGuid = "b", ProductName = "Kabel VVG 3×2.5", Quantity = 10.5, PriceAtSale = 13000, UnitAtSale = "METR" },
                new() { ProductGuid = "c", ProductName = "Rasmsiz tovar", Quantity = 1, PriceAtSale = 131500, UnitAtSale = "DONA" },
            }
        };

        [Fact]
        public void Xlsx_is_well_formed_and_embeds_images_of_items_that_have_them()
        {
            var img1 = TempPng(800, 400);
            var img2 = TempPng(120, 300);
            var path = Path.Combine(Path.GetTempPath(), "pos_receipt_" + Guid.NewGuid().ToString("N") + ".xlsx");
            try
            {
                var images = new Dictionary<string, string?> { ["a"] = img1, ["b"] = img2, ["c"] = null };
                ReceiptExcelExporter.Export(SampleSale(), path, it => images[it.ProductGuid]);

                using var zip = ZipFile.OpenRead(path);
                var names = zip.Entries.Select(e => e.FullName).ToList();
                Assert.Contains("[Content_Types].xml", names);
                Assert.Contains("xl/workbook.xml", names);
                Assert.Contains("xl/worksheets/sheet1.xml", names);
                Assert.Contains("xl/drawings/drawing1.xml", names);
                Assert.Equal(2, names.Count(n => n.StartsWith("xl/media/") && n.EndsWith(".jpeg")));

                // Har bir XML qismi to'g'ri o'qilishi kerak (maxsus belgilar qochirilgan)
                foreach (var e in zip.Entries.Where(e => e.FullName.EndsWith(".xml") || e.FullName.EndsWith(".rels")))
                {
                    using var s = e.Open();
                    XDocument.Load(s);
                }
                using (var s = zip.GetEntry("xl/worksheets/sheet1.xml")!.Open())
                {
                    var xml = XDocument.Load(s).ToString();
                    Assert.Contains("Avtomat 16A &lt;&amp;&gt; \"test\"", xml);
                    Assert.Contains("<v>318000</v>", xml);
                    Assert.Contains("<v>10.5</v>", xml);
                    Assert.Contains("metr", xml);
                }
                // Rasm JPEG bo'lib, kichraytirilgan (≤160 px) holda saqlangan
                using (var s = zip.GetEntry("xl/media/image1.jpeg")!.Open())
                using (var ms = new MemoryStream())
                {
                    s.CopyTo(ms); ms.Position = 0;
                    var f = BitmapDecoder.Create(ms, BitmapCreateOptions.None, BitmapCacheOption.OnLoad).Frames[0];
                    Assert.True(Math.Max(f.PixelWidth, f.PixelHeight) <= 160);
                }
            }
            finally { File.Delete(img1); File.Delete(img2); File.Delete(path); }
        }

        [Fact]
        public void Receipt_without_any_image_has_no_drawing_part()
        {
            var path = Path.Combine(Path.GetTempPath(), "pos_receipt_" + Guid.NewGuid().ToString("N") + ".xlsx");
            try
            {
                ReceiptExcelExporter.Export(SampleSale(), path, _ => null);
                using var zip = ZipFile.OpenRead(path);
                Assert.DoesNotContain(zip.Entries, e => e.FullName.Contains("drawing"));
                using var s = zip.GetEntry("[Content_Types].xml")!.Open();
                Assert.DoesNotContain("drawing", new StreamReader(s).ReadToEnd());
            }
            finally { File.Delete(path); }
        }

        [Fact]
        public void Missing_or_broken_image_file_is_skipped()
        {
            var bad = Path.Combine(Path.GetTempPath(), "pos_bad_" + Guid.NewGuid().ToString("N") + ".jpg");
            File.WriteAllBytes(bad, new byte[] { 1, 2, 3 });
            try
            {
                Assert.Null(ReceiptExcelExporter.TryThumbnail(bad));
                Assert.Null(ReceiptExcelExporter.TryThumbnail(@"C:\yoq\fayl.png"));
            }
            finally { File.Delete(bad); }
        }
    }
}
