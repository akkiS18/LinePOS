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
        private readonly System.Threading.Timer _dailyBackupTimer;
        private readonly System.Threading.Timer _telegramBackupTimer;
        public TelegramBackupRunner TelegramBackup { get; }
        public ICommand OpenTelegramBackupCommand { get; }
        public ProductService ProductService { get; }
        public CurrencyService CurrencyService { get; }
        public BarcodeScannerService ScannerService { get; }
        public LocalSyncServer SyncServer { get; }
        public DeviceLicensingService LicensingService { get; }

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
        public ICommand CopyPreviewImageCommand { get; }
        public ICommand SavePreviewImageCommand { get; }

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
        public string LiveSyncStatusText => LiveClientsCount > 0 ? $"🟢 {LiveClientsCount} ta mobil" : "Wi-Fi faol";

        // Yuqori panel soati (maket TopBar: "14:32")
        public string ClockText => DateTime.Now.ToString("HH:mm");
        private System.Windows.Threading.DispatcherTimer? _clockTimer;

        // Aktivatsiya holatlari va buyruqlari
        private bool _isDeviceLocked;
        private bool _isPinModalOpen;
        private string _pinInputText = string.Empty;
        private bool _isPinVisible;
        private string _pinErrorMessage = string.Empty;
        private bool _isCopiedNoticeVisible;
        private int _logoClickCount;
        private long _lastLogoClickTime;

        public ICommand OpenPinModalCommand { get; }
        public ICommand ClosePinModalCommand { get; }
        public ICommand SubmitPinCommand { get; }
        public ICommand TogglePinVisibilityCommand { get; }
        public ICommand CopyDeviceIdCommand { get; }
        public ICommand LogoClickCommand { get; }

        // Ishlab chiqaruvchi bilan bog'lanish modali
        private bool _isContactModalOpen;
        public ICommand OpenContactModalCommand { get; }
        public ICommand CloseContactModalCommand { get; }
        public ICommand CopyPhoneCommand { get; }
        public ICommand OpenTelegramCommand { get; }

        // Karta to'lovi soliq foizini sozlash modali
        private bool _isCardTaxModalOpen;
        private string _cardTaxRateInput = "1.8";
        private string _cardTaxErrorMessage = string.Empty;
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
            Services.AdminGate.Current.Initialize(Database);
            ProductService = new ProductService(Database);
            CurrencyService = new CurrencyService(Database);
            ScannerService = new BarcodeScannerService();
            SyncServer = new LocalSyncServer(Database, CurrencyService);
            LicensingService = new DeviceLicensingService(Database);

            _isDeviceLocked = !LicensingService.IsActivated;

            LicensingService.ActivationStateChanged += activated =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    IsDeviceLocked = !activated;
                    OnPropertyChanged(nameof(LockTitle));
                    OnPropertyChanged(nameof(LockMessage));
                    if (activated)
                    {
                        IsPinModalOpen = false;
                        PinErrorMessage = string.Empty;
                    }
                });
            };
            LicensingService.WarningChanged += () =>
                App.Current?.Dispatcher.Invoke(() =>
                {
                    OnPropertyChanged(nameof(LicenseWarning));
                    OnPropertyChanged(nameof(HasLicenseWarning));
                });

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
                    InventoryVM.Refresh();
                    InventoryVM.OpenAddProduct(barcode);
                    CurrentView = InventoryVM;
                });
            };

            // Tovar formasidagi "Savatga qo'shish": tovar kassa savatiga tushadi va kassa ochiladi
            InventoryVM.RequestAddToCart += product =>
            {
                App.Current?.Dispatcher.Invoke(() =>
                {
                    CashierVM.AddToCart(product);
                    CurrentView = CashierVM;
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

            // Kunlik avtomatik zaxira (oxirgi 14 kun, .zip): ishga tushgandan 2 daqiqa keyin, so'ng har soatda
            // tekshiriladi — dastur tunda ham yopilmasa (tray), sana o'zgarganda yangi kunning zaxirasi olinadi.
            _dailyBackupTimer = new System.Threading.Timer(_ =>
            {
                try { Database.CompactSyncJournal(); } catch (Exception ex) { try { Debug.WriteLine("Jurnal tozalash xatosi: " + ex.Message); } catch { } }
                try { Database.DailyBackup(); }
                catch (Exception ex) { try { Debug.WriteLine("Kunlik zaxira xatosi: " + ex.Message); } catch { } }
            }, null, TimeSpan.FromMinutes(2), TimeSpan.FromHours(1));

            // Telegramga kunlik zaxira (baza + rasmlar): har 10 daqiqada vaqti kelganmi tekshiriladi
            TelegramBackup = new TelegramBackupRunner(Database);
            _telegramBackupTimer = new System.Threading.Timer(_ =>
            {
                try { TelegramBackup.RunIfDueAsync().GetAwaiter().GetResult(); }
                catch (Exception ex) { try { Debug.WriteLine("Telegram zaxira xatosi: " + ex.Message); } catch { } }
            }, null, TimeSpan.FromMinutes(3), TimeSpan.FromMinutes(10));
            OpenTelegramBackupCommand = new RelayCommand(() =>
            {
                if (!Services.AdminGate.Current.EnsureUnlocked("Telegram zaxirani sozlash uchun Admin PIN kerak.")) return;
                new Views.TelegramBackupDialog(TelegramBackup) { Owner = Application.Current?.MainWindow }.ShowDialog();
            });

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
                if (Services.AdminGate.Current.EnsureUnlocked("Bazani tiklash uchun Admin PIN kerak.")) PerformDatabaseRestore();
            });
            ExportWarehouseCostReportCommand = new RelayCommand(() =>
            {
                if (Services.AdminGate.Current.EnsureUnlocked("Tan narx hisobotini ochish uchun Admin PIN kerak."))
                    ExcelExportService.ExportWarehouseCostReport(Database, CurrencyService);
            });
            OpenAdminPinSettingsCommand = new RelayCommand(() =>
                new Views.AdminPinSettingsDialog { Owner = Application.Current?.MainWindow }.ShowDialog());
            LockAdminCommand = new RelayCommand(() => Services.AdminGate.Current.Lock());
            CloseImagePreviewCommand = new RelayCommand(CloseImage);
            CopyPreviewImageCommand = new RelayCommand(() =>
            {
                var res = ProductImageClipboard.CopyImageToClipboard(PreviewImagePath);
                if (res.Success)
                    ShowPreviewNotice("Rasm nusxalandi — Ctrl+V bilan joylashtiring", isError: false, markCopied: true);
                else
                    ShowPreviewNotice(res.Error ?? "Rasmni nusxalab bo'lmadi", isError: true);
            });
            SavePreviewImageCommand = new RelayCommand(() =>
            {
                var res = ProductImageClipboard.SaveImageWithDialog(PreviewImagePath, PreviewImageTitle, Application.Current?.MainWindow);
                if (res.Saved)
                    ShowPreviewNotice($"Saqlandi: {Path.GetFileName(res.SavedPath)}", isError: false, markCopied: false, seconds: 2.8);
                else if (!res.Cancelled)
                    ShowPreviewNotice(res.Error ?? "Rasmni saqlab bo'lmadi", isError: true);
            });

            OpenPinModalCommand = new RelayCommand(() =>
            {
                PinInputText = string.Empty;
                PinErrorMessage = string.Empty;
                IsPinVisible = false; // Xavfsiz: har doim yashirin holda ochiladi
                IsPinModalOpen = true;
            });

            ClosePinModalCommand = new RelayCommand(() =>
            {
                IsPinModalOpen = false;
                PinInputText = string.Empty;
                PinErrorMessage = string.Empty;
                IsPinVisible = false;
            });

            TogglePinVisibilityCommand = new RelayCommand(() =>
            {
                IsPinVisible = !IsPinVisible;
            });

            SubmitPinCommand = new RelayCommand(async () =>
            {
                if (string.IsNullOrWhiteSpace(PinInputText))
                {
                    PinErrorMessage = "Aktivatsiya paroli yoki telefon kodini kiriting.";
                    return;
                }

                // Kodni taxmin qilib topishga qarshi: 5 ta xatodan keyin 5 daqiqa kutish
                if (DateTime.UtcNow < _pinLockedUntil)
                {
                    var wait = (int)Math.Ceiling((_pinLockedUntil - DateTime.UtcNow).TotalMinutes);
                    PinErrorMessage = $"Ko'p marta xato kiritildi. {wait} daqiqadan keyin urinib ko'ring.";
                    return;
                }

                var result = await LicensingService.ActivateAsync(PinInputText);
                if (result == ActivationResult.Ok)
                {
                    _pinFailures = 0;
                    IsPinModalOpen = false;
                    PinInputText = string.Empty;
                    PinErrorMessage = string.Empty;
                    if (!LicensingService.IsActivated)
                    {
                        // Parol to'g'ri, lekin muddat/internet sababli hali yopiq
                        OnPropertyChanged(nameof(LockTitle));
                        OnPropertyChanged(nameof(LockMessage));
                    }
                    return;
                }

                if (result == ActivationResult.WrongCode && ++_pinFailures >= 5)
                {
                    _pinFailures = 0;
                    _pinLockedUntil = DateTime.UtcNow.AddMinutes(5);
                }
                PinErrorMessage = result switch
                {
                    ActivationResult.NoInternet => "Internet yo'q. Aktivatsiya paroli faqat internet bilan ishlaydi — internetsiz dasturchidan 8 xonali telefon kodini oling.",
                    ActivationResult.Blocked => "Dastur dasturchi tomonidan bloklangan. Faqat dasturchi bergan 8 xonali telefon kodi ochadi.",
                    ActivationResult.CodeAlreadyUsed => "Bu kod allaqachon ishlatilgan. Dasturchidan yangi kod oling.",
                    _ => "Kod noto'g'ri. Qayta tekshirib kiriting."
                };
            });

            CopyDeviceIdCommand = new RelayCommand(() =>
            {
                try
                {
                    Clipboard.SetText(DeviceId);
                    IsCopiedNoticeVisible = true;
                    System.Threading.Tasks.Task.Delay(2500).ContinueWith(_ =>
                    {
                        App.Current?.Dispatcher.Invoke(() => IsCopiedNoticeVisible = false);
                    });
                }
                catch { }
            });

            LogoClickCommand = new RelayCommand(() =>
            {
                var now = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
                if (now - _lastLogoClickTime < 600)
                {
                    _logoClickCount++;
                    if (_logoClickCount >= 3)
                    {
                        _logoClickCount = 0;
                        PinInputText = string.Empty;
                        PinErrorMessage = string.Empty;
                        IsPinModalOpen = true;
                    }
                }
                else
                {
                    _logoClickCount = 1;
                }
                _lastLogoClickTime = now;
            });

            OpenContactModalCommand = new RelayCommand(() => IsContactModalOpen = true);
            CloseContactModalCommand = new RelayCommand(() => IsContactModalOpen = false);

            OpenCardTaxModalCommand = new RelayCommand(() =>
            {
                if (!Services.AdminGate.Current.EnsureUnlocked("Karta foizini o'zgartirish uchun Admin PIN kerak.")) return;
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
                var raw = (CardTaxRateInput ?? string.Empty).Replace(" ", "").Replace("\u00A0", "").Replace(',', '.').Trim();
                if (double.TryParse(raw, System.Globalization.NumberStyles.Any, System.Globalization.CultureInfo.InvariantCulture, out var rate) && rate >= 0 && rate <= 100)
                {
                    rate = Math.Round(rate, 2);
                    Database.SetCardTaxRate(rate);
                    CashierVM.CurrentCardTaxRate = rate;
                    IsCardTaxModalOpen = false;
                    CashierVM.ShowToast("Soliq foizi saqlandi! 🎉", $"Karta to'lovlari uchun belgilandi: {rate}%");
                }
                else
                {
                    CardTaxErrorMessage = "0 dan 100 gacha to'g'ri foiz kiriting (masalan: 1.8)";
                }
            });

            CopyPhoneCommand = new RelayCommand(() =>
            {
                try
                {
                    Clipboard.SetText("+998957208833");
                    MessageBox.Show("Telefon raqam nusxalandi: +998 95 720 88 33", "Nusxalandi", MessageBoxButton.OK, MessageBoxImage.Information);
                }
                catch { }
            });

            OpenTelegramCommand = new RelayCommand(() =>
            {
                try
                {
                    Process.Start(new ProcessStartInfo
                    {
                        FileName = "https://t.me/S18_2003",
                        UseShellExecute = true
                    });
                }
                catch
                {
                    Clipboard.SetText("@S18_2003");
                    MessageBox.Show("Telegram username nusxalandi: @S18_2003", "Telegram", MessageBoxButton.OK, MessageBoxImage.Information);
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
                    Title = "Line kassa ma'lumotlar bazasini saqlash (Zaxira nusxa)",
                    Filter = "SQLite Baza fayli (*.db)|*.db|Barcha fayllar (*.*)|*.*",
                    FileName = $"LineKassa_Baza_{DateTime.Now:yyyy-MM-dd_HHmm}.db"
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
                MessageBox.Show($"Zaxira nusxa olishda xatolik yuz berdi:\n{ex.Message}", "Xatolik", MessageBoxButton.OK, MessageBoxImage.Error);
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
                    Title = "Line kassa ma'lumotlar bazasini tiklash (Zaxira fayldan)",
                    Filter = "Zaxira fayli (*.db, *.zip)|*.db;*.zip|Barcha fayllar (*.*)|*.*",
                    InitialDirectory = Directory.Exists(Database.BackupsDirectory) ? Database.BackupsDirectory : null
                };

                if (ofd.ShowDialog() != true) return;
                bool isZip = string.Equals(Path.GetExtension(ofd.FileName), ".zip", StringComparison.OrdinalIgnoreCase);

                // Telegram zaxirasining 2-, 3-qismlari: bazasiz, faqat rasmlar — bazaga tegmay rasmlarni qaytaramiz
                if (isZip && !BackupPackage.ContainsDatabase(ofd.FileName))
                {
                    var count = BackupPackage.CountImages(ofd.FileName);
                    if (count == 0) throw new InvalidOperationException("Zip ichida baza ham, tovar rasmlari ham topilmadi.");
                    if (MessageBox.Show($"Bu faylda faqat tovar rasmlari bor ({count} ta).\nBaza o'zgarmaydi — rasmlar tovarlarga qaytariladi. Davom etilsinmi?",
                            "Rasmlarni tiklash", MessageBoxButton.YesNo, MessageBoxImage.Question) != MessageBoxResult.Yes) return;
                    var extracted = BackupPackage.ExtractImages(ofd.FileName, BackupPackage.DefaultImagesDir);
                    var (fixedImgs, stillMissing) = BackupPackage.RepairImagePaths(Database.DatabaseFilePath, BackupPackage.DefaultImagesDir);
                    CashierVM.RefreshProducts();
                    InventoryVM.Refresh();
                    MessageBox.Show($"✅ {extracted} ta rasm tiklandi, {fixedImgs} ta tovarga qayta bog'landi." +
                                    (stillMissing > 0 ? $"\n\n{stillMissing} ta tovar rasmi hali topilmadi — boshqa qismlarni ham tiklang." : ""),
                        "Rasmlar tiklandi", MessageBoxButton.OK, MessageBoxImage.Information);
                    return;
                }

                var (restorePath, restoreIsTemp) = DatabaseContext.PrepareBackupForRestore(ofd.FileName);
                try
                {
                    var (backupLastSale, lostSales, lostAmount) = Database.PreviewRestoreLoss(restorePath);
                    var dlg = new Views.RestoreConfirmDialog(ofd.FileName, backupLastSale, lostSales, lostAmount)
                    {
                        Owner = Application.Current?.MainWindow
                    };
                    if (dlg.ShowDialog() != true) return;

                    var wasRunning=SyncServer.IsRunning;
                    try {
                        await SyncServer.StopAndWaitAsync();
                        Database.RestoreDatabase(restorePath);
                        CashierVM.ReloadDebtDatabase();
                        DebtsVM.ReloadDebtDatabase();
                        Services.AdminGate.Current.Reload();
                    } finally { if(wasRunning)SyncServer.Start(); }

                    // Rasmlar: zipda bo'lsa papkaga ochiladi, so'ng yo'llar shu kompyuterdagi papkaga moslanadi
                    string imagesNote = string.Empty;
                    try
                    {
                        var extracted = isZip ? BackupPackage.ExtractImages(ofd.FileName, BackupPackage.DefaultImagesDir) : 0;
                        var (_, stillMissing) = BackupPackage.RepairImagePaths(Database.DatabaseFilePath, BackupPackage.DefaultImagesDir);
                        if (extracted > 0) imagesNote += $"\n{extracted} ta tovar rasmi ham tiklandi.";
                        if (stillMissing > 0) imagesNote += $"\n\n⚠️ {stillMissing} ta tovar rasmi topilmadi. Telegram zaxirasi bir necha qismdan iborat bo'lsa, qolgan qismlarini ham shu yerdan tiklang.";
                    }
                    catch (Exception imgEx) { imagesNote = "\n\n⚠️ Rasmlarni tiklab bo'lmadi: " + imgEx.Message; }

                    // Re-initialize view models
                    CashierVM.RefreshProducts();
                    CashierVM.RefreshCategories();
                    CashierVM.RefreshActiveCustomers();
                    InventoryVM.Refresh();
                    DebtsVM.RefreshAll();
                    ReportsVM.LoadData();

                    MessageBox.Show(
                        "✅ Ma'lumotlar bazasi zaxiradan muvaffaqiyatli tiklandi!\n\n" +
                        "Barcha tovarlar, qarzlar va hisobotlar yangilandi." + imagesNote,
                        "Muvaffaqiyatli tiklandi",
                        MessageBoxButton.OK,
                        MessageBoxImage.Information);
                }
                finally
                {
                    if (restoreIsTemp) try { File.Delete(restorePath); } catch { }
                }
            }
            catch (Exception ex)
            {
                MessageBox.Show($"Bazani tiklashda xatolik yuz berdi:\n{ex.Message}", "Xatolik", MessageBoxButton.OK, MessageBoxImage.Error);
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
                    Services.CostReveal.Current.Hide(); // kassadan chiqilganda yashirin tannarx yopiladi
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

        private int _pinFailures;
        private DateTime _pinLockedUntil = DateTime.MinValue;

        public string LockTitle => LicensingService.LockReason switch
        {
            LockReason.RemoteBlocked => "Dastur bloklangan",
            LockReason.PaymentExpired => "To'lov muddati tugadi",
            LockReason.OfflineTooLong => "Internetga ulaning",
            LockReason.ClockTampered => "Kompyuter sanasi noto'g'ri",
            _ => "Dastur yopiq"
        };

        public string LockMessage => LicensingService.LockReason switch
        {
            LockReason.RemoteBlocked =>
                "Dastur dasturchi tomonidan to'xtatildi. Ma'lumotlaringiz saqlangan. To'lov yoki savol bo'yicha dasturchi bilan bog'laning.",
            LockReason.PaymentExpired =>
                $"Litsenziya {LicenseRules.FormatDate(LicensingService.PaidUntilMs)} gacha to'langan edi. Ma'lumotlaringiz saqlangan. To'lovdan so'ng dasturchi muddatni uzaytiradi — internet bo'lsa dastur o'zi ochiladi.",
            LockReason.OfflineTooLong =>
                $"Dastur {LicensingService.OfflineDays} kundan ortiq internetga ulanmadi. Internetni yoqing — dastur o'zi ochiladi. Internet bo'lmasa, dasturchidan 8 xonali telefon kodini oling.",
            LockReason.ClockTampered =>
                "Windows sanasi va vaqtini to'g'rilang hamda internetga ulaning — dastur o'zi ochiladi.",
            _ => "Ishga tushirish uchun dasturchi bergan aktivatsiya parolini kiriting yoki dasturchi telefondan masofadan ruxsat bersin."
        };

        public string? LicenseWarning => LicensingService.Warning;
        public bool HasLicenseWarning => !string.IsNullOrEmpty(LicensingService.Warning);

        public bool IsDeviceLocked
        {
            get => _isDeviceLocked;
            set => SetProperty(ref _isDeviceLocked, value);
        }

        public string DeviceId => LicensingService.DeviceId;
        public string DeviceModel => LicensingService.DeviceModel;

        public bool IsPinModalOpen
        {
            get => _isPinModalOpen;
            set => SetProperty(ref _isPinModalOpen, value);
        }

        public string PinInputText
        {
            get => _pinInputText;
            set => SetProperty(ref _pinInputText, value);
        }

        public bool IsPinVisible
        {
            get => _isPinVisible;
            set
            {
                if (SetProperty(ref _isPinVisible, value))
                {
                    OnPropertyChanged(nameof(PasswordBoxVisibility));
                    OnPropertyChanged(nameof(TextBoxVisibility));
                    OnPropertyChanged(nameof(EyeButtonIcon));
                    OnPropertyChanged(nameof(EyeButtonTooltip));
                }
            }
        }

        public Visibility PasswordBoxVisibility => IsPinVisible ? Visibility.Collapsed : Visibility.Visible;
        public Visibility TextBoxVisibility => IsPinVisible ? Visibility.Visible : Visibility.Collapsed;
        public string EyeButtonIcon => IsPinVisible ? "🔒" : "👁️";
        public string EyeButtonTooltip => IsPinVisible ? "Kodni yashirish" : "Kodni ko'rsatish";

        public string PinErrorMessage
        {
            get => _pinErrorMessage;
            set => SetProperty(ref _pinErrorMessage, value);
        }

        public bool IsCopiedNoticeVisible
        {
            get => _isCopiedNoticeVisible;
            set => SetProperty(ref _isCopiedNoticeVisible, value);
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
            Instance.ClearPreviewNotice();
            Instance.PreviewImagePath = imagePath;
            Instance.PreviewImageTitle = string.IsNullOrWhiteSpace(title) ? "Mahsulot rasmi" : title;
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

        private string _previewNoticeText = string.Empty;
        public string PreviewNoticeText { get => _previewNoticeText; set => SetProperty(ref _previewNoticeText, value); }

        private bool _isPreviewNoticeVisible;
        public bool IsPreviewNoticeVisible { get => _isPreviewNoticeVisible; set => SetProperty(ref _isPreviewNoticeVisible, value); }

        private bool _isPreviewNoticeError;
        public bool IsPreviewNoticeError { get => _isPreviewNoticeError; set => SetProperty(ref _isPreviewNoticeError, value); }

        private bool _isPreviewImageCopied;
        public bool IsPreviewImageCopied { get => _isPreviewImageCopied; set => SetProperty(ref _isPreviewImageCopied, value); }

        private System.Windows.Threading.DispatcherTimer? _previewNoticeTimer;

        private void ShowPreviewNotice(string text, bool isError = false, bool markCopied = false, double seconds = 2.4)
        {
            PreviewNoticeText = text;
            IsPreviewNoticeError = isError;
            IsPreviewImageCopied = markCopied;
            IsPreviewNoticeVisible = true;

            _previewNoticeTimer?.Stop();
            _previewNoticeTimer = new System.Windows.Threading.DispatcherTimer
            {
                Interval = TimeSpan.FromSeconds(seconds)
            };
            _previewNoticeTimer.Tick += (_, _) =>
            {
                _previewNoticeTimer?.Stop();
                IsPreviewNoticeVisible = false;
                IsPreviewImageCopied = false;
            };
            _previewNoticeTimer.Start();
        }

        private void ClearPreviewNotice()
        {
            _previewNoticeTimer?.Stop();
            IsPreviewNoticeVisible = false;
            IsPreviewNoticeError = false;
            IsPreviewImageCopied = false;
            PreviewNoticeText = string.Empty;
        }

        public static void CloseImage()
        {
            if (Instance == null) return;
            Instance.ClearPreviewNotice();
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
