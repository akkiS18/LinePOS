package uz.pos.electro.ui.debt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uz.pos.electro.data.debt.DebtAccountItemDto
import uz.pos.electro.data.debt.DebtCustomerDetailDto
import uz.pos.electro.data.debt.DebtCustomerItemDto
import uz.pos.electro.data.debt.DebtFilter
import uz.pos.electro.data.debt.DebtPaymentAllocationPreview
import uz.pos.electro.data.debt.DebtService
import uz.pos.electro.data.debt.DebtSummaryDto
import uz.pos.electro.data.sync.LocalSyncManager
import javax.inject.Inject

@HiltViewModel
class DebtsViewModel @Inject constructor(
    private val debtService: DebtService,
    private val localSyncManager: LocalSyncManager
) : ViewModel() {

    private val _summary = MutableStateFlow(DebtSummaryDto())
    val summary: StateFlow<DebtSummaryDto> = _summary.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(DebtFilter.ALL)
    val selectedFilter: StateFlow<DebtFilter> = _selectedFilter.asStateFlow()

    private val _customers = MutableStateFlow<List<DebtCustomerItemDto>>(emptyList())
    val customers: StateFlow<List<DebtCustomerItemDto>> = _customers.asStateFlow()

    private val _selectedCustomer = MutableStateFlow<DebtCustomerItemDto?>(null)
    val selectedCustomer: StateFlow<DebtCustomerItemDto?> = _selectedCustomer.asStateFlow()

    private val _selectedCustomerDetails = MutableStateFlow<DebtCustomerDetailDto?>(null)
    val selectedCustomerDetails: StateFlow<DebtCustomerDetailDto?> = _selectedCustomerDetails.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Mijoz yaratish / tahrirlash dialogi
    private val _isCustomerDialogOpen = MutableStateFlow(false)
    val isCustomerDialogOpen: StateFlow<Boolean> = _isCustomerDialogOpen.asStateFlow()

    private val _editingCustomer = MutableStateFlow<DebtCustomerItemDto?>(null)
    val editingCustomer: StateFlow<DebtCustomerItemDto?> = _editingCustomer.asStateFlow()

    // To'lov olish dialogi
    private val _isPaymentDialogOpen = MutableStateFlow(false)
    val isPaymentDialogOpen: StateFlow<Boolean> = _isPaymentDialogOpen.asStateFlow()

    private val _paymentTargetAccount = MutableStateFlow<DebtAccountItemDto?>(null)
    val paymentTargetAccount: StateFlow<DebtAccountItemDto?> = _paymentTargetAccount.asStateFlow()

    private val _paymentCashAmount = MutableStateFlow("0")
    val paymentCashAmount: StateFlow<String> = _paymentCashAmount.asStateFlow()

    private val _paymentCardAmount = MutableStateFlow("0")
    val paymentCardAmount: StateFlow<String> = _paymentCardAmount.asStateFlow()

    private val _paymentAllocationPreview = MutableStateFlow<DebtPaymentAllocationPreview?>(null)
    val paymentAllocationPreview: StateFlow<DebtPaymentAllocationPreview?> = _paymentAllocationPreview.asStateFlow()

    private val _isSubmittingPayment = MutableStateFlow(false)
    val isSubmittingPayment: StateFlow<Boolean> = _isSubmittingPayment.asStateFlow()

    // Xabarlar
    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    init {
        viewModelScope.launch {
            localSyncManager.dataUpdateEvents.collect {
                loadData()
            }
        }
        loadData()
    }

    fun loadData() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                refreshSummary()
                refreshCustomers()
                _selectedCustomer.value?.let { current ->
                    loadCustomerDetails(current.guid)
                }
            } catch (e: Throwable) {
                _toastEvent.emit("Ma'lumotlarni yuklashda xatolik: ${e.message}")
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun refreshSummary() {
        try {
            _summary.value = debtService.getSummary()
        } catch (_: Throwable) { }
    }

    private suspend fun refreshCustomers() {
        try {
            val list = debtService.getCustomerList(
                search = _searchQuery.value,
                filter = _selectedFilter.value
            )
            _customers.value = list
            // Agar tanlangan mijoz yangilangan ro'yxatda bo'lsa, uni ham sinxronlaymiz
            val sel = _selectedCustomer.value
            if (sel != null) {
                _selectedCustomer.value = list.find { it.guid == sel.guid }
            }
        } catch (_: Throwable) { }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        viewModelScope.launch {
            refreshCustomers()
        }
    }

    fun onFilterChanged(filter: DebtFilter) {
        _selectedFilter.value = filter
        viewModelScope.launch {
            refreshCustomers()
        }
    }

    fun selectCustomer(customer: DebtCustomerItemDto?) {
        _selectedCustomer.value = customer
        if (customer != null) {
            viewModelScope.launch {
                loadCustomerDetails(customer.guid)
            }
        } else {
            _selectedCustomerDetails.value = null
        }
    }

    private suspend fun loadCustomerDetails(customerGuid: String) {
        try {
            _selectedCustomerDetails.value = debtService.getCustomerDetails(customerGuid)
        } catch (e: Throwable) {
            _toastEvent.emit("Mijoz tafsilotlarini yuklashda xatolik: ${e.message}")
        }
    }

    fun openCreateCustomerDialog() {
        _editingCustomer.value = null
        _isCustomerDialogOpen.value = true
    }

    fun openEditCustomerDialog(customer: DebtCustomerItemDto) {
        _editingCustomer.value = customer
        _isCustomerDialogOpen.value = true
    }

    fun closeCustomerDialog() {
        _isCustomerDialogOpen.value = false
        _editingCustomer.value = null
    }

    fun saveCustomer(name: String, phone: String, note: String) {
        if (name.isBlank()) {
            viewModelScope.launch { _toastEvent.emit("Mijoz ismi kiritilishi shart") }
            return
        }
        viewModelScope.launch {
            try {
                val editing = _editingCustomer.value
                if (editing != null) {
                    debtService.updateCustomer(
                        customerGuid = editing.guid,
                        name = name,
                        phone = phone,
                        note = note,
                        revision = editing.revision
                    )
                    localSyncManager.sendLiveCustomerChange()
                    _toastEvent.emit("Mijoz ma'lumotlari yangilandi")
                } else {
                    val newGuid = debtService.createCustomer(name, phone, note)
                    _toastEvent.emit("Yangi mijoz qo'shildi")
                }
                closeCustomerDialog()
                loadData()
            } catch (e: Throwable) {
                _toastEvent.emit("Xatolik: ${e.message}")
            }
        }
    }

    fun toggleArchiveCustomer(customer: DebtCustomerItemDto) {
        viewModelScope.launch {
            try {
                val newArchived = !customer.archived
                debtService.archiveCustomer(customer.guid, newArchived)
                localSyncManager.sendLiveCustomerChange()
                val msg = if (newArchived) "Mijoz bloklandi" else "Mijoz blokdan chiqarildi"
                _toastEvent.emit(msg)
                loadData()
            } catch (e: Throwable) {
                _toastEvent.emit("Xatolik: ${e.message}")
            }
        }
    }

    fun openPaymentDialog(customer: DebtCustomerItemDto, targetAccount: DebtAccountItemDto? = null) {
        if(_isSubmittingPayment.value) return
        _isSubmittingPayment.value=true
        viewModelScope.launch {
            try {
                val recovered=debtService.recoverPaymentAttempt(customer.guid)
                if(recovered!=null) {
                    loadData()
                    _toastEvent.emit("Oldingi to‘lov saqlangan. Takror to‘lov kiritilmadi.")
                } else openPaymentDialogReady(customer,targetAccount)
            } finally { _isSubmittingPayment.value=false }
        }
    }
    private fun openPaymentDialogReady(customer: DebtCustomerItemDto, targetAccount: DebtAccountItemDto?) {
        _selectedCustomer.value = customer
        _paymentTargetAccount.value = targetAccount
        _paymentCashAmount.value = "0"
        _paymentCardAmount.value = "0"
        _paymentAllocationPreview.value = null
        _isPaymentDialogOpen.value = true

        // Agar bitta maqsadli account tanlangan bo'lsa, uning balansini dastlabki summa qilib qo'yishimiz mumkin
        if (targetAccount != null && targetAccount.balanceMinor > 0) {
            val initial = (targetAccount.balanceMinor / 100.0).toLong().toString()
            _paymentCashAmount.value = initial
            recalculatePaymentPreview(initial, "0")
        }
    }

    fun closePaymentDialog() {
        _isPaymentDialogOpen.value = false
        _paymentTargetAccount.value = null
        _paymentCashAmount.value = "0"
        _paymentCardAmount.value = "0"
        _paymentAllocationPreview.value = null
    }

    fun onPaymentCashChanged(cashStr: String) {
        val filtered = cashStr.filter { it.isDigit() }
        _paymentCashAmount.value = filtered
        recalculatePaymentPreview(filtered, _paymentCardAmount.value)
    }

    fun onPaymentCardChanged(cardStr: String) {
        val filtered = cardStr.filter { it.isDigit() }
        _paymentCardAmount.value = filtered
        recalculatePaymentPreview(_paymentCashAmount.value, filtered)
    }

    private fun recalculatePaymentPreview(cashStr: String, cardStr: String) {
        val cust = _selectedCustomer.value ?: return
        val cashVal = cashStr.toLongOrNull() ?: 0L
        val cardVal = cardStr.toLongOrNull() ?: 0L
        val totalPaymentMinor = (cashVal + cardVal) * 100L

        if (totalPaymentMinor <= 0L) {
            _paymentAllocationPreview.value = null
            return
        }

        viewModelScope.launch {
            try {
                val preview = debtService.previewPayment(
                    customerGuid = cust.guid,
                    paymentMinor = totalPaymentMinor,
                    targetAccountGuid = _paymentTargetAccount.value?.accountGuid
                )
                _paymentAllocationPreview.value = preview
            } catch (_: Throwable) {
                _paymentAllocationPreview.value = null
            }
        }
    }

    /** Saqlangan to'lov cheki — ekran chek printeriga yuboradi (belgi yoqilgan bo'lsa). */
    val paymentReceipt = kotlinx.coroutines.flow.MutableSharedFlow<uz.pos.electro.printing.ReceiptData>(extraBufferCapacity = 1)

    fun submitPayment() {
        if(!_isPaymentDialogOpen.value || _isSubmittingPayment.value) return
        val cust = _selectedCustomer.value ?: return
        val cashVal = _paymentCashAmount.value.toLongOrNull() ?: 0L
        val cardVal = _paymentCardAmount.value.toLongOrNull() ?: 0L
        val amounts=runCatching {
            val cash=Math.multiplyExact(cashVal,100L)
            val card=Math.multiplyExact(cardVal,100L)
            Triple(cash,card,Math.addExact(cash,card))
        }.getOrNull()
        if(amounts==null) {
            viewModelScope.launch { _toastEvent.emit("To‘lov summasi juda katta") }
            return
        }
        val (cashMinor,cardMinor,totalPaymentMinor)=amounts
        val targetAccountGuid=_paymentTargetAccount.value?.accountGuid

        if (totalPaymentMinor <= 0L) {
            viewModelScope.launch { _toastEvent.emit("To'lov summasi 0 dan katta bo'lishi kerak") }
            return
        }

        val maxAllowedMinor = _paymentTargetAccount.value?.balanceMinor ?: cust.balanceMinor
        if (totalPaymentMinor > maxAllowedMinor) {
            viewModelScope.launch {
                _toastEvent.emit("Ortiqcha to'lov qabul qilinmaydi! Maksimal qarz: ${(maxAllowedMinor / 100.0).toLong()} so'm")
            }
            return
        }

        if (_isSubmittingPayment.value) return
        _isSubmittingPayment.value = true

        viewModelScope.launch {
            try {
                debtService.recordPayment(
                    customerGuid = cust.guid,
                    cashMinor = cashMinor,
                    cardMinor = cardMinor,
                    targetAccountGuid = targetAccountGuid
                )
                val targetReceipt = _paymentTargetAccount.value?.receiptNumber
                val remainingMinor = (cust.balanceMinor - totalPaymentMinor).coerceAtLeast(0L) // mijozning umumiy qolgan qarzi
                paymentReceipt.tryEmit(
                    uz.pos.electro.printing.ReceiptData(
                        number = null, time = System.currentTimeMillis(), items = emptyList(), discount = 0.0,
                        total = totalPaymentMinor / 100.0,
                        payments = buildList {
                            if (cashMinor > 0) add("Naqd" to cashMinor / 100.0)
                            if (cardMinor > 0) add("Karta" to cardMinor / 100.0)
                            add("Qolgan qarz" to remainingMinor / 100.0)
                        },
                        title = "QARZ TO'LOVI",
                        notes = buildList {
                            add("Mijoz" to cust.name)
                            if (!targetReceipt.isNullOrBlank()) add("Nasiya cheki" to targetReceipt.take(14))
                        },
                        totalLabel = "TO'LANDI"
                    )
                )
                closePaymentDialog()
                debtService.recoverPaymentAttempt(cust.guid)
                localSyncManager.sendLiveCustomerChange()
                _toastEvent.emit("To'lov muvaffaqiyatli qabul qilindi!")
                loadData()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) {
                _toastEvent.emit("To'lovni saqlashda xatolik: ${e.message}")
            } finally {
                _isSubmittingPayment.value = false
            }
        }
    }
}
