package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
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
  var pendingDeleteBudget by remember { mutableStateOf<BudgetEntity?>(null) }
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
          multiCats.isNotEmpty() -> if (state.isBn) "${multiCats.size} টি খাত" else "${multiCats.size} categories"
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
              Text(bs.budget.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(
                buildString {
                  append(runCatching { BudgetPeriod.valueOf(bs.budget.period).label(state.isBn) }.getOrDefault(bs.budget.period))
                  if (catLabel != null) append(" • $catLabel")
                  if (bs.budget.rolloverEnabled) append(if (state.isBn) " • রোলওভার" else " • Rollover")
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
            IconButton(onClick = { pendingDeleteBudget = bs.budget }) {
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
    var currencyId by remember(existing?.id) { mutableStateOf(existing?.currencyId ?: state.baseCurrency.id) }
    val budgetCur = state.currencyMap[currencyId] ?: state.baseCurrency
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var limitText by remember(existing?.id) {
      mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.limitMinor, budgetCur.decimalPlaces) } ?: "")
    }
    var thresholdText by remember(existing?.id) { mutableStateOf((existing?.warningThreshold ?: 80).toString()) }
    var period by remember(existing?.id) {
      mutableStateOf(runCatching { BudgetPeriod.valueOf(existing?.period ?: "MONTHLY") }.getOrDefault(BudgetPeriod.MONTHLY))
    }
    var rollover by remember(existing?.id) { mutableStateOf(existing?.rolloverEnabled ?: false) }
    var carryText by remember(existing?.id) {
      mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.rolloverCarryMinor, budgetCur.decimalPlaces) } ?: "")
    }
    val initialCats = existing?.let { b -> state.budgetCategories[b.id] ?: setOfNotNull(b.categoryId) } ?: emptySet()
    var selectedCatIds by remember(existing?.id) { mutableStateOf(initialCats) }
    var errorMsg by remember(existing?.id) { mutableStateOf<String?>(null) }
    val expCats = remember(state.categories) { state.categories.filter { it.parentId == null && it.type == "EXPENSE" && it.isActive } }

    AlertDialog(
      onDismissRequest = { showDialog = false; editingBudget = null },
      title = { Text(if (existing != null) strings.edit else strings.addBudget) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(value = name, onValueChange = { name = it; errorMsg = null }, label = { Text(if (state.isBn) "নাম" else "Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          if (state.currencies.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(state.currencies) { c ->
                FilterChip(
                  selected = currencyId == c.id,
                  onClick = { currencyId = c.id; errorMsg = null },
                  label = { Text("${c.symbol} ${c.code}") },
                )
              }
            }
          }
          OutlinedTextField(value = limitText, onValueChange = { limitText = it; errorMsg = null }, label = { Text("${strings.budgetLimit} (${budgetCur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = thresholdText, onValueChange = { thresholdText = it; errorMsg = null }, label = { Text("${strings.warningThreshold} (10–100%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(strings.rolloverLabel, style = MaterialTheme.typography.bodySmall)
            Switch(checked = rollover, onCheckedChange = { rollover = it; errorMsg = null })
          }
          if (rollover) {
            OutlinedTextField(value = carryText, onValueChange = { carryText = it; errorMsg = null }, label = { Text(if (state.isBn) "পূর্বের জের (${budgetCur.symbol})" else "Carryover (${budgetCur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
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
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (name.isBlank()) {
            errorMsg = if (state.isBn) "বাজেটের নাম লিখুন" else "Enter a budget name"
            return@TextButton
          }
          val lim = MoneyMath.parseToMinorUnits(
            limitText,
            budgetCur.decimalPlaces,
            budgetCur.decimalSeparator,
            budgetCur.thousandSeparator,
          )
          if (lim == null || lim <= 0L) {
            errorMsg = if (state.isBn) "০-এর বেশি সঠিক সীমা লিখুন" else "Enter a valid positive limit"
            return@TextButton
          }
          val parsedThresh = thresholdText.trim().toIntOrNull()
          if (parsedThresh == null || parsedThresh !in 10..100) {
            errorMsg = if (state.isBn) "সতর্কতা সীমা ১০ থেকে ১০০ এর মধ্যে দিন" else "Enter warning threshold between 10 and 100"
            return@TextButton
          }
          val carry = if (rollover && carryText.isNotBlank()) {
            val parsedCarry = MoneyMath.parseToMinorUnits(
              carryText,
              budgetCur.decimalPlaces,
              budgetCur.decimalSeparator,
              budgetCur.thousandSeparator,
            )
            if (parsedCarry == null) {
              errorMsg = if (state.isBn) "সঠিক পূর্বের জের লিখুন (০ বা তার বেশি)" else "Enter a valid non-negative carryover amount"
              return@TextButton
            }
            parsedCarry
          } else 0L
          val base = existing ?: BudgetEntity(name = "", limitMinor = lim, currencyId = budgetCur.id)
          vm.saveBudget(
            base.copy(
              name = name.trim(),
              limitMinor = lim,
              currencyId = budgetCur.id,
              period = period.name,
              categoryId = selectedCatIds.singleOrNull(),
              warningThreshold = parsedThresh,
              rolloverEnabled = rollover,
              rolloverCarryMinor = carry,
            ),
            categoryIds = selectedCatIds.toList(),
          )
          showDialog = false
          editingBudget = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showDialog = false; editingBudget = null }) { Text(strings.cancel) } },
    )
  }

  pendingDeleteBudget?.let { b ->
    AlertDialog(
      onDismissRequest = { pendingDeleteBudget = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${b.name}\" বাজেটটি মুছে ফেলতে চান?"
          else "Delete budget \"${b.name}\"?",
        )
      },
      confirmButton = {
        TextButton(
          onClick = { vm.deleteBudget(b.id); pendingDeleteBudget = null },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteBudget = null }) { Text(strings.cancel) }
      },
    )
  }
}

@Composable
private fun SavingsTab(state: MainUiState, vm: MainViewModel) {
  val strings = LocalStrings.current
  val colors = FinanceTheme.colors
  var showNewGoal by remember { mutableStateOf(false) }
  var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
  var contribGoal by remember { mutableStateOf<Pair<SavingsGoalEntity, Boolean>?>(null) }
  var pendingArchiveGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
  var pendingDeleteGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { editingGoal = null; showNewGoal = true },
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
            Text(
              goal.name + if (goal.isArchived) " (${strings.archived})" else "",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(shape = RoundedCornerShape(8.dp), color = colors.savingsContainer) {
                Text(
                  if (goal.isCompleted) strings.completed else "$pct%",
                  color = colors.savings,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
              IconButton(onClick = { editingGoal = goal; showNewGoal = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = strings.edit, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = {
                if (!goal.isArchived) pendingArchiveGoal = goal
                else vm.saveGoal(goal.copy(isArchived = false))
              }) {
                Icon(if (goal.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, contentDescription = strings.archived, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { pendingDeleteGoal = goal }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = colors.expense, modifier = Modifier.size(18.dp))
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
                "${DateUtils.formatShortDate(c.contributedAt, state.isBn)}: ${formatMoney(c.signedAmountMinor, cur, masked = state.settings.hideBalances, showSign = true, useBnDigits = state.useBnDigits)}" + if (c.note.isNotBlank()) " (${c.note})" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { contribGoal = goal to false }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
              Text(strings.contribute, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = { contribGoal = goal to true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
              Text(strings.withdraw, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }

  pendingArchiveGoal?.let { goal ->
    AlertDialog(
      onDismissRequest = { pendingArchiveGoal = null },
      title = { Text(if (state.isBn) "লক্ষ্য আর্কাইভ করবেন?" else "Archive goal?") },
      text = {
        Text(
          if (state.isBn) "\"${goal.name}\" আর্কাইভ হিসেবে চিহ্নিত হবে। পরে পুনরুদ্ধার করা যাবে।"
          else "Archive \"${goal.name}\"? You can unarchive it anytime."
        )
      },
      confirmButton = {
        TextButton(onClick = {
          vm.saveGoal(goal.copy(isArchived = true))
          pendingArchiveGoal = null
        }) { Text(if (state.isBn) "আর্কাইভ" else "Archive") }
      },
      dismissButton = {
        TextButton(onClick = { pendingArchiveGoal = null }) { Text(strings.cancel) }
      },
    )
  }

  pendingDeleteGoal?.let { goal ->
    AlertDialog(
      onDismissRequest = { pendingDeleteGoal = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${goal.name}\" সঞ্চয় লক্ষ্যটি স্থায়ীভাবে মুছে ফেলতে চান?"
          else "Permanently delete savings goal \"${goal.name}\"?"
        )
      },
      confirmButton = {
        TextButton(
          onClick = { vm.deleteGoal(goal.id); pendingDeleteGoal = null },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteGoal = null }) { Text(strings.cancel) }
      },
    )
  }

  if (showNewGoal) {
    val existing = editingGoal
    val goalCur = existing?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var targetText by remember(existing?.id) {
      mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.targetMinor, goalCur.decimalPlaces) } ?: "")
    }
    var desc by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var errorMsg by remember(existing?.id) { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { showNewGoal = false; editingGoal = null },
      title = { Text(if (existing != null) strings.edit else strings.addGoal) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(value = name, onValueChange = { name = it; errorMsg = null }, label = { Text(if (state.isBn) "লক্ষ্যের নাম" else "Goal Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = targetText, onValueChange = { targetText = it; errorMsg = null }, label = { Text("${strings.targetAmount} (${goalCur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.description) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (name.isBlank()) {
            errorMsg = if (state.isBn) "লক্ষ্যের নাম লিখুন" else "Enter a goal name"
            return@TextButton
          }
          val tgt = MoneyMath.parseToMinorUnits(
            targetText,
            goalCur.decimalPlaces,
            goalCur.decimalSeparator,
            goalCur.thousandSeparator,
          )
          if (tgt == null || tgt <= 0L) {
            errorMsg = if (state.isBn) "০-এর বেশি লক্ষ্য পরিমাণ লিখুন" else "Enter a valid positive target"
            return@TextButton
          }
          val base = existing ?: SavingsGoalEntity(name = "", targetMinor = tgt, currencyId = goalCur.id)
          vm.saveGoal(
            base.copy(
              name = name.trim(),
              targetMinor = tgt,
              description = desc.trim(),
              isCompleted = base.currentMinor >= tgt,
            ),
          )
          showNewGoal = false
          editingGoal = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showNewGoal = false; editingGoal = null }) { Text(strings.cancel) } },
    )
  }

  contribGoal?.let { (goal, isWithdraw) ->
    var amtText by remember(goal.id, isWithdraw) { mutableStateOf("") }
    var note by remember(goal.id, isWithdraw) { mutableStateOf("") }
    var errorMsg by remember(goal.id, isWithdraw) { mutableStateOf<String?>(null) }
    val cur = state.currencyMap[goal.currencyId] ?: state.baseCurrency
    AlertDialog(
      onDismissRequest = { contribGoal = null },
      title = { Text("${if (isWithdraw) strings.withdraw else strings.contribute}: ${goal.name}") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(value = amtText, onValueChange = { amtText = it; errorMsg = null }, label = { Text("${strings.amount} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val amt = MoneyMath.parseToMinorUnits(
            amtText,
            cur.decimalPlaces,
            cur.decimalSeparator,
            cur.thousandSeparator,
          )
          if (amt == null || amt <= 0L) {
            errorMsg = if (state.isBn) "০-এর বেশি সঠিক পরিমাণ লিখুন" else "Enter a valid positive amount"
            return@TextButton
          }
          if (isWithdraw && amt > goal.currentMinor) {
            errorMsg = if (state.isBn) "উত্তোলন বর্তমান সঞ্চয়ের চেয়ে বেশি হতে পারবে না" else "Withdrawal cannot exceed saved balance"
            return@TextButton
          }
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
  var editingDebt by remember { mutableStateOf<DebtEntity?>(null) }
  var pendingDeleteDebt by remember { mutableStateOf<DebtEntity?>(null) }
  var payDebt by remember { mutableStateOf<DebtEntity?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      FilledTonalButton(
        onClick = { editingDebt = null; showNewDebt = true },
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
              Text(d.counterpartyName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            IconButton(onClick = { editingDebt = d; showNewDebt = true }) {
              Icon(Icons.Rounded.Edit, contentDescription = strings.edit, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { pendingDeleteDebt = d }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = colors.expense, modifier = Modifier.size(18.dp))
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
          val isOverdue = !d.isSettled && d.dueDate != null && DateUtils.endOfDay(d.dueDate) < System.currentTimeMillis()
          if (isOverdue || d.installmentCount > 0 || d.dueDate != null) {
            Spacer(Modifier.height(4.dp))
            Text(
              buildString {
                if (isOverdue) append(if (state.isBn) "মেয়াদোত্তীর্ণ • " else "OVERDUE • ")
                if (d.dueDate != null) append((if (state.isBn) "নির্ধারিত: " else "Due ") + DateUtils.formatShortDate(d.dueDate, state.isBn))
                if (d.installmentCount > 0) {
                  val per = d.principalMinor / d.installmentCount
                  if (isNotEmpty()) append(" • ")
                  append("${d.installmentCount} ${strings.installmentsLabel} (~${formatMoney(per, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)})")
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
                "${DateUtils.formatShortDate(ph.paidAt, state.isBn)}: ${formatMoney(ph.principalAmountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (!d.isSettled) {
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = { payDebt = d }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
              Text(strings.recordPayment)
            }
          }
        }
      }
    }
  }

  pendingDeleteDebt?.let { d ->
    AlertDialog(
      onDismissRequest = { pendingDeleteDebt = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${d.counterpartyName}\" এর ঋণ রেকর্ডটি স্থায়ীভাবে মুছে ফেলতে চান?"
          else "Permanently delete debt record for \"${d.counterpartyName}\"?"
        )
      },
      confirmButton = {
        TextButton(
          onClick = { vm.deleteDebt(d.id); pendingDeleteDebt = null },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteDebt = null }) { Text(strings.cancel) }
      },
    )
  }

  if (showNewDebt) {
    val existing = editingDebt
    val debtCur = existing?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
    var debtType by remember(existing?.id) { mutableStateOf(runCatching { DebtType.valueOf(existing?.debtType ?: DebtType.PAYABLE.name) }.getOrDefault(DebtType.PAYABLE)) }
    var name by remember(existing?.id) { mutableStateOf(existing?.counterpartyName ?: "") }
    var principalText by remember(existing?.id) { mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.principalMinor, debtCur.decimalPlaces) } ?: "") }
    var interestText by remember(existing?.id) { mutableStateOf(existing?.interestRateText ?: "") }
    var instText by remember(existing?.id) { mutableStateOf(existing?.installmentCount?.takeIf { it > 0 }?.toString() ?: "") }
    var dueDate by remember(existing?.id) { mutableStateOf(existing?.dueDate) }
    var reminderEnabled by remember(existing?.id) { mutableStateOf(existing?.reminderEnabled ?: true) }
    var showDueDatePicker by remember(existing?.id) { mutableStateOf(false) }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var errorMsg by remember(existing?.id) { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { showNewDebt = false; editingDebt = null },
      title = { Text(if (existing != null) strings.edit else strings.addDebt) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DebtType.entries.forEach { t ->
              FilterChip(selected = debtType == t, onClick = { debtType = t }, label = { Text(t.label(state.isBn)) })
            }
          }
          OutlinedTextField(value = name, onValueChange = { name = it; errorMsg = null }, label = { Text(strings.counterparty) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = principalText, onValueChange = { principalText = it; errorMsg = null }, label = { Text("${strings.principal} (${debtCur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = interestText, onValueChange = { interestText = it }, label = { Text("${strings.interestRate} (${strings.optional})") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = instText, onValueChange = { instText = it }, label = { Text("${strings.installmentsLabel} (${if (state.isBn) "০=নেই" else "0=none"})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedButton(
              onClick = { showDueDatePicker = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                dueDate?.let { "${strings.dueDate}: ${DateUtils.formatShortDate(it, state.isBn)}" }
                  ?: "${strings.dueDate} (${strings.optional})",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (dueDate != null) {
              IconButton(onClick = { dueDate = null }) {
                Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(if (state.isBn) "মেয়াদের রিমাইন্ডার" else "Due date reminder", style = MaterialTheme.typography.bodySmall)
            Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
          }
          OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(strings.notes) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (name.isBlank()) {
            errorMsg = if (state.isBn) "ব্যক্তি বা প্রতিষ্ঠানের নাম লিখুন" else "Enter a counterparty name"
            return@TextButton
          }
          val p = MoneyMath.parseToMinorUnits(
            principalText,
            debtCur.decimalPlaces,
            debtCur.decimalSeparator,
            debtCur.thousandSeparator,
          )
          if (p == null || p <= 0L) {
            errorMsg = if (state.isBn) "০-এর বেশি মূলধন লিখুন" else "Enter a valid positive principal"
            return@TextButton
          }
          val base = existing ?: DebtEntity(debtType = debtType.name, counterpartyName = "", principalMinor = p, currencyId = debtCur.id)
          vm.saveDebt(
            base.copy(
              debtType = debtType.name,
              counterpartyName = name.trim(),
              principalMinor = p,
              currencyId = debtCur.id,
              interestRateText = interestText.trim(),
              installmentCount = (instText.toIntOrNull() ?: 0).coerceAtLeast(0),
              dueDate = dueDate,
              reminderEnabled = reminderEnabled,
              notes = notes.trim(),
              isSettled = base.paidMinor >= p,
            )
          )
          showNewDebt = false
          editingDebt = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showNewDebt = false; editingDebt = null }) { Text(strings.cancel) } },
    )
    if (showDueDatePicker) {
      @OptIn(ExperimentalMaterial3Api::class)
      val dpState = rememberDatePickerState(
        initialSelectedDateMillis = DateUtils.localMillisToUtcDatePickerMillis(dueDate ?: System.currentTimeMillis()),
      )
      @OptIn(ExperimentalMaterial3Api::class)
      DatePickerDialog(
        onDismissRequest = { showDueDatePicker = false },
        confirmButton = {
          TextButton(onClick = {
            dpState.selectedDateMillis?.let { chosen ->
              dueDate = DateUtils.utcDateMillisToLocalStartOfDay(chosen)
            }
            showDueDatePicker = false
          }) { Text(strings.confirm) }
        },
        dismissButton = { TextButton(onClick = { showDueDatePicker = false }) { Text(strings.cancel) } },
      ) {
        @OptIn(ExperimentalMaterial3Api::class)
        DatePicker(state = dpState)
      }
    }
  }

  payDebt?.let { debt ->
    val cur = state.currencyMap[debt.currencyId] ?: state.baseCurrency
    var principalText by remember { mutableStateOf("") }
    var interestText by remember { mutableStateOf("") }
    var accId by remember { mutableStateOf(state.accounts.firstOrNull { it.isActive }?.id) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { payDebt = null },
      title = { Text("${strings.recordPayment}: ${debt.counterpartyName}") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(value = principalText, onValueChange = { principalText = it; errorMsg = null }, label = { Text("${strings.principal} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = interestText, onValueChange = { interestText = it; errorMsg = null }, label = { Text(strings.interestPaidOrReceived) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          if (state.accounts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(state.accounts.filter { it.isActive }) { a ->
                FilterChip(selected = accId == a.id, onClick = { accId = a.id }, label = { Text(a.name) })
              }
            }
          }
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.notes) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val p = if (principalText.isBlank()) 0L else (MoneyMath.parseToMinorUnits(principalText, cur.decimalPlaces, cur.decimalSeparator, cur.thousandSeparator) ?: -1L)
          val i = if (interestText.isBlank()) 0L else (MoneyMath.parseToMinorUnits(interestText, cur.decimalPlaces, cur.decimalSeparator, cur.thousandSeparator) ?: -1L)
          if (p < 0L || i < 0L) {
            errorMsg = if (state.isBn) "সঠিক সংখ্যা লিখুন" else "Enter valid numeric amounts"
            return@TextButton
          }
          if (p <= 0L && i <= 0L) {
            errorMsg = if (state.isBn) "মূলধন বা সুদের পরিমাণ লিখুন" else "Enter a principal or interest amount"
            return@TextButton
          }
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
  var editingRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
  var pendingDeleteRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
  val hasActiveAccounts = state.accounts.any { it.isActive }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalButton(
          onClick = { editingRule = null; showDialog = true },
          enabled = hasActiveAccounts,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_recurring_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text(strings.addRecurring)
        }
        if (!hasActiveAccounts) {
          Text(
            text = strings.createAccountFirst,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
          )
        }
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
              Text(rule.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text(
              if (state.isBn) "বাকি / মেয়াদোত্তীর্ণ — সমন্বয় করতে এখন যুক্ত করুন বা এড়িয়ে যান"
              else "Missed / Overdue — Post Now or Skip to catch up",
              style = MaterialTheme.typography.labelSmall,
              color = colors.expense,
            )
          }
          val occHist = state.recurringOccurrences.filter { it.ruleId == rule.id }.take(2)
          if (occHist.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
              (if (state.isBn) "সর্বশেষ: " else "Last: ") +
                occHist.joinToString(", ") { occ ->
                  val statusText = when (occ.status) {
                    "POSTED" -> if (state.isBn) "যুক্ত" else "Posted"
                    "SKIPPED" -> if (state.isBn) "এড়ানো" else "Skipped"
                    else -> occ.status
                  }
                  "$statusText (${DateUtils.formatShortDate(occ.scheduledDate, state.isBn)})"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
              onClick = { vm.postRecurring(rule.id) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              enabled = rule.isActive,
            ) {
              Text(strings.postNow, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = { vm.skipRecurring(rule.id) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              enabled = rule.isActive,
            ) {
              Text(strings.skipDue, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
          Spacer(Modifier.height(4.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = { editingRule = rule; showDialog = true }) {
              Icon(Icons.Rounded.Edit, contentDescription = strings.edit, modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = { vm.saveRecurringRule(rule.copy(isActive = !rule.isActive)) }) {
              Icon(
                if (rule.isActive) Icons.Rounded.PauseCircleOutline else Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(if (rule.isActive) strings.pause else strings.resume)
            }
            IconButton(onClick = { pendingDeleteRule = rule }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = colors.expense)
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    val existing = editingRule
    val existingCur = existing?.let { state.currencyMap[it.currencyId] } ?: state.baseCurrency
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var amountText by remember(existing?.id) { mutableStateOf(existing?.let { MoneyMath.minorToEditableString(it.amountMinor, existingCur.decimalPlaces) } ?: "") }
    var type by remember(existing?.id) { mutableStateOf(runCatching { TransactionType.valueOf(existing?.transactionType ?: TransactionType.EXPENSE.name) }.getOrDefault(TransactionType.EXPENSE)) }
    var recType by remember(existing?.id) { mutableStateOf(runCatching { RecurrenceType.valueOf(existing?.recurrenceType ?: RecurrenceType.MONTHLY.name) }.getOrDefault(RecurrenceType.MONTHLY)) }
    var intervalDaysText by remember(existing?.id) { mutableStateOf((existing?.intervalDays ?: 7).coerceAtLeast(1).toString()) }
    var nextDueMillis by remember(existing?.id) { mutableStateOf(existing?.nextDueDate ?: System.currentTimeMillis()) }
    var showDuePicker by remember(existing?.id) { mutableStateOf(false) }
    var accId by remember(existing?.id) { mutableStateOf(existing?.accountId ?: state.accounts.firstOrNull { it.isActive }?.id ?: "") }
    var errorMsg by remember(existing?.id) { mutableStateOf<String?>(null) }
    val acc = state.accountMap[accId]
    val cur = acc?.let { state.currencyMap[it.currencyId] } ?: existingCur
    AlertDialog(
      onDismissRequest = { showDialog = false; editingRule = null },
      title = { Text(if (existing != null) strings.edit else strings.addRecurring) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(TransactionType.EXPENSE, TransactionType.INCOME).forEach { t ->
              FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label(state.isBn)) })
            }
          }
          OutlinedTextField(value = title, onValueChange = { title = it; errorMsg = null }, label = { Text(strings.description) }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = amountText, onValueChange = { amountText = it; errorMsg = null }, label = { Text("${strings.amount} (${cur.symbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(RecurrenceType.entries) { rt ->
              FilterChip(selected = recType == rt, onClick = { recType = rt; errorMsg = null }, label = { Text(rt.label(state.isBn)) })
            }
          }
          if (recType == RecurrenceType.CUSTOM_DAYS) {
            OutlinedTextField(
              value = intervalDaysText,
              onValueChange = { intervalDaysText = it; errorMsg = null },
              label = { Text(if (state.isBn) "প্রতি কত দিন পরপর" else "Repeat every (days)") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          OutlinedButton(
            onClick = { showDuePicker = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("${strings.dueDate}: ${DateUtils.formatShortDate(nextDueMillis, state.isBn)}", maxLines = 1)
          }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.accounts.filter { it.isActive }) { a ->
              FilterChip(selected = accId == a.id, onClick = { accId = a.id; errorMsg = null }, label = { Text(a.name) })
            }
          }
          errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (title.isBlank()) {
            errorMsg = if (state.isBn) "বিবরণ লিখুন" else "Enter a description"
            return@TextButton
          }
          if (accId.isBlank()) {
            errorMsg = strings.createAccountFirst
            return@TextButton
          }
          val amt = MoneyMath.parseToMinorUnits(
            amountText,
            cur.decimalPlaces,
            cur.decimalSeparator,
            cur.thousandSeparator,
          )
          if (amt == null || amt <= 0L) {
            errorMsg = if (state.isBn) "০-এর বেশি সঠিক পরিমাণ লিখুন" else "Enter a valid positive amount"
            return@TextButton
          }
          val intervalDays = if (recType == RecurrenceType.CUSTOM_DAYS) {
            val parsedDays = intervalDaysText.trim().toIntOrNull()
            if (parsedDays == null || parsedDays < 1) {
              errorMsg = if (state.isBn) "অন্তত ১ দিন লিখুন" else "Enter at least 1 day"
              return@TextButton
            }
            parsedDays
          } else {
            existing?.intervalDays ?: 1
          }
          val base = existing ?: RecurringRuleEntity(
            title = "",
            transactionType = type.name,
            amountMinor = amt,
            currencyId = cur.id,
            accountId = accId,
            recurrenceType = recType.name,
            intervalDays = intervalDays,
            startDate = nextDueMillis,
            nextDueDate = nextDueMillis,
          )
          vm.saveRecurringRule(
            base.copy(
              title = title.trim(),
              transactionType = type.name,
              amountMinor = amt,
              currencyId = cur.id,
              accountId = accId,
              recurrenceType = recType.name,
              intervalDays = intervalDays,
              nextDueDate = nextDueMillis,
            )
          )
          showDialog = false
          editingRule = null
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showDialog = false; editingRule = null }) { Text(strings.cancel) } },
    )
    if (showDuePicker) {
      @OptIn(ExperimentalMaterial3Api::class)
      val dpState = rememberDatePickerState(
        initialSelectedDateMillis = DateUtils.localMillisToUtcDatePickerMillis(nextDueMillis),
      )
      @OptIn(ExperimentalMaterial3Api::class)
      DatePickerDialog(
        onDismissRequest = { showDuePicker = false },
        confirmButton = {
          TextButton(onClick = {
            dpState.selectedDateMillis?.let { chosen ->
              nextDueMillis = DateUtils.utcDateMillisToLocalStartOfDay(chosen)
            }
            showDuePicker = false
          }) { Text(strings.confirm) }
        },
        dismissButton = { TextButton(onClick = { showDuePicker = false }) { Text(strings.cancel) } },
      ) {
        @OptIn(ExperimentalMaterial3Api::class)
        DatePicker(state = dpState)
      }
    }
  }

  pendingDeleteRule?.let { rule ->
    AlertDialog(
      onDismissRequest = { pendingDeleteRule = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${rule.title}\" নিয়মিত বিলটি মুছে ফেলতে চান?"
          else "Delete recurring bill \"${rule.title}\"?",
        )
      },
      confirmButton = {
        TextButton(
          onClick = { vm.deleteRecurringRule(rule.id); pendingDeleteRule = null },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteRule = null }) { Text(strings.cancel) }
      },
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
  var pendingDeleteEvent by remember { mutableStateOf<FinancialEventEntity?>(null) }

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
          }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = if (state.isBn) "আগের মাস" else "Previous month") }
          Text(DateUtils.formatMonthYear(year, month, state.isBn), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          IconButton(onClick = {
            if (month == 11) { month = 0; year++ } else month++
            selectedDay = 1
          }) { Icon(Icons.Rounded.ChevronRight, contentDescription = if (state.isBn) "পরের মাস" else "Next month") }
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
        OutlinedButton(onClick = { showAddEvent = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(strings.addEvent, maxLines = 1) }
        FilledTonalButton(onClick = { onQuickAddForDate(selectedDateMillis) }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text(if (state.isBn) "+ লেনদেন" else "+ Tx", maxLines = 1)
        }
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
        val evTypeLabel = localizedEventType(ev.eventType, state.isBn)
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.transferContainer.copy(alpha = 0.5f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              "• ${ev.title} ($evTypeLabel)",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { pendingDeleteEvent = ev }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
      items(dayDebts, key = { "debt_${it.id}" }) { d ->
        val cur = state.currencyMap[d.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.expenseContainer.copy(alpha = 0.45f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              if (state.isBn) "বাকি: ${d.counterpartyName}" else "Due: ${d.counterpartyName}",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(formatMoney((d.principalMinor - d.paidMinor).coerceAtLeast(0L), cur, useBnDigits = state.useBnDigits), style = MaterialTheme.typography.labelLarge, color = colors.expense, maxLines = 1)
          }
        }
      }
      items(dayRules, key = { "rule_${it.id}" }) { rule ->
        val cur = state.currencyMap[rule.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.warningContainer.copy(alpha = 0.5f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              "⟳ ${rule.title}",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(formatMoney(rule.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits), style = MaterialTheme.typography.labelLarge, color = colors.warning, maxLines = 1)
          }
        }
      }
      items(dayTxs, key = { "tx_${it.id}" }) { tx ->
        val cur = state.currencyMap[tx.currencyId] ?: state.baseCurrency
        MiuiCard(modifier = Modifier.fillMaxWidth()) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              tx.description.ifBlank { tx.transactionType },
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Text(
              formatMoney(tx.amountMinor, cur, masked = state.settings.hideBalances, useBnDigits = state.useBnDigits),
              style = MaterialTheme.typography.labelLarge,
              color = if (tx.transactionType == "INCOME") colors.income else colors.expense,
              maxLines = 1,
            )
          }
        }
      }
    }
  }

  if (showAddEvent) {
    var title by remember { mutableStateOf("") }
    var evType by remember { mutableStateOf("EVENT") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { showAddEvent = false },
      title = { Text(strings.addEvent) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it; errorMsg = null },
            label = { Text(strings.description) },
            isError = errorMsg != null,
            supportingText = errorMsg?.let { msg -> { Text(msg) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("EVENT", "BILL", "MILESTONE", "TAX")) { t ->
              FilterChip(selected = evType == t, onClick = { evType = t }, label = { Text(localizedEventType(t, state.isBn)) })
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          if (title.isBlank()) {
            errorMsg = if (state.isBn) "ইভেন্টের শিরোনাম লিখুন" else "Enter an event title"
            return@TextButton
          }
          vm.saveFinancialEvent(FinancialEventEntity(title = title.trim(), eventType = evType, eventDate = selectedDateMillis))
          showAddEvent = false
        }) { Text(strings.save) }
      },
      dismissButton = { TextButton(onClick = { showAddEvent = false }) { Text(strings.cancel) } },
    )
  }

  pendingDeleteEvent?.let { ev ->
    AlertDialog(
      onDismissRequest = { pendingDeleteEvent = null },
      title = { Text(strings.delete) },
      text = {
        Text(
          if (state.isBn) "\"${ev.title}\" ইভেন্টটি মুছে ফেলতে চান?"
          else "Delete event \"${ev.title}\"?",
        )
      },
      confirmButton = {
        TextButton(
          onClick = { vm.deleteFinancialEvent(ev.id); pendingDeleteEvent = null },
          colors = ButtonDefaults.textButtonColors(contentColor = colors.expense),
        ) { Text(strings.delete) }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteEvent = null }) { Text(strings.cancel) }
      },
    )
  }
}

private fun localizedEventType(type: String, isBn: Boolean): String = when (type) {
  "EVENT" -> if (isBn) "ইভেন্ট" else "EVENT"
  "BILL" -> if (isBn) "বিল" else "BILL"
  "MILESTONE" -> if (isBn) "মাইলফলক" else "MILESTONE"
  "TAX" -> if (isBn) "কর" else "TAX"
  else -> type
}

