package com.example.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.DefaultSeeder
import com.example.data.local.ExpenseDatabase
import com.example.data.preferences.UserPrefsStore
import com.example.domain.service.AnalyticsCalculator
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ReminderWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val prefs = UserPrefsStore(applicationContext)
    if (!prefs.notificationsEnabled.first()) {
      return Result.success()
    }

    val db = ExpenseDatabase.getInstance(applicationContext)
    val settings = db.settingsDao().getSettings()
    val currencies = db.currencyDao().getAll().associateBy { it.id }
    val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
    val budgets = db.planningDao().getAllBudgets().filter { it.isActive }
    val budgetCats = db.planningDao().getAllBudgetCategories()
      .groupBy { it.budgetId }
      .mapValues { e -> e.value.map { it.categoryId }.toSet() }
    val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
    val rules = db.planningDao().getAllRecurringRules().filter { it.isActive }
    val debts = db.planningDao().getAllDebts().filter { !it.isSettled }
    val now = System.currentTimeMillis()
    val oneDayMs = 86_400_000L

    ensureChannel(applicationContext)

    val statuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = budgets,
      transactions = txs,
      now = now,
      budgetCategories = budgetCats,
      splitsByTxId = splitsByTxId,
      currencies = currencies,
      baseCurrency = baseCur,
    )
    statuses.firstOrNull { it.isExceeded || it.isOverThreshold }?.let { bs ->
      val pct = (bs.ratio * 100).toInt()
      sendNotification(
        applicationContext,
        1001,
        if (bs.isExceeded) "Budget Exceeded: ${bs.budget.name}" else "Budget Alert: ${bs.budget.name}",
        "You have used $pct% of your budget.",
      )
    }

    val dueRules = rules.filter { it.nextDueDate <= now + oneDayMs }
    if (dueRules.isNotEmpty()) {
      sendNotification(
        applicationContext,
        1002,
        "Upcoming Bills (${dueRules.size})",
        "${dueRules.first().title} is due soon. Open Plan → Bills to confirm.",
      )
    }

    val dueDebts = debts.filter { it.dueDate != null && it.dueDate <= now + oneDayMs }
    if (dueDebts.isNotEmpty()) {
      sendNotification(
        applicationContext,
        1003,
        "Debt Reminder (${dueDebts.size})",
        "${dueDebts.first().counterpartyName} payment is due.",
      )
    }

    return Result.success()
  }

  companion object {
    private const val CHANNEL_ID = "expense_alerts"
    private const val WORK_NAME = "expense_periodic_reminders"

    fun schedule(context: Context) {
      val req = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        req,
      )
    }

    fun ensureChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          "Financial Reminders",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Offline alerts for budgets, due bills, and debt reminders."
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
      }
    }

    private fun sendNotification(context: Context, id: Int, title: String, text: String) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
      ) {
        return
      }
      val notif = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(text)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .build()
      NotificationManagerCompat.from(context).notify(id, notif)
    }
  }
}
