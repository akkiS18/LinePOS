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
    }
}
