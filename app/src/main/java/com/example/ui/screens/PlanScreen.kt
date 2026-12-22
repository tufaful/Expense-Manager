package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.localization.LocalStrings
import com.example.data.local.*
import com.example.domain.model.BudgetPeriod
import com.example.domain.model.DebtType
import com.example.domain.model.RecurrenceType
import com.example.domain.model.TransactionType
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MiuiCard
import com.example.ui.components.formatMoney
import com.example.ui.state.MainUiState
import com.example.ui.state.MainViewModel
import com.example.ui.theme.FinanceTheme
import java.util.Calendar

@Composable
fun PlanScreen(
  state: MainUiState,
  vm: MainViewModel,
  selectedTab: Int,
  onSelectTab: (Int) -> Unit,
  onQuickAddForDate: (Long) -> Unit = {},
) {
  val strings = LocalStrings.current
  val tabs = listOf(strings.tabBudgets, strings.tabSavings, strings.tabDebts, strings.tabRecurring, strings.tabCalendar)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
      com.example.ui.components.IosLargeTitleHeader(title = strings.navPlan)
      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(tabs.indices.toList()) { idx ->
          FilterChip(
            selected = selectedTab == idx,
            onClick = { onSelectTab(idx) },
            label = { Text(tabs[idx]) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = 48.dp).testTag("plan_tab_$idx"),
          )
        }
      }
    }

    when (selectedTab) {
      0 -> BudgetsTab(state, vm)
      1 -> SavingsTab(state, vm)
      2 -> DebtsTab(state, vm)
      3 -> RecurringTab(state, vm)
      else -> CalendarTab(state, vm, onQuickAddForDate)
    }
  }
}

