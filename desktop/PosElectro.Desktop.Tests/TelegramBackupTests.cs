using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Net.Http;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.Data.Sqlite;
using Newtonsoft.Json.Linq;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Services;
using Xunit;

namespace PosElectro.Desktop.Tests
{
    /// <summary>Kompyuterdan Telegramga zaxira: baza + rasmlar paketi, qismlarga bo'lish, tiklash va jadval.</summary>
    public sealed class TelegramBackupTests : IDisposable
    {
        private readonly string _dir = Path.Combine(Path.GetTempPath(), "linepos-tg-" + Guid.NewGuid().ToString("N"));
        private readonly string _dbPath;
        private readonly string _imagesDir;

        public TelegramBackupTests()
        {
            Directory.CreateDirectory(_dir);
            _dbPath = Path.Combine(_dir, "pos.db");
            _imagesDir = Path.Combine(_dir, "product_images");
            Directory.CreateDirectory(_imagesDir);
        }

        public void Dispose()
        {
            SqliteConnection.ClearAllPools();
            try { Directory.Delete(_dir, true); } catch { }
        }

        private void AddProduct(string guid, string imagePath, bool deleted = false)
        {
            using var c = new SqliteConnection("Data Source=" + _dbPath); c.Open();
            using var cmd = c.CreateCommand();
            cmd.CommandText = @"INSERT INTO products (guid, name, cost_price, selling_price, stock_quantity, unit_type, is_deleted, image_path, updated_at)
                                VALUES ($g, $g, 1, 2, 1, 0, $d, $p, 1)";
            cmd.Parameters.AddWithValue("$g", guid);
            cmd.Parameters.AddWithValue("$d", deleted ? 1 : 0);
            cmd.Parameters.AddWithValue("$p", imagePath);
            cmd.ExecuteNonQuery();
        }

        private string Image(string name, int bytes)
        {
            var p = Path.Combine(_imagesDir, name);
            var data = new byte[bytes];
            new Random(name.GetHashCode()).NextBytes(data);
            File.WriteAllBytes(p, data);
            return p;
        }

        private string ImagePathOf(string guid)
        {
            using var c = new SqliteConnection("Data Source=" + _dbPath); c.Open();
            using var cmd = c.CreateCommand();
            cmd.CommandText = "SELECT image_path FROM products WHERE guid=$g";
            cmd.Parameters.AddWithValue("$g", guid);
            return (string)cmd.ExecuteScalar()!;
        }

        [Fact]
        public void Package_ContainsDatabaseAndOnlyLiveExistingImages()
        {
            var db = new DatabaseContext(_dbPath);
            AddProduct("a", Image("prod_a.jpg", 1000));
            AddProduct("b", Image("prod_b.jpg", 2000));
            AddProduct("del", Image("prod_del.jpg", 3000), deleted: true);
            AddProduct("gone", Path.Combine(_imagesDir, "prod_gone.jpg"));
            AddProduct("none", "");

            var res = BackupPackage.Build(db, Path.Combine(_dir, "out"), "pkg");

            Assert.Single(res.Parts);
            Assert.Equal(2, res.ImageCount);
            Assert.Equal(1, res.MissingImages);
            using var zip = ZipFile.OpenRead(res.Parts[0]);
            var names = zip.Entries.Select(e => e.FullName).OrderBy(x => x).ToArray();
            Assert.Equal(new[] { "pos_desktop.db", "product_images/prod_a.jpg", "product_images/prod_b.jpg" }, names);
            Assert.Empty(Directory.GetFiles(Path.Combine(_dir, "out"), "*.db")); // vaqtinchalik baza tozalangan
        }

        [Fact]
        public void Package_SplitsIntoPartsUnderLimit_DatabaseOnlyInFirst()
        {
            var db = new DatabaseContext(_dbPath);
            for (int i = 0; i < 6; i++) AddProduct("p" + i, Image($"prod_{i}.jpg", 300 * 1024));
            const long limit = 700 * 1024;

            var res = BackupPackage.Build(db, Path.Combine(_dir, "out"), "pkg", limit);

            Assert.True(res.Parts.Count >= 3, $"qismlar: {res.Parts.Count}");
            Assert.All(res.Parts, p => Assert.True(new FileInfo(p).Length <= limit + 4096, $"{Path.GetFileName(p)} juda katta"));
            Assert.True(BackupPackage.ContainsDatabase(res.Parts[0]));
            Assert.All(res.Parts.Skip(1), p => Assert.False(BackupPackage.ContainsDatabase(p)));
            Assert.Equal(6, res.Parts.Sum(BackupPackage.CountImages));
            Assert.EndsWith("pkg_2-qism.zip", res.Parts[1]);
        }

