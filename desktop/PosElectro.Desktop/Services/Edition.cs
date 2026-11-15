namespace PosElectro.Desktop.Services
{
    /// <summary>
    /// LinePOS (Microsoft Store, western markets) edition switches.
    /// This branch is a fork of the Uzbek "Line kassa" desktop app; features that only make sense there are switched off here.
    /// </summary>
    public static class Edition
    {
        public const string ProductName = "LinePOS";

        /// <summary>Wi-Fi sync with the Android app. Off in v1: the Android app is Uzbek-only and not on Google Play.</summary>
        public const bool PhoneSyncEnabled = false;

        /// <summary>USD/UZS rate from the Central Bank of Uzbekistan. Off: LinePOS works in one store currency and makes no network calls.</summary>
        public const bool ExchangeRateEnabled = false;
    }
}
