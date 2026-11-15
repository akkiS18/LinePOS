using System;
using System.Collections.Generic;
using System.Collections.ObjectModel;
using System.Globalization;
using System.Linq;
using System.Windows;
using System.Windows.Input;
using PosElectro.Desktop.Data;
using PosElectro.Desktop.Debt;

namespace PosElectro.Desktop.ViewModels;

public class DebtsViewModel : ViewModelBase
{
    private DebtService _debtService;
    private readonly DatabaseContext _db;

    public event Action<DebtCustomerItemDto>? RequestOpenCashierForCustomer;

    // --- KPI SUMMARY ---
    private string _totalActiveDebtText = $"{Cur.F(0)}";
    public string TotalActiveDebtText { get => _totalActiveDebtText; set => SetProperty(ref _totalActiveDebtText, value); }

    private string _debtorsCountText = "0";
    public string DebtorsCountText { get => _debtorsCountText; set => SetProperty(ref _debtorsCountText, value); }

    private string _overdueDebtText = $"{Cur.F(0)}";
    public string OverdueDebtText { get => _overdueDebtText; set => SetProperty(ref _overdueDebtText, value); }

    private string _overdueDebtorsCountText = "0";
    public string OverdueDebtorsCountText { get => _overdueDebtorsCountText; set => SetProperty(ref _overdueDebtorsCountText, value); }

    private string _totalCreditText = $"{Cur.F(0)}";
    public string TotalCreditText { get => _totalCreditText; set => SetProperty(ref _totalCreditText, value); }

    // --- SEARCH VA FILTERS ---
    private string _searchQuery = string.Empty;
    public string SearchQuery
    {
        get => _searchQuery;
        set
        {
            if (SetProperty(ref _searchQuery, value))
            {
                OnPropertyChanged(nameof(HasSearchQuery));
                RefreshCustomers();
            }
        }
    }

    public bool HasSearchQuery => !string.IsNullOrWhiteSpace(_searchQuery);

    public IReadOnlyList<DebtFilterOption> FilterOptions { get; } = new List<DebtFilterOption>
    {
        new(DebtFilter.ActiveDebt, "🔴 Owes"),
        new(DebtFilter.Overdue, "⚠️ Overdue"),
        new(DebtFilter.All, "All"),
        new(DebtFilter.Settled, "⚪ Settled"),
        new(DebtFilter.Credit, "🟢 Overpaid")
    };

    private DebtFilterOption _selectedFilterOption;
    public DebtFilterOption SelectedFilterOption
    {
        get => _selectedFilterOption;
        set
        {
            if (SetProperty(ref _selectedFilterOption, value) && value != null)
            {
                SelectedFilter = value.Filter;
            }
        }
    }

    private DebtFilter _selectedFilter = DebtFilter.ActiveDebt;
    public DebtFilter SelectedFilter
    {
        get => _selectedFilter;
        set
        {
            if (SetProperty(ref _selectedFilter, value))
            {
                OnPropertyChanged(nameof(IsFilterAll));
                OnPropertyChanged(nameof(IsFilterActiveDebt));
                OnPropertyChanged(nameof(IsFilterOverdue));
                OnPropertyChanged(nameof(IsFilterSettled));
                OnPropertyChanged(nameof(IsFilterCredit));
                if (_selectedFilterOption == null || _selectedFilterOption.Filter != value)
                {
                    _selectedFilterOption = FilterOptions.FirstOrDefault(x => x.Filter == value) ?? FilterOptions[0];
                    OnPropertyChanged(nameof(SelectedFilterOption));
                }
                RefreshCustomers();
            }
        }
    }

    public bool IsFilterAll => SelectedFilter == DebtFilter.All;
    public bool IsFilterActiveDebt => SelectedFilter == DebtFilter.ActiveDebt;
    public bool IsFilterOverdue => SelectedFilter == DebtFilter.Overdue;
    public bool IsFilterSettled => SelectedFilter == DebtFilter.Settled;
    public bool IsFilterCredit => SelectedFilter == DebtFilter.Credit;

    // --- CUSTOMER LIST ---
    public ObservableCollection<DebtCustomerItemDto> Customers { get; } = new();

