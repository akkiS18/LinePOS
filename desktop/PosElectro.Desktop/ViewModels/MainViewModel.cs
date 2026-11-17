using System;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Input;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Services;

namespace PosElectro.Desktop.ViewModels
{
    public class MainViewModel : ViewModelBase
    {
        private ViewModelBase _currentView = null!;

        public DatabaseContext Database { get; }
        public ProductService ProductService { get; }
        public CurrencyService CurrencyService { get; }
        public BarcodeScannerService ScannerService { get; }
        public LocalSyncServer SyncServer { get; }
        public StoreLicenseService LicenseService { get; }

        public CashierViewModel CashierVM { get; }
        public InventoryViewModel InventoryVM { get; }
        public DebtsViewModel DebtsVM { get; }
        public ReportsViewModel ReportsVM { get; }
        public SyncViewModel SyncVM { get; }
        public LabelPrintService PrintService => LabelPrintService.Instance;

        public ICommand NavigateCashierCommand { get; }
        public ICommand NavigateInventoryCommand { get; }
        public ICommand NavigateDebtsCommand { get; }
        public ICommand NavigateReportsCommand { get; }
        public ICommand NavigateSyncCommand { get; }
        public ICommand BackupDatabaseCommand { get; }
        public ICommand RestoreDatabaseCommand { get; }
        public ICommand OpenAdminPinSettingsCommand { get; }
        public ICommand LockAdminCommand { get; }
        public ICommand ExportWarehouseCostReportCommand { get; }
        public ICommand CloseImagePreviewCommand { get; }

        // Jonli Wi-Fi sinxron holati
        private int _liveClientsCount;
        public int LiveClientsCount
        {
            get => _liveClientsCount;
            set
            {
                if (SetProperty(ref _liveClientsCount, value))
                {
                    OnPropertyChanged(nameof(IsLiveSyncActive));
                    OnPropertyChanged(nameof(LiveSyncStatusText));
                }
            }
        }
        public bool IsLiveSyncActive => LiveClientsCount > 0;
        public string LiveSyncStatusText => LiveClientsCount > 0 ? $"🟢 {LiveClientsCount} mobile" : "Wi-Fi faol";

        // Yuqori panel soati (maket TopBar: "14:32")
        public string ClockText => DateTime.Now.ToString("HH:mm");
        private System.Windows.Threading.DispatcherTimer? _clockTimer;

        // Microsoft Store license (free trial / full). Locked only when the trial has ended.
        private bool _isDeviceLocked;
        private bool _isBuying;
        private string _purchaseMessage = string.Empty;
        public ICommand BuyCommand { get; }

        // Support dialog
        public const string SupportEmail = "sultonxojakalon@gmail.com";
        private bool _isContactModalOpen;
        public ICommand OpenContactModalCommand { get; }
        public ICommand CloseContactModalCommand { get; }
        public ICommand CopySupportEmailCommand { get; }
        public ICommand EmailSupportCommand { get; }

        // Karta to'lovi soliq foizini sozlash modali
        private bool _isCardTaxModalOpen;
        private string _cardTaxRateInput = "1.8";
        private string _cardTaxErrorMessage = string.Empty;
        public ICommand OpenStoreSetupCommand { get; }
        public ICommand OpenStaffSettingsCommand { get; }
        public ICommand SwitchUserCommand { get; }
        public ICommand OpenShiftCommand { get; }
        public ICommand PayInOutCommand { get; }
        public ICommand CloseShiftCommand { get; }
        public ICommand ShiftReportCommand { get; }

        /// <summary>Store setup (currency, receipt header, sales tax). Mandatory on first run.</summary>
        public void OpenStoreSetup(bool firstRun)
        {
            var before = Services.StoreCurrency.Current.Code;
            var dlg = new Views.StoreSetupDialog(firstRun) { Owner = System.Windows.Application.Current?.MainWindow };
            if (dlg.ShowDialog() != true) return;
            if (!firstRun && before != Services.StoreCurrency.Current.Code)
            {
                System.Windows.MessageBox.Show("The new currency is saved. Restart LinePOS to show it on every screen.",
                    "Store setup", System.Windows.MessageBoxButton.OK, System.Windows.MessageBoxImage.Information);
            }
        }