@Composable
private fun BudgetsTab(state: MainUiState, vm: MainViewModel) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
  var showDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { editingBudget = null; showDialog = true },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_budget_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(strings.addBudget)
      }
    }
    if (state.budgetStatuses.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.Rounded.PieChartOutline,
          title = strings.noDataTitle,
          subtitle = if (state.isBn) "ক্যাটাগরি বা মাসিক খরচের সীমা নির্ধারণ করুন।" else "Set monthly or category spending limits with warning alerts.",
        )
      }
    } else {
      items(state.budgetStatuses, key = { it.budget.id }) { bs ->
        val cur = state.currencyMap[bs.budget.currencyId] ?: state.baseCurrency
        val multiCats = state.budgetCategories[bs.budget.id].orEmpty()
        val catLabel = when {
          multiCats.isNotEmpty() -> "${multiCats.size} categories"
          bs.budget.categoryId != null -> state.categoryMap[bs.budget.categoryId]?.let { if (state.isBn) it.nameBn else it.name }
          else -> null
        }
        val statusColor = when {
          bs.isExceeded -> colors.expense
          bs.isOverThreshold -> colors.warning
          else -> colors.income
        }
        val rem = (bs.limitMinor - bs.spentMinor).coerceAtLeast(0L)
        MiuiCard(modifier = Modifier.fillMaxWidth(), onClick = { editingBudget = bs.budget; showDialog = true }) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(bs.budget.name, style = MaterialTheme.typography.titleMedium)
              Text(
                buildString {
                  append(runCatching { BudgetPeriod.valueOf(bs.budget.period).label(state.isBn) }.getOrDefault(bs.budget.period))
                  if (catLabel != null) append(" • $catLabel")
                  if (bs.budget.rolloverEnabled) append(" • Rollover")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (bs.isExceeded || bs.isOverThreshold) {
              Surface(shape = RoundedCornerShape(8.dp), color = if (bs.isExceeded) colors.expenseContainer else colors.warningContainer) {
                Text(
                  if (bs.isExceeded) strings.overBudget else strings.nearLimit,
                  color = statusColor,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
            IconButton(onClick = { vm.deleteBudget(bs.budget.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, modifier = Modifier.size(18.dp))
            }
          }
          Spacer(Modifier.height(10.dp))
          LinearProgressIndicator(
            progress = { bs.ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)),
            color = statusColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
              "${strings.spent}: ${formatMoney(bs.spentMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)}",
              style = MaterialTheme.typography.labelMedium,
              color = statusColor,
            )
            Text(
              "${strings.remaining}: ${formatMoney(rem, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  if (showDialog) {
    val existing = editingBudget
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var limitText by remember { mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.limitMinor, state.baseCurrency.decimalPlaces) } ?: "") }
    var thresholdText by remember { mutableStateOf((existing?.warningThreshold ?: 80).toString()) }
    var period by remember { mutableStateOf(runCatching { BudgetPeriod.valueOf(existing?.period ?: "MONTHLY") }.getOrDefault(BudgetPeriod.MONTHLY)) }
    var rollover by remember { mutableStateOf(existing?.rolloverEnabled ?: false) }
    var carryText by remember { mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.rolloverCarryMinor, state.baseCurrency.decimalPlaces) } ?: "") }
    val initialCats = existing?.let { b -> state.budgetCategories[b.id] ?: setOfNotNull(b.categoryId) } ?: emptySet()
    var selectedCatIds by remember { mutableStateOf(initialCats) }
    val expCats = remember(state.categories) { state.categories.filter { it.parentId == null && it.type == "EXPENSE" && it.isActive } }

    AlertDialog(
      onDismissRequest = { showDialog = false; editingBudget = null },
      title = { Text(if (existing != null) strings.edit else strings.addBudget) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
          OutlinedTextField(value = limitText, onValueChange = { limitText = it }, label = { Text("${strings.budgetLimit} (${state.baseCurrency.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          OutlinedTextField(value = thresholdText, onValueChange = { thresholdText = it }, label = { Text(strings.warningThreshold) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings.rolloverLabel, style = MaterialTheme.typography.bodySmall)
            Switch(checked = rollover, onCheckedChange = { rollover = it })
          }
          if (rollover) {
            OutlinedTextField(value = carryText, onValueChange = { carryText = it }, label = { Text("Carryover (${state.baseCurrency.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(BudgetPeriod.DAILY, BudgetPeriod.WEEKLY, BudgetPeriod.MONTHLY, BudgetPeriod.YEARLY)) { p ->
              FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label(state.isBn)) })
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = selectedCatIds.isEmpty(), onClick = { selectedCatIds = emptySet() }, label = { Text(strings.all) }) }
            items(expCats) { c ->
              val sel = selectedCatIds.contains(c.id)
              FilterChip(
                selected = sel,
                onClick = { selectedCatIds = if (sel) selectedCatIds - c.id else selectedCatIds + c.id },
                label = { Text(if (state.isBn) c.nameBn else c.name) },
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val lim = MoneyMath.parseToMinorUnits(limitText, state.baseCurrency.decimalPlaces) ?: return@TextButton
          val carry = if (rollover) (MoneyMath.parseToMinorUnits(carryText, state.baseCurrency.decimalPlaces) ?: 0L) else 0L
          if (name.isNotBlank() && lim > 0L) {
            val base = existing ?: BudgetEntity(name = "", limitMinor = lim, currencyId = state.baseCurrency.id)
            vm.saveBudget(
              base.copy(
                name = name.trim(),
                limitMinor = lim,
                period = period.name,
                categoryId = selectedCatIds.singleOrNull(),
                warningThreshold = (thresholdText.toIntOrNull() ?: 80).coerceIn(10, 100),
                rolloverEnabled = rollover,
                rolloverCarryMinor = carry,
              ),
              categoryIds = selectedCatIds.toList(),
            )
            showDialog = false
            editingBudget = null
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showDialog = false; editingBudget = null }) { Text(strings.cancel) } },
    )
  }
}

@Composable
private fun SavingsTab(state: MainUiState, vm: MainViewModel) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  var showNewGoal by remember { mutableStateOf(false) }
  var contribGoal by remember { mutableStateOf<Pair<SavingsGoalEntity, Boolean>?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { showNewGoal = true },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_goal_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(strings.addGoal)
      }
    }
    if (state.goals.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.Rounded.Savings,
          title = strings.noDataTitle,
          subtitle = if (state.isBn) "জরুরি তহবিল, ভ্রমণ বা কেনাকাটার জন্য সঞ্চয় লক্ষ্য তৈরি করুন।" else "Track savings targets. Allocations are never miscounted as income.",
        )
      }
    } else {
      items(state.goals, key = { it.id }) { goal ->
        val cur = state.currencyMap[goal.currencyId] ?: state.baseCurrency
        val ratio = if (goal.targetMinor > 0) (goal.currentMinor.toFloat() / goal.targetMinor.toFloat()).coerceIn(0f, 1f) else 0f
        val pct = (ratio * 100).toInt()
        val contribs = state.contributions.filter { it.goalId == goal.id }.take(3)
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(goal.name + if (goal.isArchived) " (${strings.archived})" else "", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(shape = RoundedCornerShape(8.dp), color = colors.savingsContainer) {
                Text(
                  if (goal.isCompleted) strings.completed else "$pct%",
                  color = colors.savings,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
              IconButton(onClick = { vm.saveGoal(goal.copy(isArchived = !goal.isArchived)) }) {
                Icon(if (goal.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, contentDescription = strings.archived, modifier = Modifier.size(18.dp))
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)),
            color = colors.savings,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Text(
            "${formatMoney(goal.currentMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)} / ${formatMoney(goal.targetMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)}",
            style = MaterialTheme.typography.bodyMedium,
          )
          if (contribs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            contribs.forEach { c ->
              Text(
                "${DateUtils.formatShortDate(c.contributedAt, state.isBn)}: ${formatMoney(c.signedAmountMinor, cur, showSign = true, useBnDigits = state.useBnDigits)}" + if (c.note.isNotBlank()) " (${c.note})" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { contribGoal = goal to false }, modifier = Modifier.weight(1f)) {
              Text(strings.contribute)
            }
            OutlinedButton(onClick = { contribGoal = goal to true }, modifier = Modifier.weight(1f)) {
              Text(strings.withdraw)
            }
          }
        }
      }
    }
  }

  if (showNewGoal) {
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showNewGoal = false },
      title = { Text(strings.addGoal) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, singleLine = true)
          OutlinedTextField(value = targetText, onValueChange = { targetText = it }, label = { Text("${strings.targetAmount} (${state.baseCurrency.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.description) }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val tgt = MoneyMath.parseToMinorUnits(targetText, state.baseCurrency.decimalPlaces) ?: return@TextButton
          if (name.isNotBlank() && tgt > 0L) {
            vm.saveGoal(SavingsGoalEntity(name = name.trim(), targetMinor = tgt, currencyId = state.baseCurrency.id, description = desc.trim()))
            showNewGoal = false
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showNewGoal = false }) { Text(strings.cancel) } },
    )
  }

  contribGoal?.let { (goal, isWithdraw) ->
    var amtText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val cur = state.currencyMap[goal.currencyId] ?: state.baseCurrency
    AlertDialog(
      onDismissRequest = { contribGoal = null },
      title = { Text("${if (isWithdraw) strings.withdraw else strings.contribute}: ${goal.name}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = amtText, onValueChange = { amtText = it }, label = { Text("${strings.amount} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val amt = MoneyMath.parseToMinorUnits(amtText, cur.decimalPlaces) ?: return@TextButton
          vm.contributeToGoal(goal.id, amt, isWithdraw, note)
          contribGoal = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { contribGoal = null }) { Text(strings.cancel) } },
    )
  }
}