    private DebtCustomerItemDto? _selectedCustomer;
    public DebtCustomerItemDto? SelectedCustomer
    {
        get => _selectedCustomer;
        set
        {
            if (SetProperty(ref _selectedCustomer, value))
            {
                OnPropertyChanged(nameof(IsCustomerSelected));
                OnPropertyChanged(nameof(HasCredit));
                OnPropertyChanged(nameof(HasActiveDebt));
                OnPropertyChanged(nameof(CanTransferCredit));
                OnPropertyChanged(nameof(BlockButtonText));
                OnPropertyChanged(nameof(SelectedCustomerNoteOrEmpty));
                LoadSelectedCustomerDetails();
            }
        }
    }

    public bool IsCustomerSelected => SelectedCustomer != null;
    public bool HasCredit => SelectedCustomer != null && SelectedCustomer.BalanceMinor < 0;
    public bool HasActiveDebt => SelectedCustomer != null && SelectedCustomer.BalanceMinor > 0;
    public bool CanTransferCredit => HasCredit && SelectedCustomerAccounts.Any(a => a.BalanceMinor > 0);
    public string BlockButtonText => SelectedCustomer?.Archived == true ? "Unblock" : "Block";

    // --- CUSTOMER DETAILS (RIGHT PANEL) ---
    private DebtCustomerDetailDto? _selectedCustomerDetails;
    public DebtCustomerDetailDto? SelectedCustomerDetails
    {
        get => _selectedCustomerDetails;
        set => SetProperty(ref _selectedCustomerDetails, value);
    }

    public ObservableCollection<DebtAccountItemDto> SelectedCustomerAccounts { get; } = new();
    public ObservableCollection<DebtEventItemDto> SelectedCustomerEvents { get; } = new();

    private int _selectedDetailTab = 0; // 0 = Accounts/Cheklar, 1 = Events/Tarix
    public int SelectedDetailTab
    {
        get => _selectedDetailTab;
        set
        {
            if (SetProperty(ref _selectedDetailTab, value))
            {
                OnPropertyChanged(nameof(IsAccountsTabSelected));
                OnPropertyChanged(nameof(IsHistoryTabSelected));
            }
        }
    }

    public bool IsAccountsTabSelected => SelectedDetailTab == 0;
    public bool IsHistoryTabSelected => SelectedDetailTab == 1;

    // --- MODAL: CUSTOMER CREATE / EDIT ---
    private bool _isCustomerModalOpen;
    public bool IsCustomerModalOpen { get => _isCustomerModalOpen; set => SetProperty(ref _isCustomerModalOpen, value); }

    private bool _isEditingCustomer;
    public bool IsEditingCustomer { get => _isEditingCustomer; set => SetProperty(ref _isEditingCustomer, value); }

    public string CustomerModalTitle => IsEditingCustomer ? "Edit customer details" : "Add new customer";

    private string _modalCustomerName = string.Empty;
    public string ModalCustomerName { get => _modalCustomerName; set => SetProperty(ref _modalCustomerName, value); }

    private string _modalCustomerPhone = string.Empty;
    public string ModalCustomerPhone { get => _modalCustomerPhone; set => SetProperty(ref _modalCustomerPhone, value); }

    private string _modalCustomerNote = string.Empty;
    public string ModalCustomerNote { get => _modalCustomerNote; set => SetProperty(ref _modalCustomerNote, value); }

    private string _modalCustomerErrorMessage = string.Empty;
    public string ModalCustomerErrorMessage { get => _modalCustomerErrorMessage; set => SetProperty(ref _modalCustomerErrorMessage, value); }

    // --- MODAL: PAYMENT COLLECTION ---
    private bool _isPaymentModalOpen;
    public bool IsPaymentModalOpen { get => _isPaymentModalOpen; set => SetProperty(ref _isPaymentModalOpen, value); }

    private int _paymentType = 0; // 0 = Cash, 1 = Card, 2 = Split
    public int PaymentType
    {
        get => _paymentType;
        set
        {
            if (SetProperty(ref _paymentType, value))
            {
                OnPropertyChanged(nameof(IsPaymentCash));
                OnPropertyChanged(nameof(IsPaymentCard));
                OnPropertyChanged(nameof(IsPaymentSplit));
                RecalculatePaymentInputs();
            }
        }
    }

    public bool IsPaymentCash => PaymentType == 0;
    public bool IsPaymentCard => PaymentType == 1;
    public bool IsPaymentSplit => PaymentType == 2;

