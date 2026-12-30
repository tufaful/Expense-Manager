package com.example.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
import com.example.MainActivity
import com.example.R
import com.example.data.local.DefaultSeeder
import com.example.data.local.ExpenseDatabase
import com.example.data.preferences.UserPrefsStore
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.util.MoneyMath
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
    val isBn = settings?.language == "bn"
    val useBnDigits = settings?.useBengaliDigits == true
    val currencies = db.currencyDao().getAll().associateBy { it.id }
    val rates = db.currencyDao().getAllRates()
    val baseCur = settings?.baseCurrencyId?.let { currencies[it] } ?: DefaultSeeder.defaultCurrencies.first()
    val budgets = db.planningDao().getAllBudgets().filter { it.isActive }
    val budgetCats = db.planningDao().getAllBudgetCategories()
      .groupBy { it.budgetId }
      .mapValues { e -> e.value.map { it.categoryId }.toSet() }
    val splitsByTxId = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
    val rules = db.planningDao().getAllRecurringRules().filter { it.isActive }
    val debts = db.planningDao().getAllDebts().filter { !it.isSettled && it.reminderEnabled }
    val now = System.currentTimeMillis()
    val oneDayMs = 86_400_000L

    ensureChannel(applicationContext, isBn)

    val statuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = budgets,
      transactions = txs,
      now = now,
      budgetCategories = budgetCats,
      splitsByTxId = splitsByTxId,
      currencies = currencies,
      baseCurrency = baseCur,
      latestRateLookup = { from, to -> AnalyticsCalculator.resolveRate(from, to, rates, baseCur.id) },
    )
    statuses.filter { it.isExceeded || it.isOverThreshold }
      .take(10)
      .forEachIndexed { index, bs ->
        val rawPct = (bs.ratio * 100).toInt().toString()
        val pctText = if (useBnDigits) MoneyMath.toBengaliDigits(rawPct) else rawPct
        val title = if (isBn) {
          if (bs.isExceeded) "বাজেট অতিক্রম করেছে: ${bs.budget.name}" else "বাজেট সতর্কতা: ${bs.budget.name}"
        } else {
          if (bs.isExceeded) "Budget Exceeded: ${bs.budget.name}" else "Budget Alert: ${bs.budget.name}"
        }
        val body = if (isBn) {
          "আপনি বাজেটের $pctText% ব্যবহার করেছেন।"
        } else {
          "You have used $pctText% of your budget."
        }
        sendNotification(applicationContext, 1001 + index, title, body)
      }

    val dueRules = rules.filter { it.nextDueDate <= now + oneDayMs }
    if (dueRules.isNotEmpty()) {
      val countStr = if (useBnDigits) MoneyMath.toBengaliDigits(dueRules.size.toString()) else dueRules.size.toString()
      sendNotification(
        applicationContext,
        1101,
        if (isBn) "আসন্ন নিয়মিত বিল ($countStr)" else "Upcoming Bills ($countStr)",
        if (isBn) {
          "\"${dueRules.first().title}\" শিগগিরই পরিশোধের সময় হয়েছে। প্ল্যান → বিল খুলুন।"
        } else {
          "${dueRules.first().title} is due soon. Open Plan → Bills to confirm."
        },
      )
    }

    val dueDebts = debts.filter { it.dueDate != null && it.dueDate <= now + oneDayMs }
    if (dueDebts.isNotEmpty()) {
      val countStr = if (useBnDigits) MoneyMath.toBengaliDigits(dueDebts.size.toString()) else dueDebts.size.toString()
      sendNotification(
        applicationContext,
        1102,
        if (isBn) "ঋণ পরিশোধের রিমাইন্ডার ($countStr)" else "Debt Reminder ($countStr)",
        if (isBn) {
          "${dueDebts.first().counterpartyName}-এর ঋণের সময় হয়েছে।"
        } else {
          "${dueDebts.first().counterpartyName} payment is due."
        },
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

    fun ensureChannel(context: Context, isBn: Boolean = false) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          if (isBn) "আর্থিক রিমাইন্ডার" else "Financial Reminders",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = if (isBn) {
            "বাজেট, বকেয়া বিল ও ঋণের অফলাইন সতর্কতা।"
          } else {
            "Offline alerts for budgets, due bills, and debt reminders."
          }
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
      val launchIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pendingIntent = PendingIntent.getActivity(
        context,
        id,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      val notif = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(text)
        .setContentIntent(pendingIntent)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .build()
      NotificationManagerCompat.from(context).notify(id, notif)
    }
  }
}
