package com.example.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.preferences.UserPrefsStore
import com.example.data.repository.BackupExportManager
import com.example.data.repository.BackupPreview
import com.example.data.repository.BackupScope
import com.example.data.repository.ExpenseRepository
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.service.*
import com.example.domain.util.DateUtils
import com.example.security.SecurityManager
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class MainUiState(
  val isLoaded: Boolean = false,
  val settings: AppSettingsEntity = AppSettingsEntity(),
  val currencies: List<CurrencyEntity> = emptyList(),
  val rates: List<CurrencyRateEntity> = emptyList(),
  val accounts: List<AccountEntity> = emptyList(),
  val accountBalances: Map<String, Long> = emptyMap(),
  val categories: List<CategoryEntity> = emptyList(),
  val transactions: List<TransactionEntity> = emptyList(),
  val deletedTransactions: List<TransactionEntity> = emptyList(),
  val transactionSplits: List<TransactionSplitEntity> = emptyList(),
  val lookupItems: List<LookupItemEntity> = emptyList(),
  val tags: List<TagEntity> = emptyList(),
  val ledgerEntries: List<LedgerEntryEntity> = emptyList(),
  val attachments: List<TransactionAttachmentEntity> = emptyList(),
  val budgets: List<BudgetEntity> = emptyList(),
  val budgetCategories: Map<String, Set<String>> = emptyMap(),
  val budgetStatuses: List<BudgetStatus> = emptyList(),
  val goals: List<SavingsGoalEntity> = emptyList(),
  val contributions: List<SavingsContributionEntity> = emptyList(),
  val debts: List<DebtEntity> = emptyList(),
  val debtPayments: List<DebtPaymentEntity> = emptyList(),
  val recurringRules: List<RecurringRuleEntity> = emptyList(),
  val recurringOccurrences: List<RecurringOccurrenceEntity> = emptyList(),
  val financialEvents: List<FinancialEventEntity> = emptyList(),
  val auditLogs: List<AuditLogEntity> = emptyList(),
  val backupHistory: List<BackupHistoryEntity> = emptyList(),
  val dashboardAccountId: String? = null,
  val dashboardSummary: DashboardCompactSummary = DashboardCompactSummary(0, 0, 0, 0, 0, 0, 0, 0, 0),
  val selectedPeriod: ReportPeriod = ReportPeriod.MONTH,
  val customRangeStart: Long? = null,
  val customRangeEnd: Long? = null,
  val reportFilter: ReportFilterState = ReportFilterState(),
  val filteredReportTransactions: List<TransactionEntity> = emptyList(),
  val drilledReportTransactions: List<TransactionEntity> = emptyList(),
  val groupedReportRows: List<GroupedReportRow> = emptyList(),
  val reportComparison: ReportComparisonResult? = null,
  val totalNetWorthBaseMinor: Long = 0L,
  val txRunningBalances: Map<String, AnalyticsCalculator.TxRunningBalanceSnapshot> = emptyMap(),
  val todayExpenseBaseMinor: Long = 0L,
  val periodSummary: PeriodSummary = PeriodSummary(0, 0, 0, 0, 0, 0, 0),
  val highestExpenseDay: AnalyticsCalculator.HighestExpenseDay? = null,
  val expenseBreakdown: List<CategoryBreakdownItem> = emptyList(),
  val incomeBreakdown: List<CategoryBreakdownItem> = emptyList(),
  val monthlyTrend: List<CashFlowBucket> = emptyList(),
  val notificationsEnabled: Boolean = true,
  val outboxCount: Int = 0,
  val lastDeletedTxId: String? = null,
  val undoTxIds: List<String> = emptyList(),
  val isExporting: Boolean = false,
  val isBackingUp: Boolean = false,
  val isLocked: Boolean = false,
  val pinLockoutRemainingSeconds: Long = 0L,
  val toastMessage: String? = null,
) {
  val isBn: Boolean get() = settings.language == "bn"
  val useBnDigits: Boolean get() = settings.useBengaliDigits
  val baseCurrency: CurrencyEntity
    get() = currencies.firstOrNull { it.id == settings.baseCurrencyId }
      ?: currencies.firstOrNull { it.isBase }
      ?: DefaultSeeder.defaultCurrencies.first()

  val currencyMap: Map<String, CurrencyEntity> get() = currencies.associateBy { it.id }
  val accountMap: Map<String, AccountEntity> get() = accounts.associateBy { it.id }
  val categoryMap: Map<String, CategoryEntity> get() = categories.associateBy { it.id }
  val splitsByTxId: Map<String, List<TransactionSplitEntity>> get() = transactionSplits.groupBy { it.transactionId }

  val effectiveDefaultAccountId: String?
    get() = resolveEntryAccountId(preferredAccountId = null)

  fun resolveEntryAccountId(preferredAccountId: String? = null): String? {
    return resolveAccountForEntry(
      preferredAccountId = preferredAccountId,
      activeAccountIds = accounts.filter { it.isActive }.map { it.id },
      defaultAccountId = settings.defaultAccountId,
    )
  }
}

fun resolveAccountForEntry(
  preferredAccountId: String?,
  activeAccountIds: List<String>,
  defaultAccountId: String?,
): String? {
  val activeSet = activeAccountIds.toSet()
  if (preferredAccountId != null && preferredAccountId in activeSet) return preferredAccountId
  if (defaultAccountId != null && defaultAccountId in activeSet) return defaultAccountId
  return activeAccountIds.firstOrNull()
}

private data class CoreBundle(
  val settings: AppSettingsEntity?,
  val currencies: List<CurrencyEntity>,
  val rates: List<CurrencyRateEntity>,
  val accounts: List<AccountEntity>,
  val categories: List<CategoryEntity>,
)

private data class TxBundle(
  val transactions: List<TransactionEntity>,
  val deleted: List<TransactionEntity>,
  val ledger: List<LedgerEntryEntity>,
  val attachments: List<TransactionAttachmentEntity>,
  val splits: List<TransactionSplitEntity>,
  val lookups: List<LookupItemEntity>,
  val tags: List<TagEntity>,
)