    private string _paymentAmountInput = string.Empty;
    public string PaymentAmountInput
    {
        get => _paymentAmountInput;
        set
        {
            if (SetProperty(ref _paymentAmountInput, value))
            {
                if (PaymentType != 2)
                {
                    RecalculatePaymentInputs();
                }
                UpdateAllocationPreview();
            }
        }
    }

    private string _paymentCashInput = string.Empty;
    public string PaymentCashInput
    {
        get => _paymentCashInput;
        set
        {
            if (SetProperty(ref _paymentCashInput, value))
            {
                if (PaymentType == 2)
                {
                    UpdateSplitTotalFromParts();
                }
            }
        }
    }

    private string _paymentCardInput = string.Empty;
    public string PaymentCardInput
    {
        get => _paymentCardInput;
        set
        {
            if (SetProperty(ref _paymentCardInput, value))
            {
                if (PaymentType == 2)
                {
                    UpdateSplitTotalFromParts();
                }
            }
        }
    }

    public ObservableCollection<DebtAccountItemDto> AvailableAccountsForPayment { get; } = new();

    private DebtAccountItemDto? _selectedTargetAccount;
    public DebtAccountItemDto? SelectedTargetAccount
    {
        get => _selectedTargetAccount;
        set
        {
            if (SetProperty(ref _selectedTargetAccount, value))
            {
                if (value != null && value.BalanceMinor > 0)
                {
                    PaymentAmountInput = (value.BalanceMinor / 100.0).ToString("0", CultureInfo.InvariantCulture);
                }
                UpdateAllocationPreview();
            }
        }
    }

    public ObservableCollection<DebtAllocationLinePreview> AllocationPreviewLines { get; } = new();

    private string _previewRemainingDebtText = string.Empty;
    public string PreviewRemainingDebtText { get => _previewRemainingDebtText; set => SetProperty(ref _previewRemainingDebtText, value); }

    private string _paymentErrorMessage = string.Empty;
    public string PaymentErrorMessage { get => _paymentErrorMessage; set => SetProperty(ref _paymentErrorMessage, value); }

    private bool _isSubmittingPayment;
    public bool IsSubmittingPayment { get => _isSubmittingPayment; set => SetProperty(ref _isSubmittingPayment, value); }

    // --- MODAL: CREDIT REFUND ---
    private bool _isRefundCreditModalOpen;
    public bool IsRefundCreditModalOpen { get => _isRefundCreditModalOpen; set => SetProperty(ref _isRefundCreditModalOpen, value); }

    private string _refundCreditCashInput = "0";
    public string RefundCreditCashInput { get => _refundCreditCashInput; set => SetProperty(ref _refundCreditCashInput, value); }

    private string _refundCreditCardInput = "0";
    public string RefundCreditCardInput { get => _refundCreditCardInput; set => SetProperty(ref _refundCreditCardInput, value); }

    private string _refundCreditMaxAmountText = string.Empty;
    public string RefundCreditMaxAmountText { get => _refundCreditMaxAmountText; set => SetProperty(ref _refundCreditMaxAmountText, value); }

    private string _refundCreditErrorMessage = string.Empty;
    public string RefundCreditErrorMessage { get => _refundCreditErrorMessage; set => SetProperty(ref _refundCreditErrorMessage, value); }

    private bool _isSubmittingRefundCredit;
    public bool IsSubmittingRefundCredit { get => _isSubmittingRefundCredit; set => SetProperty(ref _isSubmittingRefundCredit, value); }

    // --- COMMANDS ---
    public ICommand ClearSearchCommand { get; }
    public ICommand SetFilterCommand { get; }
    public ICommand RefreshCommand { get; }
    public ICommand SelectDetailTabCommand { get; }

    public ICommand OpenCreateCustomerModalCommand { get; }
    public ICommand OpenEditCustomerModalCommand { get; }
    public ICommand CloseCustomerModalCommand { get; }
    public ICommand SaveCustomerModalCommand { get; }
    public ICommand ToggleArchiveCustomerCommand { get; }

    public ICommand OpenPaymentModalCommand { get; }
    public ICommand ClosePaymentModalCommand { get; }
    public ICommand SelectPaymentTypeCommand { get; }
    public ICommand ConfirmPaymentCommand { get; }

    public ICommand ReversePaymentCommand { get; }
    public ICommand OpenRefundCreditModalCommand { get; }
    public ICommand CloseRefundCreditModalCommand { get; }
    public ICommand ConfirmRefundCreditCommand { get; }
    public ICommand TransferCreditCommand { get; }

