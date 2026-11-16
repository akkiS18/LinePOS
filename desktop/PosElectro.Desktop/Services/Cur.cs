namespace PosElectro.Desktop
{
    /// <summary>
    /// Short helpers for showing money in the store currency from anywhere in the app
    /// (lives in the root namespace so every file can use it without a using).
    /// </summary>
    public static class Cur
    {
        /// <summary>"$1,234.56"</summary>
        public static string F(double amount) => Services.StoreCurrency.Current.Format(amount);

        /// <summary>"1,234.56" (no currency symbol)</summary>
        public static string N(double amount) => Services.StoreCurrency.Current.Number(amount);

        /// <summary>Signed: "+$12.00" / "−$12.00"</summary>
        public static string Signed(double amount) => amount > 0 ? "+" + F(amount) : F(amount);

        public static string Symbol => Services.StoreCurrency.Current.Symbol;

        public static string Code => Services.StoreCurrency.Current.Code;

        /// <summary>Input-box text: "8.99" (invariant, currency precision).</summary>
        public static string In(double amount) => Services.StoreCurrency.Current.Input(amount);

        /// <summary>Rounds to the currency precision.</summary>
        public static double R(double amount) => Services.StoreCurrency.Current.Round(amount);

        /// <summary>
        /// Normalises typed numbers to invariant form: "1,250.50" → "1250.50", "1,250" → "1250",
        /// "8,99" → "8.99" (decimal comma), "1 250" → "1250".
        /// </summary>
        public static string Clean(string? s)
        {
            var t = (s ?? string.Empty).Replace(" ", "").Replace(" ", "").Replace("'", "").Trim();
            if (t.Contains('.')) return t.Replace(",", "");
            int commas = 0; foreach (var ch in t) if (ch == ',') commas++;
            if (commas == 0) return t;
            int tail = t.Length - t.LastIndexOf(',') - 1;
            return commas > 1 || tail == 3 ? t.Replace(",", "") : t.Replace(',', '.');
        }

        /// <summary>"1 item" / "3 items" / "2.5 units" (English singular/plural).</summary>
        public static string P(double count, string singular, string? plural = null)
        {
            var n = count.ToString("#,0.##", System.Globalization.CultureInfo.InvariantCulture);
            return n + " " + (count == 1 ? singular : plural ?? singular + "s");
        }

        /// <summary>Tolerance for comparing money amounts.</summary>
        public static double Eps => Services.StoreCurrency.Current.Epsilon;
    }
}
