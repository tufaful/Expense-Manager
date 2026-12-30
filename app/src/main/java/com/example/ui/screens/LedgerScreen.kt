package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.localization.LocalStrings
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.TransactionAttachmentEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionSplitEntity
import com.example.domain.model.SortOrder
import com.example.domain.model.TransactionType
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MiuiCard
import com.example.ui.components.ReceiptViewerDialog
import com.example.ui.components.TransactionRow
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
  state: MainUiState,
  initialOpenFilters: Boolean = false,
  onConsumedOpenFilters: () -> Unit = {},
  onAddTransaction: () -> Unit,
  onSelectTransaction: (TransactionEntity) -> Unit,
  onBulkDelete: (Set<String>) -> Unit = {},
  onRestoreTransaction: (String) -> Unit = {},
  onHardDeleteTransaction: (String) -> Unit = {},
  onEmptyTrash: () -> Unit = {},
) {
  val strings = LocalStrings.current
  val isBn = state.isBn
  val useBnDigits = state.useBnDigits
  val masked = state.settings.hideBalances

  var query by rememberSaveable { mutableStateOf("") }
  var typeFilter by rememberSaveable { mutableStateOf<TransactionType?>(null) }
  var accountFilter by rememberSaveable { mutableStateOf<String?>(null) }
  var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
  var minAmountText by rememberSaveable { mutableStateOf("") }
  var sortOrder by rememberSaveable { mutableStateOf(SortOrder.DATE_DESC) }
  var showSortMenu by remember { mutableStateOf(false) }
  var filtersVisible by rememberSaveable { mutableStateOf(false) }
  var showFilterDialog by rememberSaveable { mutableStateOf(false) }
  var showTrashSheet by rememberSaveable { mutableStateOf(false) }
  var selectionMode by remember { mutableStateOf(false) }
  var selectedIds by remember { mutableStateOf(setOf<String>()) }
  var showBulkDeleteConfirm by remember { mutableStateOf(false) }

  LaunchedEffect(initialOpenFilters) {
    if (initialOpenFilters) {
      filtersVisible = true
      onConsumedOpenFilters()
    }
  }

  BackHandler(enabled = selectionMode) {
    selectionMode = false
    selectedIds = emptySet()
  }

  val minMinor = remember(minAmountText, state.baseCurrency) {
    MoneyMath.parseToMinorUnits(
      minAmountText,
      state.baseCurrency.decimalPlaces,
      state.baseCurrency.decimalSeparator,
      state.baseCurrency.thousandSeparator,
    ) ?: 0L
  }
  val activeFilterCount = (if (query.isNotBlank()) 1 else 0) +
    (if (typeFilter != null) 1 else 0) +
    (if (accountFilter != null) 1 else 0) +
    (if (categoryFilter != null) 1 else 0) +
    (if (minMinor > 0L) 1 else 0)

  val filtered by remember(state.transactions, query, typeFilter, accountFilter, categoryFilter, minMinor, sortOrder, state.categories, state.accounts) {
    derivedStateOf {
      val q = query.trim().lowercase()
      val tf = typeFilter
      state.transactions
        .filter { tx ->
          (tf == null || tx.transactionType == tf.name) &&
            (accountFilter == null || tx.accountId == accountFilter || tx.destinationAccountId == accountFilter) &&
            (categoryFilter == null || tx.categoryId == categoryFilter) &&
            (minMinor <= 0L || tx.baseAmountMinor >= minMinor) &&
              (q.isEmpty() ||
                tx.description.lowercase().contains(q) ||
                tx.notes.lowercase().contains(q) ||
                tx.tags.lowercase().contains(q) ||
                tx.counterparty.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q) ||
                tx.reference.lowercase().contains(q) ||
                (state.categoryMap[tx.categoryId]?.name?.lowercase()?.contains(q) == true) ||
                (state.categoryMap[tx.categoryId]?.nameBn?.lowercase()?.contains(q) == true) ||
                (state.categoryMap[tx.subcategoryId]?.name?.lowercase()?.contains(q) == true) ||
                (state.categoryMap[tx.subcategoryId]?.nameBn?.lowercase()?.contains(q) == true) ||
                (state.accountMap[tx.accountId]?.name?.lowercase()?.contains(q) == true))
        }
        .let { list ->
          when (sortOrder) {
            SortOrder.DATE_DESC -> list.sortedWith(compareByDescending<TransactionEntity> { it.transactionDate }.thenByDescending { it.createdAt })
            SortOrder.DATE_ASC -> list.sortedWith(compareBy<TransactionEntity> { it.transactionDate }.thenBy { it.createdAt })
            SortOrder.AMOUNT_DESC -> list.sortedByDescending { it.baseAmountMinor }
            SortOrder.AMOUNT_ASC -> list.sortedBy { it.baseAmountMinor }
          }
        }
    }
  }

  val filteredRunningBalances = remember(filtered, accountFilter, activeFilterCount, typeFilter, state.ledgerEntries, state.currencyMap, state.baseCurrency) {
    if (accountFilter == null && activeFilterCount > 0) {
      AnalyticsCalculator.computeFilteredRunningBalance(
        filteredTransactions = filtered,
        typeFilter = typeFilter,
        ledgerEntries = state.ledgerEntries,
        currencies = state.currencyMap,
        baseCurrency = state.baseCurrency,
      )
    } else {
      emptyMap()
    }
  }

  val grouped = remember(filtered, sortOrder) {
    if (sortOrder == SortOrder.DATE_DESC || sortOrder == SortOrder.DATE_ASC) {
      filtered.groupBy { DateUtils.dayKey(it.transactionDate) }
    } else {
      mapOf("ALL" to filtered)
    }
  }

  val balPrefix = if (isBn) "স্থিতি" else "Bal"
  val totalPrefix = if (isBn) "মোট স্থিতি" else "Total Bal"
  val runPrefix = if (isBn) "চলমান" else "Run"

  fun clearAllLedgerFilters() {
    query = ""
    typeFilter = null
    accountFilter = null
    categoryFilter = null
    minAmountText = ""
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 4.dp, bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      com.example.ui.components.IosLargeTitleHeader(
        title = if (selectionMode) "${selectedIds.size} ${strings.selectedCountSuffix}" else strings.navLedger,
        trailing = {
          if (selectionMode) {
            val allVisibleIds = filtered.map { it.id }.toSet()
            val allSelected = allVisibleIds.isNotEmpty() && selectedIds.containsAll(allVisibleIds)
            IconButton(
              onClick = {
                selectedIds = if (allSelected) emptySet() else allVisibleIds
              },
              modifier = Modifier.testTag("ledger_select_all_button"),
            ) {
              Icon(
                if (allSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                contentDescription = if (allSelected) {
                  if (isBn) "সব বাতিল করুন" else "Clear selection"
                } else {
                  if (isBn) "সব নির্বাচন করুন" else "Select all"
                },
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = { if (selectedIds.isNotEmpty()) showBulkDeleteConfirm = true },
              enabled = selectedIds.isNotEmpty(),
              modifier = Modifier.testTag("ledger_bulk_delete_button"),
            ) {
              Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = strings.delete,
                tint = if (selectedIds.isNotEmpty()) FinanceTheme.colors.expense else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
              )
            }
            IconButton(onClick = { selectedIds = emptySet(); selectionMode = false }) {
              Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
            }
          } else {
            if (state.deletedTransactions.isNotEmpty()) {
              IconButton(onClick = { showTrashSheet = true }, modifier = Modifier.testTag("ledger_trash_button")) {
                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = strings.trash, tint = MaterialTheme.colorScheme.primary)
              }
            }
            IconButton(
              onClick = { filtersVisible = !filtersVisible },
              modifier = Modifier.testTag("ledger_filter_button"),
            ) {
              BadgedBox(
                badge = {
                  if (activeFilterCount > 0) {
                    Badge { Text(activeFilterCount.toString()) }
                  }
                },
              ) {
                Icon(
                  Icons.Rounded.FilterList,
                  contentDescription = strings.filter,
                  tint = if (filtersVisible || activeFilterCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { selectionMode = true }) {
              Icon(Icons.Rounded.Checklist, contentDescription = if (isBn) "একাধিক নির্বাচন করুন" else "Select multiple", tint = MaterialTheme.colorScheme.primary)
            }
            Box {
              IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("ledger_sort_button")) {
                Icon(Icons.Rounded.Sort, contentDescription = sortOrder.label(isBn), tint = MaterialTheme.colorScheme.primary)
              }
              DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                SortOrder.entries.forEach { so ->
                  DropdownMenuItem(
                    text = { Text(so.label(isBn)) },
                    onClick = { sortOrder = so; showSortMenu = false },
                  )
                }
              }
            }
          }
        },
      )

      // Removable Active Filter Chips when Filter Drawer is Collapsed
      if (!filtersVisible && activeFilterCount > 0) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item {
            AssistChip(
              onClick = { clearAllLedgerFilters() },
              label = { Text(strings.resetFilters, style = MaterialTheme.typography.labelSmall) },
              leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp)) },
              shape = RoundedCornerShape(50),
              modifier = Modifier.heightIn(min = 48.dp).testTag("ledger_reset_chips"),
            )
          }
          if (query.isNotBlank()) {
            item {
              InputChip(
                selected = true,
                onClick = { query = "" },
                label = { Text("\"$query\"", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          typeFilter?.let { tf ->
            item {
              InputChip(
                selected = true,
                onClick = { typeFilter = null },
                label = { Text(tf.label(isBn), style = MaterialTheme.typography.labelSmall) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          accountFilter?.let { accId ->
            item {
              InputChip(
                selected = true,
                onClick = { accountFilter = null },
                label = { Text(state.accountMap[accId]?.name ?: accId, style = MaterialTheme.typography.labelSmall) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          categoryFilter?.let { catId ->
            val cat = state.categoryMap[catId]
            item {
              InputChip(
                selected = true,
                onClick = { categoryFilter = null },
                label = { Text(if (isBn) (cat?.nameBn ?: catId) else (cat?.name ?: catId), style = MaterialTheme.typography.labelSmall) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
          if (minMinor > 0L) {
            item {
              InputChip(
                selected = true,
                onClick = { minAmountText = "" },
                label = { Text("≥ ${formatMoney(minMinor, state.baseCurrency, useBnDigits = useBnDigits)}", style = MaterialTheme.typography.labelSmall) },
                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp)) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
        }
      }

      // Default-Hidden Collapsible Search & Filter Panel
      AnimatedVisibility(visible = filtersVisible) {
        MiuiCard(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ledger_filter_panel"),
          contentPadding = PaddingValues(12.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
              value = query,
              onValueChange = { query = it },
              placeholder = { Text(strings.search) },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Cancel, contentDescription = if (isBn) "মুছে ফেলুন" else "Clear") } }
              } else null,
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              colors = TextFieldDefaults.colors(
                focusedContainerColor = FinanceTheme.colors.fillSecondary,
                unfocusedContainerColor = FinanceTheme.colors.fillSecondary,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("ledger_search_input"),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item {
                FilterChip(
                  selected = typeFilter == null,
                  onClick = { typeFilter = null },
                  label = { Text(strings.all) },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
              items(listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER, TransactionType.REFUND, TransactionType.ADJUSTMENT)) { t ->
                FilterChip(
                  selected = typeFilter == t,
                  onClick = { typeFilter = if (typeFilter == t) null else t },
                  label = { Text(t.label(isBn)) },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = { showFilterDialog = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("ledger_more_filters_button"),
              ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBn) "হিসাব ও খাত" else "Account & Category")
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (activeFilterCount > 0) {
                  TextButton(
                    onClick = { clearAllLedgerFilters() },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text(strings.resetFilters, color = FinanceTheme.colors.expense)
                  }
                }
                TextButton(
                  onClick = { filtersVisible = false },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("ledger_filter_done_button"),
                ) {
                  Text(if (isBn) "বন্ধ করুন" else "Hide")
                }
              }
            }
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      EmptyStateView(
        icon = Icons.Rounded.SearchOff,
        title = strings.noTransactionsYet,
        subtitle = strings.noTransactionsTip,
        actionLabel = strings.addTransaction,
        onAction = onAddTransaction,
      )
    } else {
      LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        grouped.forEach { (dayKey, itemsForDay) ->
          if (dayKey != "ALL") {
            item(key = "hdr_$dayKey") {
              Text(
                DateUtils.formatDayHeader(itemsForDay.first().transactionDate, isBn),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
              )
            }
          }
          items(itemsForDay, key = { it.id }) { tx ->
            val cur = state.currencyMap[tx.currencyId] ?: state.baseCurrency
            val isChecked = selectedIds.contains(tx.id)
            val snap = state.txRunningBalances[tx.id]
            val srcAccName = state.accountMap[tx.accountId]?.name ?: ""
            val destAcc = tx.destinationAccountId?.let { state.accountMap[it] }

            val (runningText, isNeg, secondaryNote) = when {
              accountFilter != null -> {
                val filteredAcc = state.accountMap[accountFilter]
                val accCur = filteredAcc?.currencyId?.let { state.currencyMap[it] } ?: cur
                val balMinor = if (tx.destinationAccountId == accountFilter) {
                  snap?.destinationAccountBalanceMinor ?: snap?.sourceAccountBalanceMinor ?: 0L
                } else {
                  snap?.sourceAccountBalanceMinor ?: 0L
                }
                val txt = if (masked) "$balPrefix: ${accCur.symbol} •••" else "$balPrefix: ${formatMoney(balMinor, accCur, masked = false, useBnDigits = useBnDigits)}"
                Triple(txt, balMinor < 0L, null)
              }
              activeFilterCount > 0 -> {
                val cumMinor = filteredRunningBalances[tx.id] ?: 0L
                val txt = if (masked) "$runPrefix: ${state.baseCurrency.symbol} •••" else "$runPrefix: ${formatMoney(cumMinor, state.baseCurrency, masked = false, showSign = true, useBnDigits = useBnDigits)}"
                val note = snap?.let {
                  val accTxt = if (masked) "${cur.symbol} •••" else formatMoney(it.sourceAccountBalanceMinor, cur, masked = false, useBnDigits = useBnDigits)
                  "$srcAccName $balPrefix: $accTxt"
                }
                Triple(txt, cumMinor < 0L, note)
              }
              else -> {
                val totalMinor = snap?.totalNetWorthBaseMinor ?: state.totalNetWorthBaseMinor
                val txt = if (masked) "$totalPrefix: ${state.baseCurrency.symbol} •••" else "$totalPrefix: ${formatMoney(totalMinor, state.baseCurrency, masked = false, useBnDigits = useBnDigits)}"
                val note = snap?.let {
                  val srcTxt = if (masked) "${cur.symbol} •••" else formatMoney(it.sourceAccountBalanceMinor, cur, masked = false, useBnDigits = useBnDigits)
                  if (tx.transactionType == TransactionType.TRANSFER.name && destAcc != null && it.destinationAccountBalanceMinor != null) {
                    val destCur = state.currencyMap[destAcc.currencyId] ?: cur
                    val destTxt = if (masked) "${destCur.symbol} •••" else formatMoney(it.destinationAccountBalanceMinor, destCur, masked = false, useBnDigits = useBnDigits)
                    "$srcAccName: $srcTxt → ${destAcc.name}: $destTxt"
                  } else {
                    "$srcAccName $balPrefix: $srcTxt"
                  }
                }
                Triple(txt, totalMinor < 0L, note)
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              if (selectionMode) {
                Checkbox(
                  checked = isChecked,
                  onCheckedChange = { c ->
                    selectedIds = if (c) selectedIds + tx.id else selectedIds - tx.id
                  },
                )
              }
              Box(modifier = Modifier.weight(1f)) {
                TransactionRow(
                  tx = tx,
                  category = tx.categoryId?.let { state.categoryMap[it] },
                  subcategory = tx.subcategoryId?.let { state.categoryMap[it] },
                  accountName = srcAccName,
                  destinationName = destAcc?.name,
                  currency = cur,
                  masked = masked,
                  isBn = isBn,
                  useBnDigits = useBnDigits,
                  runningBalanceText = runningText,
                  runningBalanceNegative = isNeg,
                  secondaryBalanceNote = secondaryNote,
                  onClick = {
                    if (selectionMode) {
                      selectedIds = if (isChecked) selectedIds - tx.id else selectedIds + tx.id
                    } else onSelectTransaction(tx)
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showBulkDeleteConfirm) {
    AlertDialog(
      onDismissRequest = { showBulkDeleteConfirm = false },
      title = { Text(if (isBn) "নির্বাচিত লেনদেন মুছবেন?" else "Delete selected transactions?") },
      text = {
        Text(
          if (isBn) "${selectedIds.size}টি লেনদেন ট্র্যাশে সরানো হবে। পরে ট্র্যাশ থেকে পুনরুদ্ধার করা যাবে।"
          else "${selectedIds.size} transaction(s) will be moved to Trash. You can restore them anytime."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (selectedIds.isNotEmpty()) onBulkDelete(selectedIds)
            selectedIds = emptySet()
            selectionMode = false
            showBulkDeleteConfirm = false
          },
          colors = ButtonDefaults.textButtonColors(contentColor = FinanceTheme.colors.expense),
        ) {
          Text(strings.delete)
        }
      },
      dismissButton = {
        TextButton(onClick = { showBulkDeleteConfirm = false }) { Text(strings.cancel) }
      },
    )
  }

  if (showFilterDialog) {
    AlertDialog(
      onDismissRequest = { showFilterDialog = false },
      title = { Text(strings.filter) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(strings.accounts, style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = accountFilter == null, onClick = { accountFilter = null }, label = { Text(strings.all) }) }
            items(state.accounts) { a ->
              FilterChip(selected = accountFilter == a.id, onClick = { accountFilter = a.id }, label = { Text(a.name) })
            }
          }
          Text(strings.category, style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = categoryFilter == null, onClick = { categoryFilter = null }, label = { Text(strings.all) }) }
            items(state.categories.filter { it.parentId == null }) { c ->
              FilterChip(selected = categoryFilter == c.id, onClick = { categoryFilter = c.id }, label = { Text(if (state.isBn) c.nameBn else c.name) })
            }
          }
          OutlinedTextField(
            value = minAmountText,
            onValueChange = { minAmountText = it },
            label = { Text("${strings.minAmountLabel} (${state.baseCurrency.symbol})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = { TextButton(onClick = { showFilterDialog = false }) { Text(strings.confirm) } },
      dismissButton = {
        TextButton(onClick = {
          accountFilter = null; categoryFilter = null; minAmountText = ""; showFilterDialog = false
        }) { Text(strings.resetFilters) }
      },
    )
  }

  if (showTrashSheet) {
    ModalBottomSheet(
      onDismissRequest = { showTrashSheet = false },
      dragHandle = { com.example.ui.components.IosGrabberHandle() },
      containerColor = MaterialTheme.colorScheme.background,
    ) {
      var pendingHardDelete by remember { mutableStateOf<TransactionEntity?>(null) }
      var confirmEmptyTrash by remember { mutableStateOf(false) }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.trash, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
          if (state.deletedTransactions.isNotEmpty()) {
            TextButton(
              onClick = { confirmEmptyTrash = true },
              colors = ButtonDefaults.textButtonColors(contentColor = FinanceTheme.colors.expense),
              modifier = Modifier.heightIn(min = 48.dp).testTag("empty_trash_button"),
            ) {
              Text(if (state.isBn) "সব খালি করুন" else "Empty Trash")
            }
          }
        }
        if (state.deletedTransactions.isEmpty()) {
          Text(strings.noDataTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            items(state.deletedTransactions, key = { it.id }) { dtx ->
              val cur = state.currencyMap[dtx.currencyId] ?: state.baseCurrency
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(dtx.description.ifBlank { dtx.transactionType }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      formatMoney(dtx.amountMinor, cur, masked = masked, useBnDigits = state.useBnDigits),
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  TextButton(onClick = { onRestoreTransaction(dtx.id) }) { Text(strings.restoreItem) }
                  IconButton(onClick = { pendingHardDelete = dtx }) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = strings.deleteForever, tint = FinanceTheme.colors.expense)
                  }
                }
              }
            }
          }
        }
      }
      if (confirmEmptyTrash) {
        AlertDialog(
          onDismissRequest = { confirmEmptyTrash = false },
          title = { Text(if (state.isBn) "ট্র্যাশ খালি করবেন?" else "Empty Trash?") },
          text = {
            Text(
              if (state.isBn) {
                "ট্র্যাশের ${state.deletedTransactions.size}টি লেনদেন স্থায়ীভাবে মুছে ফেলা হবে। এটি আর ফিরিয়ে আনা যাবে না।"
              } else {
                "All ${state.deletedTransactions.size} trashed transaction(s) will be permanently deleted and cannot be recovered."
              },
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                onEmptyTrash()
                confirmEmptyTrash = false
              },
              colors = ButtonDefaults.textButtonColors(contentColor = FinanceTheme.colors.expense),
            ) {
              Text(if (state.isBn) "সব মুছুন" else "Delete All")
            }
          },
          dismissButton = {
            TextButton(onClick = { confirmEmptyTrash = false }) { Text(strings.cancel) }
          },
        )
      }
      pendingHardDelete?.let { dtx ->
        AlertDialog(
          onDismissRequest = { pendingHardDelete = null },
          title = { Text(strings.deleteForever) },
          text = {
            Text(
              if (state.isBn) {
                "\"${dtx.description.ifBlank { dtx.transactionType }}\" স্থায়ীভাবে মুছে ফেলা হবে। এটি আর ফিরিয়ে আনা যাবে না।"
              } else {
                "\"${dtx.description.ifBlank { dtx.transactionType }}\" will be permanently deleted and cannot be recovered."
              },
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                onHardDeleteTransaction(dtx.id)
                pendingHardDelete = null
              },
              colors = ButtonDefaults.textButtonColors(contentColor = FinanceTheme.colors.expense),
            ) {
              Text(strings.deleteForever)
            }
          },
          dismissButton = {
            TextButton(onClick = { pendingHardDelete = null }) { Text(strings.cancel) }
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
  tx: TransactionEntity,
  state: MainUiState,
  ledgerEntries: List<LedgerEntryEntity>,
  attachments: List<TransactionAttachmentEntity>,
  splits: List<TransactionSplitEntity> = emptyList(),
  onDismiss: () -> Unit,
  onEdit: () -> Unit,
  onDuplicate: () -> Unit,
  onRefund: () -> Unit,
  onReverse: () -> Unit,
  onDelete: () -> Unit,
  onDeleteAttachment: ((String) -> Unit)? = null,
) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val context = LocalContext.current
  val cur = state.currencyMap[tx.currencyId] ?: state.baseCurrency
  val type = runCatching { TransactionType.valueOf(tx.transactionType) }.getOrDefault(TransactionType.EXPENSE)
  val cat = tx.categoryId?.let { state.categoryMap[it] }
  val sub = tx.subcategoryId?.let { state.categoryMap[it] }
  val acc = state.accountMap[tx.accountId]
  val destAcc = tx.destinationAccountId?.let { state.accountMap[it] }
  var confirmDelete by remember { mutableStateOf(false) }
  var confirmReverse by remember { mutableStateOf(false) }
  var receiptViewerIndex by remember { mutableStateOf<Int?>(null) }
  var pendingDeleteAttachment by remember { mutableStateOf<TransactionAttachmentEntity?>(null) }

  val metadataRows = buildList {
    add(strings.date to "${DateUtils.formatShortDate(tx.transactionDate, state.isBn)} • ${DateUtils.formatTime(tx.transactionDate, state.useBnDigits)}")
    add(strings.accounts to if (destAcc != null) "${acc?.name ?: ""} → ${destAcc.name}" else (acc?.name ?: ""))
    if (tx.counterparty.isNotBlank()) {
      val partyLabel = if (type == TransactionType.INCOME) strings.payer else strings.payee
      add(partyLabel to tx.counterparty)
    }
    if (cat != null) {
      val catStr = (if (state.isBn) cat.nameBn else cat.name) + (sub?.let { " › ${if (state.isBn) it.nameBn else it.name}" } ?: "")
      add(strings.category to catStr)
    }
    if (tx.description.isNotBlank()) add(strings.description to tx.description)
    if (tx.paymentMethod.isNotBlank()) add(strings.paymentMethod to tx.paymentMethod)
    if (tx.status.isNotBlank()) {
      val statusDisplay = if (state.isBn && tx.status.equals("Cleared", ignoreCase = true)) "সম্পন্ন" else tx.status
      add(strings.statusLabel to statusDisplay)
    }
    if (tx.reference.isNotBlank()) add(strings.reference to tx.reference)
    if (tx.taxMinor > 0L) add(strings.taxLabel to formatMoney(tx.taxMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits))
    if (tx.quantity.isNotBlank() && (tx.quantity != "1" || !tx.unit.equals("PCS", ignoreCase = true))) {
      add(strings.quantityLabel to "${tx.quantity} ${tx.unit}".trim())
    }
    if (tx.tags.isNotBlank()) add(strings.tags to tx.tags)
    if (tx.notes.isNotBlank()) add(strings.notes to tx.notes)
    if (tx.destinationAmountMinor != null && destAcc != null && destAcc.currencyId != tx.currencyId) {
      val destCur = state.currencyMap[destAcc.currencyId] ?: state.baseCurrency
      add(strings.destinationAmount to formatMoney(tx.destinationAmountMinor, destCur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits))
    }
    if (tx.feeMinor > 0L) add(strings.transferFee to formatMoney(tx.feeMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits))
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    dragHandle = { com.example.ui.components.IosGrabberHandle() },
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(strings.transactionDetails, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        if (tx.isReversed) {
          Surface(shape = RoundedCornerShape(8.dp), color = colors.warningContainer) {
            Text(strings.reversedBadge, color = colors.warning, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
          }
        }
      }

      MiuiCard(modifier = Modifier.fillMaxWidth()) {
        Text(type.label(state.isBn), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(
          formatMoney(tx.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
          style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
          color = when (type) {
            TransactionType.INCOME, TransactionType.REFUND -> colors.income
            TransactionType.EXPENSE -> colors.expense
            else -> colors.transfer
          },
        )
        if (tx.currencyId != state.baseCurrency.id) {
          val rateLabel = if (state.isBn) "হার" else "Rate"
          Text(
            "≈ ${formatMoney(tx.baseAmountMinor, state.baseCurrency, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)} ($rateLabel: ${tx.exchangeRate})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Grouped Metadata rows
      com.example.ui.components.IosGroupedSection {
        metadataRows.forEachIndexed { idx, (label, value) ->
          DetailRow(label, value)
          if (idx < metadataRows.lastIndex) {
            com.example.ui.components.IosHairlineDivider(insetStart = 14.dp)
          }
        }
      }

      // Receipt attachments (strictly confined to app receipts directory)
      val receiptsRoot = remember(context) {
        File(context.filesDir, "receipts").canonicalPath + File.separator
      }
      val safeAttachments = remember(attachments, receiptsRoot) {
        attachments.filter { att ->
          val file = File(att.filePath)
          runCatching { file.canonicalPath.startsWith(receiptsRoot) }.getOrDefault(false) && file.exists()
        }
      }
      if (safeAttachments.isNotEmpty()) {
        Text(
          text = if (state.isBn) "রিসিপ্ট (${safeAttachments.size})" else "Receipts (${safeAttachments.size})",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (safeAttachments.size == 1) {
          val att = safeAttachments.first()
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(190.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable { receiptViewerIndex = 0 }
              .testTag("detail_receipt_0"),
          ) {
            AsyncImage(
              model = Uri.fromFile(File(att.filePath)),
              contentDescription = if (state.isBn) "রিসিপ্ট বড় করে দেখুন" else "View receipt full screen",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
            if (onDeleteAttachment != null) {
              IconButton(
                onClick = { pendingDeleteAttachment = att },
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .testTag("detail_receipt_delete_0"),
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = if (state.isBn) "রিসিপ্ট মুছুন" else "Remove receipt",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
            Box(
              modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = if (state.isBn) "বড় করে দেখুন" else "Tap to zoom",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
              )
            }
          }
        } else {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            itemsIndexed(safeAttachments, key = { _, att -> att.id }) { idx, att ->
              Box(
                modifier = Modifier
                  .size(156.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { receiptViewerIndex = idx }
                  .testTag("detail_receipt_$idx"),
              ) {
                AsyncImage(
                  model = Uri.fromFile(File(att.filePath)),
                  contentDescription = if (state.isBn) "রিসিপ্ট ${idx + 1} বড় করে দেখুন" else "View receipt ${idx + 1} full screen",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
                Box(
                  modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = "${idx + 1}/${safeAttachments.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                  )
                }
                if (onDeleteAttachment != null) {
                  IconButton(
                    onClick = { pendingDeleteAttachment = att },
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .testTag("detail_receipt_delete_$idx"),
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = if (state.isBn) "রিসিপ্ট মুছুন" else "Remove receipt",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      receiptViewerIndex?.let { startIdx ->
        if (safeAttachments.isNotEmpty()) {
          ReceiptViewerDialog(
            paths = safeAttachments.map { it.filePath },
            initialIndex = startIdx,
            isBn = state.isBn,
            onDismiss = { receiptViewerIndex = null },
            onRemoveAt = if (onDeleteAttachment != null) { removeIdx ->
              safeAttachments.getOrNull(removeIdx)?.let { pendingDeleteAttachment = it }
            } else null,
          )
        }
      }

      pendingDeleteAttachment?.let { att ->
        AlertDialog(
          onDismissRequest = { pendingDeleteAttachment = null },
          title = { Text(if (state.isBn) "রিসিপ্ট মুছবেন?" else "Remove receipt?") },
          text = {
            Text(
              if (state.isBn) "এই সংযুক্ত রিসিপ্টটি লেনদেন থেকে স্থায়ীভাবে মুছে যাবে।"
              else "This attached receipt photo will be permanently removed from the transaction."
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                onDeleteAttachment?.invoke(att.id)
                pendingDeleteAttachment = null
                if (safeAttachments.size <= 1) receiptViewerIndex = null
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("detail_receipt_delete_confirm"),
            ) {
              Text(strings.delete, color = MaterialTheme.colorScheme.error)
            }
          },
          dismissButton = {
            TextButton(
              onClick = { pendingDeleteAttachment = null },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(strings.cancel)
            }
          },
        )
      }

      // Split Breakdown (when transaction has multiple category lines)
      if (splits.isNotEmpty()) {
        com.example.ui.components.IosGroupedSection(header = strings.splitBreakdownTitle) {
          splits.forEachIndexed { idx, sp ->
            val pCat = sp.categoryId?.let { state.categoryMap[it] }
            val sCat = sp.subcategoryId?.let { state.categoryMap[it] }
            val catTitle = buildString {
              if (pCat != null) append(if (state.isBn) pCat.nameBn else pCat.name)
              if (sCat != null) {
                if (isNotEmpty()) append(" › ")
                append(if (state.isBn) sCat.nameBn else sCat.name)
              }
              if (isEmpty()) append(strings.category)
            }
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(catTitle, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                if (sp.note.isNotBlank()) {
                  Text(sp.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
              Text(
                formatMoney(sp.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
              )
            }
            if (idx < splits.lastIndex) com.example.ui.components.IosHairlineDivider(insetStart = 14.dp)
          }
        }
      }

      // Ledger Posting History (authoritative accounting trail)
      if (ledgerEntries.isNotEmpty()) {
        com.example.ui.components.IosGroupedSection(header = strings.ledgerPostings) {
          ledgerEntries.forEachIndexed { idx, le ->
            val leCur = state.currencyMap[le.currencyId] ?: cur
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val entryTypeLabel = when (le.entryType) {
                "DEBIT" -> if (state.isBn) "ডেবিট" else "DEBIT"
                "CREDIT" -> if (state.isBn) "ক্রেডিট" else "CREDIT"
                else -> le.entryType
              }
              Text(
                "$entryTypeLabel • ${state.accountMap[le.accountId]?.name ?: le.accountId.take(6)}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                formatMoney(le.signedAmountMinor, leCur, masked = state.settings.hideBalances, showSign = true, useBnDigits = state.useBnDigits),
                style = MaterialTheme.typography.labelLarge,
                color = if (le.signedAmountMinor >= 0) colors.income else colors.expense,
              )
            }
            if (idx < ledgerEntries.lastIndex) com.example.ui.components.IosHairlineDivider(insetStart = 14.dp)
          }
        }
      }

      // Action buttons
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(
          onClick = onEdit,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.edit)
        }
        FilledTonalButton(
          onClick = onDuplicate,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.duplicateTransaction)
        }
      }
      if ((type == TransactionType.EXPENSE && !tx.isReversed) || (!tx.isReversed && type != TransactionType.ADJUSTMENT)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          if (type == TransactionType.EXPENSE && !tx.isReversed) {
            OutlinedButton(
              onClick = onRefund,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.refundTransaction)
            }
          }
          if (!tx.isReversed && type != TransactionType.ADJUSTMENT) {
            OutlinedButton(
              onClick = { confirmReverse = true },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(strings.reverseTransaction)
            }
          }
        }
      }
      TextButton(
        onClick = { confirmDelete = true },
        colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
      ) {
        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(strings.delete)
      }
    }
  }

  if (confirmReverse) {
    AlertDialog(
      onDismissRequest = { confirmReverse = false },
      title = { Text(strings.reverseTransaction) },
      text = {
        Text(
          if (state.isBn) "এই লেনদেনের বিপরীতে একটি রিভার্স এন্ট্রি তৈরি হবে এবং মূল রেকর্ড ইতিহাস হিসেবে থেকে যাবে। এগিয়ে যাবেন?"
          else "A compensating reversal entry will be created while preserving this original record for audit history. Continue?"
        )
      },
      confirmButton = {
        TextButton(onClick = { confirmReverse = false; onReverse() }) {
          Text(strings.reverseTransaction)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmReverse = false }) { Text(strings.cancel) }
      },
    )
  }

  if (confirmDelete) {
    AlertDialog(
      onDismissRequest = { confirmDelete = false },
      title = { Text(strings.delete) },
      text = { Text(if (state.isBn) "লেনদেনটি মুছে ফেলবেন? নিরাপদ হিসাবরক্ষণের জন্য রিভার্স ব্যবহার করতে পারেন।" else "Delete this transaction? Consider Reverse to preserve full audit history.") },
      confirmButton = {
        TextButton(onClick = { confirmDelete = false; onDelete() }, colors = ButtonDefaults.textButtonColors(contentColor = colors.expense)) {
          Text(strings.delete)
        }
      },
      dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(strings.cancel) } },
    )
  }
}

@Composable
private fun DetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(12.dp))
    Text(
      value,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      textAlign = TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}