    public ICommand GoToCashierForCustomerCommand { get; }
    public ICommand PrintStatementCommand { get; }
    public ICommand OpenCustomerInfoModalCommand { get; }
    public ICommand CloseCustomerInfoModalCommand { get; }

    private bool _isCustomerInfoModalOpen;
    public bool IsCustomerInfoModalOpen { get => _isCustomerInfoModalOpen; set => SetProperty(ref _isCustomerInfoModalOpen, value); }
    public string SelectedCustomerNoteOrEmpty => string.IsNullOrWhiteSpace(SelectedCustomer?.Note) ? "No note" : SelectedCustomer.Note;

    public void ReloadDebtDatabase() {
        _debtService=new DebtService(_db);
        SelectedCustomer=null;
        IsPaymentModalOpen=false;IsRefundCreditModalOpen=false;IsCustomerModalOpen=false;
    }
    public DebtsViewModel(DatabaseContext db, DebtService? debtService = null)
    {
        _db = db ?? throw new ArgumentNullException(nameof(db));
        _debtService = debtService ?? new DebtService(_db);

        _selectedFilterOption = FilterOptions.First(x => x.Filter == DebtFilter.ActiveDebt);
        ClearSearchCommand = new RelayCommand(() => SearchQuery = string.Empty);

        SetFilterCommand = new RelayCommand<string>(f =>
        {
            if (Enum.TryParse<DebtFilter>(f, out var filter))
            {
                SelectedFilter = filter;
            }
        });

        RefreshCommand = new RelayCommand(RefreshAll);

        SelectDetailTabCommand = new RelayCommand<string>(tab =>
        {
            if (int.TryParse(tab, out var t))
            {
                SelectedDetailTab = t;
            }
        });

        OpenCreateCustomerModalCommand = new RelayCommand(OpenCreateCustomerModal);
        OpenEditCustomerModalCommand = new RelayCommand(OpenEditCustomerModal);
        CloseCustomerModalCommand = new RelayCommand(() => IsCustomerModalOpen = false);
        SaveCustomerModalCommand = new RelayCommand(SaveCustomerModal);
        ToggleArchiveCustomerCommand = new RelayCommand(ToggleArchiveCustomer);

        OpenPaymentModalCommand = new RelayCommand(OpenPaymentModal);
        ClosePaymentModalCommand = new RelayCommand(() => IsPaymentModalOpen = false);
        SelectPaymentTypeCommand = new RelayCommand<string>(p =>
        {
            if (int.TryParse(p, out var pt))
            {
                PaymentType = pt;
            }
        });
        ConfirmPaymentCommand = new RelayCommand(ConfirmPayment);

        ReversePaymentCommand = new RelayCommand<DebtEventItemDto>(ReversePayment);
        OpenRefundCreditModalCommand = new RelayCommand(OpenRefundCreditModal);
        CloseRefundCreditModalCommand = new RelayCommand(() => IsRefundCreditModalOpen = false);
        ConfirmRefundCreditCommand = new RelayCommand(ConfirmRefundCredit);
        TransferCreditCommand = new RelayCommand(TransferCredit);

        GoToCashierForCustomerCommand = new RelayCommand(() =>
        {
            if (SelectedCustomer != null && !SelectedCustomer.Archived)
            {
                RequestOpenCashierForCustomer?.Invoke(SelectedCustomer);
            }
            else if (SelectedCustomer != null && SelectedCustomer.Archived)
            {
                MessageBox.Show("Blocked customers can't get new credit sales. Unblock the customer first.", "Customer blocked", MessageBoxButton.OK, MessageBoxImage.Warning);
            }
        });

        PrintStatementCommand = new RelayCommand(PrintStatement);
        OpenCustomerInfoModalCommand = new RelayCommand(() =>
        {
            if (SelectedCustomer != null)
            {
                OnPropertyChanged(nameof(SelectedCustomerNoteOrEmpty));
                IsCustomerInfoModalOpen = true;
            }
        });
        CloseCustomerInfoModalCommand = new RelayCommand(() => IsCustomerInfoModalOpen = false);

        RefreshAll();
    }

