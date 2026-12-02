using System;
using System.IO;
using System.Linq;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Threading;
using System.Threading.Tasks;
using Newtonsoft.Json.Linq;

namespace PosElectro.Desktop.Services
{
    public sealed record TelegramChat(string ChatId, string Name);

    /// <summary>
    /// Telegram Bot API bilan ishlash (telefondagi TelegramBackupService'ning kompyuter nusxasi).
    /// Bot telefon bilan bir xil — @SmartKassaBackupBot.
    /// </summary>
    public sealed class TelegramBackupService
    {
        public const string BotUsername = "SmartKassaBackupBot";
        // Telefondagi BackupPreferences.DEFAULT_BOT_TOKEN bilan bir xil
        internal const string DefaultBotToken = "8775476456:AAGo8ZgFbprnem7aWedIqp7QWpj9M0ExA9o";

        private readonly HttpClient _http;
        private readonly string _token;

        public TelegramBackupService(HttpMessageHandler? handler = null, string? token = null)
        {
            _http = handler == null ? new HttpClient() : new HttpClient(handler);
            _http.Timeout = TimeSpan.FromMinutes(10); // 45 MB lik qism sekin internetda ham sig'ishi uchun
            _token = string.IsNullOrWhiteSpace(token) ? DefaultBotToken : token.Trim();
        }

        /// <summary>Botni shu kompyuterga bog'lash havolasi: START bosilganda bot "/start CODE" oladi.</summary>
        public static string StartLink(string code) => $"https://t.me/{BotUsername}?start={code}";

        private string Url(string method) => $"https://api.telegram.org/bot{_token}/{method}";

        /// <summary>
        /// Botga kelgan oxirgi xabarlar ichidan aynan shu kompyuterning kodi bilan "/start CODE" yuborgan chatni topadi.
        /// Bot ko'p do'konga umumiy, shuning uchun "oxirgi yozgan odam" emas, faqat kod bo'yicha tanlanadi.
        /// Yangilanishlar tasdiqlanmaydi (offset) — telefonning ulanishiga xalaqit bermasin.
        /// </summary>
        public async Task<TelegramChat?> FindChatByStartCodeAsync(string code, CancellationToken ct = default)
        {
            var json = await CallAsync(() => new HttpRequestMessage(HttpMethod.Get, Url("getUpdates?limit=100")), ct);
            return FindChatInUpdates(json, code);
        }

        public static TelegramChat? FindChatInUpdates(JObject json, string code)
        {
            var expected = "/start " + code;
            foreach (var upd in (json["result"] as JArray ?? new JArray()).Reverse())
            {
                var msg = upd["message"];
                var text = msg?["text"]?.ToString()?.Trim();
                if (!string.Equals(text, expected, StringComparison.Ordinal)) continue;
                var chat = msg!["chat"];
                var id = chat?["id"]?.ToString();
                if (string.IsNullOrEmpty(id)) continue;
                var first = msg["from"]?["first_name"]?.ToString();
                var user = msg["from"]?["username"]?.ToString();
                var name = !string.IsNullOrWhiteSpace(first) ? first! : chat?["title"]?.ToString() ?? "Foydalanuvchi";
                if (!string.IsNullOrWhiteSpace(user)) name += $" (@{user})";
                return new TelegramChat(id!, name);
            }
            return null;
        }

        public Task SendTextAsync(string chatId, string html, CancellationToken ct = default) =>
            CallAsync(() =>
            {
                var form = new MultipartFormDataContent
                {
                    { new StringContent(chatId.Trim()), "chat_id" },
                    { new StringContent(html), "text" },
                    { new StringContent("HTML"), "parse_mode" }
                };
                return new HttpRequestMessage(HttpMethod.Post, Url("sendMessage")) { Content = form };
            }, ct);

        public Task SendDocumentAsync(string chatId, string filePath, string captionHtml, CancellationToken ct = default) =>
            CallAsync(() =>
            {
                var file = new StreamContent(File.OpenRead(filePath));
                file.Headers.ContentType = new MediaTypeHeaderValue("application/zip");
                var form = new MultipartFormDataContent
                {
                    { new StringContent(chatId.Trim()), "chat_id" },
                    { new StringContent(captionHtml), "caption" },
                    { new StringContent("HTML"), "parse_mode" },
                    { file, "document", Path.GetFileName(filePath) }
                };
                return new HttpRequestMessage(HttpMethod.Post, Url("sendDocument")) { Content = form };
            }, ct);

        private async Task<JObject> CallAsync(Func<HttpRequestMessage> make, CancellationToken ct)
        {
            HttpResponseMessage resp;
            using var req = make();
            try { resp = await _http.SendAsync(req, ct).ConfigureAwait(false); }
            catch (TaskCanceledException) when (!ct.IsCancellationRequested)
            { throw new InvalidOperationException("Telegram javob bermadi (vaqt tugadi). Internetni tekshiring."); }
            catch (HttpRequestException)
            { throw new InvalidOperationException("Telegramga ulanib bo'lmadi. Internetni tekshiring."); }

            using (resp)
            {
                var body = await resp.Content.ReadAsStringAsync(ct).ConfigureAwait(false);
                JObject? json = null;
                try { json = JObject.Parse(body); } catch { }
                if (!resp.IsSuccessStatusCode || json?["ok"]?.Value<bool>() != true)
                {
                    var desc = json?["description"]?.ToString();
                    throw new InvalidOperationException(Explain(desc, (int)resp.StatusCode));
                }
                return json!;
            }
        }

        /// <summary>Telegram xatolarini do'kon egasi tushunadigan tilga o'giradi (tokenni hech qachon ko'rsatmaydi).</summary>
        public static string Explain(string? desc, int status)
        {
            var d = desc ?? string.Empty;
            if (d.Contains("chat not found", StringComparison.OrdinalIgnoreCase))
                return "Telegram chat topilmadi. Botga qayta ulaning.";
            if (d.Contains("bot was blocked", StringComparison.OrdinalIgnoreCase))
                return "Bot Telegramda bloklangan. Botni ochib, blokdan chiqaring va START bosing.";
            if (d.Contains("too large", StringComparison.OrdinalIgnoreCase) || status == 413)
                return "Fayl Telegram uchun juda katta.";
            if (status == 429) return "Telegram juda ko'p so'rov deb to'xtatdi. Birozdan keyin qayta urinib ko'ring.";
            return string.IsNullOrWhiteSpace(d) ? $"Telegram xatosi (HTTP {status})" : $"Telegram xatosi: {d}";
        }
    }
}