        [Fact]
        public void Restore_OnAnotherComputer_ExtractsImagesAndRepointsPaths()
        {
            var db = new DatabaseContext(_dbPath);
            AddProduct("a", Image("prod_a.jpg", 1500));
            var res = BackupPackage.Build(db, Path.Combine(_dir, "out"), "pkg");

            // "Yangi kompyuter": rasm yo'li eski joyni ko'rsatadi, papka bo'sh
            using (var c = new SqliteConnection("Data Source=" + _dbPath))
            {
                c.Open();
                using var cmd = c.CreateCommand();
                cmd.CommandText = @"UPDATE products SET image_path='C:\Users\Boshqa\AppData\Local\Programs\LineKassa\product_images\prod_a.jpg'";
                cmd.ExecuteNonQuery();
            }
            var newImages = Path.Combine(_dir, "new_pc_images");

            Assert.Equal(1, BackupPackage.ExtractImages(res.Parts[0], newImages));
            var (fixedCount, missing) = BackupPackage.RepairImagePaths(_dbPath, newImages);

            Assert.Equal(1, fixedCount);
            Assert.Equal(0, missing);
            Assert.Equal(Path.Combine(newImages, "prod_a.jpg"), ImagePathOf("a"));
            Assert.Equal(1500, new FileInfo(ImagePathOf("a")).Length);
        }

        [Fact]
        public void ExtractImages_IgnoresPathTraversalNames()
        {
            var zipPath = Path.Combine(_dir, "evil.zip");
            using (var zip = ZipFile.Open(zipPath, ZipArchiveMode.Create))
            {
                using (var w = new StreamWriter(zip.CreateEntry("product_images/../../evil.jpg").Open())) w.Write("x");
                using (var w = new StreamWriter(zip.CreateEntry("product_images/ok.jpg").Open())) w.Write("y");
            }
            var target = Path.Combine(_dir, "imgs");

            BackupPackage.ExtractImages(zipPath, target);

            Assert.False(File.Exists(Path.Combine(_dir, "evil.jpg")));
            Assert.True(File.Exists(Path.Combine(target, "evil.jpg")) || !File.Exists(Path.Combine(_dir, "evil.jpg")));
            Assert.True(File.Exists(Path.Combine(target, "ok.jpg")));
        }

        [Theory]
        // jadval 23:00; oxirgi zaxira kecha 23:05 → bugun 22:00 da hali kerak emas
        [InlineData("2026-12-02 22:00", "2026-12-01 23:05", null, false)]
        // bugun 23:10, oxirgi zaxira kecha → yuborish kerak
        [InlineData("2026-12-02 23:10", "2026-12-01 23:05", null, true)]
        // kompyuter kecha 23:00 da o'chiq edi, ertalab yoqildi → o'tkazib yuborilgani yuboriladi
        [InlineData("2026-12-02 09:00", "2026-11-30 23:01", null, true)]
        // hech qachon yuborilmagan
        [InlineData("2026-12-02 09:00", null, null, true)]
        // xato bo'lganiga 10 daqiqa bo'ldi → hali qayta urinilmaydi
        [InlineData("2026-12-02 23:20", "2026-12-01 23:05", "2026-12-02 23:10", false)]
        // xatodan 40 daqiqa o'tdi → qayta urinish
        [InlineData("2026-12-02 23:50", "2026-12-01 23:05", "2026-12-02 23:10", true)]
        public void IsDue_FollowsDailySlotAndRetryDelay(string now, string? lastOk, string? lastTry, bool expected)
        {
            DateTime? P(string? s) => s == null ? null : DateTime.Parse(s, System.Globalization.CultureInfo.InvariantCulture);
            Assert.Equal(expected, TelegramBackupRunner.IsDue(P(now)!.Value, 23, 0, P(lastOk), P(lastTry)));
        }