    private void PrintStatement()
    {
        if (SelectedCustomer == null || SelectedCustomerDetails == null) return;
        var printer = new PosElectro.Desktop.Services.PrinterService(_db);
        var res = printer.PrintCustomerStatement(SelectedCustomerDetails);

        if (res.Success)
        {
            MessageBox.Show("Customer statement sent to the printer.", "Print statement", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        else
        {
            var statementText = DebtReceiptFormatter.BuildCustomerStatementText(SelectedCustomerDetails);
            try { Clipboard.SetText(statementText); } catch { }
            MessageBox.Show($"Could not reach the printer ({res.ErrorMessage}).\n\nThe statement text was copied to the clipboard:\n\n{statementText}", "Statement", MessageBoxButton.OK, MessageBoxImage.Information);
        }
    }

    public void RefreshAll()
    {
        UpdateSummary();
        RefreshCustomers();
    }

    public void RefreshSummary() => UpdateSummary();

    private void UpdateSummary()
    {
        var summary = _debtService.GetSummary();
        TotalActiveDebtText = $"{Cur.F(summary.TotalActiveDebtMinor / 100.0)}";
        DebtorsCountText = $"{summary.DebtorsCount} customers";
        OverdueDebtText = $"{Cur.F(summary.OverdueDebtMinor / 100.0)}";
        OverdueDebtorsCountText = $"{summary.OverdueDebtorsCount} customers";
        TotalCreditText = $"{Cur.F(summary.TotalCreditMinor / 100.0)}";
    }

    public void RefreshCustomers()
    {
        var currentSelectedGuid = SelectedCustomer?.Guid;
        var list = _debtService.GetCustomerList(SearchQuery, SelectedFilter);

        Customers.Clear();
        foreach (var c in list)
        {
            Customers.Add(c);
        }

        if (currentSelectedGuid != null)
        {
            SelectedCustomer = Customers.FirstOrDefault(c => c.Guid == currentSelectedGuid);
        }

        if (SelectedCustomer == null && Customers.Count > 0)
        {
            SelectedCustomer = Customers[0];
        }
        else if (Customers.Count == 0)
        {
            SelectedCustomer = null;
            SelectedCustomerDetails = null;
            SelectedCustomerAccounts.Clear();
            SelectedCustomerEvents.Clear();
        }
    }

    private void LoadSelectedCustomerDetails()
    {
        if (SelectedCustomer == null)
        {
            SelectedCustomerDetails = null;
            SelectedCustomerAccounts.Clear();
            SelectedCustomerEvents.Clear();
            return;
        }

        var details = _debtService.GetCustomerDetails(SelectedCustomer.Guid);
        SelectedCustomerDetails = details;

        SelectedCustomerAccounts.Clear();
        SelectedCustomerEvents.Clear();

        if (details != null)
        {
            foreach (var a in details.Accounts)
            {
                SelectedCustomerAccounts.Add(a);
            }
            foreach (var e in details.Events)
            {
                SelectedCustomerEvents.Add(e);
            }
        }

        OnPropertyChanged(nameof(HasCredit));
        OnPropertyChanged(nameof(HasActiveDebt));
        OnPropertyChanged(nameof(CanTransferCredit));
    }

    // --- CUSTOMER MODAL LOGIC ---
    private void OpenCreateCustomerModal()
    {
        IsEditingCustomer = false;
        ModalCustomerName = string.Empty;
        ModalCustomerPhone = string.Empty;
        ModalCustomerNote = string.Empty;
        ModalCustomerErrorMessage = string.Empty;
        OnPropertyChanged(nameof(CustomerModalTitle));
        IsCustomerModalOpen = true;
    }

    private void OpenEditCustomerModal()
    {
        if (SelectedCustomer == null) return;
        IsEditingCustomer = true;
        ModalCustomerName = SelectedCustomer.Name;
        ModalCustomerPhone = SelectedCustomer.Phone;
        ModalCustomerNote = SelectedCustomer.Note;
        ModalCustomerErrorMessage = string.Empty;
        OnPropertyChanged(nameof(CustomerModalTitle));
        IsCustomerModalOpen = true;
    }

    private void SaveCustomerModal()
    {
        var name = ModalCustomerName?.Trim();
        if (string.IsNullOrWhiteSpace(name))
        {
            ModalCustomerErrorMessage = "Customer name is required!";
            return;
        }

        if (_debtService.IsCustomerNameExists(name, IsEditingCustomer ? SelectedCustomer?.Guid : null))
        {
            ModalCustomerErrorMessage = "⚠️ A customer with this name already exists! Please enter a different name.";
            return;
        }

        try
        {
            if (IsEditingCustomer)
            {
                if (SelectedCustomer == null) return;
                _debtService.UpdateCustomer(SelectedCustomer.Guid, name, ModalCustomerPhone, ModalCustomerNote, SelectedCustomer.Revision);
            }
            else
            {
                var newGuid = _debtService.CreateCustomer(name, ModalCustomerPhone, ModalCustomerNote);
                SearchQuery = string.Empty;
            }

            IsCustomerModalOpen = false;
            RefreshAll();
        }
        catch (Exception ex)
        {
            ModalCustomerErrorMessage = $"Error: {ex.Message}";
        }
    }

    // Maket 3.7: tasdiq endi ekran ichidagi oynada (avval MessageBox edi). Bloklash amali o'zgarmagan.
    private bool _isBlockConfirmOpen;
    public bool IsBlockConfirmOpen { get => _isBlockConfirmOpen; set => SetProperty(ref _isBlockConfirmOpen, value); }
    public string BlockConfirmTitle => SelectedCustomer?.Archived == true ? "Unblock this customer?" : "Block this customer?";
    public string BlockConfirmButtonText => SelectedCustomer?.Archived == true ? "Yes, unblock" : "Yes, block";
    private ICommand? _confirmToggleArchiveCommand;
    public ICommand ConfirmToggleArchiveCommand => _confirmToggleArchiveCommand ??= new RelayCommand(ConfirmToggleArchive);
    private ICommand? _cancelToggleArchiveCommand;
    public ICommand CancelToggleArchiveCommand => _cancelToggleArchiveCommand ??= new RelayCommand(() => IsBlockConfirmOpen = false);

    private void ToggleArchiveCustomer()
    {
        if (SelectedCustomer == null) return;
        OnPropertyChanged(nameof(BlockConfirmTitle));
        OnPropertyChanged(nameof(BlockConfirmButtonText));
        IsBlockConfirmOpen = true;
    }

    private void ConfirmToggleArchive()
    {
        IsBlockConfirmOpen = false;
        if (SelectedCustomer == null) return;
        try
        {
            _debtService.ArchiveCustomer(SelectedCustomer.Guid, !SelectedCustomer.Archived);
            RefreshAll();
            OnPropertyChanged(nameof(BlockButtonText));
        }
        catch (Exception ex)
        {
            MessageBox.Show($"Error: {ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }

    // --- PAYMENT COLLECTION MODAL LOGIC ---
    private void OpenPaymentModal()
    {
        if (SelectedCustomer == null) return;
        if (IsSubmittingPayment) return;
        var recovered=_debtService.Repository.RecoverPaymentAttempt(SelectedCustomer.Guid);
        if(recovered!=null) {
            RefreshAll();
            MessageBox.Show("The earlier payment was already saved. The balance was refreshed; no duplicate payment was recorded.","Payment",MessageBoxButton.OK,MessageBoxImage.Information);
            return;
        }
        if (SelectedCustomer.BalanceMinor <= 0)
        {
            MessageBox.Show("This customer doesn't owe anything.", "Nothing owed", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        PaymentErrorMessage = string.Empty;
        PaymentType = 0; // Naqd
        SelectedTargetAccount = null;

        AvailableAccountsForPayment.Clear();
        if (SelectedCustomerDetails != null)
        {
            foreach (var a in SelectedCustomerDetails.Accounts.Where(x => x.BalanceMinor > 0))
            {
                AvailableAccountsForPayment.Add(a);
            }
        }

        PaymentAmountInput = (SelectedCustomer.BalanceMinor / 100.0).ToString("0", CultureInfo.InvariantCulture);
        RecalculatePaymentInputs();
        UpdateAllocationPreview();

        IsPaymentModalOpen = true;
    }

    private void RecalculatePaymentInputs()
    {
        var clean = CleanNumber(PaymentAmountInput);
        if (double.TryParse(clean, NumberStyles.Any, CultureInfo.InvariantCulture, out var total) && total > 0)
        {
            if (PaymentType == 0) // Naqd
            {
                _paymentCashInput = total.ToString("0", CultureInfo.InvariantCulture);
                _paymentCardInput = "0";
            }
            else if (PaymentType == 1) // Karta
            {
                _paymentCashInput = "0";
                _paymentCardInput = total.ToString("0", CultureInfo.InvariantCulture);
            }
            else // Split
            {
                var half = Math.Round(total / 2.0);
                _paymentCashInput = half.ToString("0", CultureInfo.InvariantCulture);
                _paymentCardInput = (total - half).ToString("0", CultureInfo.InvariantCulture);
            }
        }
        else
        {
            _paymentCashInput = "0";
            _paymentCardInput = "0";
        }
        OnPropertyChanged(nameof(PaymentCashInput));
        OnPropertyChanged(nameof(PaymentCardInput));
    }

    private void UpdateSplitTotalFromParts()
    {
        double.TryParse(CleanNumber(PaymentCashInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var cash);
        double.TryParse(CleanNumber(PaymentCardInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var card);
        var total = Math.Max(0, cash) + Math.Max(0, card);
        _paymentAmountInput = total.ToString("0", CultureInfo.InvariantCulture);
        OnPropertyChanged(nameof(PaymentAmountInput));
        UpdateAllocationPreview();
    }

    private static string CleanNumber(string? s)
    {
        return (s ?? "").Replace(" ", "").Replace("\u00A0", "").Replace(',', '.').Trim();
    }

    private void UpdateAllocationPreview()
    {
        PaymentErrorMessage = string.Empty;
        AllocationPreviewLines.Clear();
        PreviewRemainingDebtText = string.Empty;

        if (SelectedCustomer == null) return;

        var clean = CleanNumber(PaymentAmountInput);
        if (!double.TryParse(clean, NumberStyles.Any, CultureInfo.InvariantCulture, out var totalAmount) || totalAmount <= 0)
        {
            return;
        }

        long paymentMinor = checked((long)Math.Round(totalAmount * 100));
        try
        {
            var preview = _debtService.PreviewPayment(
                SelectedCustomer.Guid,
                paymentMinor,
                SelectedTargetAccount?.AccountGuid);

            foreach (var line in preview.Lines)
            {
                AllocationPreviewLines.Add(line);
            }

            PreviewRemainingDebtText = $"Remaining balance: {Cur.F(preview.RemainingBalanceMinor / 100.0)}";
        }
        catch (Exception ex)
        {
            PaymentErrorMessage = ex.Message;
        }
    }

    private void ConfirmPayment()
    {
        if (SelectedCustomer == null) return;
        if (IsSubmittingPayment || !IsPaymentModalOpen) return;

        double.TryParse(CleanNumber(PaymentCashInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var cash);
        double.TryParse(CleanNumber(PaymentCardInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var card);

        if (cash < 0 || card < 0 || (cash + card) <= 0)
        {
            PaymentErrorMessage = "Please enter a valid payment amount!";
            return;
        }

        long cashMinor = checked((long)Math.Round(cash * 100));
        long cardMinor = checked((long)Math.Round(card * 100));
        long totalMinor = cashMinor + cardMinor;

        if (totalMinor > SelectedCustomer.BalanceMinor)
        {
            PaymentErrorMessage = $"The payment ({Cur.F(totalMinor / 100.0)}) can't be more than the balance owed!";
            return;
        }

        IsSubmittingPayment = true;
        PaymentErrorMessage = string.Empty;

        try
        {
            _debtService.RecordPayment(
                SelectedCustomer.Guid,
                cashMinor,
                cardMinor,
                SelectedTargetAccount?.AccountGuid);

            IsPaymentModalOpen = false;
            _debtService.Repository.RecoverPaymentAttempt(SelectedCustomer.Guid);
            RefreshAll();

            MessageBox.Show(
                $"✅ Payment of {Cur.F(totalMinor / 100.0)} received from '{SelectedCustomer.Name}'!",
                "Payment received",
                MessageBoxButton.OK,
                MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            PaymentErrorMessage = $"Error: {ex.Message}";
        }
        finally
        {
            IsSubmittingPayment = false;
        }
    }

    private void ReversePayment(DebtEventItemDto? ev)
    {
        if (ev == null || !ev.CanReverse) return;

        var result = MessageBox.Show(
            $"Void the {ev.AmountDisplay} payment from {ev.OccurredAtDisplay}?\n\nThis restores the balance and records a void entry.",
            "Void payment",
            MessageBoxButton.YesNo,
            MessageBoxImage.Warning);

        if (result != MessageBoxResult.Yes) return;

        try
        {
            _debtService.ReversePayment(ev.EventGuid, "Voided by cashier", ev.FeeMinor);
            RefreshAll();
            MessageBox.Show("✅ Payment voided!", "Voided", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show($"Something went wrong: {ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }

    private void OpenRefundCreditModal()
    {
        if (SelectedCustomer == null || SelectedCustomer.BalanceMinor >= 0) return;

        var creditAccount = SelectedCustomerAccounts.FirstOrDefault(a => a.BalanceMinor < 0);
        if (creditAccount == null)
        {
            MessageBox.Show("No receipt with a credit balance was found.", "Info", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        var maxRefund = Math.Abs(creditAccount.BalanceMinor) / 100.0;
        RefundCreditMaxAmountText = $"Maximum refund: {Cur.F(maxRefund)} ({creditAccount.ReceiptNumber})";
        RefundCreditCashInput = maxRefund.ToString("0", CultureInfo.InvariantCulture);
        RefundCreditCardInput = "0";
        RefundCreditErrorMessage = string.Empty;
        IsRefundCreditModalOpen = true;
    }

    private void ConfirmRefundCredit()
    {
        if (SelectedCustomer == null) return;
        if (IsSubmittingRefundCredit || !IsRefundCreditModalOpen) return;

        var creditAccount = SelectedCustomerAccounts.FirstOrDefault(a => a.BalanceMinor < 0);
        if (creditAccount == null)
        {
            RefundCreditErrorMessage = "No receipt with a credit balance was found.";
            return;
        }

        double.TryParse(CleanNumber(RefundCreditCashInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var cash);
        double.TryParse(CleanNumber(RefundCreditCardInput), NumberStyles.Any, CultureInfo.InvariantCulture, out var card);

        if (cash < 0 || card < 0 || (cash + card) <= 0)
        {
            RefundCreditErrorMessage = "Please enter a valid refund amount!";
            return;
        }

        long cashMinor = checked((long)Math.Round(cash * 100));
        long cardMinor = checked((long)Math.Round(card * 100));
        long totalMinor = cashMinor + cardMinor;
        long maxAvailableMinor = Math.Abs(creditAccount.BalanceMinor);

        if (totalMinor > maxAvailableMinor)
        {
            RefundCreditErrorMessage = $"The refund can't be more than the credit balance ({Cur.F(maxAvailableMinor / 100.0)})!";
            return;
        }

        IsSubmittingRefundCredit = true;
        RefundCreditErrorMessage = string.Empty;

        try
        {
            _debtService.RefundCredit(
                SelectedCustomer.Guid,
                creditAccount.AccountGuid,
                cashMinor,
                cardMinor,
                "Overpayment refunded from the register");

            IsRefundCreditModalOpen = false;
            RefreshAll();

            MessageBox.Show(
                $"✅ Overpayment of {Cur.F(totalMinor / 100.0)} refunded to '{SelectedCustomer.Name}'!",
                "Money refunded",
                MessageBoxButton.OK,
                MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            RefundCreditErrorMessage = $"Error: {ex.Message}";
        }
        finally
        {
            IsSubmittingRefundCredit = false;
        }
    }

    private void TransferCredit()
    {
        if (SelectedCustomer == null) return;

        var source = SelectedCustomerAccounts.FirstOrDefault(a => a.BalanceMinor < 0);
        var target = SelectedCustomerAccounts.FirstOrDefault(a => a.BalanceMinor > 0);

        if (source == null || target == null)
        {
            MessageBox.Show("To apply a credit, the customer needs both a receipt in credit and a receipt that is owed.", "Can't apply credit", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        long transferMinor = Math.Min(Math.Abs(source.BalanceMinor), target.BalanceMinor);

        var res = MessageBox.Show(
            $"Apply the {Cur.F(transferMinor / 100.0)} overpayment on '{source.ReceiptNumber}' to the balance owed on '{target.ReceiptNumber}'?",
            "Apply credit to balance",
            MessageBoxButton.YesNo,
            MessageBoxImage.Question);

        if (res != MessageBoxResult.Yes) return;

        try
        {
            _debtService.TransferCredit(
                SelectedCustomer.Guid,
                source.AccountGuid,
                target.AccountGuid,
                transferMinor,
                "Credit applied to another receipt");

            RefreshAll();

            MessageBox.Show(
                $"✅ {Cur.F(transferMinor / 100.0)} applied and the balance reduced!",
                "Applied",
                MessageBoxButton.OK,
                MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show($"Something went wrong: {ex.Message}", "Error", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }
}

public sealed record DebtFilterOption(DebtFilter Filter, string DisplayName);
