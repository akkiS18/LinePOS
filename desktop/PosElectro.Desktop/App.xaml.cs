using System;
using System.IO;
using System.Windows;

namespace PosElectro.Desktop
{
    public partial class App : Application
    {
        private static void LogUnhandledException(Exception exception)
        {
            try
            {
                var directory = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "LinePOS", "Logs");
                Directory.CreateDirectory(directory);
                File.AppendAllText(Path.Combine(directory, $"errors-{DateTime.Now:yyyy-MM-dd}.log"),
                    $"{DateTimeOffset.Now:O}\n{exception}\n\n");
            }
            catch { /* Logging must not replace the original error. */ }
        }

        protected override void OnStartup(StartupEventArgs e)
        {
            // LinePOS is an English app: dates, month names and number parsing use en-US
            // regardless of the PC's regional settings (money uses the store currency).
            var culture = System.Globalization.CultureInfo.GetCultureInfo("en-US");
            System.Globalization.CultureInfo.DefaultThreadCurrentCulture = culture;
            System.Globalization.CultureInfo.DefaultThreadCurrentUICulture = culture;
            System.Globalization.CultureInfo.CurrentCulture = culture;
            System.Globalization.CultureInfo.CurrentUICulture = culture;
            FrameworkElement.LanguageProperty.OverrideMetadata(typeof(FrameworkElement),
                new FrameworkPropertyMetadata(System.Windows.Markup.XmlLanguage.GetLanguage(culture.IetfLanguageTag)));

            base.OnStartup(e);

            try
            {
                System.Text.Encoding.RegisterProvider(System.Text.CodePagesEncodingProvider.Instance);
            }
            catch { }

            // Barcha ochiladigan oynalarga avtomatik to'q sarlavha paneli (#0F172A) berish
            try
            {
                EventManager.RegisterClassHandler(typeof(Window), FrameworkElement.LoadedEvent, new RoutedEventHandler((s, _) =>
                {
                    if (s is Window w)
                    {
                        Services.WindowStyleHelper.ApplyDarkTheme(w);
                    }
                }));
            }
            catch { }

            // LinePOS: keyboard layout is left as the user set it (no forced en-US).

            bool isShowingError = false;
            DispatcherUnhandledException += (s, args) =>
            {
                LogUnhandledException(args.Exception);
                Console.WriteLine($"DISPATCHER EXCEPTION: {args.Exception}");
                if (isShowingError)
                {
                    args.Handled = true;
                    return;
                }
                isShowingError = true;
                try
                {
                    MessageBox.Show(
                        $"An unexpected error occurred:\n{args.Exception.Message}",
                        "Error",
                        MessageBoxButton.OK,
                        MessageBoxImage.Error);
                }
                catch { }
                finally
                {
                    isShowingError = false;
                }
                args.Handled = true;
            };

            AppDomain.CurrentDomain.UnhandledException += (s, args) =>
            {
                if (args.ExceptionObject is Exception ex)
                {
                    LogUnhandledException(ex);
                    MessageBox.Show(
                        $"Critical error:\n{ex.Message}",
                        "Critical error",
                        MessageBoxButton.OK,
                        MessageBoxImage.Error);
                }
            };
        }
    }
}
