using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Security;
using System.Text;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using PosElectro.Desktop.Models;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Chekni haqiqiy Excel (.xlsx) faylga yozadi — mijozga Telegram orqali yuborish uchun.
    /// Tovarda rasm bo'lsa, kichik rasm faylning ICHIGA joylanadi (havola emas), shuning uchun boshqa kompyuter
    /// yoki telefonda ham ko'rinadi. Tashqi kutubxonasiz: xlsx — bu bir nechta XML fayl solingan zip.
    /// </summary>
    public static class ReceiptExcelExporter
    {
        private const int ThumbPx = 160;      // faylga yoziladigan rasm o'lchami (sifat/hajm muvozanati)
        private const int CellImagePx = 76;   // Excel'da ko'rinadigan o'lcham
        private const double ItemRowPt = 62;  // rasmli qator balandligi (pt) ≈ 83 px
        private const long EmuPerPx = 9525;

        public static string DefaultFileName(Sale sale)
        {
            var shortNo = sale.ReceiptNumber.Length > 11 ? sale.ReceiptNumber[..11] : sale.ReceiptNumber;
            return $"Chek_{sale.CreatedDateTime:yyyy-MM-dd_HHmm}_{shortNo}.xlsx";
        }

        /// <summary>
        /// "Excel'ga saqlash": joyni so'raydi, faylni yozadi va Explorer'da belgilab ochadi
        /// (faylni Telegram'ga sudrab tashlash oson bo'lsin). Bekor qilinsa yoki xato bo'lsa null.
        /// </summary>
        public static string? SaveWithDialog(Sale sale, Data.DatabaseContext? db, System.Windows.Window? owner)
        {
            var dlg = new Microsoft.Win32.SaveFileDialog
            {
                Title = "Chekni Excel faylga saqlash",
                Filter = "Excel fayli (*.xlsx)|*.xlsx",
                FileName = DefaultFileName(sale),
                InitialDirectory = Environment.GetFolderPath(Environment.SpecialFolder.Desktop)
            };
            if (dlg.ShowDialog(owner) != true) return null;
            try
            {
                var cache = new Dictionary<string, string?>();
                Export(sale, dlg.FileName, item =>
                {
                    if (db == null || string.IsNullOrEmpty(item.ProductGuid)) return null;
                    if (!cache.TryGetValue(item.ProductGuid, out var img))
                        cache[item.ProductGuid] = img = TryGet(() => db.GetProductByGuid(item.ProductGuid)?.ImagePath);
                    return img;
                });
                try { System.Diagnostics.Process.Start("explorer.exe", $"/select,\"{dlg.FileName}\""); } catch { }
                return dlg.FileName;
            }
            catch (Exception ex)
            {
                System.Windows.MessageBox.Show($"Excel faylni saqlab bo'lmadi: {ex.Message}", "Xatolik",
                    System.Windows.MessageBoxButton.OK, System.Windows.MessageBoxImage.Error);
                return null;
            }
        }

        private static T? TryGet<T>(Func<T?> f) { try { return f(); } catch { return default; } }

        /// <param name="imageForItem">Qator uchun tovar rasmi yo'li (yo'q bo'lsa null).</param>
        public static void Export(Sale sale, string path, Func<SaleItem, string?> imageForItem)
        {
            var images = new List<(int row, byte[] jpeg, int w, int h)>();
            var rows = new StringBuilder();
            var merges = new List<string>();
            int r = 0;
            var ci = CultureInfo.InvariantCulture;

            string Cell(string col, int row, string text, int style) =>
                $"<c r=\"{col}{row}\" t=\"inlineStr\" s=\"{style}\"><is><t xml:space=\"preserve\">{SecurityElement.Escape(text)}</t></is></c>";
            string Num(string col, int row, double v, int style) =>
                $"<c r=\"{col}{row}\" s=\"{style}\"><v>{v.ToString("0.######", ci)}</v></c>";
            void Row(string cells, double? heightPt = null) =>
                rows.Append($"<row r=\"{r}\"{(heightPt is double h ? $" ht=\"{h.ToString(ci)}\" customHeight=\"1\"" : "")}>{cells}</row>");

            // Sarlavha
            r = 1; Row(Cell("A", r, "LINE KASSA — TOVAR CHEKI", S.Title), 26); merges.Add("A1:G1");
            r = 2; Row(Cell("A", r, $"Chek: {sale.ReceiptNumber}", S.Muted)); merges.Add("A2:G2");
            r = 3; Row(Cell("A", r, $"Sana: {sale.CreatedDateTime:dd.MM.yyyy HH:mm}   ·   To'lov: {PaymentText(sale)}", S.Muted)); merges.Add("A3:G3");
            if (!string.IsNullOrEmpty(sale.OriginalReceiptNumber))
            {
                r = 4; Row(Cell("A", r, $"Asl chek: {sale.OriginalReceiptNumber}", S.Muted)); merges.Add("A4:G4");
            }

            r += 2;
            Row(Cell("A", r, "№", S.Head) + Cell("B", r, "Rasm", S.Head) + Cell("C", r, "Tovar nomi", S.Head) +
                Cell("D", r, "Miqdor", S.HeadRight) + Cell("E", r, "Birlik", S.Head) +
                Cell("F", r, "Narx (so'm)", S.HeadRight) + Cell("G", r, "Summa (so'm)", S.HeadRight), 22);

            int idx = 0;
            double itemsSum = 0;
            foreach (var item in sale.Items)
            {
                r++; idx++;
                itemsSum += item.TotalPrice;
                var thumb = TryThumbnail(imageForItem(item));
                if (thumb is { } t) images.Add((r, t.jpeg, t.w, t.h));
                Row(Num("A", r, idx, S.Center) + Cell("B", r, "", S.Text) + Cell("C", r, item.ProductName, S.Text) +
                    Num("D", r, item.Quantity, item.Quantity == Math.Floor(item.Quantity) ? S.Money : S.Qty) + Cell("E", r, UnitText(item.UnitAtSale), S.Text) +
                    Num("F", r, item.PriceAtSale, S.Money) + Num("G", r, item.TotalPrice, S.Money),
                    thumb != null ? ItemRowPt : 24);
            }

            r++;
            double discount = Math.Round(itemsSum - sale.TotalAmount, 2);
            if (Math.Abs(discount) >= 1)
            {
                Row(Cell("F", r, "Chegirma", S.TotalLabel) + Num("G", r, -discount, S.Money), 20);
                r++;
            }
            Row(Cell("F", r, "JAMI", S.TotalLabel) + Num("G", r, sale.TotalAmount, S.Total), 24);
            if (sale.PaymentType == PaymentType.SPLIT)
            {
                r++; Row(Cell("F", r, "Naqd", S.TotalLabel) + Num("G", r, sale.CashAmount, S.Money));
                r++; Row(Cell("F", r, "Karta", S.TotalLabel) + Num("G", r, sale.CardAmount, S.Money));
            }
            r += 2;
            Row(Cell("A", r, "Xaridingiz uchun rahmat!", S.Muted)); merges.Add($"A{r}:G{r}");

            WriteZip(path, rows.ToString(), merges, images);
        }

        public static string UnitText(string? unit) => (unit ?? string.Empty).Trim().ToUpperInvariant() switch
        {
            "" or "DONA" or "0" => "dona",
            "METR" or "1" => "metr",
            "KG" or "2" => "kg",
            _ => unit!.Trim().ToLowerInvariant()
        };

        private static string PaymentText(Sale s) => s.PaymentType switch
        {
            PaymentType.CASH => "Naqd",
            PaymentType.CARD => "Karta",
            PaymentType.SPLIT => "Aralash (naqd + karta)",
            PaymentType.DEBT => "Nasiya",
            PaymentType.RETURN => "Qaytarish",
            PaymentType.RETURN_REVERSAL => "Qaytarishni bekor qilish",
            PaymentType.BRAK => "Brak",
            _ => s.PaymentType.ToString()
        };

        /// <summary>Rasmni kichraytirib JPEG qiladi; o'qib bo'lmasa null (chek rasmsiz chiqadi).</summary>
        public static (byte[] jpeg, int w, int h)? TryThumbnail(string? path)
        {
            if (string.IsNullOrWhiteSpace(path) || !File.Exists(path)) return null;
            try
            {
                BitmapSource src;
                using (var fs = File.OpenRead(path))
                    src = BitmapDecoder.Create(fs, BitmapCreateOptions.IgnoreColorProfile, BitmapCacheOption.OnLoad).Frames[0];
                double scale = Math.Min(1.0, (double)ThumbPx / Math.Max(src.PixelWidth, src.PixelHeight));
                BitmapSource scaled = scale < 1 ? new TransformedBitmap(ProductImageFiles.DropEmptyAlpha(src), new ScaleTransform(scale, scale)) : src;
                // Shaffof joylar qora bo'lmasin: oq fonga chizib olamiz
                int w = scaled.PixelWidth, h = scaled.PixelHeight;
                var visual = new DrawingVisual();
                using (var dc = visual.RenderOpen())
                {
                    dc.DrawRectangle(Brushes.White, null, new System.Windows.Rect(0, 0, w, h));
                    dc.DrawImage(scaled, new System.Windows.Rect(0, 0, w, h));
                }
                var rtb = new RenderTargetBitmap(w, h, 96, 96, PixelFormats.Pbgra32);
                rtb.Render(visual);
                var enc = new JpegBitmapEncoder { QualityLevel = 85 };
                enc.Frames.Add(BitmapFrame.Create(rtb));
                using var ms = new MemoryStream();
                enc.Save(ms);
                return (ms.ToArray(), w, h);
            }
            catch { return null; }
        }

        // ---- Uslublar (styles.xml dagi cellXfs tartibi) ----
        private static class S
        {
            public const int Title = 1, Muted = 2, Head = 3, HeadRight = 4, Text = 5, Center = 6, Qty = 7, Money = 8, TotalLabel = 9, Total = 10;
        }

        private const string StylesXml =