private data class PlanBundle(
  val budgets: List<BudgetEntity>,
  val budgetCats: List<BudgetCategoryEntity>,
  val goals: List<SavingsGoalEntity>,
  val contribs: List<SavingsContributionEntity>,
  val debts: List<DebtEntity>,
  val debtPayments: List<DebtPaymentEntity>,
  val rules: List<RecurringRuleEntity>,
  val occs: List<RecurringOccurrenceEntity>,
  val events: List<FinancialEventEntity>,
)

private data class MetaBundle(
  val logs: List<AuditLogEntity>,
  val backups: List<BackupHistoryEntity>,
  val period: ReportPeriod,
  val customRange: Pair<Long?, Long?>,
  val locked: Boolean?,
  val toast: String?,
  val notifEnabled: Boolean,
  val lastDeletedId: String?,
  val undoTxIds: List<String>,
  val isExporting: Boolean,
  val isBackingUp: Boolean,
  val dashboardAccountId: String?,
  val reportFilter: ReportFilterState,
)

class MainViewModel(
  val repository: ExpenseRepository,
  val backupManager: BackupExportManager,
  val prefsStore: UserPrefsStore,
  private val appContext: Context,
) : ViewModel() {

  private val selectedPeriod = MutableStateFlow(ReportPeriod.MONTH)
  private val customRange = MutableStateFlow<Pair<Long?, Long?>>(null to null)
  private val dashboardAccountId = MutableStateFlow<String?>(null)
  private val reportFilterFlow = MutableStateFlow(ReportFilterState())
  private val lockOverride = MutableStateFlow<Boolean?>(null)
  private val toastFlow = MutableStateFlow<String?>(null)
  private val lastDeletedId = MutableStateFlow<String?>(null)
  private val undoTxIdsFlow = MutableStateFlow<List<String>>(emptyList())
  private val isExportingFlow = MutableStateFlow(false)
  private val isBackingUpFlow = MutableStateFlow(false)
  private val outboxCount = MutableStateFlow(0)
  private val failedPinAttempts = MutableStateFlow(0)
  private val pinLockoutUntilMillis = MutableStateFlow(0L)

  private val coreFlow = combine(
    repository.settingsFlow,
    repository.currenciesFlow,
    repository.ratesFlow,
    repository.accountsFlow,
    repository.categoriesFlow,
  ) { s, cur, r, a, cat -> CoreBundle(s, cur, r, a, cat) }

  private val txFlow = combine(
    repository.transactionsFlow,
    repository.deletedTransactionsFlow,
    repository.ledgerFlow,
    repository.attachmentsFlow,
    repository.splitsFlow,
    repository.lookupItemsFlow,
    repository.tagsFlow,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    TxBundle(
      transactions = arr[0] as List<TransactionEntity>,
      deleted = arr[1] as List<TransactionEntity>,
      ledger = arr[2] as List<LedgerEntryEntity>,
      attachments = arr[3] as List<TransactionAttachmentEntity>,
      splits = arr[4] as List<TransactionSplitEntity>,
      lookups = arr[5] as List<LookupItemEntity>,
      tags = arr[6] as List<TagEntity>,
    )
  }

  private val planFlow = combine(
    repository.budgetsFlow,
    repository.budgetCategoriesFlow,
    repository.goalsFlow,
    repository.contributionsFlow,
    repository.debtsFlow,
    repository.debtPaymentsFlow,
    repository.recurringRulesFlow,
    repository.recurringOccurrencesFlow,
    repository.financialEventsFlow,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    PlanBundle(
      budgets = arr[0] as List<BudgetEntity>,
      budgetCats = arr[1] as List<BudgetCategoryEntity>,
      goals = arr[2] as List<SavingsGoalEntity>,
      contribs = arr[3] as List<SavingsContributionEntity>,
      debts = arr[4] as List<DebtEntity>,
      debtPayments = arr[5] as List<DebtPaymentEntity>,
      rules = arr[6] as List<RecurringRuleEntity>,
      occs = arr[7] as List<RecurringOccurrenceEntity>,
      events = arr[8] as List<FinancialEventEntity>,
    )
  }

  private val metaFlow = combine(
    repository.auditLogsFlow,
    repository.backupHistoryFlow,
    selectedPeriod,
    customRange,
    lockOverride,
    toastFlow,
    prefsStore.notificationsEnabled,
    lastDeletedId,
    undoTxIdsFlow,
    isExportingFlow,
    isBackingUpFlow,
    dashboardAccountId,
    reportFilterFlow,
  ) { arr ->
    @Suppress("UNCHECKED_CAST")
    MetaBundle(
      logs = arr[0] as List<AuditLogEntity>,
      backups = arr[1] as List<BackupHistoryEntity>,
      period = arr[2] as ReportPeriod,
      customRange = arr[3] as Pair<Long?, Long?>,
      locked = arr[4] as Boolean?,
      toast = arr[5] as String?,
      notifEnabled = arr[6] as Boolean,
      lastDeletedId = arr[7] as String?,
      undoTxIds = arr[8] as List<String>,
      isExporting = arr[9] as Boolean,
      isBackingUp = arr[10] as Boolean,
      dashboardAccountId = arr[11] as String?,
      reportFilter = arr[12] as ReportFilterState,
    )
  }

  val uiState: StateFlow<MainUiState> = combine(coreFlow, txFlow, planFlow, metaFlow, outboxCount) { core, txb, plan, meta, outbox ->
    val settings = core.settings ?: AppSettingsEntity()
    val isBn = settings.language == "bn"
    val currencyMap = core.currencies.associateBy { it.id }
    val accountMap = core.accounts.associateBy { it.id }
    val categoryMap = core.categories.associateBy { it.id }
    val baseCur = currencyMap[settings.baseCurrencyId] ?: core.currencies.firstOrNull { it.isBase } ?: DefaultSeeder.defaultCurrencies.first()
    val balances = AnalyticsCalculator.computeAllAccountBalances(core.accounts, txb.ledger)
    val rateLookup: (String, String) -> String? = { from, to ->
      AnalyticsCalculator.resolveRate(from, to, core.rates, baseCur.id)
    }
    val totalNetWorth = AnalyticsCalculator.computeTotalNetWorthBase(core.accounts, balances, currencyMap, baseCur, rateLookup)
    val txRunningBalances = AnalyticsCalculator.computeLedgerRunningBalances(
      accounts = core.accounts,
      transactions = txb.transactions,
      ledgerEntries = txb.ledger,
      currencies = currencyMap,
      baseCurrency = baseCur,
      latestRateLookup = rateLookup,
    )
    val todayExpense = AnalyticsCalculator.computeTodayExpenseBaseMinor(
      transactions = txb.transactions,
      currencies = currencyMap,
      baseCurrency = baseCur,
    )
    val splitsByTxId = txb.splits.groupBy { it.transactionId }
    val dashSummary = ReportFilterEngine.computeDashboardSummary(
      selectedAccountId = meta.dashboardAccountId,
      accounts = core.accounts,
      accountBalances = balances,
      ledgerEntries = txb.ledger,
      transactions = txb.transactions,
      totalNetWorthBaseMinor = totalNetWorth,
      currencies = currencyMap,
      baseCurrency = baseCur,
    )

    // Custom filtered report calculations
    val filter = meta.reportFilter
    val (pStart, pEnd) = filter.effectiveBounds()
    val filteredTxs = ReportFilterEngine.filterTransactions(
      txb.transactions,
      filter,
      includeDateBounds = true,
      splitsByTxId = splitsByTxId,
    )
    val drilledTxs = ReportFilterEngine.applyDrillDown(
      transactions = filteredTxs,
      drillDown = filter.activeDrillDown,
      accounts = accountMap,
      categories = categoryMap,
      isBn = isBn,
      splitsByTxId = splitsByTxId,
    )
    val groupedRows = ReportFilterEngine.groupTransactions(
      filteredTxs,
      filter.groupBy,
      accountMap,
      categoryMap,
      isBn,
      splitsByTxId = splitsByTxId,
      currencies = currencyMap,
      baseCurrency = baseCur,
    )
    val comparison = ReportFilterEngine.computePreviousPeriodComparison(
      txb.transactions,
      filter,
      currencyMap,
      baseCur,
      splitsByTxId = splitsByTxId,
    )
    val summary = AnalyticsCalculator.computePeriodSummary(filteredTxs, pStart, pEnd, currencyMap, baseCur)
    val highestDay = AnalyticsCalculator.computeHighestExpenseDay(filteredTxs, pStart, pEnd)
    val expBreak = AnalyticsCalculator.computeCategoryBreakdown(
      filteredTxs,
      core.categories,
      TransactionType.EXPENSE,
      pStart,
      pEnd,
      splitsByTxId = splitsByTxId,
      currencies = currencyMap,
      baseCurrency = baseCur,
    )
    val incBreak = AnalyticsCalculator.computeCategoryBreakdown(
      filteredTxs,
      core.categories,
      TransactionType.INCOME,
      pStart,
      pEnd,
      splitsByTxId = splitsByTxId,
      currencies = currencyMap,
      baseCurrency = baseCur,
    )
    val trend = AnalyticsCalculator.computeMonthlyTrend(txb.transactions, 6, isBn)
    val budgetCatMap = plan.budgetCats.groupBy { it.budgetId }.mapValues { e -> e.value.map { it.categoryId }.toSet() }
    val budgetStatuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = plan.budgets,
      transactions = txb.transactions,
      budgetCategories = budgetCatMap,
      splitsByTxId = splitsByTxId,
      currencies = currencyMap,
      baseCurrency = baseCur,
      latestRateLookup = rateLookup,
    )
    val effectiveLocked = settings.pinEnabled && !settings.pinHash.isNullOrBlank() && !settings.pinSalt.isNullOrBlank() && (meta.locked ?: true)

    MainUiState(
      isLoaded = core.settings != null,
      settings = settings,
      currencies = core.currencies,
      rates = core.rates,
      accounts = core.accounts,
      accountBalances = balances,
      categories = core.categories,
      transactions = txb.transactions,
      deletedTransactions = txb.deleted,
      transactionSplits = txb.splits,
      lookupItems = txb.lookups,
      tags = txb.tags,
      ledgerEntries = txb.ledger,
      attachments = txb.attachments,
      budgets = plan.budgets,
      budgetCategories = budgetCatMap,
      budgetStatuses = budgetStatuses,
      goals = plan.goals,
      contributions = plan.contribs,
      debts = plan.debts,
      debtPayments = plan.debtPayments,
      recurringRules = plan.rules,
      recurringOccurrences = plan.occs,
      financialEvents = plan.events,
      auditLogs = meta.logs,
      backupHistory = meta.backups,
      dashboardAccountId = meta.dashboardAccountId,
      dashboardSummary = dashSummary,
      selectedPeriod = filter.period,
      customRangeStart = filter.customStart,
      customRangeEnd = filter.customEnd,
      reportFilter = filter,
      filteredReportTransactions = filteredTxs,
      drilledReportTransactions = drilledTxs,
      groupedReportRows = groupedRows,
      reportComparison = comparison,
      totalNetWorthBaseMinor = totalNetWorth,
      txRunningBalances = txRunningBalances,
      todayExpenseBaseMinor = todayExpense,
      periodSummary = summary,
      highestExpenseDay = highestDay,
      expenseBreakdown = expBreak,
      incomeBreakdown = incBreak,
      monthlyTrend = trend,
      notificationsEnabled = meta.notifEnabled,
      outboxCount = outbox,
      lastDeletedTxId = meta.lastDeletedId,
      undoTxIds = meta.undoTxIds,
      isExporting = meta.isExporting,
      isBackingUp = meta.isBackingUp,
      isLocked = effectiveLocked,
      pinLockoutRemainingSeconds = pinLockoutRemainingSeconds(),
      toastMessage = meta.toast,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

  init {
    viewModelScope.launch {
      repository.ensureSeeded()
      outboxCount.value = runCatching { repository.getOutboxCount() }.getOrDefault(0)
      runCatching { prefsStore.getPinLockoutState() }.getOrNull()?.let { (attempts, until) ->
        if (until > System.currentTimeMillis() || attempts > 0) {
          failedPinAttempts.value = attempts
          pinLockoutUntilMillis.value = until
        }
      }
    }
  }

  private fun refreshWidgets() {
    runCatching { WidgetUpdater.refreshAll(appContext) }
  }

  fun showToast(msg: String) {
    undoTxIdsFlow.value = emptyList()
    toastFlow.value = msg
  }
  private fun showUndoToast(msg: String, ids: List<String>) {
    undoTxIdsFlow.value = ids
    toastFlow.value = msg
  }
  fun clearToast() { toastFlow.value = null }
  fun clearLastDeleted() {
    lastDeletedId.value = null
    undoTxIdsFlow.value = emptyList()
  }
  fun clearUndoTxIds() { undoTxIdsFlow.value = emptyList() }

  fun setDashboardAccount(accountId: String?) {
    dashboardAccountId.value = accountId
  }

  fun setPeriod(period: ReportPeriod) {
    selectedPeriod.value = period
    customRange.value = null to null
    val cur = reportFilterFlow.value
    val keepDrill = if (cur.activeDrillDown is ReportDrillDown.SummaryMetric &&
      cur.activeDrillDown.metric == ReportSummaryMetric.HIGHEST_EXPENSE_DAY
    ) null else cur.activeDrillDown
    reportFilterFlow.value = cur.copy(period = period, customStart = null, customEnd = null, activeDrillDown = keepDrill)
  }

  fun setCustomDateRange(startMillis: Long, endMillis: Long) {
    customRange.value = startMillis to endMillis
    val cur = reportFilterFlow.value
    val keepDrill = if (cur.activeDrillDown is ReportDrillDown.SummaryMetric &&
      cur.activeDrillDown.metric == ReportSummaryMetric.HIGHEST_EXPENSE_DAY
    ) null else cur.activeDrillDown
    reportFilterFlow.value = cur.copy(customStart = startMillis, customEnd = endMillis, activeDrillDown = keepDrill)
  }

  fun updateReportFilter(transform: (ReportFilterState) -> ReportFilterState) {
    val prev = reportFilterFlow.value
    val next = transform(prev)
    val cleaned = if (prev.groupBy != next.groupBy && next.activeDrillDown is ReportDrillDown.GroupBucket) {
      next.copy(activeDrillDown = null)
    } else {
      next
    }
    reportFilterFlow.value = cleaned
  }

  fun selectReportDrillDown(drillDown: ReportDrillDown?) {
    reportFilterFlow.value = reportFilterFlow.value.copy(activeDrillDown = drillDown)
  }

  fun clearReportDrillDown() {
    reportFilterFlow.value = reportFilterFlow.value.copy(activeDrillDown = null)
  }

  fun resetReportFilter() {
    reportFilterFlow.value = ReportFilterState(period = ReportPeriod.MONTH)
    selectedPeriod.value = ReportPeriod.MONTH
    customRange.value = null to null
  }

  fun pinLockoutRemainingSeconds(): Long {
    val remMillis = pinLockoutUntilMillis.value - System.currentTimeMillis()
    return if (remMillis > 0L) (remMillis + 999L) / 1000L else 0L
  }

  private fun checkPinWithLockout(pin: String, unlockOnSuccess: Boolean): Boolean {
    if (pinLockoutRemainingSeconds() > 0L) return false
    val s = uiState.value.settings
    if (!s.pinEnabled) return true
    val hash = s.pinHash?.takeIf { it.isNotBlank() } ?: return false
    val salt = s.pinSalt?.takeIf { it.isNotBlank() } ?: return false
    val ok = SecurityManager.verifyPin(pin, hash, salt)
    if (ok) {
      failedPinAttempts.value = 0
      pinLockoutUntilMillis.value = 0L
      if (unlockOnSuccess) lockOverride.value = false
      viewModelScope.launch { runCatching { prefsStore.clearPinLockoutState() } }
    } else {
      val attempts = failedPinAttempts.value + 1
      failedPinAttempts.value = attempts
      val until = if (attempts >= 5) {
        val penaltySec = (30L * (1L shl (attempts - 5).coerceAtMost(3))).coerceAtMost(300L)
        System.currentTimeMillis() + penaltySec * 1000L
      } else {
        0L
      }
      if (until > 0L) pinLockoutUntilMillis.value = until
      viewModelScope.launch { runCatching { prefsStore.savePinLockoutState(attempts, until) } }
    }
    return ok
  }

  fun unlockWithPin(pin: String): Boolean = checkPinWithLockout(pin, unlockOnSuccess = true)

  fun unlockBiometricSuccess() {
    failedPinAttempts.value = 0
    pinLockoutUntilMillis.value = 0L
    lockOverride.value = false
    viewModelScope.launch { runCatching { prefsStore.clearPinLockoutState() } }
  }
  fun lockNow() { if (uiState.value.settings.pinEnabled) lockOverride.value = true }

  fun setPin(pin: String) = viewModelScope.launch {
    val (hash, salt) = SecurityManager.hashPin(pin)
    repository.updateSettings { it.copy(pinEnabled = true, pinHash = hash, pinSalt = salt) }
    failedPinAttempts.value = 0
    pinLockoutUntilMillis.value = 0L
    runCatching { prefsStore.clearPinLockoutState() }
    lockOverride.value = false
    repository.logAudit("SECURITY", "PIN", "app", "Updated app PIN")
    showToast(if (uiState.value.isBn) "পিন সক্রিয় করা হয়েছে" else "App PIN enabled")
  }

  fun verifyCurrentPin(pin: String): Boolean = checkPinWithLockout(pin, unlockOnSuccess = false)

  fun disablePin() = viewModelScope.launch {
    repository.updateSettings { it.copy(pinEnabled = false, pinHash = null, pinSalt = null, biometricEnabled = false) }
    failedPinAttempts.value = 0
    pinLockoutUntilMillis.value = 0L
    runCatching { prefsStore.clearPinLockoutState() }
    lockOverride.value = false
    repository.logAudit("SECURITY", "PIN", "app", "Disabled app PIN")
    showToast(if (uiState.value.isBn) "পিন বন্ধ করা হয়েছে" else "App PIN disabled")
  }

  fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
    repository.updateSettings { it.copy(biometricEnabled = enabled) }
    repository.logAudit("SECURITY", "BIOMETRIC", "app", "Biometric unlock=$enabled")
  }

  fun toggleHideBalances() = viewModelScope.launch {
    val next = !uiState.value.settings.hideBalances
    repository.updateSettings { it.copy(hideBalances = next) }
    prefsStore.setWidgetHideBalances(next)
    refreshWidgets()
  }

  fun setLanguage(code: String) = viewModelScope.launch {
    repository.updateSettings { it.copy(language = code) }
    refreshWidgets()
  }

  fun setBengaliDigits(enabled: Boolean) = viewModelScope.launch {
    repository.updateSettings { it.copy(useBengaliDigits = enabled) }
    refreshWidgets()
  }
  fun setThemeMode(mode: String) = viewModelScope.launch { repository.updateSettings { it.copy(themeMode = mode) } }
  fun setPrimaryAccent(accent: String) = viewModelScope.launch { repository.updateSettings { it.copy(primaryAccent = accent) } }
  fun setWidgetOrder(order: String) = viewModelScope.launch { repository.updateSettings { it.copy(widgetOrder = order) } }
  fun setScreenshotProtection(enabled: Boolean) = viewModelScope.launch { repository.updateSettings { it.copy(screenshotProtection = enabled) } }
  fun setAutoLockSeconds(seconds: Int) = viewModelScope.launch { repository.updateSettings { it.copy(autoLockSeconds = seconds) } }
  fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { prefsStore.setNotificationsEnabled(enabled) }

  fun completeOnboarding(
    language: String,
    themeMode: String,
    baseCurrencyId: String,
    accountName: String?,
    accountType: String,
    openingMinor: Long,
  ) = viewModelScope.launch {
    repository.completeOnboarding(language, language == "bn", themeMode, baseCurrencyId, accountName, accountType, openingMinor)
    refreshWidgets()
  }

  fun saveLookupItem(item: LookupItemEntity) = viewModelScope.launch {
    repository.saveLookupItem(item)
    showToast(if (uiState.value.isBn) "সংরক্ষিত হয়েছে" else "Saved")
  }

  fun deleteLookupItem(id: String) = viewModelScope.launch {
    repository.deleteLookupItem(id)
    showToast(if (uiState.value.isBn) "মুছে ফেলা হয়েছে" else "Deleted")
  }

  fun saveTag(name: String) = viewModelScope.launch {
    repository.saveTag(name)
  }

  fun deleteTag(id: String) = viewModelScope.launch {
    repository.deleteTag(id)
  }

  fun saveTransaction(
    id: String? = null,
    type: TransactionType,
    amountMinor: Long,
    accountId: String,
    destinationAccountId: String? = null,
    destinationAmountMinor: Long? = null,
    feeMinor: Long = 0L,
    categoryId: String? = null,
    subcategoryId: String? = null,
    dateMillis: Long,
    description: String,
    notes: String = "",
    paymentMethod: String = "",
    reference: String = "",
    tags: String = "",
    counterparty: String = "",
    status: String = "Cleared",
    taxMinor: Long = 0L,
    quantity: String = "1",
    unit: String = "PCS",
    splits: List<TransactionSplitEntity> = emptyList(),
    relatedTransactionId: String? = null,
    attachmentPath: String? = null,
    attachmentMerchant: String = "",
    overrideRate: String? = null,
    attachmentPaths: List<String> = emptyList(),
    syncAttachments: Boolean = false,
    onDone: (Boolean) -> Unit = {},
  ) = viewModelScope.launch {
    val res = repository.saveTransaction(
      id, type, amountMinor, accountId, destinationAccountId, destinationAmountMinor, feeMinor,
      categoryId, subcategoryId, dateMillis, description, notes, paymentMethod, reference, tags,
      counterparty, status, taxMinor, quantity, unit, splits,
      relatedTransactionId, attachmentPath, attachmentMerchant, overrideRate,
      attachmentPaths, syncAttachments,
    )
    if (res.isSuccess) {
      refreshWidgets()
      showToast(if (uiState.value.isBn) "লেনদেন সংরক্ষিত হয়েছে" else "Transaction saved")
      onDone(true)
    } else {
      showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "লেনদেন সংরক্ষণে ত্রুটি হয়েছে" else "Error saving transaction")
      onDone(false)
    }
  }

  fun deleteAttachment(attachmentId: String) = viewModelScope.launch {
    val receiptsDir = java.io.File(appContext.filesDir, "receipts")
    val res = repository.deleteAttachment(attachmentId, receiptsDir)
    showToast(
      if (res.isSuccess) {
        if (uiState.value.isBn) "রিসিপ্ট মুছে ফেলা হয়েছে" else "Receipt removed"
      } else {
        res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error"
      }
    )
  }

  fun reverseTransaction(id: String) = viewModelScope.launch {
    val res = repository.reverseTransaction(id)
    if (res.isSuccess) refreshWidgets()
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "রিভার্স এন্ট্রি তৈরি হয়েছে" else "Transaction reversed"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun deleteTransaction(id: String) = viewModelScope.launch {
    repository.softDeleteTransaction(id)
    lastDeletedId.value = id
    refreshWidgets()
    showUndoToast(
      if (uiState.value.isBn) "লেনদেন ট্র্যাশে সরানো হয়েছে" else "Moved to Trash",
      listOf(id),
    )
  }

  fun bulkDeleteTransactions(ids: Set<String>) = viewModelScope.launch {
    if (ids.isEmpty()) return@launch
    val list = ids.toList()
    list.forEach { repository.softDeleteTransaction(it) }
    lastDeletedId.value = list.firstOrNull()
    refreshWidgets()
    showUndoToast(
      if (uiState.value.isBn) "${list.size}টি লেনদেন ট্র্যাশে সরানো হয়েছে" else "${list.size} moved to Trash",
      list,
    )
  }

  fun restoreTransaction(id: String) = viewModelScope.launch {
    val res = repository.restoreTransaction(id)
    if (res.isSuccess) {
      if (lastDeletedId.value == id) lastDeletedId.value = null
      undoTxIdsFlow.value = undoTxIdsFlow.value - id
      refreshWidgets()
      showToast(if (uiState.value.isBn) "লেনদেন পুনরুদ্ধার হয়েছে" else "Transaction restored")
    } else showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "পুনরুদ্ধার ব্যর্থ হয়েছে" else "Restore failed")
  }

  fun restoreTransactions(ids: List<String>) = viewModelScope.launch {
    if (ids.isEmpty()) return@launch
    var restored = 0
    ids.forEach { id ->
      if (repository.restoreTransaction(id).isSuccess) restored++
    }
    lastDeletedId.value = null
    undoTxIdsFlow.value = emptyList()
    refreshWidgets()
    showToast(
      if (restored > 0) {
        if (uiState.value.isBn) "${restored}টি লেনদেন পুনরুদ্ধার হয়েছে" else "$restored transaction(s) restored"
      } else {
        if (uiState.value.isBn) "পুনরুদ্ধার ব্যর্থ হয়েছে" else "Restore failed"
      }
    )
  }

  fun permanentlyDeleteTransaction(id: String) = viewModelScope.launch {
    val receiptsDir = java.io.File(appContext.filesDir, "receipts")
    repository.permanentlyDeleteTransaction(id, receiptsDir)
    showToast(if (uiState.value.isBn) "স্থায়ীভাবে মুছে ফেলা হয়েছে" else "Deleted permanently")
  }

  fun emptyTrash() = viewModelScope.launch {
    val receiptsDir = java.io.File(appContext.filesDir, "receipts")
    val deletedCount = repository.emptyTrash(receiptsDir)
    if (deletedCount > 0) {
      lastDeletedId.value = null
      undoTxIdsFlow.value = emptyList()
      refreshWidgets()
      showToast(if (uiState.value.isBn) "ট্র্যাশ খালি করা হয়েছে (${deletedCount}টি)" else "Emptied Trash ($deletedCount)")
    }
  }

  fun saveAccount(account: AccountEntity, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
    val res = repository.saveAccount(account)
    if (res.isSuccess) {
      refreshWidgets()
      showToast(if (uiState.value.isBn) "অ্যাকাউন্ট সংরক্ষিত" else "Account saved")
      onDone(true)
    } else {
      val msg = if (uiState.value.isBn) {
        "লেনদেন থাকায় অ্যাকাউন্টের মুদ্রা পরিবর্তন করা যাবে না"
      } else {
        res.exceptionOrNull()?.message ?: "Could not save account"
      }
      showToast(msg)
      onDone(false)
    }
  }

  fun setDefaultAccount(accountId: String?) = viewModelScope.launch {
    val res = repository.setDefaultAccount(accountId)
    if (res.isSuccess) {
      val msg = if (accountId == null) {
        if (uiState.value.isBn) "ডিফল্ট অ্যাকাউন্ট সরানো হয়েছে" else "Default account cleared"
      } else {
        val name = uiState.value.accountMap[accountId]?.name.orEmpty()
        if (uiState.value.isBn) "$name ডিফল্ট অ্যাকাউন্ট হিসেবে সেট হয়েছে" else "$name set as default account"
      }
      showToast(msg)
    } else {
      showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
    }
  }

  fun reorderAccounts(orderedActiveIds: List<String>) = viewModelScope.launch {
    repository.reorderAccounts(orderedActiveIds)
    refreshWidgets()
  }

  fun archiveOrDeleteAccount(id: String) = viewModelScope.launch {
    val res = repository.archiveOrDeleteAccount(id)
    if (dashboardAccountId.value == id) {
      dashboardAccountId.value = null
    }
    refreshWidgets()
    showToast(when (res.getOrNull()) {
      "ARCHIVED" -> if (uiState.value.isBn) "লেনদেন থাকায় আর্কাইভ করা হয়েছে" else "Archived (contains transactions)"
      "DELETED" -> if (uiState.value.isBn) "অ্যাকাউন্ট মুছে ফেলা হয়েছে" else "Account deleted"
      else -> res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error"
    })
  }

  fun restoreAccount(id: String) = viewModelScope.launch {
    repository.restoreAccount(id)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "অ্যাকাউন্ট পুনরুদ্ধার হয়েছে" else "Account restored")
  }

  fun reconcileAccount(accountId: String, targetMinor: Long, note: String) = viewModelScope.launch {
    val res = repository.reconcileAccountBalance(accountId, targetMinor, note)
    if (res.isSuccess) refreshWidgets()
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "ব্যালেন্স সমন্বয় সম্পন্ন" else "Balance reconciled"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun saveCategory(category: CategoryEntity, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
    val res = repository.saveCategory(category)
    if (res.isSuccess) {
      showToast(if (uiState.value.isBn) "ক্যাটাগরি সংরক্ষিত" else "Category saved")
      onDone(true)
    } else {
      showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "অবৈধ ক্যাটাগরি বিন্যাস" else "Invalid hierarchy")
      onDone(false)
    }
  }

  fun archiveCategory(id: String, active: Boolean) = viewModelScope.launch { repository.archiveCategory(id, active) }
  fun deleteOrReassignCategory(id: String, reassignToId: String?) = viewModelScope.launch {
    val res = repository.deleteOrReassignCategory(id, reassignToId)
    showToast(res.getOrNull() ?: res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "সম্পন্ন" else "Done")
  }

  fun saveCurrency(currency: CurrencyEntity, makeBase: Boolean) = viewModelScope.launch {
    repository.saveCurrency(currency, makeBase)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "মুদ্রা সংরক্ষিত" else "Currency saved")
  }

  fun addExchangeRate(fromId: String, toId: String, rate: String, note: String?) = viewModelScope.launch {
    repository.addExchangeRate(fromId, toId, rate, note)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "বিনিময় হার সংরক্ষিত" else "Exchange rate saved")
  }

  fun saveBudget(budget: BudgetEntity, categoryIds: List<String> = emptyList()) = viewModelScope.launch {
    repository.saveBudget(budget, categoryIds)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "বাজেট সংরক্ষিত" else "Budget saved")
  }

  fun deleteBudget(id: String) = viewModelScope.launch {
    repository.deleteBudget(id)
    refreshWidgets()
  }

  fun saveGoal(goal: SavingsGoalEntity) = viewModelScope.launch {
    repository.saveGoal(goal)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "সঞ্চয় লক্ষ্য সংরক্ষিত" else "Savings goal saved")
  }

  fun deleteGoal(goalId: String) = viewModelScope.launch {
    repository.deleteGoal(goalId)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "সঞ্চয় লক্ষ্য মুছে ফেলা হয়েছে" else "Savings goal deleted")
  }

  fun contributeToGoal(goalId: String, amountMinor: Long, isWithdrawal: Boolean, note: String) = viewModelScope.launch {
    val res = repository.recordSavingsContribution(goalId, amountMinor, isWithdrawal, note)
    if (res.isSuccess) refreshWidgets()
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "সঞ্চয় আপডেট হয়েছে" else "Goal updated"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun saveDebt(debt: DebtEntity) = viewModelScope.launch {
    repository.saveDebt(debt)
    showToast(if (uiState.value.isBn) "ঋণ রেকর্ড সংরক্ষিত" else "Debt record saved")
  }

  fun deleteDebt(debtId: String) = viewModelScope.launch {
    repository.deleteDebt(debtId)
    refreshWidgets()
    showToast(if (uiState.value.isBn) "ঋণ রেকর্ড মুছে ফেলা হয়েছে" else "Debt record deleted")
  }

  fun recordDebtPayment(debtId: String, principalMinor: Long, interestMinor: Long, accountId: String?, note: String) = viewModelScope.launch {
    val res = repository.recordDebtPayment(debtId, principalMinor, interestMinor, accountId, note)
    if (res.isSuccess) refreshWidgets()
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "পরিশোধ সংরক্ষিত হয়েছে" else "Payment recorded"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun saveRecurringRule(rule: RecurringRuleEntity) = viewModelScope.launch {
    repository.saveRecurringRule(rule)
    showToast(if (uiState.value.isBn) "নিয়মিত নিয়ম সংরক্ষিত" else "Recurring rule saved")
  }

  fun deleteRecurringRule(id: String) = viewModelScope.launch { repository.deleteRecurringRule(id) }

  fun postRecurring(id: String) = viewModelScope.launch {
    val res = repository.postRecurringOccurrence(id)
    if (res.isSuccess) refreshWidgets()
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "লেনদেন যুক্ত হয়েছে" else "Recurring entry posted"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun skipRecurring(id: String) = viewModelScope.launch {
    val res = repository.skipRecurringOccurrence(id)
    showToast(if (res.isSuccess) {
      if (uiState.value.isBn) "এই কিস্তি এড়ানো হয়েছে" else "Occurrence skipped"
    } else res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "একটি ত্রুটি ঘটেছে" else "Error")
  }

  fun saveFinancialEvent(event: FinancialEventEntity) = viewModelScope.launch {
    repository.saveFinancialEvent(event)
    showToast(if (uiState.value.isBn) "ইভেন্ট সংরক্ষিত" else "Event saved")
  }

  fun deleteFinancialEvent(id: String) = viewModelScope.launch { repository.deleteFinancialEvent(id) }

  fun exportCsvAndShare(filteredOnly: Boolean = true) = viewModelScope.launch {
    if (isExportingFlow.value) return@launch
    isExportingFlow.value = true
    try {
      runCatching {
        val st = uiState.value
        val txs = if (filteredOnly) st.filteredReportTransactions else null
        val file = backupManager.exportTransactionsCsv(
          filteredTransactions = txs,
          summary = st.periodSummary,
          groupedRows = st.groupedReportRows,
          groupByLabel = st.reportFilter.groupBy.label(st.isBn),
          periodLabel = st.reportFilter.summaryLabel(st.isBn),
          baseCurrency = st.baseCurrency,
          isBn = st.isBn,
          useBnDigits = st.useBnDigits,
        )
        backupManager.shareFile(file, "text/csv", if (st.isBn) "CSV রিপোর্ট শেয়ার করুন" else "Share Expense Report CSV")
      }.onFailure {
        showToast(if (uiState.value.isBn) "CSV এক্সপোর্ট ব্যর্থ হয়েছে: ${it.message}" else "Export failed: ${it.message}")
      }
    } finally {
      isExportingFlow.value = false
    }
  }

  fun exportPdfAndShare(periodLabel: String, filteredOnly: Boolean = true) = viewModelScope.launch {
    if (isExportingFlow.value) return@launch
    isExportingFlow.value = true
    try {
      runCatching {
        val st = uiState.value
        val txs = if (filteredOnly) st.filteredReportTransactions else null
        val label = if (filteredOnly) st.reportFilter.summaryLabel(st.isBn) else periodLabel
        val file = backupManager.exportPdfReport(
          title = if (st.isBn) "খরচ ব্যবস্থাপক রিপোর্ট" else "Expense Manager Financial Report",
          periodLabel = label,
          baseCurrency = st.baseCurrency,
          summary = st.periodSummary,
          breakdown = st.expenseBreakdown,
          filteredTransactions = txs,
          groupedRows = st.groupedReportRows,
          groupByLabel = st.reportFilter.groupBy.label(st.isBn),
          isBn = st.isBn,
          useBnDigits = st.useBnDigits,
        )
        backupManager.shareFile(file, "application/pdf", if (st.isBn) "PDF রিপোর্ট শেয়ার করুন" else "Share PDF Report")
      }.onFailure {
        showToast(if (uiState.value.isBn) "PDF এক্সপোর্ট ব্যর্থ হয়েছে: ${it.message}" else "PDF export failed: ${it.message}")
      }
    } finally {
      isExportingFlow.value = false
    }
  }

  fun printReport(activityContext: Context, periodLabel: String, filteredOnly: Boolean = true) = viewModelScope.launch {
    if (isExportingFlow.value) return@launch
    isExportingFlow.value = true
    try {
      runCatching {
        val st = uiState.value
        val txs = if (filteredOnly) st.filteredReportTransactions else null
        val label = if (filteredOnly) st.reportFilter.summaryLabel(st.isBn) else periodLabel
        val file = backupManager.exportPdfReport(
          title = if (st.isBn) "খরচ ব্যবস্থাপক রিপোর্ট" else "Expense Manager Financial Report",
          periodLabel = label,
          baseCurrency = st.baseCurrency,
          summary = st.periodSummary,
          breakdown = st.expenseBreakdown,
          filteredTransactions = txs,
          groupedRows = st.groupedReportRows,
          groupByLabel = st.reportFilter.groupBy.label(st.isBn),
          isBn = st.isBn,
          useBnDigits = st.useBnDigits,
        )
        backupManager.printPdf(activityContext, file, "ExpenseManagerReport")
      }.onFailure {
        showToast(if (uiState.value.isBn) "প্রিন্ট ব্যর্থ হয়েছে: ${it.message}" else "Print failed: ${it.message}")
      }
    } finally {
      isExportingFlow.value = false
    }
  }

  fun exportXlsxAndShare(filteredOnly: Boolean = true) = viewModelScope.launch {
    if (isExportingFlow.value) return@launch
    isExportingFlow.value = true
    try {
      runCatching {
        val st = uiState.value
        val txs = if (filteredOnly) st.filteredReportTransactions else null
        val file = backupManager.exportXlsxReport(
          filteredTransactions = txs,
          summary = st.periodSummary,
          groupedRows = st.groupedReportRows,
          groupByLabel = st.reportFilter.groupBy.label(st.isBn),
          periodLabel = st.reportFilter.summaryLabel(st.isBn),
          baseCurrency = st.baseCurrency,
          isBn = st.isBn,
          useBnDigits = st.useBnDigits,
        )
        backupManager.shareFile(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", if (st.isBn) "Excel রিপোর্ট শেয়ার করুন" else "Share Excel Report")
      }.onFailure {
        showToast(if (uiState.value.isBn) "Excel এক্সপোর্ট ব্যর্থ হয়েছে: ${it.message}" else "Excel export failed: ${it.message}")
      }
    } finally {
      isExportingFlow.value = false
    }
  }

  fun createBackupAndShare(password: String?, scope: BackupScope = BackupScope.FULL, onDone: (File?) -> Unit = {}) = viewModelScope.launch {
    if (isBackingUpFlow.value) return@launch
    isBackingUpFlow.value = true
    try {
      val res = backupManager.createBackupFile(password, scope)
      if (res.isSuccess) {
        val file = res.getOrThrow()
        val mime = when (file.extension) {
          "zip" -> "application/zip"
          "emzip", "embackup" -> "application/octet-stream"
          else -> "application/json"
        }
        backupManager.shareFile(file, mime, if (uiState.value.isBn) "ব্যাকআপ শেয়ার করুন" else "Share Expense Manager Backup")
        showToast(if (uiState.value.isBn) "ব্যাকআপ তৈরি হয়েছে: ${file.name}" else "Backup created: ${file.name}")
        onDone(file)
      } else {
        showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "ব্যাকআপ ব্যর্থ হয়েছে" else "Backup failed")
        onDone(null)
      }
    } finally {
      isBackingUpFlow.value = false
    }
  }

  fun previewBackupBytes(bytes: ByteArray, password: String?): Result<BackupPreview> =
    backupManager.parseAndPreviewBackupBytes(bytes, password)

  suspend fun previewBackupBytesAsync(bytes: ByteArray, password: String?): Result<BackupPreview> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
      backupManager.parseAndPreviewBackupBytes(bytes, password)
    }

  fun confirmRestore(preview: BackupPreview, fileName: String, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
    if (isBackingUpFlow.value) return@launch
    isBackingUpFlow.value = true
    try {
      val res = backupManager.restoreFromPreview(preview, fileName)
      if (res.isSuccess) {
        refreshWidgets()
        showToast(if (uiState.value.isBn) "ব্যাকআপ সফলভাবে রিস্টোর হয়েছে" else "Backup restored successfully")
        onDone(true)
      } else {
        showToast(res.exceptionOrNull()?.message ?: if (uiState.value.isBn) "রিস্টোর ব্যর্থ হয়েছে" else "Restore failed")
        onDone(false)
      }
    } finally {
      isBackingUpFlow.value = false
    }
  }

  class Factory(
    private val repository: ExpenseRepository,
    private val backupManager: BackupExportManager,
    private val prefsStore: UserPrefsStore,
    private val appContext: Context,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MainViewModel(repository, backupManager, prefsStore, appContext) as T
    }
  }
}