@Composable
private fun DebtsTab(state: MainUiState, vm: MainViewModel) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  var showNewDebt by remember { mutableStateOf(false) }
  var payDebt by remember { mutableStateOf<DebtEntity?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { showNewDebt = true },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_debt_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(strings.addDebt)
      }
    }
    if (state.debts.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.Rounded.Handshake,
          title = strings.noDataTitle,
          subtitle = if (state.isBn) "দেনা ও পাওনা ট্র্যাক করুন। মূলধন আয়/ব্যয় হিসাবে গণনা হয় না।" else "Track money owed and receivable. Principal is separate from income/expense; interest posts accurately.",
        )
      }
    } else {
      items(state.debts, key = { it.id }) { d ->
        val cur = state.currencyMap[d.currencyId] ?: state.baseCurrency
        val isPayable = d.debtType == DebtType.PAYABLE.name
        val rem = (d.principalMinor - d.paidMinor).coerceAtLeast(0L)
        val ratio = if (d.principalMinor > 0) (d.paidMinor.toFloat() / d.principalMinor.toFloat()).coerceIn(0f, 1f) else 0f
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(d.counterpartyName, style = MaterialTheme.typography.titleMedium)
              Text(
                if (isPayable) strings.iOwe else strings.owedToMe,
                style = MaterialTheme.typography.labelMedium,
                color = if (isPayable) colors.expense else colors.income,
              )
            }
            Surface(shape = RoundedCornerShape(8.dp), color = if (d.isSettled) colors.incomeContainer else if (isPayable) colors.expenseContainer else colors.incomeContainer) {
              Text(
                if (d.isSettled) strings.settled else formatMoney(rem, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
                color = if (d.isSettled || !isPayable) colors.income else colors.expense,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
          Spacer(Modifier.height(8.dp))
          LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
            color = if (isPayable) colors.expense else colors.income,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )
          if (d.interestRateText.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("${strings.interestRate}: ${d.interestRateText}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          val isOverdue = !d.isSettled && d.dueDate != null && d.dueDate < System.currentTimeMillis()
          if (isOverdue || d.installmentCount > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
              buildString {
                if (isOverdue) append("OVERDUE • ")
                if (d.dueDate != null) append("Due ${DateUtils.formatShortDate(d.dueDate, state.isBn)}")
                if (d.installmentCount > 0) {
                  val per = d.principalMinor / d.installmentCount
                  append(" • ${d.installmentCount} ${strings.installmentsLabel} (~${formatMoney(per, cur, useBnDigits = state.useBnDigits)})")
                }
              },
              style = MaterialTheme.typography.labelSmall,
              color = if (isOverdue) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val payHist = state.debtPayments.filter { it.debtId == d.id }.take(3)
          if (payHist.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            payHist.forEach { ph ->
              Text(
                "${DateUtils.formatShortDate(ph.paidAt, state.isBn)}: ${formatMoney(ph.principalAmountMinor, cur, useBnDigits = state.useBnDigits)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (!d.isSettled) {
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = { payDebt = d }, modifier = Modifier.fillMaxWidth()) {
              Text(strings.recordPayment)
            }
          }
        }
      }
    }
  }

  if (showNewDebt) {
    var debtType by remember { mutableStateOf(DebtType.PAYABLE) }
    var name by remember { mutableStateOf("") }
    var principalText by remember { mutableStateOf("") }
    var interestText by remember { mutableStateOf("") }
    var instText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showNewDebt = false },
      title = { Text(strings.addDebt) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DebtType.entries.forEach { t ->
              FilterChip(selected = debtType == t, onClick = { debtType = t }, label = { Text(t.label(state.isBn)) })
            }
          }
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.counterparty) }, singleLine = true)
          OutlinedTextField(value = principalText, onValueChange = { principalText = it }, label = { Text("${strings.principal} (${state.baseCurrency.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          OutlinedTextField(value = interestText, onValueChange = { interestText = it }, label = { Text("${strings.interestRate} (${strings.optional})") }, singleLine = true)
          OutlinedTextField(value = instText, onValueChange = { instText = it }, label = { Text("${strings.installmentsLabel} (0=none)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
          OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(strings.notes) }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val p = MoneyMath.parseToMinorUnits(principalText, state.baseCurrency.decimalPlaces) ?: return@TextButton
          if (name.isNotBlank() && p > 0L) {
            vm.saveDebt(
              DebtEntity(
                debtType = debtType.name,
                counterpartyName = name.trim(),
                principalMinor = p,
                currencyId = state.baseCurrency.id,
                interestRateText = interestText.trim(),
                installmentCount = (instText.toIntOrNull() ?: 0).coerceAtLeast(0),
                notes = notes.trim(),
              )
            )
            showNewDebt = false
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showNewDebt = false }) { Text(strings.cancel) } },
    )
  }

  payDebt?.let { debt ->
    val cur = state.currencyMap[debt.currencyId] ?: state.baseCurrency
    var principalText by remember { mutableStateOf("") }
    var interestText by remember { mutableStateOf("") }
    var accId by remember { mutableStateOf(state.accounts.firstOrNull { it.isActive }?.id) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { payDebt = null },
      title = { Text("${strings.recordPayment}: ${debt.counterpartyName}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = principalText, onValueChange = { principalText = it }, label = { Text("${strings.principal} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          OutlinedTextField(value = interestText, onValueChange = { interestText = it }, label = { Text(strings.interestPaidOrReceived) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          if (state.accounts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(state.accounts.filter { it.isActive }) { a ->
                FilterChip(selected = accId == a.id, onClick = { accId = a.id }, label = { Text(a.name) })
              }
            }
          }
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val p = MoneyMath.parseToMinorUnits(principalText, cur.decimalPlaces) ?: 0L
          val i = MoneyMath.parseToMinorUnits(interestText, cur.decimalPlaces) ?: 0L
          vm.recordDebtPayment(debt.id, p, i, accId, note)
          payDebt = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { payDebt = null }) { Text(strings.cancel) } },
    )
  }
}

@Composable
private fun RecurringTab(state: MainUiState, vm: MainViewModel) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  var showDialog by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { showDialog = true },
        enabled = state.accounts.any { it.isActive },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_recurring_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(strings.addRecurring)
      }
    }
    if (state.recurringRules.isEmpty()) {
      item {
        EmptyStateView(
          icon = Icons.Rounded.Repeat,
          title = strings.noDataTitle,
          subtitle = if (state.isBn) "ভাড়া, বেতন বা বিলগুলোর নিয়মিত সময়সূচি তৈরি করুন।" else "Schedule recurring rent, bills, or salary with duplicate-proof occurrence keys.",
        )
      }
    } else {
      items(state.recurringRules, key = { it.id }) { rule ->
        val cur = state.currencyMap[rule.currencyId] ?: state.baseCurrency
        val recType = runCatching { RecurrenceType.valueOf(rule.recurrenceType).label(state.isBn) }.getOrDefault(rule.recurrenceType)
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(rule.title, style = MaterialTheme.typography.titleMedium)
              Text(
                "$recType • ${strings.dueDate}: ${DateUtils.formatShortDate(rule.nextDueDate, state.isBn)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              formatMoney(rule.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = if (rule.transactionType == TransactionType.INCOME.name) colors.income else colors.expense,
            )
          }
          val isMissed = rule.isActive && rule.nextDueDate < DateUtils.startOfDay(System.currentTimeMillis())
          if (isMissed) {
            Spacer(Modifier.height(4.dp))
            Text("Missed / Overdue — Post Now or Skip to catch up", style = MaterialTheme.typography.labelSmall, color = colors.expense)
          }
          val occHist = state.recurringOccurrences.filter { it.ruleId == rule.id }.take(2)
          if (occHist.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
              "Last: " + occHist.joinToString(", ") { "${it.status} (${DateUtils.formatShortDate(it.scheduledDate, state.isBn)})" },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(onClick = { vm.postRecurring(rule.id) }, modifier = Modifier.weight(1f), enabled = rule.isActive) {
              Text(strings.postNow)
            }
            OutlinedButton(onClick = { vm.skipRecurring(rule.id) }, modifier = Modifier.weight(1f), enabled = rule.isActive) {
              Text(strings.skipDue)
            }
            IconButton(onClick = { vm.saveRecurringRule(rule.copy(isActive = !rule.isActive)) }) {
              Icon(if (rule.isActive) Icons.Rounded.PauseCircleOutline else Icons.Rounded.PlayCircleOutline, contentDescription = if (rule.isActive) strings.pause else strings.resume)
            }
            IconButton(onClick = { vm.deleteRecurringRule(rule.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete)
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var recType by remember { mutableStateOf(RecurrenceType.MONTHLY) }
    var accId by remember { mutableStateOf(state.accounts.firstOrNull { it.isActive }?.id ?: "") }
    val acc = state.accountMap[accId]
    val cur = acc?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
    AlertDialog(
      onDismissRequest = { showDialog = false },
      title = { Text(strings.addRecurring) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
              FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label(state.isBn)) })
            }
          }
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.description) }, singleLine = true)
          OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("${strings.amount} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(RecurrenceType.entries.take(4)) { rt ->
              FilterChip(selected = recType == rt, onClick = { recType = rt }, label = { Text(rt.label(state.isBn)) })
            }
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.accounts.filter { it.isActive }) { a ->
              FilterChip(selected = accId == a.id, onClick = { accId = a.id }, label = { Text(a.name) })
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val amt = MoneyMath.parseToMinorUnits(amountText, cur.decimalPlaces) ?: return@TextButton
          if (title.isNotBlank() && accId.isNotBlank() && amt > 0L) {
            val now = System.currentTimeMillis()
            vm.saveRecurringRule(
              RecurringRuleEntity(
                title = title.trim(),
                transactionType = type.name,
                amountMinor = amt,
                currencyId = cur.id,
                accountId = accId,
                recurrenceType = recType.name,
                startDate = now,
                nextDueDate = now,
              )
            )
            showDialog = false
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showDialog = false }) { Text(strings.cancel) } },
    )
  }
}

