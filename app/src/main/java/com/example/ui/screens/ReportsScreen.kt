package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.data.local.TransactionEntity
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.service.ReportDrillDown
import com.example.domain.service.ReportFilterState
import com.example.domain.service.ReportGroupBy
import com.example.domain.service.ReportSortOrder
import com.example.domain.service.ReportSummaryMetric
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosHairlineDivider
import com.example.ui.components.IosLargeTitleHeader
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.MiuiCard
import com.example.ui.components.MultiSelectOptionPickerSheet
import com.example.ui.components.PickerField
import com.example.ui.components.PickerOption
import com.example.ui.components.TransactionRow
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme
import kotlinx.coroutines.launch

private data class ActiveFilterChipItem(
  val key: String,
  val label: String,
  val onRemove: () -> Unit,
)

private enum class ActiveReportPicker {
  ACCOUNTS,
  CATEGORIES,
  SUBCATEGORIES,
  PARTIES,
  PAYMENT_METHODS,
  STATUSES,
  TAGS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
  state: MainUiState,
  onSelectPeriod: (ReportPeriod) -> Unit,
  onUpdateFilter: ((ReportFilterState) -> ReportFilterState) -> Unit,
  onResetFilters: () -> Unit,
  onSelectDrillDown: (ReportDrillDown?) -> Unit = {},
  onClearDrillDown: () -> Unit = {},
  onOpenTransaction: (TransactionEntity) -> Unit = {},
  onExportCsv: () -> Unit,
  onExportPdf: () -> Unit = {},
  onExportXlsx: () -> Unit = {},
  onPrint: () -> Unit = {},
  onOpenBackup: () -> Unit,
) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val baseCur = state.baseCurrency
  val masked = state.settings.hideBalances
  val isBn = state.isBn
  val useBnDigits = state.useBnDigits
  val filter = state.reportFilter

  var filtersExpanded by rememberSaveable { mutableStateOf(false) }
  var filterStep by remember { mutableIntStateOf(0) } // 0 = Date & Type, 1 = Accounts & Categories, 2 = More
  var selectedResultTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Summary & Group, 1 = Transactions List
  var showRangePicker by remember { mutableStateOf(false) }
  var activePicker by remember { mutableStateOf<ActiveReportPicker?>(null) }
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()

  var minAmtInput by remember {
    mutableStateOf(filter.minAmountMinor?.let { MoneyMath.minorToEditableString(it, baseCur.decimalPlaces) } ?: "")
  }
  var maxAmtInput by remember {
    mutableStateOf(filter.maxAmountMinor?.let { MoneyMath.minorToEditableString(it, baseCur.decimalPlaces) } ?: "")
  }

  val allParties = remember(state.lookupItems, state.transactions) {
    (state.lookupItems.filter { it.type == "PAYEE" || it.type == "PAYER" }.map { it.name } +
      state.transactions.map { it.counterparty })
      .map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val allMethods = remember(state.lookupItems, state.transactions) {
    (state.lookupItems.filter { it.type == "PAYMENT_METHOD" }.map { it.name } +
      state.transactions.map { it.paymentMethod })
      .map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val allStatuses = remember(state.lookupItems, state.transactions) {
    (state.lookupItems.filter { it.type == "STATUS" }.map { it.name } +
      state.transactions.map { it.status })
      .map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val allTags = remember(state.tags, state.transactions) {
    (state.tags.map { it.name } +
      state.transactions.flatMap { it.tags.split(",").map { t -> t.trim() } })
      .filter { it.isNotEmpty() }.distinct().sorted()
  }

  val accountOptions = remember(state.accounts, state.currencyMap) {
    state.accounts.map { PickerOption(it.id, it.name, state.currencyMap[it.currencyId]?.code) }
  }
  val categoryOptions = remember(state.categories, isBn) {
    state.categories.filter { it.parentId == null }.map {
      PickerOption(it.id, if (isBn) it.nameBn else it.name, if (it.type == "INCOME") strings.income else strings.expense)
    }
  }
  val subOptions = remember(state.categories, filter.categoryIds, isBn) {
    state.categories
      .filter { it.parentId != null && (filter.categoryIds.isEmpty() || it.parentId in filter.categoryIds) }
      .map { sub ->
        val parent = state.categoryMap[sub.parentId]
        val pName = if (isBn) parent?.nameBn else parent?.name
        val sName = if (isBn) sub.nameBn else sub.name
        PickerOption(sub.id, sName ?: sub.name, pName)
      }
  }
  val partyOptions = remember(allParties) { allParties.map { PickerOption(it, it) } }
  val methodOptions = remember(allMethods) { allMethods.map { PickerOption(it, it) } }
  val statusOptions = remember(allStatuses) { allStatuses.map { PickerOption(it, it) } }
  val tagOptions = remember(allTags) { allTags.map { PickerOption(it, "#$it") } }

  fun clearAllFilters() {
    minAmtInput = ""
    maxAmtInput = ""
    onResetFilters()
  }

  fun openDrillDown(drillDown: ReportDrillDown) {
    onSelectDrillDown(drillDown)
    selectedResultTab = 1
    coroutineScope.launch {
      // Ensure segmented tab + filtered transactions start in view if scrolled deep inside groups
      if (listState.firstVisibleItemIndex > 3) {
        listState.animateScrollToItem(if (filtersExpanded) 3 else 2)
      }
    }
  }

  // Count active criteria per filter step for step tab badges
  val step1Badge = (if (filter.customStart != null && filter.customEnd != null) 1 else 0) +
    if (filter.transactionTypes.isNotEmpty()) 1 else 0
  val step2Badge = (if (filter.accountIds.isNotEmpty()) 1 else 0) +
    (if (filter.categoryIds.isNotEmpty()) 1 else 0) +
    if (filter.subcategoryIds.isNotEmpty()) 1 else 0
  val step3Badge = (if (filter.counterparties.isNotEmpty()) 1 else 0) +
    (if (filter.paymentMethods.isNotEmpty()) 1 else 0) +
    (if (filter.statuses.isNotEmpty()) 1 else 0) +
    (if (filter.tags.isNotEmpty()) 1 else 0) +
    if (filter.minAmountMinor != null || filter.maxAmountMinor != null) 1 else 0

  val activeChips = remember(filter, state.accountMap, state.categoryMap, baseCur, isBn) {
    buildList {
      filter.activeDrillDown?.let { dd ->
        val ddLabel = when (dd) {
          is ReportDrillDown.SummaryMetric -> dd.label(isBn)
          is ReportDrillDown.GroupBucket -> dd.label(isBn)
        }
        add(ActiveFilterChipItem("drill_${dd.key}", ddLabel) { onClearDrillDown() })
      }
      if (filter.customStart != null && filter.customEnd != null) {
        add(
          ActiveFilterChipItem(
            key = "date_custom",
            label = "${DateUtils.formatShortDate(filter.customStart, isBn)}–${DateUtils.formatShortDate(filter.customEnd, isBn)}",
            onRemove = { onUpdateFilter { it.copy(customStart = null, customEnd = null) } },
          )
        )
      }
      filter.accountIds.forEach { id ->
        val name = state.accountMap[id]?.name ?: id
        add(ActiveFilterChipItem("acc_$id", name) { onUpdateFilter { it.copy(accountIds = it.accountIds - id) } })
      }
      filter.categoryIds.forEach { id ->
        val c = state.categoryMap[id]
        val name = if (isBn) (c?.nameBn ?: id) else (c?.name ?: id)
        add(ActiveFilterChipItem("cat_$id", name) {
          onUpdateFilter { f ->
            val nextCats = f.categoryIds - id
            val validSubs = if (nextCats.isEmpty()) f.subcategoryIds else f.subcategoryIds.filter { subId ->
              state.categoryMap[subId]?.parentId in nextCats
            }.toSet()
            f.copy(categoryIds = nextCats, subcategoryIds = validSubs)
          }
        })
      }
      filter.subcategoryIds.forEach { id ->
        val c = state.categoryMap[id]
        val name = if (isBn) (c?.nameBn ?: id) else (c?.name ?: id)
        add(ActiveFilterChipItem("sub_$id", name) { onUpdateFilter { it.copy(subcategoryIds = it.subcategoryIds - id) } })
      }
      filter.transactionTypes.forEach { tName ->
        val lbl = runCatching { TransactionType.valueOf(tName).label(isBn) }.getOrDefault(tName)
        add(ActiveFilterChipItem("type_$tName", lbl) { onUpdateFilter { it.copy(transactionTypes = it.transactionTypes - tName) } })
      }
      filter.counterparties.forEach { cp ->
        add(ActiveFilterChipItem("cp_$cp", cp) { onUpdateFilter { it.copy(counterparties = it.counterparties - cp) } })
      }
      filter.paymentMethods.forEach { pm ->
        add(ActiveFilterChipItem("pm_$pm", pm) { onUpdateFilter { it.copy(paymentMethods = it.paymentMethods - pm) } })
      }
      filter.statuses.forEach { st ->
        add(ActiveFilterChipItem("st_$st", st) { onUpdateFilter { it.copy(statuses = it.statuses - st) } })
      }
      filter.tags.forEach { tag ->
        add(ActiveFilterChipItem("tag_$tag", "#$tag") { onUpdateFilter { it.copy(tags = it.tags - tag) } })
      }
      if (filter.minAmountMinor != null || filter.maxAmountMinor != null) {
        val minTxt = filter.minAmountMinor?.let { MoneyMath.minorToEditableString(it, baseCur.decimalPlaces) } ?: "0"
        val maxTxt = filter.maxAmountMinor?.let { MoneyMath.minorToEditableString(it, baseCur.decimalPlaces) } ?: "∞"
        add(ActiveFilterChipItem("amt_range", "${baseCur.symbol}$minTxt–$maxTxt") {
          minAmtInput = ""; maxAmtInput = ""
          onUpdateFilter { it.copy(minAmountMinor = null, maxAmountMinor = null) }
        })
      }
    }
  }

  val maxRowMagnitude = remember(state.groupedReportRows) {
    state.groupedReportRows.maxOfOrNull { maxOf(it.incomeBaseMinor, it.expenseBaseMinor) }?.coerceAtLeast(1L) ?: 1L
  }

  fun summarizeSelection(options: List<PickerOption>, selectedIds: Set<String>, emptyText: String): String {
    return when {
      selectedIds.isNotEmpty() -> options.filter { it.id in selectedIds }.joinToString(", ") { it.title }.ifEmpty { "${selectedIds.size}" }
      options.isEmpty() -> emptyText
      else -> strings.all
    }
  }

  LazyColumn(
    state = listState,
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Classic iOS Large Title Header
    item {
      Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        IosLargeTitleHeader(
          title = strings.reportsTitle,
          subtitle = "${state.filteredReportTransactions.size} ${if (isBn) "টি লেনদেন পাওয়া গেছে" else "matching"} • ${baseCur.code}",
          trailing = {
            val badge = if (filter.activeFilterCount > 0) " (${filter.activeFilterCount})" else ""
            FilledTonalButton(
              onClick = { filtersExpanded = !filtersExpanded },
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier.heightIn(min = 48.dp).testTag("reports_filter_toggle"),
            ) {
              Icon(
                if (filtersExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                contentDescription = strings.filter,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                "${if (filtersExpanded) strings.hideFilters else strings.showFilters}$badge",
                maxLines = 1,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              )
            }
          },
        )

        // Export Bar (PDF, Excel, CSV, Print, Backup)
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          item {
            IosExportPill(
              icon = Icons.Rounded.PictureAsPdf,
              label = strings.exportPdf,
              tint = colors.expense,
              enabled = !state.isExporting,
              loading = state.isExporting,
              onClick = onExportPdf,
              modifier = Modifier.testTag("export_pdf_button"),
            )
          }
          item {
            IosExportPill(
              icon = Icons.Rounded.TableChart,
              label = strings.exportXlsx,
              tint = colors.income,
              enabled = !state.isExporting,
              loading = state.isExporting,
              onClick = onExportXlsx,
              modifier = Modifier.testTag("export_xlsx_button"),
            )
          }
          item {
            IosExportPill(
              icon = Icons.Rounded.FileDownload,
              label = "CSV",
              tint = MaterialTheme.colorScheme.primary,
              enabled = !state.isExporting,
              loading = state.isExporting,
              onClick = onExportCsv,
              modifier = Modifier.testTag("export_csv_button"),
            )
          }
          item {
            IosExportPill(
              icon = Icons.Rounded.Print,
              label = strings.printReport,
              tint = MaterialTheme.colorScheme.onSurface,
              enabled = !state.isExporting,
              loading = state.isExporting,
              onClick = onPrint,
            )
          }
          item {
            IosExportPill(
              icon = Icons.Rounded.Backup,
              label = strings.exportBackup,
              tint = colors.savings,
              onClick = onOpenBackup,
            )
          }
        }
      }
    }

    // Active Filter Removable Chips Strip
    if (activeChips.isNotEmpty()) {
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          item {
            AssistChip(
              onClick = { clearAllFilters() },
              label = { Text(strings.resetFilters, style = MaterialTheme.typography.labelSmall) },
              leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp)) },
              shape = RoundedCornerShape(50),
              modifier = Modifier.heightIn(min = 48.dp).testTag("reports_reset_chips"),
            )
          }
          items(activeChips, key = { it.key }) { chip ->
            InputChip(
              selected = true,
              onClick = chip.onRemove,
              label = { Text(chip.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
              trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = strings.delete, modifier = Modifier.size(14.dp)) },
              shape = RoundedCornerShape(50),
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }
    }

    // Step-by-Step Segmented Filter Card (User's Selected Layout)
    item {
      AnimatedVisibility(visible = filtersExpanded) {
        IosGroupedSection(
          header = if (isBn) "ধাপে ধাপে ফিল্টার করুন" else "Step-by-Step Filters",
          modifier = Modifier.padding(horizontal = 16.dp),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                when (filterStep) {
                  0 -> if (isBn) "ধাপ ১/৩: সময়কাল ও লেনদেনের ধরন" else "Step 1 of 3: Date & Type"
                  1 -> if (isBn) "ধাপ ২/৩: অ্যাকাউন্ট ও ক্যাটাগরি" else "Step 2 of 3: Account & Category"
                  else -> if (isBn) "ধাপ ৩/৩: প্রাপক, মাধ্যম ও টাকার সীমা" else "Step 3 of 3: Parties, Status & Amount"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
              if (filter.activeFilterCount > 0) {
                TextButton(
                  onClick = { clearAllFilters() },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text(strings.resetFilters, color = colors.expense, style = MaterialTheme.typography.labelMedium)
                }
              }
            }

            // Segmented Step Tabs
            IosSegmentedControl(
              items = if (isBn) listOf("১. তারিখ", "২. হিসাব", "৩. অন্যান্য") else listOf("1. Date", "2. Account", "3. More"),
              selectedIndex = filterStep,
              onSelect = { filterStep = it },
              badgeCounts = listOf(step1Badge, step2Badge, step3Badge),
              testTagPrefix = "reports_step_tab",
            )

            IosHairlineDivider()

            AnimatedContent(targetState = filterStep, label = "report_filter_step_content") { step ->
              when (step) {
                0 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(
                    if (isBn) "সময়কাল নির্বাচন করুন" else "Period",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(ReportPeriod.entries) { period ->
                      val sel = filter.customStart == null && filter.period == period
                      FilterChip(
                        selected = sel,
                        onClick = { onSelectPeriod(period) },
                        label = { Text(period.label(isBn), style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.heightIn(min = 48.dp),
                      )
                    }
                    item {
                      FilterChip(
                        selected = filter.customStart != null && filter.customEnd != null,
                        onClick = { showRangePicker = true },
                        leadingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = {
                          val lbl = if (filter.customStart != null && filter.customEnd != null) {
                            "${DateUtils.formatShortDate(filter.customStart, isBn)}–${DateUtils.formatShortDate(filter.customEnd, isBn)}"
                          } else {
                            if (isBn) "কাস্টম তারিখ" else "Custom"
                          }
                          Text(lbl, style = MaterialTheme.typography.labelSmall)
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("reports_custom_date_chip"),
                      )
                    }
                  }

                  Text(
                    if (isBn) "লেনদেনের ধরন (ঐচ্ছিক)" else "Transaction Type (Optional)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val tTypes = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER, TransactionType.REFUND)
                    items(tTypes) { t ->
                      val sel = t.name in filter.transactionTypes
                      FilterChip(
                        selected = sel,
                        onClick = {
                          onUpdateFilter { f ->
                            f.copy(transactionTypes = if (sel) f.transactionTypes - t.name else f.transactionTypes + t.name)
                          }
                        },
                        label = { Text(t.label(isBn), style = MaterialTheme.typography.labelSmall) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.heightIn(min = 48.dp),
                      )
                    }
                  }

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                      onClick = { filterStep = 1 },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("reports_step_next_1"),
                    ) {
                      Text(if (isBn) "পরবর্তী: হিসাব ও খাত" else "Next: Account & Category")
                      Spacer(Modifier.width(6.dp))
                      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                  }
                }

                1 -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledReportPickerField(
                      label = strings.accounts,
                      value = summarizeSelection(accountOptions, filter.accountIds, strings.noneOption),
                      enabled = accountOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.ACCOUNTS },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_accounts",
                    )
                    LabeledReportPickerField(
                      label = strings.category,
                      value = summarizeSelection(categoryOptions, filter.categoryIds, strings.noneOption),
                      enabled = categoryOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.CATEGORIES },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_categories",
                    )
                  }
                  LabeledReportPickerField(
                    label = strings.subcategory,
                    value = summarizeSelection(subOptions, filter.subcategoryIds, strings.noSubcategories),
                    enabled = subOptions.isNotEmpty(),
                    onClick = { activePicker = ActiveReportPicker.SUBCATEGORIES },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "reports_picker_subcategories",
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    OutlinedButton(
                      onClick = { filterStep = 0 },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text(strings.back)
                    }
                    Button(
                      onClick = { filterStep = 2 },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("reports_step_next_2"),
                    ) {
                      Text(if (isBn) "পরবর্তী: অন্যান্য" else "Next: More")
                      Spacer(Modifier.width(6.dp))
                      Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                  }
                }

                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledReportPickerField(
                      label = "${strings.payee}/${strings.payer}",
                      value = summarizeSelection(partyOptions, filter.counterparties, strings.noneOption),
                      enabled = partyOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.PARTIES },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_parties",
                    )
                    LabeledReportPickerField(
                      label = strings.paymentMethod,
                      value = summarizeSelection(methodOptions, filter.paymentMethods, strings.noneOption),
                      enabled = methodOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.PAYMENT_METHODS },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_methods",
                    )
                  }
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledReportPickerField(
                      label = strings.statusLabel,
                      value = summarizeSelection(statusOptions, filter.statuses, strings.noneOption),
                      enabled = statusOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.STATUSES },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_statuses",
                    )
                    LabeledReportPickerField(
                      label = strings.tagsTitle,
                      value = summarizeSelection(tagOptions, filter.tags, strings.noneOption),
                      enabled = tagOptions.isNotEmpty(),
                      onClick = { activePicker = ActiveReportPicker.TAGS },
                      modifier = Modifier.weight(1f),
                      testTag = "reports_picker_tags",
                    )
                  }
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                      value = minAmtInput,
                      onValueChange = {
                        minAmtInput = it
                        onUpdateFilter { f ->
                          f.copy(
                            minAmountMinor = if (it.isBlank()) null else MoneyMath.parseToMinorUnits(
                              it,
                              baseCur.decimalPlaces,
                              baseCur.decimalSeparator,
                              baseCur.thousandSeparator,
                            ),
                          )
                        }
                      },
                      label = { Text(strings.minAmountLabel) },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                      singleLine = true,
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.weight(1f).testTag("reports_min_amount"),
                    )
                    OutlinedTextField(
                      value = maxAmtInput,
                      onValueChange = {
                        maxAmtInput = it
                        onUpdateFilter { f ->
                          f.copy(
                            maxAmountMinor = if (it.isBlank()) null else MoneyMath.parseToMinorUnits(
                              it,
                              baseCur.decimalPlaces,
                              baseCur.decimalSeparator,
                              baseCur.thousandSeparator,
                            ),
                          )
                        }
                      },
                      label = { Text(strings.maxAmountLabel) },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                      singleLine = true,
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.weight(1f).testTag("reports_max_amount"),
                    )
                  }
                  if (filter.minAmountMinor != null && filter.maxAmountMinor != null && filter.minAmountMinor > filter.maxAmountMinor) {
                    Text(
                      text = if (isBn) "সর্বনিম্ন পরিমাণ সর্বোচ্চ পরিমাণের চেয়ে বড় হতে পারে না।" else "Minimum amount cannot be greater than maximum amount.",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.expense,
                    )
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    OutlinedButton(
                      onClick = { filterStep = 1 },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text(strings.back)
                    }
                    Button(
                      onClick = { filtersExpanded = false },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("reports_step_done"),
                    ) {
                      Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text(if (isBn) "ফলাফল দেখুন (${state.filteredReportTransactions.size})" else "Apply (${state.filteredReportTransactions.size})")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 2x2 iOS Filtered KPI Summary Grid (Every KPI Card is Interactive Drill-Down)
    item {
      val activeSummaryMetric = (filter.activeDrillDown as? ReportDrillDown.SummaryMetric)?.metric
      Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ReportCompactKpi(
            title = strings.income,
            value = formatMoney(state.periodSummary.incomeBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits),
            delta = state.reportComparison?.incomeDeltaPercent,
            prevLabel = strings.vsPrevShort,
            tint = colors.income,
            isSelected = activeSummaryMetric == ReportSummaryMetric.INCOME,
            onClick = { openDrillDown(ReportDrillDown.SummaryMetric(ReportSummaryMetric.INCOME)) },
            modifier = Modifier.weight(1f).testTag("summary_kpi_income"),
          )
          ReportCompactKpi(
            title = strings.expense,
            value = formatMoney(state.periodSummary.netExpenseBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits),
            delta = state.reportComparison?.expenseDeltaPercent,
            prevLabel = strings.vsPrevShort,
            tint = colors.expense,
            isSelected = activeSummaryMetric == ReportSummaryMetric.EXPENSE,
            onClick = { openDrillDown(ReportDrillDown.SummaryMetric(ReportSummaryMetric.EXPENSE)) },
            modifier = Modifier.weight(1f).testTag("summary_kpi_expense"),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ReportCompactKpi(
            title = strings.avgDailySpend,
            value = formatMoney(state.periodSummary.avgDailyExpenseBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits),
            delta = null,
            prevLabel = strings.vsPrevShort,
            tint = colors.warning,
            isSelected = activeSummaryMetric == ReportSummaryMetric.AVG_DAILY_SPEND,
            onClick = { openDrillDown(ReportDrillDown.SummaryMetric(ReportSummaryMetric.AVG_DAILY_SPEND)) },
            modifier = Modifier.weight(1f).testTag("summary_kpi_avg_daily"),
          )
          ReportCompactKpi(
            title = strings.netCashFlow,
            value = formatMoney(state.periodSummary.netCashFlowBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits),
            delta = null,
            prevLabel = strings.vsPrevShort,
            tint = if (state.periodSummary.netCashFlowBaseMinor >= 0) colors.savings else colors.expense,
            isSelected = activeSummaryMetric == ReportSummaryMetric.NET_CASH_FLOW,
            onClick = { openDrillDown(ReportDrillDown.SummaryMetric(ReportSummaryMetric.NET_CASH_FLOW)) },
            modifier = Modifier.weight(1f).testTag("summary_kpi_net_cash_flow"),
          )
        }
      }
    }

    // iOS Segmented Result Switcher: Summary & Group | Transactions (N)
    item {
      IosSegmentedControl(
        items = listOf(
          strings.tabSummaryGroup,
          "${strings.tabTransactionsList} (${state.drilledReportTransactions.size})",
        ),
        selectedIndex = selectedResultTab,
        onSelect = { selectedResultTab = it },
        testTagPrefix = "reports_result_seg",
        modifier = Modifier.padding(horizontal = 16.dp),
      )
    }

    if (selectedResultTab == 0) {
      item {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            strings.groupByLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ReportGroupBy.entries) { gb ->
              FilterChip(
                selected = filter.groupBy == gb,
                onClick = { onUpdateFilter { f -> f.copy(groupBy = gb) } },
                label = { Text(gb.label(isBn), style = MaterialTheme.typography.labelSmall) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp).testTag("group_by_${gb.name.lowercase()}"),
              )
            }
          }
          state.highestExpenseDay?.let { hd ->
            val shortDay = DateUtils.formatShortDate(hd.dayStartMillis, isBn)
            val isHighestSelected = (filter.activeDrillDown as? ReportDrillDown.SummaryMetric)?.metric == ReportSummaryMetric.HIGHEST_EXPENSE_DAY
            MiuiCard(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("summary_highest_expense_day"),
              onClick = {
                openDrillDown(
                  ReportDrillDown.SummaryMetric(
                    metric = ReportSummaryMetric.HIGHEST_EXPENSE_DAY,
                    dayStartMillis = hd.dayStartMillis,
                    formattedDate = shortDay,
                  )
                )
              },
              containerColor = if (isHighestSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                  "${strings.highestExpenseDay}: $shortDay",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.weight(1f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  formatMoney(hd.amountBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits),
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                  color = colors.expense,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                  imageVector = Icons.Rounded.ChevronRight,
                  contentDescription = null,
                  tint = colors.chevronTint,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      if (state.groupedReportRows.isEmpty()) {
        item {
          Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            EmptyFilteredCard(strings.noMatchingTransactions, strings.resetFilters) { clearAllFilters() }
          }
        }
      } else {
        items(state.groupedReportRows, key = { it.key }) { row ->
          val activeBucket = filter.activeDrillDown as? ReportDrillDown.GroupBucket
          val isRowSelected = activeBucket != null &&
            activeBucket.groupBy == filter.groupBy &&
            activeBucket.bucketKey == row.key
          MiuiCard(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .heightIn(min = 48.dp)
              .testTag("report_group_row_${row.key}"),
            onClick = {
              openDrillDown(
                ReportDrillDown.GroupBucket(
                  groupBy = filter.groupBy,
                  bucketKey = row.key,
                  bucketLabel = row.label,
                )
              )
            },
            containerColor = if (isRowSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                  row.label,
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  "${row.count} ${strings.txShortCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                  imageVector = Icons.Rounded.ChevronRight,
                  contentDescription = null,
                  tint = colors.chevronTint,
                  modifier = Modifier.size(18.dp),
                )
              }
              if (row.incomeBaseMinor > 0L) {
                val ratio = (row.incomeBaseMinor.toFloat() / maxRowMagnitude.toFloat()).coerceIn(0.03f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  LinearProgressIndicator(
                    progress = { ratio },
                    color = colors.income,
                    trackColor = colors.income.copy(alpha = 0.14f),
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                  )
                  Text(
                    "+${formatMoney(row.incomeBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.income,
                  )
                }
              }
              if (row.expenseBaseMinor > 0L) {
                val ratio = (row.expenseBaseMinor.toFloat() / maxRowMagnitude.toFloat()).coerceIn(0.03f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  LinearProgressIndicator(
                    progress = { ratio },
                    color = colors.expense,
                    trackColor = colors.expense.copy(alpha = 0.14f),
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                  )
                  Text(
                    "-${formatMoney(row.expenseBaseMinor, baseCur, masked = masked, useBnDigits = useBnDigits)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.expense,
                  )
                }
              }
            }
          }
        }
      }
    } else {
      filter.activeDrillDown?.let { dd ->
        val ddTitle = when (dd) {
          is ReportDrillDown.SummaryMetric -> dd.label(isBn)
          is ReportDrillDown.GroupBucket -> dd.label(isBn)
        }
        item {
          MiuiCard(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .testTag("reports_drilldown_banner"),
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Rounded.FilterAlt,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Column {
                  Text(
                    text = ddTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${state.drilledReportTransactions.size} ${strings.txShortCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              TextButton(
                onClick = {
                  onClearDrillDown()
                  selectedResultTab = 0
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("drilldown_back_summary"),
              ) {
                Text(
                  text = if (isBn) "সামারি" else "Summary",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
              }
              IconButton(
                onClick = onClearDrillDown,
                modifier = Modifier.testTag("drilldown_clear_only"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = strings.resetFilters,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(strings.sortLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ReportSortOrder.entries) { order ->
              FilterChip(
                selected = filter.sortOrder == order,
                onClick = { onUpdateFilter { f -> f.copy(sortOrder = order) } },
                label = { Text(order.label(isBn), style = MaterialTheme.typography.labelSmall) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp).testTag("sort_${order.name.lowercase()}"),
              )
            }
          }
        }
      }

      if (state.drilledReportTransactions.isEmpty()) {
        item {
          Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            if (filter.activeDrillDown != null) {
              EmptyFilteredCard(
                message = strings.noMatchingTransactions,
                resetLabel = if (isBn) "ফিল্টার সরান" else "Clear Selection",
                onReset = { onClearDrillDown() },
              )
            } else {
              EmptyFilteredCard(strings.noMatchingTransactions, strings.resetFilters) { clearAllFilters() }
            }
          }
        }
      } else {
        items(state.drilledReportTransactions, key = { it.id }) { tx ->
          TransactionRow(
            tx = tx,
            category = tx.categoryId?.let { state.categoryMap[it] },
            subcategory = tx.subcategoryId?.let { state.categoryMap[it] },
            accountName = state.accountMap[tx.accountId]?.name ?: "",
            destinationName = tx.destinationAccountId?.let { state.accountMap[it]?.name },
            currency = state.currencyMap[tx.currencyId] ?: baseCur,
            masked = masked,
            isBn = isBn,
            useBnDigits = useBnDigits,
            onClick = { onOpenTransaction(tx) },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }
    }
  }

  // Searchable Multi-Select Bottom Sheets
  when (activePicker) {
    ActiveReportPicker.ACCOUNTS -> MultiSelectOptionPickerSheet(
      title = strings.accounts,
      options = accountOptions,
      selectedIds = filter.accountIds,
      onConfirm = { chosen -> onUpdateFilter { it.copy(accountIds = chosen) } },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.CATEGORIES -> MultiSelectOptionPickerSheet(
      title = strings.category,
      options = categoryOptions,
      selectedIds = filter.categoryIds,
      onConfirm = { chosen ->
        onUpdateFilter { f ->
          val validSubs = if (chosen.isEmpty()) f.subcategoryIds else f.subcategoryIds.filter { subId ->
            state.categoryMap[subId]?.parentId in chosen
          }.toSet()
          f.copy(categoryIds = chosen, subcategoryIds = validSubs)
        }
      },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.SUBCATEGORIES -> MultiSelectOptionPickerSheet(
      title = strings.subcategory,
      options = subOptions,
      selectedIds = filter.subcategoryIds,
      onConfirm = { chosen -> onUpdateFilter { it.copy(subcategoryIds = chosen) } },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.PARTIES -> MultiSelectOptionPickerSheet(
      title = "${strings.payee} / ${strings.payer}",
      options = partyOptions,
      selectedIds = filter.counterparties,
      onConfirm = { chosen -> onUpdateFilter { it.copy(counterparties = chosen) } },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.PAYMENT_METHODS -> MultiSelectOptionPickerSheet(
      title = strings.paymentMethod,
      options = methodOptions,
      selectedIds = filter.paymentMethods,
      onConfirm = { chosen -> onUpdateFilter { it.copy(paymentMethods = chosen) } },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.STATUSES -> MultiSelectOptionPickerSheet(
      title = strings.statusLabel,
      options = statusOptions,
      selectedIds = filter.statuses,
      onConfirm = { chosen -> onUpdateFilter { it.copy(statuses = chosen) } },
      onDismiss = { activePicker = null },
    )
    ActiveReportPicker.TAGS -> MultiSelectOptionPickerSheet(
      title = strings.tagsTitle,
      options = tagOptions,
      selectedIds = filter.tags,
      onConfirm = { chosen -> onUpdateFilter { it.copy(tags = chosen) } },
      onDismiss = { activePicker = null },
    )
    null -> Unit
  }

  if (showRangePicker) {
    val rangeState = rememberDateRangePickerState(
      initialSelectedStartDateMillis = filter.customStart?.let { DateUtils.localMillisToUtcDatePickerMillis(it) },
      initialSelectedEndDateMillis = filter.customEnd?.let { DateUtils.localMillisToUtcDatePickerMillis(it) },
    )
    DatePickerDialog(
      onDismissRequest = { showRangePicker = false },
      confirmButton = {
        TextButton(onClick = {
          val s = rangeState.selectedStartDateMillis
          val e = rangeState.selectedEndDateMillis
          if (s != null && e != null) {
            val localStart = DateUtils.utcDateMillisToLocalStartOfDay(s)
            val localEnd = DateUtils.utcDateMillisToLocalEndOfDay(e)
            onUpdateFilter { f -> f.copy(customStart = localStart, customEnd = localEnd) }
          }
          showRangePicker = false
        }) { Text(strings.confirm) }
      },
      dismissButton = { TextButton(onClick = { showRangePicker = false }) { Text(strings.cancel) } },
    ) {
      DateRangePicker(state = rangeState, modifier = Modifier.height(420.dp))
    }
  }
}

@Composable
private fun IosExportPill(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  loading: Boolean = false,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(0.6.dp, FinanceTheme.colors.separator.copy(alpha = 0.65f)),
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (loading) {
        CircularProgressIndicator(
          modifier = Modifier.size(14.dp),
          strokeWidth = 2.dp,
          color = tint,
        )
      } else {
        Icon(icon, contentDescription = null, tint = if (enabled) tint else tint.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
      }
      Text(
        label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun LabeledReportPickerField(
  label: String,
  value: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String? = null,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    PickerField(
      value = value,
      placeholder = label,
      onClick = onClick,
      enabled = enabled,
      modifier = Modifier.fillMaxWidth(),
      testTag = testTag,
    )
  }
}

@Composable
private fun EmptyFilteredCard(message: String, resetLabel: String, onReset: () -> Unit) {
  MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      OutlinedButton(onClick = onReset, shape = RoundedCornerShape(10.dp)) { Text(resetLabel) }
    }
  }
}

@Composable
private fun ReportCompactKpi(
  title: String,
  value: String,
  delta: Int?,
  prevLabel: String,
  tint: Color,
  isSelected: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  MiuiCard(
    modifier = modifier.heightIn(min = 48.dp),
    onClick = onClick,
    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = Icons.Rounded.ChevronRight,
          contentDescription = null,
          tint = FinanceTheme.colors.chevronTint,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (delta != null) {
        val arrow = if (delta >= 0) "↑" else "↓"
        Text("$arrow ${kotlin.math.abs(delta)}% $prevLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}
