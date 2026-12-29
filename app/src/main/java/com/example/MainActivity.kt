package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.localization.BengaliStrings
import com.example.core.localization.EnglishStrings
import com.example.core.localization.LocalStrings
import com.example.data.local.TransactionEntity
import com.example.domain.model.ThemeMode
import com.example.domain.model.TransactionType
import com.example.domain.service.MetricDrillDownSpec
import com.example.domain.util.MoneyMath
import com.example.platform.ReminderWorker
import com.example.security.BiometricHelper
import com.example.ui.screens.*
import com.example.ui.state.MainUiState
import com.example.ui.state.MainViewModel
import com.example.ui.theme.ExpenseManagerTheme
import kotlinx.coroutines.launch

private enum class TopTab { OVERVIEW, LEDGER, PLAN, REPORTS, MORE }

class MainActivity : FragmentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as ExpenseManagerApp
    ReminderWorker.schedule(this)

    setContent {
      val vm: MainViewModel = viewModel(
        factory = MainViewModel.Factory(app.repository, app.backupManager, app.prefsStore, applicationContext)
      )
      val state by vm.uiState.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current
      val scope = rememberCoroutineScope()

      // Real background auto-lock timer persisted via DataStore
      DisposableEffect(lifecycleOwner, state.settings.pinEnabled, state.settings.autoLockSeconds) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_STOP -> {
              scope.launch { app.prefsStore.saveLastBackgroundAt(System.currentTimeMillis()) }
            }
            Lifecycle.Event.ON_START -> {
              if (state.settings.pinEnabled && state.settings.autoLockSeconds >= 0) {
                scope.launch {
                  val last = app.prefsStore.getLastBackgroundAt()
                  if (last > 0L) {
                    val elapsedSec = (System.currentTimeMillis() - last) / 1000L
                    if (elapsedSec >= state.settings.autoLockSeconds) {
                      vm.lockNow()
                    }
                  }
                }
              }
            }
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      LaunchedEffect(state.settings.screenshotProtection) {
        if (state.settings.screenshotProtection) {
          window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      val isDark = when (runCatching { ThemeMode.valueOf(state.settings.themeMode) }.getOrDefault(ThemeMode.SYSTEM)) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
      }
      val strings = if (state.isBn) BengaliStrings else EnglishStrings
      val canBiometric = remember { BiometricHelper.isBiometricAvailable(this@MainActivity) }

      CompositionLocalProvider(LocalStrings provides strings) {
        ExpenseManagerTheme(
          darkTheme = isDark,
          isBengali = state.isBn,
          primaryAccent = state.settings.primaryAccent,
        ) {
          if (!state.isLoaded) {
            Box(modifier = Modifier.fillMaxSize())
          } else if (!state.settings.onboardingDone) {
            OnboardingScreen(
              currencies = state.currencies,
              onComplete = { lang, theme, curId, accName, accType, openMinor ->
                vm.completeOnboarding(lang, theme, curId, accName, accType, openMinor)
              },
            )
          } else if (state.isLocked) {
            var lockoutSec by remember { mutableLongStateOf(vm.pinLockoutRemainingSeconds()) }
            LaunchedEffect(lockoutSec) {
              if (lockoutSec > 0L) {
                kotlinx.coroutines.delay(1000L)
                lockoutSec = vm.pinLockoutRemainingSeconds()
              }
            }
            PinLockScreen(
              onUnlock = { entered ->
                val ok = vm.unlockWithPin(entered)
                if (!ok) lockoutSec = vm.pinLockoutRemainingSeconds()
                ok
              },
              lockoutRemainingSeconds = lockoutSec,
              showBiometric = state.settings.biometricEnabled && canBiometric,
              onBiometricClick = {
                BiometricHelper.promptUnlock(
                  activity = this@MainActivity,
                  title = strings.appName,
                  subtitle = strings.enterPin,
                  negativeButtonText = strings.cancel,
                  onSuccess = { vm.unlockBiometricSuccess() },
                  onError = { vm.showToast(it) },
                )
              },
            )
          } else {
            ExpenseManagerRoot(vm = vm, state = state)
          }
        }
      }
    }
  }
}

