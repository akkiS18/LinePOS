using System;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Media.Imaging;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Bufer (Ctrl+V) yoki sudrab tashlangan ma'lumotdan rasmni topadi — qaysi dasturdan kelganidan qat'i nazar:
    /// Explorer/Telegram fayli, PNG/JPEG/WebP oqimi (brauzer, Telegram), HTML ichidagi &lt;img&gt;
    /// (data: yoki internet manzili), oddiy DIB (skrinshot, "Qirqish"), fayl yo'li yoki rasm manzili yozilgan matn.
    /// </summary>
    public static class PastedImageReader
    {
        public sealed record Result(string? FilePath = null, BitmapSource? Bitmap = null, Uri? Url = null);

        private static readonly string[] ImageExts =
            { ".jpg", ".jpeg", ".jfif", ".png", ".webp", ".bmp", ".gif", ".tif", ".tiff", ".ico", ".heic", ".heif", ".avif" };

        /// <summary>Tayyor kodlangan rasm oqimlari: eng sifatlisidan boshlab (shaffoflik va asl sifat saqlanadi).</summary>
        private static readonly string[] EncodedFormats =
            { "PNG", "image/png", "image/webp", "image/jpeg", "image/jpg", "JFIF", "image/gif", "GIF", "image/bmp" };

        public static bool IsImageFile(string path)
        {
            var ext = Path.GetExtension(path).ToLowerInvariant();
            return ImageExts.Contains(ext);
        }

        /// <summary>Sudrab olib kelinayotganda (DragOver) tez tekshiruv: ichida rasm bo'lishi mumkinmi.</summary>
        public static bool MayContainImage(IDataObject data)
        {
            try
            {
                if (data.GetDataPresent(DataFormats.FileDrop))
                    return data.GetData(DataFormats.FileDrop) is string[] files
                           && files.Any(f => IsImageFile(f) || Path.GetExtension(f).Length == 0);
                if (EncodedFormats.Any(data.GetDataPresent)) return true;
                if (data.GetDataPresent(DataFormats.Bitmap) || data.GetDataPresent(DataFormats.Dib)) return true;
                if (data.GetDataPresent(DataFormats.Html) && FindImgSrc(data.GetData(DataFormats.Html) as string) != null) return true;
                if (data.GetDataPresent("FileGroupDescriptorW")) return true;
                if (data.GetDataPresent(DataFormats.UnicodeText) && TextAsImage(data.GetData(DataFormats.UnicodeText) as string) != null) return true;
            }
            catch { }
            return false;
        }

        /// <summary>Rasmni topadi; topilmasa null. Har bir manba alohida sinab ko'riladi — biri buzuq bo'lsa keyingisiga o'tiladi.</summary>
        public static Result? Read(IDataObject data)
        {
            // 1) Fayl (Explorer'dan nusxa, Telegram'dan sudrash)
            var file = Try(() => data.GetDataPresent(DataFormats.FileDrop) && data.GetData(DataFormats.FileDrop) is string[] files
                ? files.FirstOrDefault(f => File.Exists(f) && (IsImageFile(f) || CanDecodeFile(f)))
                : null);
            if (file != null) return new Result(FilePath: file);

            // 2) Kodlangan rasm oqimi (PNG/JPEG/WebP)
            foreach (var fmt in EncodedFormats)
            {
                var bmp = Try(() => data.GetDataPresent(fmt) ? Decode(ReadBytes(data.GetData(fmt))) : null);
                if (bmp != null) return new Result(Bitmap: bmp);
            }

            // 3) Brauzerdan sudralgan "virtual fayl" (FileContents)
            if (Try(() => data.GetDataPresent("FileContents")))
            {
                var bmp = Try(() => Decode(ReadBytes(data.GetData("FileContents"))));
                if (bmp != null) return new Result(Bitmap: bmp);
            }

            // 4) Oddiy rasm (DIB) — skrinshot, Telegram "Copy image", Word, Paint
            var dib = Try(() => data.GetDataPresent(DataFormats.Bitmap) ? data.GetData(DataFormats.Bitmap) as BitmapSource : null);
            if (dib != null && dib.PixelWidth > 0 && dib.PixelHeight > 0) return new Result(Bitmap: dib);

            // 5) HTML ichidagi <img src> (brauzer, sayt, Word)
            var html = Try(() => data.GetDataPresent(DataFormats.Html) ? data.GetData(DataFormats.Html) as string : null);
            var fromHtml = SourceToResult(FindImgSrc(html));
            if (fromHtml != null) return fromHtml;

            // 6) Matn: fayl yo'li, data: yoki rasm manzili
            var text = Try(() => data.GetDataPresent(DataFormats.UnicodeText) ? data.GetData(DataFormats.UnicodeText) as string : null);
            return TextAsImage(text);
        }

        /// <summary>Matn rasm manbai bo'lsa (fayl yo'li, data:image, http(s) rasm manzili) — natija, aks holda null.</summary>
        public static Result? TextAsImage(string? text)
        {
            if (string.IsNullOrWhiteSpace(text)) return null;
            var t = text.Trim().Trim('"');
            if (t.Contains('\n')) return null;
            if (t.StartsWith("data:image/", StringComparison.OrdinalIgnoreCase)) return SourceToResult(t);
            if (Uri.TryCreate(t, UriKind.Absolute, out var u))
            {
                if (u.IsFile) return File.Exists(u.LocalPath) && IsImageFile(u.LocalPath) ? new Result(FilePath: u.LocalPath) : null;
                if ((u.Scheme == Uri.UriSchemeHttp || u.Scheme == Uri.UriSchemeHttps) && IsImageFile(u.AbsolutePath))
                    return new Result(Url: u);
            }
            return null;
        }

        public static string? FindImgSrc(string? html)
        {
            if (string.IsNullOrEmpty(html)) return null;
            var m = Regex.Match(html, @"<img\b[^>]*?\bsrc\s*=\s*(?:""([^""]+)""|'([^']+)'|([^\s>]+))", RegexOptions.IgnoreCase);
            if (!m.Success) return null;
            var src = m.Groups[1].Success ? m.Groups[1].Value : m.Groups[2].Success ? m.Groups[2].Value : m.Groups[3].Value;
            return System.Net.WebUtility.HtmlDecode(src);
        }

        private static Result? SourceToResult(string? src)
        {
            if (string.IsNullOrWhiteSpace(src)) return null;
            if (src.StartsWith("data:image/", StringComparison.OrdinalIgnoreCase))
            {
                int comma = src.IndexOf(',');
                if (comma < 0 || !src[..comma].Contains(";base64", StringComparison.OrdinalIgnoreCase)) return null;
                var bmp = Try(() => Decode(Convert.FromBase64String(src[(comma + 1)..])));
                return bmp != null ? new Result(Bitmap: bmp) : null;
            }
            if (Uri.TryCreate(src, UriKind.Absolute, out var u))
            {
                if (u.IsFile) return File.Exists(u.LocalPath) ? new Result(FilePath: u.LocalPath) : null;
                if (u.Scheme == Uri.UriSchemeHttp || u.Scheme == Uri.UriSchemeHttps) return new Result(Url: u);
            }
            return null;
        }

        public static BitmapSource? Decode(byte[]? bytes)
        {
            if (bytes == null || bytes.Length < 8) return null;
            using var ms = new MemoryStream(bytes);
            var frame = BitmapDecoder.Create(ms, BitmapCreateOptions.PreservePixelFormat | BitmapCreateOptions.IgnoreColorProfile,
                BitmapCacheOption.OnLoad).Frames[0];
            if (frame.PixelWidth <= 0 || frame.PixelHeight <= 0) return null;
            frame.Freeze();
            return frame;
        }

        private static byte[]? ReadBytes(object? o) => o switch
        {
            byte[] b => b,
            MemoryStream ms => ms.ToArray(),
            Stream s => ReadAll(s),
            _ => null
        };

        private static byte[] ReadAll(Stream s)
        {
            using var ms = new MemoryStream();
            s.CopyTo(ms);
            return ms.ToArray();
        }

        private static bool CanDecodeFile(string path)
        {
            try
            {
                using var fs = File.OpenRead(path);
                return BitmapDecoder.Create(fs, BitmapCreateOptions.None, BitmapCacheOption.None).Frames.Count > 0;
            }
            catch { return false; }
        }

        private static T? Try<T>(Func<T?> f)
        {
            try { return f(); } catch { return default; }
        }
    }
}
