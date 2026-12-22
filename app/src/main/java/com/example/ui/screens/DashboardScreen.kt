package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
    // Classic iOS Large Title Bar + Circular Action Pills
    IosLargeTitleHeader(
      title = selectedAccount?.name ?: strings.appName,
      subtitle = if (state.isBn) "অফলাইন ব্যক্তিগত হিসাব • ${displayCurrency.code}" else "100% Offline • ${displayCurrency.code}",
      trailing = {
        IosTopCircleAction(
          icon = Icons.Rounded.Mic,
          contentDescription = strings.voiceEntry,
          onClick = onOpenVoice,
          testTag = "dash_voice_button",
        )
        Spacer(Modifier.width(6.dp))
        IosTopCircleAction(
          icon = Icons.Rounded.DocumentScanner,
          contentDescription = strings.scanReceipt,
          onClick = onOpenReceipt,
          testTag = "dash_receipt_button",
        )
        Spacer(Modifier.width(6.dp))
        IosTopCircleAction(
          icon = if (masked) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
          contentDescription = if (masked) strings.showBalance else strings.hideBalance,
          onClick = onToggleHideBalance,
          testTag = "toggle_balance_visibility",
        )
        Spacer(Modifier.width(6.dp))
        IosTopCircleAction(
          icon = Icons.Rounded.Search,
          contentDescription = strings.search,
          onClick = onGoToLedger,
          testTag = "dash_search_button",
        )
      },
    )

    // Account Switcher: iOS Segmented Control when <= 3 accounts, sleek pills when more
    if (activeAccounts.size <= 2) {
      val segLabels = activeAccounts.map { it.name } + strings.all
      val selectedIdx = if (state.dashboardAccountId == null) {
        activeAccounts.size
      } else {
        activeAccounts.indexOfFirst { it.id == state.dashboardAccountId }.coerceAtLeast(0)
      }
      IosSegmentedControl(
        items = segLabels,
        selectedIndex = selectedIdx,
        onSelect = { idx ->
          if (idx == activeAccounts.size) onSelectAccount(null)
          else onSelectAccount(activeAccounts[idx].id)
        },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        testTagPrefix = "dash_seg",
      )
    } else {
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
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
        item {
          FilterChip(
            selected = state.dashboardAccountId == null,
            onClick = { onSelectAccount(null) },
            label = { Text(strings.all, maxLines = 1) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp).testTag("dash_tab_all"),
          )
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top iOS Action Row: SUMMARY | BUDGET | ACTIVITY
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IosQuickActionTile(
            label = strings.summary,
            icon = Icons.Rounded.BarChart,
            tint = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).testTag("dash_btn_summary"),
            onClick = onGoToReports,
          )
          IosQuickActionTile(
            label = strings.tabBudgets,
            icon = Icons.Rounded.TrackChanges,
            tint = colors.savings,
            containerColor = colors.savingsContainer.copy(alpha = 0.8f),
            contentColor = colors.savings,
            modifier = Modifier.weight(1f).testTag("dash_btn_budget"),
            onClick = { onGoToPlan(0) },
          )
          IosQuickActionTile(
            label = strings.activity,
            icon = Icons.Rounded.FormatListBulleted,
            tint = MaterialTheme.colorScheme.onSurface,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            borderColor = colors.separator.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f).testTag("dash_btn_activity"),
            onClick = onGoToLedger,
          )
        }
      }

      // Balance Summary Inset Grouped Card
      item {
        IosGroupedSection(header = if (state.isBn) "ব্যালেন্স" else "Balance") {
          SummaryMetricRow(
            label = strings.currentBalance,
            value = formatMoney(summary.currentBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.currentBalanceMinor < 0) colors.expense else colors.income,
            isBold = true,
            testTag = "dash_metric_current_balance",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.BALANCE,
                  period = ReportPeriod.ALL,
                  accountId = state.dashboardAccountId,
                  includeOpeningBalance = true,
                ),
              )
            },
          )
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.thisMonthBalance,
            value = formatMoney(summary.thisMonthBalanceMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = if (summary.thisMonthBalanceMinor < 0) colors.expense else colors.income,
            testTag = "dash_metric_month_balance",
            onClick = {
              onOpenMetricDrillDown(
                MetricDrillDownSpec(
                  metric = DashboardMetricType.BALANCE,
                  period = ReportPeriod.MONTH,
                  accountId = state.dashboardAccountId,
                  includeOpeningBalance = false,
                ),
              )
            },
          )
        }
      }

      // Income Summary Inset Grouped Card
      item {
        IosGroupedSection(header = strings.income) {
          SummaryMetricRow(
            label = strings.thisWeekIncome,
            value = formatMoney(summary.thisWeekIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.income,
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
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.thisMonthIncome,
            value = formatMoney(summary.thisMonthIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.income,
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
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.ytdIncome,
            value = formatMoney(summary.ytdIncomeMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.income,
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

      // Quick Entry Action Row: RECURRING | + INCOME | + EXPENSE
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IosQuickActionTile(
            label = strings.tabRecurring,
            icon = Icons.Rounded.Repeat,
            tint = colors.warning,
            containerColor = colors.warningContainer,
            contentColor = colors.warning,
            modifier = Modifier.weight(1f).testTag("dash_btn_recurring"),
            onClick = { onGoToPlan(3) },
          )
          IosQuickActionTile(
            label = "+ ${strings.income}",
            icon = Icons.Rounded.Add,
            tint = Color.White,
            containerColor = colors.income,
            contentColor = Color.White,
            modifier = Modifier.weight(1f).testTag("quick_add_income"),
            onClick = { onQuickAction(TransactionType.INCOME) },
          )
          IosQuickActionTile(
            label = "+ ${strings.expense}",
            icon = Icons.Rounded.Add,
            tint = Color.White,
            containerColor = colors.expense,
            contentColor = Color.White,
            modifier = Modifier.weight(1f).testTag("quick_add_expense"),
            onClick = { onQuickAction(TransactionType.EXPENSE) },
          )
        }
      }

      // Expense Summary Inset Grouped Card
      item {
        IosGroupedSection(header = strings.expense) {
          SummaryMetricRow(
            label = strings.todayExpense,
            value = formatMoney(summary.todayExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.expense,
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
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.thisWeekExpense,
            value = formatMoney(summary.thisWeekExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.expense,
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
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.thisMonthExpense,
            value = formatMoney(summary.thisMonthExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.expense,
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
          IosHairlineDivider(insetStart = 14.dp)
          SummaryMetricRow(
            label = strings.ytdExpense,
            value = formatMoney(summary.ytdExpenseMinor, displayCurrency, masked = masked, useBnDigits = useBnDigits),
            valueColor = colors.expense,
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

      // Bottom Shortcut Row: CALENDAR | CHART | TRANSFER
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IosQuickActionTile(
            label = strings.tabCalendar,
            icon = Icons.Rounded.CalendarMonth,
            tint = MaterialTheme.colorScheme.onSurface,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            borderColor = colors.separator.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f).testTag("dash_btn_calendar"),
            onClick = { onGoToPlan(4) },
          )
          IosQuickActionTile(
            label = strings.chart,
            icon = Icons.Rounded.PieChart,
            tint = MaterialTheme.colorScheme.onSurface,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            borderColor = colors.separator.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f).testTag("dash_btn_chart"),
            onClick = onGoToReports,
          )
          IosQuickActionTile(
            label = strings.transfer,
            icon = Icons.Rounded.SwapHoriz,
            tint = Color.White,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier.weight(1f).testTag("quick_add_transfer"),
            onClick = { onQuickAction(TransactionType.TRANSFER) },
          )
        }
      }

      // Optional empty account prompt
      if (activeAccounts.isEmpty()) {
        item {
          MiuiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Text(strings.createAccountFirst, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              TextButton(onClick = onGoToAccounts) { Text(strings.add) }
            }
          }
        }
      }

      // Recent Activity Preview
      if (recentScoped.isNotEmpty()) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              strings.recentTransactions.uppercase(),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              "${strings.viewAll} ›",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.clickable(onClick = onGoToLedger).padding(6.dp),
            )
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
private fun IosTopCircleAction(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  testTag: String,
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier.testTag(testTag),
  ) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(CircleShape)
        .background(FinanceTheme.colors.fillSecondary),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun IosQuickActionTile(
  label: String,
  icon: ImageVector,
  tint: Color,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
  borderColor: Color? = null,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = containerColor,
    border = borderColor?.let { BorderStroke(0.6.dp, it) },
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(4.dp))
      Text(
        label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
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
      .heightIn(min = 48.dp)
      .clickable(onClick = onClick)
      .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)
      .testTag(testTag),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      label,
      style = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
      ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    Spacer(Modifier.width(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        value,
        style = MaterialTheme.typography.bodyLarge.copy(
          fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
          fontFeatureSettings = "tnum",
        ),
        color = valueColor,
        maxLines = 1,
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
