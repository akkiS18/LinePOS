using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using Microsoft.Data.Sqlite;
using PosElectro.Desktop.Data;

namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// Baza + tovar rasmlari bitta (yoki bir necha) .zip zaxirada.
    /// 1-qism: <c>pos_desktop.db</c> va sig'gancha rasm; qolgan qismlarda faqat rasmlar (<c>product_images/…</c>).
    /// Har bir qism <see cref="MaxPartBytes"/> dan oshmaydi — Telegram bot 50 MB dan katta faylni qabul qilmaydi.
    /// Bazada rasmning faqat yo'li saqlanadi, shuning uchun tiklashda rasmlar papkaga ochiladi va yo'llar
    /// shu kompyuterdagi papkaga moslab qayta yoziladi (<see cref="RepairImagePaths"/>).
    /// </summary>
    public static class BackupPackage
    {
        public const string DbEntryName = "pos_desktop.db";
        public const string ImagesFolder = "product_images/";
        public const long MaxPartBytes = 45L * 1024 * 1024;
        private const long EntryOverhead = 512;

        /// <summary>Dastur rasmlarni saqlaydigan papka (InventoryViewModel, ProductImageSync bilan bir xil).</summary>
        public static string DefaultImagesDir => Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "product_images");

        public sealed record Result(IReadOnlyList<string> Parts, int ImageCount, int MissingImages);

        /// <summary>
        /// <paramref name="outDir"/> ga <paramref name="baseName"/>.zip (va kerak bo'lsa _2-qism.zip, …) yozadi.
        /// Faqat o'chirilmagan tovarlarning mavjud rasm fayllari qo'shiladi.
        /// </summary>
        public static Result Build(DatabaseContext db, string outDir, string baseName, long maxPartBytes = MaxPartBytes)
        {
            Directory.CreateDirectory(outDir);
            var (images, missing) = CollectImages(db.DatabaseFilePath);
            var parts = new List<string>();
            var tempDb = Path.Combine(outDir, $"pkg_tmp_{Guid.NewGuid():N}.db");
            try
            {
                db.BackupDatabase(tempDb);

                int part = 1;
                string PartPath(int n) => Path.Combine(outDir, n == 1 ? baseName + ".zip" : $"{baseName}_{n}-qism.zip");

                var path = PartPath(part);
                var fs = new FileStream(path, FileMode.Create, FileAccess.ReadWrite, FileShare.None);
                var zip = new ZipArchive(fs, ZipArchiveMode.Create, leaveOpen: true);
                parts.Add(path);
                try
                {
                    zip.CreateEntryFromFile(tempDb, DbEntryName, CompressionLevel.Optimal);
                    int entriesInPart = 1;
                    foreach (var img in images)
                    {
                        var size = new FileInfo(img).Length;
                        bool partHasContent = entriesInPart > 0;
                        if (partHasContent && fs.Length + size + EntryOverhead > maxPartBytes)
                        {
                            zip.Dispose(); fs.Flush(true); fs.Dispose();
                            part++;
                            path = PartPath(part);
                            fs = new FileStream(path, FileMode.Create, FileAccess.ReadWrite, FileShare.None);
                            zip = new ZipArchive(fs, ZipArchiveMode.Create, leaveOpen: true);
                            parts.Add(path);
                            entriesInPart = 0;
                        }
                        // JPEG allaqachon siqilgan — qayta siqish faqat vaqt oladi
                        zip.CreateEntryFromFile(img, ImagesFolder + Path.GetFileName(img), CompressionLevel.NoCompression);
                        entriesInPart++;
                    }
                }
                finally
                {
                    zip.Dispose();
                    try { fs.Flush(true); } catch { }
                    fs.Dispose();
                }
                return new Result(parts, images.Count, missing);
            }
            catch
            {
                foreach (var p in parts) try { File.Delete(p); } catch { }
                throw;
            }
            finally
            {
                try { if (File.Exists(tempDb)) File.Delete(tempDb); } catch { }
            }
        }

        /// <summary>Faol tovarlarning diskda mavjud rasm fayllari (takrorlarsiz) va fayli topilmaganlar soni.</summary>
        public static (List<string> files, int missing) CollectImages(string dbPath)
        {
            var files = new List<string>();
            var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            int missing = 0;
            using var conn = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = dbPath, Mode = SqliteOpenMode.ReadOnly }.ToString());
            conn.Open();
            using var cmd = conn.CreateCommand();
            cmd.CommandText = "SELECT image_path FROM products WHERE is_deleted=0 AND image_path IS NOT NULL AND image_path<>''";
            using var r = cmd.ExecuteReader();
            while (r.Read())
            {
                var p = r.GetString(0);
                if (!File.Exists(p)) { missing++; continue; }
                if (seen.Add(Path.GetFileName(p))) files.Add(p);
            }
            return (files, missing);
        }

        /// <summary>Zip ichida baza bormi (yo'q bo'lsa — faqat rasmlar qismi).</summary>
        public static bool ContainsDatabase(string zipPath)
        {
            using var zip = ZipFile.OpenRead(zipPath);
            return zip.Entries.Any(e => e.FullName.EndsWith(".db", StringComparison.OrdinalIgnoreCase));
        }

        public static int CountImages(string zipPath)
        {
            using var zip = ZipFile.OpenRead(zipPath);
            return zip.Entries.Count(IsImageEntry);
        }

        private static bool IsImageEntry(ZipArchiveEntry e) =>
            e.FullName.StartsWith(ImagesFolder, StringComparison.OrdinalIgnoreCase) && e.Name.Length > 0;

        /// <summary>
        /// Zipdagi rasmlarni <paramref name="imagesDir"/> ga ochadi (bor va hajmi bir xil bo'lsa tegmaydi).
        /// Fayl nomi faqat oxirgi qismdan olinadi — zip ichidagi "..\" kabi yo'llar papkadan tashqariga chiqolmaydi.
        /// </summary>
        public static int ExtractImages(string zipPath, string imagesDir)
        {
            if (!string.Equals(Path.GetExtension(zipPath), ".zip", StringComparison.OrdinalIgnoreCase)) return 0;
            Directory.CreateDirectory(imagesDir);
            int n = 0;
            using var zip = ZipFile.OpenRead(zipPath);
            foreach (var e in zip.Entries.Where(IsImageEntry))
            {
                var name = Path.GetFileName(e.Name);
                if (string.IsNullOrWhiteSpace(name) || name.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0) continue;
                var dest = Path.Combine(imagesDir, name);
                if (File.Exists(dest) && new FileInfo(dest).Length == e.Length) { n++; continue; }
                var tmp = dest + ".tmp";
                e.ExtractToFile(tmp, overwrite: true);
                File.Move(tmp, dest, overwrite: true);
                n++;
            }
            return n;
        }

        /// <summary>
        /// Rasm yo'li boshqa kompyuterga (yoki eski papkaga) ishora qilib, fayl topilmasa, lekin shu nomdagi fayl
        /// <paramref name="imagesDir"/> da bo'lsa — yo'lni yangilaydi. Faqat image_path o'zgaradi (sinxron jurnaliga yozilmaydi).
        /// Qaytaradi: (tuzatilganlar, hali ham fayli yo'qlar).
        /// </summary>
        public static (int fixedCount, int stillMissing) RepairImagePaths(string dbPath, string imagesDir)
        {
            int fixedCount = 0, stillMissing = 0;
            using var conn = new SqliteConnection(new SqliteConnectionStringBuilder { DataSource = dbPath }.ToString());
            conn.Open();
            var updates = new List<(string guid, string path)>();
            using (var cmd = conn.CreateCommand())
            {
                cmd.CommandText = "SELECT guid, image_path FROM products WHERE is_deleted=0 AND image_path IS NOT NULL AND image_path<>''";
                using var r = cmd.ExecuteReader();
                while (r.Read())
                {
                    string guid = r.GetString(0), path = r.GetString(1);
                    if (File.Exists(path)) continue;
                    var local = Path.Combine(imagesDir, Path.GetFileName(path.Replace('/', '\\')));
                    if (File.Exists(local)) updates.Add((guid, local)); else stillMissing++;
                }
            }
            if (updates.Count == 0) return (0, stillMissing);
            using var tx = conn.BeginTransaction();
            foreach (var (guid, path) in updates)
            {
                using var up = conn.CreateCommand();
                up.Transaction = tx;
                up.CommandText = "UPDATE products SET image_path=@p WHERE guid=@g";
                up.Parameters.AddWithValue("@p", path);
                up.Parameters.AddWithValue("@g", guid);
                fixedCount += up.ExecuteNonQuery();
            }
            tx.Commit();
            return (fixedCount, stillMissing);
        }
    }
}
