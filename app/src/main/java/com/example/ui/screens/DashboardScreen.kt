package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.data.local.TransactionEntity
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TransactionType
import com.example.domain.service.DashboardMetricType
import com.example.domain.service.MetricDrillDownSpec
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosHairlineDivider
import com.example.ui.components.IosLargeTitleHeader
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.MiuiCard
import com.example.ui.components.TransactionRow
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.theme.FinanceTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  state: MainUiState,
  onSelectAccount: (String?) -> Unit = {},
  onSelectPeriod: (ReportPeriod) -> Unit,
  onCustomDateRange: (Long, Long) -> Unit = { _, _ -> },
  onToggleHideBalance: () -> Unit,
  onQuickAction: (TransactionType) -> Unit,
  onOpenVoice: () -> Unit,
  onOpenReceipt: () -> Unit,
  onOpenTransaction: (TransactionEntity) -> Unit,
  onGoToLedger: () -> Unit,
  onOpenSearch: () -> Unit = onGoToLedger,
  onGoToAccounts: () -> Unit,
  onGoToPlan: (Int) -> Unit,
  onGoToReports: () -> Unit,
  onOpenMetricDrillDown: (MetricDrillDownSpec) -> Unit = {},
) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val activeAccounts = state.accounts.filter { it.isActive }
  val selectedAccount = state.dashboardAccountId?.let { state.accountMap[it] }
  val displayCurrency = selectedAccount?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
  val masked = state.settings.hideBalances
  val useBnDigits = state.useBnDigits
  val summary = state.dashboardSummary

  val recentScoped = remember(state.transactions, state.dashboardAccountId) {
    val base = if (state.dashboardAccountId == null) {
      state.transactions
    } else {
      state.transactions.filter {
        it.accountId == state.dashboardAccountId || it.destinationAccountId == state.dashboardAccountId
      }
    }
    base.take(5)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    // Clean Material 3 Top App Header (calm, low clutter)
    IosLargeTitleHeader(
      title = selectedAccount?.name ?: strings.appName,
      subtitle = displayCurrency.code,
      trailing = {
        IconButton(
          onClick = onToggleHideBalance,
          modifier = Modifier.testTag("toggle_balance_visibility"),
        ) {
          Icon(
            imageVector = if (masked) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
            contentDescription = if (masked) strings.showBalance else strings.hideBalance,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onOpenSearch,
          modifier = Modifier.testTag("dash_search_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = strings.search,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
    )

    // Account Switcher: "All" first on the left (default), followed by ordered active accounts (newest -> oldest or custom)
    val useSegmented = activeAccounts.size <= 2 && activeAccounts.all { it.name.length <= 10 }
    if (useSegmented) {
      val segLabels = listOf(strings.all) + activeAccounts.map { it.name }
      val selectedIdx = if (state.dashboardAccountId == null) {
        0
      } else {
        val found = activeAccounts.indexOfFirst { it.id == state.dashboardAccountId }
        if (found >= 0) found + 1 else 0
      }
      IosSegmentedControl(
        items = segLabels,
        selectedIndex = selectedIdx,
        onSelect = { idx ->
          if (idx == 0) onSelectAccount(null)
          else onSelectAccount(activeAccounts[idx - 1].id)
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        testTagPrefix = "dash_seg",
      )
    } else {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item(key = "__all__") {
          FilterChip(
            selected = state.dashboardAccountId == null,
            onClick = { onSelectAccount(null) },
            label = { Text(strings.all, maxLines = 1) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp).testTag("dash_tab_all"),
          )
        }
        items(activeAccounts, key = { it.id }) { acc ->
          val sel = state.dashboardAccountId == acc.id
          FilterChip(
            selected = sel,
            onClick = { onSelectAccount(acc.id) },
            label = { Text(acc.name, maxLines = 1) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp).testTag("dash_tab_${acc.id}"),
          )
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // M3 Hero Balance Card (primary focal point)
      item {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Current Balance (clickable drill-down)
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onOpenMetricDrillDown(
                    MetricDrillDownSpec(
                      metric = DashboardMetricType.BALANCE,
                      period = ReportPeriod.ALL,
                      accountId = state.dashboardAccountId,
                      includeOpeningBalance = true,
                    ),
                  )
                }
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("dash_metric_current_balance"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = strings.currentBalance,
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Icon(
                  imageVector = Icons.Rounded.ChevronRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = formatMoney(summary.currentBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
                style = MaterialTheme.typography.displaySmall.copy(
                  fontFeatureSettings = "tnum",
                ),
                color = if (summary.currentBalanceMinor < 0) colors.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            HorizontalDivider(
              thickness = 0.5.dp,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
              modifier = Modifier.padding(horizontal = 20.dp),
            )

            // This Month Net Balance (clickable drill-down)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable {
                  onOpenMetricDrillDown(
                    MetricDrillDownSpec(
                      metric = DashboardMetricType.BALANCE,
                      period = ReportPeriod.MONTH,
                      accountId = state.dashboardAccountId,
                      includeOpeningBalance = false,
                    ),
                  )
                }
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("dash_metric_month_balance"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.thisMonthBalance,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = formatMoney(summary.thisMonthBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
                  style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                  ),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                  imageVector = Icons.Rounded.ChevronRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      // Primary Quick Entry Tonal Pills (clean, restrained)
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TonalEntryButton(
            label = strings.income,
            icon = Icons.Rounded.ArrowDownward,
            containerColor = colors.incomeContainer,
            contentColor = colors.income,
            modifier = Modifier.weight(1f).testTag("quick_add_income"),
            onClick = { onQuickAction(TransactionType.INCOME) },
          )
          TonalEntryButton(
            label = strings.expense,
            icon = Icons.Rounded.ArrowUpward,
            containerColor = colors.expenseContainer,
            contentColor = colors.expense,
            modifier = Modifier.weight(1f).testTag("quick_add_expense"),
            onClick = { onQuickAction(TransactionType.EXPENSE) },
          )
          TonalEntryButton(
            label = strings.transfer,
            icon = Icons.Rounded.SwapHoriz,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f).testTag("quick_add_transfer"),
            onClick = { onQuickAction(TransactionType.TRANSFER) },
          )
        }
      }

      // Calm Monochrome Shortcut Strip (replaces 6 noisy rainbow tiles)
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item {
            CompactToolShortcut(
              label = strings.voiceEntry,
              icon = Icons.Rounded.Mic,
              testTag = "dash_voice_button",
              onClick = onOpenVoice,
            )
          }
          item {
            CompactToolShortcut(
              label = strings.scanReceipt,
              icon = Icons.Rounded.ReceiptLong,
              testTag = "dash_receipt_button",
              onClick = onOpenReceipt,
            )
          }
          item {
            CompactToolShortcut(
              label = strings.tabBudgets,
              icon = Icons.Rounded.TrackChanges,
              testTag = "dash_btn_budget",
              onClick = { onGoToPlan(0) },
            )
          }
          item {
            CompactToolShortcut(
              label = strings.tabRecurring,
              icon = Icons.Rounded.Repeat,
              testTag = "dash_btn_recurring",
              onClick = { onGoToPlan(3) },
            )
          }
          item {
            CompactToolShortcut(
              label = strings.tabCalendar,
              icon = Icons.Rounded.CalendarMonth,
              testTag = "dash_btn_calendar",
              onClick = { onGoToPlan(4) },
            )
          }
          item {
            CompactToolShortcut(
              label = strings.summary,
              icon = Icons.Rounded.BarChart,
              testTag = "dash_btn_summary",
              onClick = onGoToReports,
            )
          }
        }
      }

      // Income Breakdown (all 3 rows interactive)
      item {
        IosGroupedSection(header = strings.income) {
          SummaryMetricRow(
            label = strings.thisWeekIncome,
            value = formatMoney(summary.thisWeekIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.thisWeekIncomeMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.income,
            testTag = "dash_metric_week_income",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.INCOME,
                  period = ReportPeriod.WEEK,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 16.dp)
          SummaryMetricRow(
            label = strings.thisMonthIncome,
            value = formatMoney(summary.thisMonthIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.thisMonthIncomeMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.income,
            testTag = "dash_metric_month_income",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.INCOME,
                  period = ReportPeriod.MONTH,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 16.dp)
          SummaryMetricRow(
            label = strings.ytdIncome,
            value = formatMoney(summary.ytdIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.ytdIncomeMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.income,
            isBold = true,
            testTag = "dash_metric_ytd_income",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.INCOME,
                  period = ReportPeriod.YEAR,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
        }
      }

      // Expense Breakdown (all 4 rows interactive)
      item {
        IosGroupedSection(header = strings.expense) {
          SummaryMetricRow(
            label = strings.todayExpense,
            value = formatMoney(summary.todayExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.todayExpenseMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.expense,
            testTag = "dash_metric_today_expense",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.EXPENSE,
                  period = ReportPeriod.DAY,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 16.dp)
          SummaryMetricRow(
            label = strings.thisWeekExpense,
            value = formatMoney(summary.thisWeekExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.thisWeekExpenseMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.expense,
            testTag = "dash_metric_week_expense",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.EXPENSE,
                  period = ReportPeriod.WEEK,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 16.dp)
          SummaryMetricRow(
            label = strings.thisMonthExpense,
            value = formatMoney(summary.thisMonthExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.thisMonthExpenseMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.expense,
            testTag = "dash_metric_month_expense",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.EXPENSE,
                  period = ReportPeriod.MONTH,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 16.dp)
          SummaryMetricRow(
            label = strings.ytdExpense,
            value = formatMoney(summary.ytdExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.ytdExpenseMinor == 0L) MaterialTheme.colorScheme.onSurfaceVariant else colors.expense,
            isBold = true,
            testTag = "dash_metric_ytd_expense",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.EXPENSE,
                  period = ReportPeriod.YEAR,
                  accountId = state.dashboardAccountId,
                ),
              )
            },
          )
        }
      }

      // Optional empty account prompt
      if (activeAccounts.isEmpty()) {
        item {
          MiuiCard(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(strings.createAccountFirst, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
              TextButton(onClick = onGoToAccounts) { Text(strings.add) }
            }
          }
        }
      }

      // Recent Transactions
      if (recentScoped.isNotEmpty()) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              strings.recentTransactions,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
              color = MaterialTheme.colorScheme.primary,
            )
            TextButton(
              onClick = onGoToLedger,
              modifier = Modifier.heightIn(min = 48.dp).testTag("dash_btn_activity"),
            ) {
              Text(strings.viewAll)
            }
          }
        }
        items(recentScoped, key = { it.id }) { tx ->
          TransactionRow(
            tx = tx,
            category = tx.categoryId?.let { state.categoryMap[it] },
            subcategory = tx.subcategoryId?.let { state.categoryMap[it] },
            accountName = state.accountMap[tx.accountId]?.name ?: "",
            destinationName = tx.destinationAccountId?.let { state.accountMap[it]?.name },
            currency = state.currencyMap[tx.currencyId] ?: state.baseCurrency,
            masked = masked,
            isBn = state.isBn,
            useBnDigits = useBnDigits,
            onClick = { onOpenTransaction(tx) },
          )
        }
      }
    }
  }
}

@Composable
private fun TonalEntryButton(
  label: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    contentColor = contentColor,
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(5.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CompactToolShortcut(
  label: String,
  icon: ImageVector,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.heightIn(min = 48.dp).testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun SummaryMetricRow(
  label: String,
  value: String,
  valueColor: Color,
  isBold: Boolean = false,
  testTag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .clickable(onClick = onClick)
      .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
      .testTag(testTag),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      style = MaterialTheme.typography.bodyLarge.copy(
        fontWeight = if (isBold) FontWeight.Medium else FontWeight.Normal,
      ),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    Spacer(Modifier.width(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        value,
        style = MaterialTheme.typography.bodyLarge.copy(
          fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Medium,
          fontFeatureSettings = "tnum",
        ),
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.width(4.dp))
      Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = FinanceTheme.colors.chevronTint,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