@Composable
private fun ExpenseManagerRoot(vm: MainViewModel, state: MainUiState) {
  val strings = LocalStrings.current
  val context = androidx.compose.ui.platform.LocalContext.current
  var currentTab by remember { mutableStateOf(TopTab.OVERVIEW) }
  var planTab by remember { mutableIntStateOf(0) }
  var secondaryScreen by remember { mutableStateOf<SecondaryScreen?>(null) }
  var metricDrillDownSpec by remember { mutableStateOf<MetricDrillDownSpec?>(null) }
  var editorSeed by remember { mutableStateOf<TransactionEditorSeed?>(null) }
  var selectedTx by remember { mutableStateOf<TransactionEntity?>(null) }
  var showVoiceSheet by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.toastMessage) {
    state.toastMessage?.let { msg ->
      val deletedId = state.lastDeletedTxId
      val res = if (deletedId != null && (msg.contains("Trash") || msg.contains("ট্র্যাশ"))) {
        snackbarHostState.showSnackbar(msg, actionLabel = strings.undo, duration = SnackbarDuration.Short)
      } else {
        snackbarHostState.showSnackbar(msg)
      }
      if (res == SnackbarResult.ActionPerformed && deletedId != null) {
        vm.restoreTransaction(deletedId)
      }
      vm.clearToast()
    }
  }

  secondaryScreen?.let { sec ->
    when (sec) {
      SecondaryScreen.ACCOUNTS -> AccountsScreen(state, vm) { secondaryScreen = null }
      SecondaryScreen.CATEGORIES -> CategoriesScreen(state, vm, onBack = { secondaryScreen = null })
      SecondaryScreen.EXPENSE_CATEGORIES -> CategoriesScreen(state, vm, onBack = { secondaryScreen = null }, initialType = "EXPENSE")
      SecondaryScreen.INCOME_CATEGORIES -> CategoriesScreen(state, vm, onBack = { secondaryScreen = null }, initialType = "INCOME")
      SecondaryScreen.CURRENCIES -> CurrenciesScreen(state, vm) { secondaryScreen = null }
      SecondaryScreen.BACKUP -> BackupRestoreScreen(state, vm) { secondaryScreen = null }
      SecondaryScreen.SECURITY -> SecuritySettingsScreen(state, vm) { secondaryScreen = null }
      SecondaryScreen.PAYEES -> LookupManagerScreen(
        title = strings.payee, lookupType = "PAYEE", state = state,
        onBack = { secondaryScreen = null },
        onSaveLookup = { vm.saveLookupItem(it) }, onDeleteLookup = { vm.deleteLookupItem(it) },
        onSaveTag = { vm.saveTag(it) }, onDeleteTag = { vm.deleteTag(it) },
      )
      SecondaryScreen.PAYERS -> LookupManagerScreen(
        title = strings.payer, lookupType = "PAYER", state = state,
        onBack = { secondaryScreen = null },
        onSaveLookup = { vm.saveLookupItem(it) }, onDeleteLookup = { vm.deleteLookupItem(it) },
        onSaveTag = { vm.saveTag(it) }, onDeleteTag = { vm.deleteTag(it) },
      )
      SecondaryScreen.PAYMENT_METHODS -> LookupManagerScreen(
        title = strings.paymentMethodsTitle, lookupType = "PAYMENT_METHOD", state = state,
        onBack = { secondaryScreen = null },
        onSaveLookup = { vm.saveLookupItem(it) }, onDeleteLookup = { vm.deleteLookupItem(it) },
        onSaveTag = { vm.saveTag(it) }, onDeleteTag = { vm.deleteTag(it) },
      )
      SecondaryScreen.STATUSES -> LookupManagerScreen(
        title = strings.statusesTitle, lookupType = "STATUS", state = state,
        onBack = { secondaryScreen = null },
        onSaveLookup = { vm.saveLookupItem(it) }, onDeleteLookup = { vm.deleteLookupItem(it) },
        onSaveTag = { vm.saveTag(it) }, onDeleteTag = { vm.deleteTag(it) },
      )
      SecondaryScreen.TAGS -> LookupManagerScreen(
        title = strings.tagsTitle, lookupType = "TAG", state = state,
        onBack = { secondaryScreen = null },
        onSaveLookup = { vm.saveLookupItem(it) }, onDeleteLookup = { vm.deleteLookupItem(it) },
        onSaveTag = { vm.saveTag(it) }, onDeleteTag = { vm.deleteTag(it) },
      )
      SecondaryScreen.DIAGNOSTICS -> DiagnosticsScreen(state) { secondaryScreen = null }
      SecondaryScreen.ABOUT -> AboutScreen(isBn = state.isBn) { secondaryScreen = null }
    }
    return
  }

  BackHandler(enabled = metricDrillDownSpec == null && currentTab != TopTab.OVERVIEW) {
    currentTab = TopTab.OVERVIEW
  }

  val activeDrillDown = metricDrillDownSpec
  if (activeDrillDown != null) {
    MetricDrillDownScreen(
      initialSpec = activeDrillDown,
      state = state,
      onBack = { metricDrillDownSpec = null },
      onOpenTransaction = { selectedTx = it },
      onQuickAdd = { t, accId, catId, dateMs ->
        editorSeed = TransactionEditorSeed(
          initialType = t,
          accountId = state.resolveEntryAccountId(accId ?: state.dashboardAccountId),
          categoryId = catId,
          dateMillis = dateMs,
        )
      },
      onOpenReports = { period ->
        vm.setPeriod(period)
        metricDrillDownSpec = null
        currentTab = TopTab.REPORTS
      },
    )
  } else BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 600.dp
    Row(modifier = Modifier.fillMaxSize()) {
      if (isExpanded) {
        NavigationRail(modifier = Modifier.statusBarsPadding().navigationBarsPadding()) {
          Spacer(Modifier.height(12.dp))
          TopTab.entries.forEach { tab ->
            val selected = currentTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { currentTab = tab },
              icon = { Icon(tabIcon(tab, selected), contentDescription = tabLabel(tab, strings)) },
              label = { Text(tabLabel(tab, strings)) },
            )
          }
        }
      }

      Scaffold(
        modifier = Modifier.weight(1f),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        floatingActionButton = {
          if (currentTab == TopTab.OVERVIEW || currentTab == TopTab.LEDGER) {
            FloatingActionButton(
              onClick = {
                val targetAcc = if (currentTab == TopTab.OVERVIEW) {
                  state.resolveEntryAccountId(state.dashboardAccountId)
                } else {
                  state.resolveEntryAccountId(null)
                }
                editorSeed = TransactionEditorSeed(initialType = TransactionType.EXPENSE, accountId = targetAcc)
              },
              shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp, pressedElevation = 4.dp),
              modifier = Modifier.testTag("fab_add_transaction"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = strings.addTransaction)
            }
          }
        },
        bottomBar = {
          if (!isExpanded) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
              contentColor = MaterialTheme.colorScheme.onSurface,
              tonalElevation = 0.dp,
            ) {
              TopTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val label = tabLabel(tab, strings)
                NavigationBarItem(
                  selected = selected,
                  onClick = { currentTab = tab },
                  icon = {
                    Icon(
                      imageVector = tabIcon(tab, selected),
                      contentDescription = label,
                    )
                  },
                  label = {
                    Text(
                      text = label,
                      maxLines = 1,
                      softWrap = false,
                    )
                  },
                  alwaysShowLabel = true,
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                  modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
          when (currentTab) {
            TopTab.OVERVIEW -> DashboardScreen(
              state = state,
              onSelectAccount = { vm.setDashboardAccount(it) },
              onSelectPeriod = { vm.setPeriod(it) },
              onCustomDateRange = { s, e -> vm.setCustomDateRange(s, e) },
              onToggleHideBalance = { vm.toggleHideBalances() },
              onQuickAction = { t ->
                editorSeed = TransactionEditorSeed(
                  initialType = t,
                  accountId = state.resolveEntryAccountId(state.dashboardAccountId),
                )
              },
              onOpenVoice = { showVoiceSheet = true },
              onOpenReceipt = {
                editorSeed = TransactionEditorSeed(
                  initialType = TransactionType.EXPENSE,
                  openReceiptMode = true,
                  accountId = state.resolveEntryAccountId(state.dashboardAccountId),
                )
              },
              onOpenTransaction = { selectedTx = it },
              onGoToLedger = { currentTab = TopTab.LEDGER },
              onGoToAccounts = { secondaryScreen = SecondaryScreen.ACCOUNTS },
              onGoToPlan = { idx -> planTab = idx; currentTab = TopTab.PLAN },
              onGoToReports = { currentTab = TopTab.REPORTS },
              onOpenMetricDrillDown = { metricDrillDownSpec = it },
            )
            TopTab.LEDGER -> LedgerScreen(
              state = state,
              onAddTransaction = {
                editorSeed = TransactionEditorSeed(
                  initialType = TransactionType.EXPENSE,
                  accountId = state.resolveEntryAccountId(null),
                )
              },
              onSelectTransaction = { selectedTx = it },
              onBulkDelete = { ids -> vm.bulkDeleteTransactions(ids) },
              onRestoreTransaction = { id -> vm.restoreTransaction(id) },
              onHardDeleteTransaction = { id -> vm.permanentlyDeleteTransaction(id) },
            )
            TopTab.PLAN -> PlanScreen(
              state = state,
              vm = vm,
              selectedTab = planTab,
              onSelectTab = { planTab = it },
              onQuickAddForDate = { millis ->
                editorSeed = TransactionEditorSeed(
                  initialType = TransactionType.EXPENSE,
                  accountId = state.resolveEntryAccountId(null),
                  dateMillis = millis,
                )
              },
            )
            TopTab.REPORTS -> ReportsScreen(
              state = state,
              onSelectPeriod = { vm.setPeriod(it) },
              onUpdateFilter = { vm.updateReportFilter(it) },
              onResetFilters = { vm.resetReportFilter() },
              onSelectDrillDown = { vm.selectReportDrillDown(it) },
              onClearDrillDown = { vm.clearReportDrillDown() },
              onOpenTransaction = { tx ->
                val curDec = state.currencyMap[tx.currencyId]?.decimalPlaces ?: state.baseCurrency.decimalPlaces
                val destCurDec = tx.destinationAccountId?.let { state.accountMap[it]?.currencyId }?.let { state.currencyMap[it]?.decimalPlaces } ?: curDec
                val txSplits = state.splitsByTxId[tx.id].orEmpty()
                val txAtts = state.attachments.filter { it.transactionId == tx.id }
                editorSeed = TransactionEditorSeed.fromTransaction(
                  tx, curDec, duplicate = false, splits = txSplits, destDecimals = destCurDec, attachments = txAtts
                )
              },
              onExportCsv = { vm.exportCsvAndShare(filteredOnly = true) },
              onExportPdf = { vm.exportPdfAndShare(state.reportFilter.summaryLabel(state.isBn), filteredOnly = true) },
              onExportXlsx = { vm.exportXlsxAndShare(filteredOnly = true) },
              onPrint = { vm.printReport(context, state.reportFilter.summaryLabel(state.isBn), filteredOnly = true) },
              onOpenBackup = { secondaryScreen = SecondaryScreen.BACKUP },
            )
            TopTab.MORE -> MoreHubScreen(
              state = state,
              vm = vm,
              onNavigate = { secondaryScreen = it },
            )
          }
        }
      }
    }
  }

  editorSeed?.let { seed ->
    TransactionEditorSheet(
      seed = seed,
      state = state,
      onDismiss = { editorSeed = null },
      onSave = { id, type, amountMinor, accountId, destAccountId, destAmountMinor, feeMinor, categoryId, subcategoryId, dateMillis, desc, notes, pm, ref, tags, counterparty, status, taxMinor, qty, unit, splits, relId, attPaths, attMerchant, rate ->
        vm.saveTransaction(
          id, type, amountMinor, accountId, destAccountId, destAmountMinor, feeMinor,
          categoryId, subcategoryId, dateMillis, desc, notes, pm, ref, tags,
          counterparty, status, taxMinor, qty, unit, splits,
          relId, null, attMerchant, rate,
          attachmentPaths = attPaths,
          syncAttachments = true,
        ) { ok -> if (ok) editorSeed = null }
      },
      onDelete = { id -> vm.deleteTransaction(id) },
      onNeedAccount = { secondaryScreen = SecondaryScreen.ACCOUNTS },
    )
  }

  selectedTx?.let { tx ->
    val txLedger = state.ledgerEntries.filter { it.transactionId == tx.id }
    val txAtts = state.attachments.filter { it.transactionId == tx.id }
    val curDec = state.currencyMap[tx.currencyId]?.decimalPlaces ?: state.baseCurrency.decimalPlaces
    val destCurDec = tx.destinationAccountId?.let { state.accountMap[it]?.currencyId }?.let { state.currencyMap[it]?.decimalPlaces } ?: curDec
    val txSplits = state.splitsByTxId[tx.id].orEmpty()
    TransactionDetailSheet(
      tx = tx,
      state = state,
      ledgerEntries = txLedger,
      attachments = txAtts,
      splits = txSplits,
      onDismiss = { selectedTx = null },
      onEdit = {
        selectedTx = null
        editorSeed = TransactionEditorSeed.fromTransaction(
          tx, curDec, duplicate = false, splits = txSplits, destDecimals = destCurDec, attachments = txAtts
        )
      },
      onDuplicate = {
        selectedTx = null
        editorSeed = TransactionEditorSeed.fromTransaction(
          tx, curDec, duplicate = true, splits = txSplits, destDecimals = destCurDec
        )
      },
      onRefund = {
        selectedTx = null
        editorSeed = TransactionEditorSeed(
          initialType = TransactionType.REFUND,
          amountInput = MoneyMath.minorToEditableString(tx.amountMinor, curDec),
          accountId = tx.accountId,
          categoryId = tx.categoryId,
          subcategoryId = tx.subcategoryId,
          description = "Refund: ${tx.description}",
          relatedTransactionId = tx.id,
        )
      },
      onReverse = {
        vm.reverseTransaction(tx.id)
        selectedTx = null
      },
      onDelete = {
        vm.deleteTransaction(tx.id)
        selectedTx = null
      },
      onDeleteAttachment = { attId ->
        vm.deleteAttachment(attId)
      },
    )
  }

  if (showVoiceSheet) {
    VoiceEntrySheet(
      state = state,
      onDismiss = { showVoiceSheet = false },
      onConfirmToEditor = { parsed ->
        showVoiceSheet = false
        val matchedCat = parsed.categoryHint?.let { hint ->
          state.categories.firstOrNull { it.parentId == null && it.name.equals(hint, ignoreCase = true) }
        }
        val matchedAcc = parsed.accountHint?.let { hint ->
          state.accounts.firstOrNull { it.isActive && (it.name.contains(hint, ignoreCase = true) || it.accountType.equals(hint, ignoreCase = true)) }
        }
        editorSeed = TransactionEditorSeed(
          initialType = parsed.type,
          amountInput = parsed.amountInput,
          accountId = state.resolveEntryAccountId(matchedAcc?.id),
          categoryId = matchedCat?.id,
          description = parsed.description,
          dateMillis = parsed.dateMillis ?: System.currentTimeMillis(),
        )
      },
    )
  }
}

private fun tabIcon(tab: TopTab, selected: Boolean) = when (tab) {
  TopTab.OVERVIEW -> if (selected) Icons.Rounded.SpaceDashboard else Icons.Outlined.SpaceDashboard
  TopTab.LEDGER -> if (selected) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong
  TopTab.PLAN -> if (selected) Icons.Rounded.TrackChanges else Icons.Outlined.TrackChanges
  TopTab.REPORTS -> if (selected) Icons.Rounded.BarChart else Icons.Outlined.BarChart
  TopTab.MORE -> if (selected) Icons.Rounded.GridView else Icons.Outlined.GridView
}

private fun tabLabel(tab: TopTab, s: com.example.core.localization.AppStrings) = when (tab) {
  TopTab.OVERVIEW -> s.navOverview
  TopTab.LEDGER -> s.navLedger
  TopTab.PLAN -> s.navPlan
  TopTab.REPORTS -> s.navReports
  TopTab.MORE -> s.navMore
}
