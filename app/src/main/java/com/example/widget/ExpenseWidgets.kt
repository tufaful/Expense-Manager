package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.DefaultSeeder
import com.example.data.local.ExpenseDatabase
import com.example.domain.model.ReportPeriod
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.DateUtils
import com.example.domain.util.MoneyMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object WidgetUpdater {
  fun refreshAll(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val balIds = manager.getAppWidgetIds(ComponentName(context, BalanceSummaryWidget::class.java))
    val budIds = manager.getAppWidgetIds(ComponentName(context, BudgetProgressWidget::class.java))
    if (balIds.isNotEmpty()) BalanceSummaryWidget.updateWidgets(context, manager, balIds)
    if (budIds.isNotEmpty()) BudgetProgressWidget.updateWidgets(context, manager, budIds)
  }
}

class BalanceSummaryWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    updateWidgets(context, appWidgetManager, appWidgetIds)
  }

  companion object {
    fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
      CoroutineScope(Dispatchers.IO).launch {
        val db = ExpenseDatabase.getInstance(context)
        val settings = db.settingsDao().getSettings()
        val currencies = db.currencyDao().getAll().associateBy { it.id }
        val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
        val accounts = db.accountDao().getAll()
        val ledger = db.transactionDao().getAllLedger()
        val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
        val rates = db.currencyDao().getAllRates()
        val balances = AnalyticsCalculator.computeAllAccountBalances(accounts, ledger)
        val total = AnalyticsCalculator.computeTotalNetWorthBase(accounts, balances, currencies, baseCur) { f, t ->
          rates.firstOrNull { it.fromCurrencyId == f && it.toCurrencyId == t }?.rate
        }
        val (s, e) = DateUtils.periodBounds(ReportPeriod.MONTH)
        val summary = AnalyticsCalculator.computePeriodSummary(txs, s, e, currencies, baseCur)
        val masked = settings?.hideBalances == true

        val balText = MoneyMath.format(total, baseCur.symbol, baseCur.decimalPlaces, masked = masked)
        val incText = "+${MoneyMath.format(summary.incomeBaseMinor, baseCur.symbol, baseCur.decimalPlaces, masked = masked)}"
        val expText = "-${MoneyMath.format(summary.netExpenseBaseMinor, baseCur.symbol, baseCur.decimalPlaces, masked = masked)}"

        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        ids.forEach { id ->
          val views = RemoteViews(context.packageName, R.layout.widget_balance).apply {
            setTextViewText(R.id.widget_balance_value, balText)
            setTextViewText(R.id.widget_income_value, incText)
            setTextViewText(R.id.widget_expense_value, expText)
            setOnClickPendingIntent(R.id.widget_balance_root, pi)
          }
          manager.updateAppWidget(id, views)
        }
      }
    }
  }
}

class BudgetProgressWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    updateWidgets(context, appWidgetManager, appWidgetIds)
  }

  companion object {
    fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
      CoroutineScope(Dispatchers.IO).launch {
        val db = ExpenseDatabase.getInstance(context)
        val settings = db.settingsDao().getSettings()
        val currencies = db.currencyDao().getAll().associateBy { it.id }
        val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
        val budgets = db.planningDao().getAllBudgets().filter { it.isActive }
        val budgetCats = db.planningDao().getAllBudgetCategories().groupBy { it.budgetId }.mapValues { e -> e.value.map { it.categoryId }.toSet() }
        val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
        val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
        val goals = db.planningDao().getAllGoals().filter { !it.isArchived }
        val status = AnalyticsCalculator.computeBudgetStatuses(
          budgets = budgets,
          transactions = txs,
          budgetCategories = budgetCats,
          splitsByTxId = splitsByTxId,
          currencies = currencies,
          baseCurrency = baseCur,
        ).firstOrNull()
        val masked = settings?.hideBalances == true

        val title = status?.budget?.name ?: "No Active Budget"
        val progressPct = status?.let { (it.ratio * 100).toInt().coerceIn(0, 100) } ?: 0
        val detail = status?.let {
          val cur = currencies[it.budget.currencyId] ?: baseCur
          "${MoneyMath.format(it.spentMinor, cur.symbol, cur.decimalPlaces, masked = masked)} / ${MoneyMath.format(it.limitMinor, cur.symbol, cur.decimalPlaces, masked = masked)}"
        } ?: "Tap to add a budget"
        val goalText = goals.firstOrNull()?.let { g ->
          val pct = if (g.targetMinor > 0) ((g.currentMinor * 100) / g.targetMinor).coerceIn(0, 100) else 0
          "Goal: ${g.name} ($pct%)"
        } ?: "Offline Expense Manager"

        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        ids.forEach { id ->
          val views = RemoteViews(context.packageName, R.layout.widget_budget).apply {
            setTextViewText(R.id.widget_budget_title, title)
            setTextViewText(R.id.widget_budget_detail, detail)
            setProgressBar(R.id.widget_budget_bar, 100, progressPct, false)
            setTextViewText(R.id.widget_goal_summary, goalText)
            setOnClickPendingIntent(R.id.widget_budget_root, pi)
          }
          manager.updateAppWidget(id, views)
        }
      }
    }
  }
}