@"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<styleSheet xmlns=""http://schemas.openxmlformats.org/spreadsheetml/2006/main"">
<numFmts count=""2""><numFmt numFmtId=""164"" formatCode=""#,##0""/><numFmt numFmtId=""165"" formatCode=""#,##0.###""/></numFmts>
<fonts count=""4"">
<font><sz val=""11""/><name val=""Calibri""/></font>
<font><b/><sz val=""16""/><color rgb=""FF0B6477""/><name val=""Calibri""/></font>
<font><sz val=""10""/><color rgb=""FF6B7280""/><name val=""Calibri""/></font>
<font><b/><sz val=""11""/><name val=""Calibri""/></font>
</fonts>
<fills count=""3""><fill><patternFill patternType=""none""/></fill><fill><patternFill patternType=""gray125""/></fill>
<fill><patternFill patternType=""solid""><fgColor rgb=""FFEEF2F5""/><bgColor indexed=""64""/></patternFill></fill></fills>
<borders count=""2""><border><left/><right/><top/><bottom/><diagonal/></border>
<border><left/><right/><top/><bottom style=""thin""><color rgb=""FFD8DEE4""/></bottom><diagonal/></border></borders>
<cellStyleXfs count=""1""><xf numFmtId=""0"" fontId=""0"" fillId=""0"" borderId=""0""/></cellStyleXfs>
<cellXfs count=""11"">
<xf numFmtId=""0"" fontId=""0"" fillId=""0"" borderId=""0"" xfId=""0""/>
<xf numFmtId=""0"" fontId=""1"" fillId=""0"" borderId=""0"" xfId=""0"" applyFont=""1""><alignment vertical=""center""/></xf>
<xf numFmtId=""0"" fontId=""2"" fillId=""0"" borderId=""0"" xfId=""0"" applyFont=""1""/>
<xf numFmtId=""0"" fontId=""3"" fillId=""2"" borderId=""1"" xfId=""0"" applyFont=""1"" applyFill=""1"" applyBorder=""1"" applyAlignment=""1""><alignment vertical=""center""/></xf>
<xf numFmtId=""0"" fontId=""3"" fillId=""2"" borderId=""1"" xfId=""0"" applyFont=""1"" applyFill=""1"" applyBorder=""1"" applyAlignment=""1""><alignment horizontal=""right"" vertical=""center""/></xf>
<xf numFmtId=""0"" fontId=""0"" fillId=""0"" borderId=""1"" xfId=""0"" applyBorder=""1"" applyAlignment=""1""><alignment vertical=""center"" wrapText=""1""/></xf>
<xf numFmtId=""0"" fontId=""0"" fillId=""0"" borderId=""1"" xfId=""0"" applyBorder=""1"" applyAlignment=""1""><alignment horizontal=""center"" vertical=""center""/></xf>
<xf numFmtId=""165"" fontId=""0"" fillId=""0"" borderId=""1"" xfId=""0"" applyNumberFormat=""1"" applyBorder=""1"" applyAlignment=""1""><alignment vertical=""center""/></xf>
<xf numFmtId=""164"" fontId=""0"" fillId=""0"" borderId=""1"" xfId=""0"" applyNumberFormat=""1"" applyBorder=""1"" applyAlignment=""1""><alignment vertical=""center""/></xf>
<xf numFmtId=""0"" fontId=""3"" fillId=""0"" borderId=""0"" xfId=""0"" applyFont=""1"" applyAlignment=""1""><alignment horizontal=""right"" vertical=""center""/></xf>
<xf numFmtId=""164"" fontId=""1"" fillId=""0"" borderId=""0"" xfId=""0"" applyNumberFormat=""1"" applyFont=""1"" applyAlignment=""1""><alignment vertical=""center""/></xf>
</cellXfs>
<cellStyles count=""1""><cellStyle name=""Normal"" xfId=""0"" builtinId=""0""/></cellStyles>
</styleSheet>";

        private static void WriteZip(string path, string sheetRows, List<string> merges, List<(int row, byte[] jpeg, int w, int h)> images)
        {
            var tmp = path + ".tmp";
            using (var fs = File.Create(tmp))
            using (var zip = new ZipArchive(fs, ZipArchiveMode.Create))
            {
                void Put(string name, string xml)
                {
                    using var w = new StreamWriter(zip.CreateEntry(name, CompressionLevel.Optimal).Open(), new UTF8Encoding(false));
                    w.Write(xml);
                }
                bool hasImg = images.Count > 0;

                Put("[Content_Types].xml",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<Types xmlns=""http://schemas.openxmlformats.org/package/2006/content-types"">
<Default Extension=""rels"" ContentType=""application/vnd.openxmlformats-package.relationships+xml""/>
<Default Extension=""xml"" ContentType=""application/xml""/>
<Default Extension=""jpeg"" ContentType=""image/jpeg""/>
<Override PartName=""/xl/workbook.xml"" ContentType=""application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml""/>
<Override PartName=""/xl/worksheets/sheet1.xml"" ContentType=""application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml""/>
<Override PartName=""/xl/styles.xml"" ContentType=""application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml""/>" +
                    (hasImg ? @"
<Override PartName=""/xl/drawings/drawing1.xml"" ContentType=""application/vnd.openxmlformats-officedocument.drawing+xml""/>" : "") + @"
</Types>");

                Put("_rels/.rels",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<Relationships xmlns=""http://schemas.openxmlformats.org/package/2006/relationships"">
<Relationship Id=""rId1"" Type=""http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"" Target=""xl/workbook.xml""/>
</Relationships>");

                Put("xl/workbook.xml",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<workbook xmlns=""http://schemas.openxmlformats.org/spreadsheetml/2006/main"" xmlns:r=""http://schemas.openxmlformats.org/officeDocument/2006/relationships"">
<sheets><sheet name=""Chek"" sheetId=""1"" r:id=""rId1""/></sheets>
</workbook>");

                Put("xl/_rels/workbook.xml.rels",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<Relationships xmlns=""http://schemas.openxmlformats.org/package/2006/relationships"">
<Relationship Id=""rId1"" Type=""http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"" Target=""worksheets/sheet1.xml""/>
<Relationship Id=""rId2"" Type=""http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles"" Target=""styles.xml""/>
</Relationships>");

                Put("xl/styles.xml", StylesXml);

                var mergeXml = merges.Count == 0 ? "" :
                    $"<mergeCells count=\"{merges.Count}\">" + string.Concat(merges.Select(m => $"<mergeCell ref=\"{m}\"/>")) + "</mergeCells>";
                Put("xl/worksheets/sheet1.xml",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<worksheet xmlns=""http://schemas.openxmlformats.org/spreadsheetml/2006/main"" xmlns:r=""http://schemas.openxmlformats.org/officeDocument/2006/relationships"">
<sheetViews><sheetView workbookViewId=""0"" showGridLines=""0""/></sheetViews>
<sheetFormatPr defaultRowHeight=""15""/>
<cols>
<col min=""1"" max=""1"" width=""5"" customWidth=""1""/>
<col min=""2"" max=""2"" width=""12.7"" customWidth=""1""/>
<col min=""3"" max=""3"" width=""44"" customWidth=""1""/>
<col min=""4"" max=""4"" width=""10"" customWidth=""1""/>
<col min=""5"" max=""5"" width=""8"" customWidth=""1""/>
<col min=""6"" max=""6"" width=""15"" customWidth=""1""/>
<col min=""7"" max=""7"" width=""17"" customWidth=""1""/>
</cols>
<sheetData>" + sheetRows + "</sheetData>" + mergeXml + @"
<pageMargins left=""0.5"" right=""0.5"" top=""0.6"" bottom=""0.6"" header=""0.3"" footer=""0.3""/>
<pageSetup paperSize=""9"" orientation=""portrait"" fitToHeight=""0""/>" +
                    (hasImg ? @"<drawing r:id=""rId1""/>" : "") + @"
</worksheet>");

                if (hasImg) WriteImages(zip, Put, images);
            }
            File.Move(tmp, path, overwrite: true);
        }

        private static void WriteImages(ZipArchive zip, Action<string, string> Put, List<(int row, byte[] jpeg, int w, int h)> images)
        {
            {
                Put("xl/worksheets/_rels/sheet1.xml.rels",
                    @"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<Relationships xmlns=""http://schemas.openxmlformats.org/package/2006/relationships"">
<Relationship Id=""rId1"" Type=""http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing"" Target=""../drawings/drawing1.xml""/>
</Relationships>");

                var drawing = new StringBuilder(@"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<xdr:wsDr xmlns:xdr=""http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"" xmlns:a=""http://schemas.openxmlformats.org/drawingml/2006/main"" xmlns:r=""http://schemas.openxmlformats.org/officeDocument/2006/relationships"">");
                var drawingRels = new StringBuilder(@"<?xml version=""1.0"" encoding=""UTF-8"" standalone=""yes""?>
<Relationships xmlns=""http://schemas.openxmlformats.org/package/2006/relationships"">");
                int colBPx = 94, rowPx = (int)Math.Round(ItemRowPt * 96 / 72);
                for (int i = 0; i < images.Count; i++)
                {
                    var (row, jpeg, w, h) = images[i];
                    double fit = Math.Min((double)CellImagePx / w, (double)CellImagePx / h);
                    int dw = Math.Max(1, (int)Math.Round(w * fit)), dh = Math.Max(1, (int)Math.Round(h * fit));
                    long offX = Math.Max(0, (colBPx - dw) / 2) * EmuPerPx, offY = Math.Max(0, (rowPx - dh) / 2) * EmuPerPx;
                    int n = i + 1;
                    using (var es = zip.CreateEntry($"xl/media/image{n}.jpeg", CompressionLevel.NoCompression).Open())
                        es.Write(jpeg, 0, jpeg.Length);
                    drawingRels.Append($"<Relationship Id=\"rId{n}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image{n}.jpeg\"/>");
                    drawing.Append($@"<xdr:oneCellAnchor><xdr:from><xdr:col>1</xdr:col><xdr:colOff>{offX}</xdr:colOff><xdr:row>{row - 1}</xdr:row><xdr:rowOff>{offY}</xdr:rowOff></xdr:from>
<xdr:ext cx=""{dw * EmuPerPx}"" cy=""{dh * EmuPerPx}""/>
<xdr:pic><xdr:nvPicPr><xdr:cNvPr id=""{n + 1}"" name=""Rasm {n}""/><xdr:cNvPicPr><a:picLocks noChangeAspect=""1""/></xdr:cNvPicPr></xdr:nvPicPr>
<xdr:blipFill><a:blip r:embed=""rId{n}""/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>
<xdr:spPr><a:xfrm><a:off x=""0"" y=""0""/><a:ext cx=""{dw * EmuPerPx}"" cy=""{dh * EmuPerPx}""/></a:xfrm><a:prstGeom prst=""rect""><a:avLst/></a:prstGeom></xdr:spPr></xdr:pic>
<xdr:clientData/></xdr:oneCellAnchor>");
                }
                drawing.Append("</xdr:wsDr>");
                drawingRels.Append("</Relationships>");
                Put("xl/drawings/drawing1.xml", drawing.ToString());
                Put("xl/drawings/_rels/drawing1.xml.rels", drawingRels.ToString());
            }
        }
    }
}