        [Fact]
        public void FindChat_MatchesOnlyThisComputersStartCode()
        {
            var json = JObject.Parse(@"{""ok"":true,""result"":[
                {""update_id"":1,""message"":{""text"":""/start pcAAAA"",""chat"":{""id"":111},""from"":{""first_name"":""Boshqa""}}},
                {""update_id"":2,""message"":{""text"":""/start pcMINE"",""chat"":{""id"":222},""from"":{""first_name"":""Ali"",""username"":""ali_shop""}}},
                {""update_id"":3,""message"":{""text"":""/start"",""chat"":{""id"":333},""from"":{""first_name"":""Kimdir""}}}
            ]}");

            var chat = TelegramBackupService.FindChatInUpdates(json, "pcMINE");

            Assert.NotNull(chat);
            Assert.Equal("222", chat!.ChatId);
            Assert.Equal("Ali (@ali_shop)", chat.Name);
            Assert.Null(TelegramBackupService.FindChatInUpdates(json, "pcNOPE"));
        }

        private sealed class FakeTelegram : HttpMessageHandler
        {
            public readonly List<(string method, string fileName, long size)> Calls = new();
            public bool Fail;
            protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken ct)
            {
                var method = request.RequestUri!.AbsolutePath.Split('/').Last();
                string file = ""; long size = 0;
                if (request.Content is MultipartFormDataContent form)
                    foreach (var part in form)
                        if (part.Headers.ContentDisposition?.Name?.Trim('"') == "document")
                        {
                            file = part.Headers.ContentDisposition.FileName?.Trim('"') ?? "";
                            size = (await part.ReadAsByteArrayAsync(ct)).Length;
                        }
                Calls.Add((method, file, size));
                return Fail
                    ? new HttpResponseMessage(HttpStatusCode.BadRequest) { Content = new StringContent(@"{""ok"":false,""description"":""Bad Request: chat not found""}") }
                    : new HttpResponseMessage(HttpStatusCode.OK) { Content = new StringContent(@"{""ok"":true,""result"":{}}") };
            }
        }

        [Fact]
        public async Task SendNow_UploadsPackageRecordsSuccessAndCleansUp()
        {
            var db = new DatabaseContext(_dbPath);
            AddProduct("a", Image("prod_a.jpg", 5000));
            db.SetSetting("tg_chat_id", "222");
            var fake = new FakeTelegram();
            var runner = new TelegramBackupRunner(db, new TelegramBackupService(fake, "test-token"));

            var res = await runner.SendNowAsync();

            Assert.True(res.Ok, res.Message);
            var doc = Assert.Single(fake.Calls);
            Assert.Equal("sendDocument", doc.method);
            Assert.EndsWith(".zip", doc.fileName);
            Assert.True(doc.size > 5000);
            Assert.NotNull(runner.LastSuccess);
            Assert.Contains("1 ta rasm", runner.LastStatus);
            var tmp = Path.Combine(db.BackupsDirectory, "telegram_tmp");
            Assert.True(!Directory.Exists(tmp) || Directory.GetFiles(tmp).Length == 0);
        }

        [Fact]
        public async Task SendNow_TelegramError_IsExplainedAndNotRecordedAsSuccess()
        {
            var db = new DatabaseContext(_dbPath);
            db.SetSetting("tg_chat_id", "222");
            var runner = new TelegramBackupRunner(db, new TelegramBackupService(new FakeTelegram { Fail = true }, "test-token"));

            var res = await runner.SendNowAsync();

            Assert.False(res.Ok);
            Assert.Contains("chat topilmadi", res.Message);
            Assert.Null(runner.LastSuccess);
            Assert.DoesNotContain("test-token", runner.LastStatus);
        }

        [Fact]
        public async Task SendNow_WithoutConnection_DoesNothing()
        {
            var db = new DatabaseContext(_dbPath);
            var fake = new FakeTelegram();
            var runner = new TelegramBackupRunner(db, new TelegramBackupService(fake, "t"));

            var res = await runner.SendNowAsync();

            Assert.False(res.Ok);
            Assert.Empty(fake.Calls);
        }
    }
}