        public ICommand OpenCardTaxModalCommand { get; }
        public ICommand CloseCardTaxModalCommand { get; }
        public ICommand SaveCardTaxCommand { get; }

        // ---- Ko'rinish: yorug' / qorong'i / tizim bo'yicha ----
        /// <summary>"light", "dark" yoki "system" — sozlamalar menyusidagi tanlov.</summary>
        public string ThemeModeSetting => Services.ThemeManager.ToSetting(Services.ThemeManager.Mode);
        public ICommand SetThemeCommand => _setThemeCommand ??= new RelayCommand<object>(p =>
        {
            Services.ThemeManager.Apply(Services.ThemeManager.Parse(p?.ToString()));
            OnPropertyChanged(nameof(ThemeModeSetting));
        });
        private ICommand? _setThemeCommand;

        public MainViewModel()
        {
            Instance = this;
            Database = new DatabaseContext();
            Services.ThemeManager.Initialize(Database);
            Staff.StaffSession.Current.Initialize(Database);
            Services.AdminGate.Current.Initialize(Database);
            Services.StoreCurrency.Current.Initialize(Database);
            Services.StoreProfile.Current.Initialize(Database);
            ProductService = new ProductService(Database);
            CurrencyService = new CurrencyService(Database);
            ScannerService = new BarcodeScannerService();
            SyncServer = new LocalSyncServer(Database, CurrencyService);
            LicenseService = new StoreLicenseService(Database);
            _isDeviceLocked = LicenseService.IsLocked;
            LicenseService.LicenseChanged += () => App.Current?.Dispatcher.Invoke(OnLicenseChanged);
            _ = LicenseService.RefreshAsync();

            CashierVM = new CashierViewModel(Database, ProductService, CurrencyService);

            _clockTimer = new System.Windows.Threading.DispatcherTimer { Interval = TimeSpan.FromSeconds(15) };
            _clockTimer.Tick += (_, _) => OnPropertyChanged(nameof(ClockText));
            _clockTimer.Start();
            InventoryVM = new InventoryViewModel(Database, ProductService, CurrencyService);

            // Kassada topilmagan shtrix-kod uchun "Ha, qo'shish" tanlanganda omborga yangi mahsulot qo'shish oynasiga o'tish
            CashierVM.RequestOpenAddProductWithBarcode += barcode =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    if (!Staff.StaffSession.Current.EnsureManager("Adding products needs a manager's approval.")) return;
                    InventoryVM.Refresh();
                    InventoryVM.OpenAddProduct(barcode);
                    CurrentView = InventoryVM;
                });
            };

            ReportsVM = new ReportsViewModel(Database, CurrencyService);
            DebtsVM = new DebtsViewModel(Database);
            DebtsVM.RequestOpenCashierForCustomer += customer =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    CashierVM.SetDebtCustomer(customer);
                    CurrentView = CashierVM;
                });
            };
            SyncVM = new SyncViewModel(SyncServer, Database);

            SyncServer.LiveClientsCountChanged += count =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    LiveClientsCount = count;
                });
            };

            // Orqa fonda Markaziy bank kursini yangilash
            _ = CurrencyService.FetchLatestUsdRateAsync();

            // Standart boshlang'ich oyna: Har doim KASSA bo'lib ochiladi!
            CurrentView = CashierVM;

            NavigateCashierCommand = new RelayCommand(() =>
            {
                CashierVM.RefreshCategories();
                CashierVM.RefreshProducts();
                CurrentView = CashierVM;
            });
            NavigateInventoryCommand = new RelayCommand(() =>
            {
                InventoryVM.Refresh();
                CurrentView = InventoryVM;
            });
            NavigateDebtsCommand = new RelayCommand(() =>
            {
                DebtsVM.RefreshSummary();
                DebtsVM.RefreshCustomers();
                CurrentView = DebtsVM;
            });
            NavigateReportsCommand = new RelayCommand(() =>
            {
                ReportsVM.LoadData();
                CurrentView = ReportsVM;
            });
            NavigateSyncCommand = new RelayCommand(() => CurrentView = SyncVM);
            BackupDatabaseCommand = new RelayCommand(PerformDatabaseBackup);
            RestoreDatabaseCommand = new RelayCommand(() =>
            {
                if (Staff.StaffSession.Current.EnsureOwner("Restoring a backup replaces all data. Owner approval is required.")) PerformDatabaseRestore();
            });
            ExportWarehouseCostReportCommand = new RelayCommand(() =>
            {
                if (Services.AdminGate.Current.EnsureUnlocked("Admin PIN is required to open the cost report."))
                    ExcelExportService.ExportWarehouseCostReport(Database, CurrencyService);
            });
            OpenAdminPinSettingsCommand = new RelayCommand(() =>
                new Views.AdminPinSettingsDialog { Owner = Application.Current?.MainWindow }.ShowDialog());
            LockAdminCommand = new RelayCommand(() => Services.AdminGate.Current.Lock());
            CloseImagePreviewCommand = new RelayCommand(CloseImage);

            BuyCommand = new RelayCommand(async () =>
            {
                if (IsBuying) return;
                IsBuying = true;
                PurchaseMessage = string.Empty;
                try
                {
                    var owner = Application.Current?.MainWindow;
                    var ok = owner != null && await LicenseService.PurchaseAsync(owner);
                    if (!ok && LicenseService.State != StoreLicenseState.Full)
                        PurchaseMessage = StoreLicenseService.IsPackaged()
                            ? "The purchase was not completed. Check your internet connection and try again."
                            : "Purchases are available in the Microsoft Store version only.";
                }
                finally
                {
                    IsBuying = false;
                }
            });

            OpenContactModalCommand = new RelayCommand(() => IsContactModalOpen = true);
            CloseContactModalCommand = new RelayCommand(() => IsContactModalOpen = false);

            OpenStoreSetupCommand = new RelayCommand(() =>
            {
                if (Staff.StaffSession.Current.EnsureOwner("Store setup can only be changed by the owner.")) OpenStoreSetup(firstRun: false);
            });
            OpenStaffSettingsCommand = new RelayCommand(() =>
            {
                if (!Staff.StaffSession.Current.EnsureOwner("Staff settings can only be changed by the owner.")) return;
                new Views.StaffSettingsDialog { Owner = Application.Current?.MainWindow }.ShowDialog();
            });
            SwitchUserCommand = new RelayCommand(() =>
            {
                var w = Application.Current?.MainWindow;
                if (!Staff.StaffSession.Current.ShowSignIn(w)) w?.Close();
            });
            OpenShiftCommand = new RelayCommand(() => Views.ShiftDialogs.OpenShift(Application.Current?.MainWindow));
            PayInOutCommand = new RelayCommand(() => Views.ShiftDialogs.CashMovement(Application.Current?.MainWindow));
            CloseShiftCommand = new RelayCommand(() => Views.ShiftDialogs.CloseShift(Application.Current?.MainWindow));
            ShiftReportCommand = new RelayCommand(() =>
            {
                var s = Staff.StaffSession.Current;
                if (s.OpenShift == null) return;
                Views.ShiftDialogs.ShowReport(Application.Current?.MainWindow, s.Store.BuildSummary(s.OpenShift.Guid));
            });
            OpenCardTaxModalCommand = new RelayCommand(() =>
            {
                if (!Services.AdminGate.Current.EnsureUnlocked("Admin PIN is required to change the card fee.")) return;
                CardTaxRateInput = Database.GetCardTaxRate().ToString("0.##");
                CardTaxErrorMessage = string.Empty;
                IsCardTaxModalOpen = true;
            });

            CloseCardTaxModalCommand = new RelayCommand(() =>
            {
                IsCardTaxModalOpen = false;
                CardTaxErrorMessage = string.Empty;
            });

            SaveCardTaxCommand = new RelayCommand(() =>
            {
                var raw = Cur.Clean(CardTaxRateInput);
                if (double.TryParse(raw, System.Globalization.NumberStyles.Any, System.Globalization.CultureInfo.InvariantCulture, out var rate) && rate >= 0 && rate <= 100)
                {
                    rate = Math.Round(rate, 2);
                    Database.SetCardTaxRate(rate);
                    CashierVM.CurrentCardTaxRate = rate;
                    IsCardTaxModalOpen = false;
                    CashierVM.ShowToast("Card fee saved! 🎉", $"Card payments fee set to {rate}%");
                }
                else
                {
                    CardTaxErrorMessage = "Enter a percentage from 0 to 100 (e.g. 1.8)";
                }
            });

            CopySupportEmailCommand = new RelayCommand(() =>
            {
                try
                {
                    Clipboard.SetText(SupportEmail);
                    CashierVM.ShowToast("Copied", SupportEmail);
                }
                catch { }
            });

            EmailSupportCommand = new RelayCommand(() =>
            {
                try
                {
                    Process.Start(new ProcessStartInfo { FileName = "mailto:" + SupportEmail + "?subject=LinePOS%20support", UseShellExecute = true });
                }
                catch
                {
                    try { Clipboard.SetText(SupportEmail); } catch { }
                }
            });

            // Baza mahsulotlari o'zgarganda barcha ekranlarni real-vaqtda yangilash
            Database.ProductsChanged += () =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    CashierVM.RefreshCategories();
                    CashierVM.RefreshProducts();
                    InventoryVM.Refresh();
                    ReportsVM.LoadData();
                    DebtsVM.RefreshSummary();
                    DebtsVM.RefreshCustomers();
                });
            };

            // Shtrix-kod o'qilganda: FAQAT KASSA oynasida bo'lsagina savatga qo'shish!
            ScannerService.BarcodeScanned += barcode =>
            {
                if (CurrentView == CashierVM)
                {
                    CashierVM.HandleBarcodeScanned(barcode);
                }
            };

            // Telefondan sinxronizatsiya bo'lganda ekranlarni yangilash
            SyncServer.DataSynced += () =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    CashierVM.RefreshCategories();
                    CashierVM.RefreshProducts();
                    InventoryVM.Refresh();
                    ReportsVM.LoadData();
                    DebtsVM.RefreshSummary();
                    DebtsVM.RefreshCustomers();
                });
            };
        }

        // ---- Maket 6.6: "Zaxira nusxa saqlandi" bildirishnomasi (faqat ko'rsatish) ----
        private string _backupToastPath = string.Empty;
        private bool _isBackupToastVisible;
        public bool IsBackupToastVisible { get => _isBackupToastVisible; set => SetProperty(ref _isBackupToastVisible, value); }
        private string _backupToastText = string.Empty;
        public string BackupToastText { get => _backupToastText; set => SetProperty(ref _backupToastText, value); }
        private ICommand? _closeBackupToastCommand;
        public ICommand CloseBackupToastCommand => _closeBackupToastCommand ??= new RelayCommand(() => IsBackupToastVisible = false);
        private ICommand? _openBackupFolderCommand;
        public ICommand OpenBackupFolderCommand => _openBackupFolderCommand ??= new RelayCommand(() =>
        {
            try
            {
                Process.Start(new ProcessStartInfo
                {
                    FileName = "explorer.exe",
                    Arguments = $"/select,\"{_backupToastPath}\"",
                    UseShellExecute = true
                });
            }
            catch { }
            IsBackupToastVisible = false;
        });

        public void PerformDatabaseBackup()
        {
            try
            {
                var sfd = new Microsoft.Win32.SaveFileDialog
                {
                    Title = "Save a LinePOS backup",
                    Filter = "LinePOS backup (*.db)|*.db|All files (*.*)|*.*",
                    FileName = $"LinePOS_Backup_{DateTime.Now:yyyy-MM-dd_HHmm}.db"
                };

                if (sfd.ShowDialog() == true)
                {
                    Database.BackupDatabase(sfd.FileName);
                    var fi = new FileInfo(sfd.FileName);
                    var sizeKb = fi.Exists ? (fi.Length / 1024.0) : 0;

                    // Maket 6.6: natija pastdagi bildirishnomada (avval MessageBox edi). Zaxiralashning o'zi o'zgarmagan.
                    _backupToastPath = sfd.FileName;
                    BackupToastText = $"{sfd.FileName} · {(sizeKb >= 1024 ? $"{sizeKb / 1024:N1} MB" : $"{sizeKb:N1} KB")}";
                    IsBackupToastVisible = true;
                }
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Could not create the backup:\n{ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
            }
        }

        private bool _isRestoringDatabase;
        public async void PerformDatabaseRestore()
        {
            if(_isRestoringDatabase)return;
            _isRestoringDatabase=true;
            try
            {
                var ofd = new Microsoft.Win32.OpenFileDialog
                {
                    Title = "Restore LinePOS from a backup file",
                    Filter = "LinePOS backup (*.db)|*.db|All files (*.*)|*.*"
                };

                if (ofd.ShowDialog() == true)
                {
                    var (backupLastSale, lostSales, lostAmount) = Database.PreviewRestoreLoss(ofd.FileName);
                    var dlg = new Views.RestoreConfirmDialog(ofd.FileName, backupLastSale, lostSales, lostAmount)
                    {
                        Owner = Application.Current?.MainWindow
                    };
                    if (dlg.ShowDialog() != true) return;

                    var wasRunning=SyncServer.IsRunning;
                    try {
                        await SyncServer.StopAndWaitAsync();
                        Database.RestoreDatabase(ofd.FileName);
                        CashierVM.ReloadDebtDatabase();
                        DebtsVM.ReloadDebtDatabase();
                        Staff.StaffSession.Current.Reload();
                        Services.AdminGate.Current.Reload();
                    } finally { if(wasRunning)SyncServer.Start(); }

                    // Re-initialize view models
                    CashierVM.RefreshProducts();
                    CashierVM.RefreshCategories();
                    CashierVM.RefreshActiveCustomers();
                    InventoryVM.Refresh();
                    DebtsVM.RefreshAll();
                    ReportsVM.LoadData();

                    MessageBox.Show(
                        "✅ Data restored from the backup!\n\n" +
                        "All products, customer balances and reports were refreshed.",
                        "Restore complete",
                        MessageBoxButton.OK,
                        MessageBoxImage.Information);
                }
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Could not restore the backup:\n{ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
            }
            finally { _isRestoringDatabase=false; }
        }

        public ViewModelBase CurrentView
        {
            get => _currentView;
            set
            {
                if (SetProperty(ref _currentView, value))
                {
                    OnPropertyChanged(nameof(IsCashierSelected));
                    OnPropertyChanged(nameof(IsInventorySelected));
                    OnPropertyChanged(nameof(IsDebtsSelected));
                    OnPropertyChanged(nameof(IsReportsSelected));
                    OnPropertyChanged(nameof(IsSyncSelected));
                }
            }
        }

        public bool IsCashierSelected => CurrentView == CashierVM;
        public bool IsInventorySelected => CurrentView == InventoryVM;
        public bool IsDebtsSelected => CurrentView == DebtsVM;
        public bool IsReportsSelected => CurrentView == ReportsVM;
        public bool IsSyncSelected => CurrentView == SyncVM;

        public bool IsDeviceLocked
        {
            get => _isDeviceLocked;
            set => SetProperty(ref _isDeviceLocked, value);
        }

        public bool IsBuying
        {
            get => _isBuying;
            set => SetProperty(ref _isBuying, value);
        }

        public string PurchaseMessage
        {
            get => _purchaseMessage;
            set => SetProperty(ref _purchaseMessage, value);
        }

        public bool IsTrial => LicenseService.State == StoreLicenseState.Trial;
        public int TrialDaysLeft => LicenseService.TrialDaysLeft;
        public string TrialBannerText => TrialDaysLeft switch
        {
            <= 0 => "Free trial ends today",
            1 => "Free trial: 1 day left",
            _ => $"Free trial: {Cur.P(TrialDaysLeft, "day")} left"
        };
        public string SupportEmailText => SupportEmail;

        private void OnLicenseChanged()
        {
            IsDeviceLocked = LicenseService.IsLocked;
            if (!IsDeviceLocked) PurchaseMessage = string.Empty;
            OnPropertyChanged(nameof(IsTrial));
            OnPropertyChanged(nameof(TrialDaysLeft));
            OnPropertyChanged(nameof(TrialBannerText));
        }

        public bool IsContactModalOpen
        {
            get => _isContactModalOpen;
            set => SetProperty(ref _isContactModalOpen, value);
        }

        public bool IsCardTaxModalOpen
        {
            get => _isCardTaxModalOpen;
            set => SetProperty(ref _isCardTaxModalOpen, value);
        }

        public string CardTaxRateInput
        {
            get => _cardTaxRateInput;
            set => SetProperty(ref _cardTaxRateInput, value);
        }

        public string CardTaxErrorMessage
        {
            get => _cardTaxErrorMessage;
            set => SetProperty(ref _cardTaxErrorMessage, value);
        }

        // --- Mahsulot rasmini to'liq ekranda ko'rish (Lightbox) ---
        public static MainViewModel? Instance { get; private set; }

        public static void ShowImage(string? imagePath, string title)
        {
            if (string.IsNullOrWhiteSpace(imagePath) || !System.IO.File.Exists(imagePath)) return;
            if (Instance == null) return;
            Instance.PreviewImagePath = imagePath;
            Instance.PreviewImageTitle = string.IsNullOrWhiteSpace(title) ? "Product image" : title;
            Instance.PreviewImageMeta = string.Empty;
            Instance.PreviewImagePrice = string.Empty;
            Instance._previewAddToCart = null;
            Instance.OnPropertyChanged(nameof(HasPreviewAddToCart));
            Instance.IsImagePreviewOpen = true;
        }

        /// <summary>Kassadan ochilganda (maket 1.12): qoldiq/shtrix-kod, narx va "Savatga +1" (mavjud savatga qo'shish).</summary>
        public static void ShowImage(string? imagePath, string title, string meta, string priceText, Action? addToCart)
        {
            if (string.IsNullOrWhiteSpace(imagePath) || !System.IO.File.Exists(imagePath)) return;
            if (Instance == null) return;
            ShowImage(imagePath, title);
            Instance.PreviewImageMeta = meta ?? string.Empty;
            Instance.PreviewImagePrice = priceText ?? string.Empty;
            Instance._previewAddToCart = addToCart;
            Instance.OnPropertyChanged(nameof(HasPreviewAddToCart));
        }

        private Action? _previewAddToCart;
        public bool HasPreviewAddToCart => _previewAddToCart != null;
        public ICommand PreviewAddToCartCommand => _previewAddToCartCommand ??= new RelayCommand(() => _previewAddToCart?.Invoke());
        private ICommand? _previewAddToCartCommand;

        private string _previewImageMeta = string.Empty;
        public string PreviewImageMeta { get => _previewImageMeta; set => SetProperty(ref _previewImageMeta, value); }

        private string _previewImagePrice = string.Empty;
        public string PreviewImagePrice { get => _previewImagePrice; set => SetProperty(ref _previewImagePrice, value); }

        public static void CloseImage()
        {
            if (Instance == null) return;
            Instance.IsImagePreviewOpen = false;
            Instance.PreviewImagePath = null;
        }

        private bool _isImagePreviewOpen;
        public bool IsImagePreviewOpen
        {
            get => _isImagePreviewOpen;
            set => SetProperty(ref _isImagePreviewOpen, value);
        }

        private string? _previewImagePath;
        public string? PreviewImagePath
        {
            get => _previewImagePath;
            set => SetProperty(ref _previewImagePath, value);
        }

        private string _previewImageTitle = string.Empty;
        public string PreviewImageTitle
        {
            get => _previewImageTitle;
            set => SetProperty(ref _previewImageTitle, value);
        }
    }
}