@Composable
private fun CalendarTab(state: MainUiState, vm: MainViewModel, onQuickAddForDate: (Long) -> Unit) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  val nowCal = remember { Calendar.getInstance() }
  var year by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
  var month by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
  var selectedDay by remember { mutableIntStateOf(nowCal.get(Calendar.DAY_OF_MONTH)) }
  var showAddEvent by remember { mutableStateOf(false) }

  val daysInMonth = remember(year, month) { DateUtils.daysInMonth(year, month) }
  val startOffset = remember(year, month) { DateUtils.firstWeekdayOffset(year, month) }
  val txByDay = remember(state.transactions) { state.transactions.groupBy { DateUtils.dayKey(it.transactionDate) } }
  val rulesByDay = remember(state.recurringRules) { state.recurringRules.filter { it.isActive }.groupBy { DateUtils.dayKey(it.nextDueDate) } }
  val debtsByDay = remember(state.debts) { state.debts.filter { !it.isSettled && it.dueDate != null }.groupBy { DateUtils.dayKey(it.dueDate!!) } }
  val eventsByDay = remember(state.financialEvents) { state.financialEvents.groupBy { DateUtils.dayKey(it.eventDate) } }
  val selectedDateMillis = remember(year, month, selectedDay) { DateUtils.dayMillis(year, month, selectedDay) }
  val selectedKey = remember(selectedDateMillis) { DateUtils.dayKey(selectedDateMillis) }
  val dayTxs = txByDay[selectedKey].orEmpty()
  val dayRules = rulesByDay[selectedKey].orEmpty()
  val dayDebts = debtsByDay[selectedKey].orEmpty()
  val dayEvents = eventsByDay[selectedKey].orEmpty()
  val dayIncome = dayTxs.filter { it.transactionType == TransactionType.INCOME.name }.sumOf { it.baseAmountMinor }
  val dayExpense = dayTxs.filter { it.transactionType == TransactionType.EXPENSE.name }.sumOf { it.baseAmountMinor }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      MiuiCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = {
            if (month == 0) { month = 11; year-- } else month--
            selectedDay = 1
          }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month") }
          Text(DateUtils.formatMonthYear(year, month, state.isBn), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          IconButton(onClick = {
            if (month == 11) { month = 0; year++ } else month++
            selectedDay = 1
          }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month") }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
          val headers = if (state.isBn) listOf("র", "সো", "ম", "বু", "বৃ", "শু", "শ") else listOf("S", "M", "T", "W", "T", "F", "S")
          headers.forEach { h ->
            Text(h, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
          }
        }
        Spacer(Modifier.height(6.dp))
        val totalCells = startOffset + daysInMonth
        val rows = (totalCells + 6) / 7
        for (r in 0 until rows) {
          Row(modifier = Modifier.fillMaxWidth()) {
            for (c in 0 until 7) {
              val cellIdx = r * 7 + c
              val dayNum = cellIdx - startOffset + 1
              if (dayNum in 1..daysInMonth) {
                val key = DateUtils.dayKey(DateUtils.dayMillis(year, month, dayNum))
                val hasTx = txByDay.containsKey(key)
                val hasDue = rulesByDay.containsKey(key) || debtsByDay.containsKey(key)
                val hasEvent = eventsByDay.containsKey(key)
                val isSel = dayNum == selectedDay
                Column(
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { selectedDay = dayNum },
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Text(
                    if (state.useBnDigits) MoneyMath.toBengaliDigits("$dayNum") else "$dayNum",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (hasTx) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.income))
                    if (hasDue) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.warning))
                    if (hasEvent) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.transfer))
                  }
                }
              } else {
                Spacer(Modifier.weight(1f))
              }
            }
          }
        }
      }
    }

    // Daily summary + Quick Add actions
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
          "+${formatMoney(dayIncome, state.baseCurrency, useBnDigits = state.useBnDigits)}  -${formatMoney(dayExpense, state.baseCurrency, useBnDigits = state.useBnDigits)}",
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { showAddEvent = true }) { Text(strings.addEvent) }
        FilledTonalButton(onClick = { onQuickAddForDate(selectedDateMillis) }) { Text("+ Tx") }
      }
    }

    if (dayTxs.isEmpty() && dayRules.isEmpty() && dayDebts.isEmpty() && dayEvents.isEmpty()) {
      item {
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Text(strings.calendarEmptyDay, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    } else {
      items(dayEvents, key = { "ev_${it.id}" }) { ev ->
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.transferContainer.copy(alpha = 0.5f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("• ${ev.title} (${ev.eventType})", style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { vm.deleteFinancialEvent(ev.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
      items(dayDebts, key = { "debt_${it.id}" }) { d ->
        val cur = state.currencyMap[d.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.expenseContainer.copy(alpha = 0.45f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Due: ${d.counterpartyName}", style = MaterialTheme.typography.titleSmall)
            Text(formatMoney((d.principalMinor - d.paidMinor).coerceAtLeast(0L), cur, useBnDigits = state.useBnDigits), style = MaterialTheme.typography.labelLarge, color = colors.expense)
          }
        }
      }
      items(dayRules, key = { "rule_${it.id}" }) { rule ->
        val cur = state.currencyMap[rule.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.warningContainer.copy(alpha = 0.5f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("⟳ ${rule.title}", style = MaterialTheme.typography.titleSmall)
            Text(formatMoney(rule.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits), style = MaterialTheme.typography.labelLarge, color = colors.warning)
          }
        }
      }
      items(dayTxs, key = { "tx_${it.id}" }) { tx ->
        val cur = state.currencyMap[tx.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tx.description.ifBlank { tx.transactionType }, style = MaterialTheme.typography.titleSmall)
            Text(
              formatMoney(tx.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
              style = MaterialTheme.typography.labelLarge,
              color = if (tx.transactionType == "INCOME") colors.income else colors.expense,
            )
          }
        }
      }
    }
  }

  if (showAddEvent) {
    var title by remember { mutableStateOf("") }
    var evType by remember { mutableStateOf("EVENT") }
    AlertDialog(
      onDismissRequest = { showAddEvent = false },
      title = { Text(strings.addEvent) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.description) }, singleLine = true)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("EVENT", "BILL", "MILESTONE", "TAX")) { t ->
              FilterChip(selected = evType == t, onClick = { evType = t }, label = { Text(t) })
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (title.isNotBlank()) {
            vm.saveFinancialEvent(FinancialEventEntity(title = title.trim(), eventType = evType, eventDate = selectedDateMillis))
            showAddEvent = false
          }
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showAddEvent = false }) { Text(strings.cancel) } },
    )
  }
}
