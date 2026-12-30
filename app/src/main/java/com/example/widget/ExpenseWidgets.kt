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
        val isBn = settings?.language == "bn"
        val useBnDigits = settings?.useBengaliDigits == true
        val currencies = db.currencyDao().getAll().associateBy { it.id }
        val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
        val accounts = db.accountDao().getAll()
        val ledger = db.transactionDao().getAllLedger()
        val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
        val rates = db.currencyDao().getAllRates()
        val balances = AnalyticsCalculator.computeAllAccountBalances(accounts, ledger)
        val total = AnalyticsCalculator.computeTotalNetWorthBase(accounts, balances, currencies, baseCur) { f, t ->
          AnalyticsCalculator.resolveRate(f, t, rates, baseCur.id)
        }
        val (s, e) = DateUtils.periodBounds(ReportPeriod.MONTH)
        val summary = AnalyticsCalculator.computePeriodSummary(txs, s, e, currencies, baseCur)
        val masked = settings?.hideBalances == true

        val balText = MoneyMath.format(
          amountMinor = total,
          symbol = baseCur.symbol,
          decimalPlaces = baseCur.decimalPlaces,
          symbolBefore = baseCur.symbolBefore,
          thousandSeparator = baseCur.thousandSeparator,
          decimalSeparator = baseCur.decimalSeparator,
          masked = masked,
          useBengaliDigits = useBnDigits,
        )
        val incText = "+${
          MoneyMath.format(
            amountMinor = summary.incomeBaseMinor,
            symbol = baseCur.symbol,
            decimalPlaces = baseCur.decimalPlaces,
            symbolBefore = baseCur.symbolBefore,
            thousandSeparator = baseCur.thousandSeparator,
            decimalSeparator = baseCur.decimalSeparator,
            masked = masked,
            useBengaliDigits = useBnDigits,
          )
        }"
        val expText = "-${
          MoneyMath.format(
            amountMinor = summary.netExpenseBaseMinor,
            symbol = baseCur.symbol,
            decimalPlaces = baseCur.decimalPlaces,
            symbolBefore = baseCur.symbolBefore,
            thousandSeparator = baseCur.thousandSeparator,
            decimalSeparator = baseCur.decimalSeparator,
            masked = masked,
            useBengaliDigits = useBnDigits,
          )
        }"
        val headerLabel = if (isBn) "ব্যালেন্স ও নগদ প্রবাহ" else "Balance & Cash Flow"
        val incomeLabel = if (isBn) "আয়" else "Income"
        val expenseLabel = if (isBn) "ব্যয়" else "Expense"

        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        ids.forEach { id ->
          val views = RemoteViews(context.packageName, R.layout.widget_balance).apply {
            setTextViewText(R.id.widget_balance_label, headerLabel)
            setTextViewText(R.id.widget_income_label, incomeLabel)
            setTextViewText(R.id.widget_expense_label, expenseLabel)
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
        val isBn = settings?.language == "bn"
        val useBnDigits = settings?.useBengaliDigits == true
        val currencies = db.currencyDao().getAll().associateBy { it.id }
        val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
        val rates = db.currencyDao().getAllRates()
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
          latestRateLookup = { f, t -> AnalyticsCalculator.resolveRate(f, t, rates, baseCur.id) },
        ).firstOrNull()
        val masked = settings?.hideBalances == true

        val title = status?.budget?.name ?: if (isBn) "সক্রিয় বাজেট নেই" else "No Active Budget"
        val progressPct = status?.let { (it.ratio * 100).toInt().coerceIn(0, 100) } ?: 0
        val detail = status?.let {
          val cur = currencies[it.budget.currencyId] ?: baseCur
          val spent = MoneyMath.format(
            amountMinor = it.spentMinor,
            symbol = cur.symbol,
            decimalPlaces = cur.decimalPlaces,
            symbolBefore = cur.symbolBefore,
            thousandSeparator = cur.thousandSeparator,
            decimalSeparator = cur.decimalSeparator,
            masked = masked,
            useBengaliDigits = useBnDigits,
          )
          val limit = MoneyMath.format(
            amountMinor = it.limitMinor,
            symbol = cur.symbol,
            decimalPlaces = cur.decimalPlaces,
            symbolBefore = cur.symbolBefore,
            thousandSeparator = cur.thousandSeparator,
            decimalSeparator = cur.decimalSeparator,
            masked = masked,
            useBengaliDigits = useBnDigits,
          )
          "$spent / $limit"
        } ?: if (isBn) "বাজেট যোগ করতে ট্যাপ করুন" else "Tap to add a budget"
        val goalText = goals.firstOrNull()?.let { g ->
          val pct = if (g.targetMinor > 0) ((g.currentMinor * 100) / g.targetMinor).coerceIn(0, 100) else 0
          val pctStr = if (useBnDigits) MoneyMath.toBengaliDigits(pct.toString()) else pct.toString()
          if (isBn) "লক্ষ্য: ${g.name} ($pctStr%)" else "Goal: ${g.name} ($pctStr%)"
        } ?: if (isBn) "অফলাইন খরচ ব্যবস্থাপক" else "Offline Expense Manager"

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
