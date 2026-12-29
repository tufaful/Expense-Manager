package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AuditLogEntity
import com.example.data.local.ExpenseDatabase
import com.example.data.repository.ExpenseRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditLogRetentionAndCleanSeedTest {

  private lateinit var db: ExpenseDatabase
  private lateinit var repo: ExpenseRepository

  @Before
  fun setup() {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    db = Room.inMemoryDatabaseBuilder(ctx, ExpenseDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repo = ExpenseRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun ensureSeeded_leavesAccountsAndTransactionsEmpty() = runBlocking {
    repo.ensureSeeded()

    assertTrue(db.currencyDao().getAll().isNotEmpty())
    assertTrue(db.categoryDao().getAll().isNotEmpty())
    assertTrue(db.transactionDao().getAllLookupItems().isNotEmpty())
    assertTrue(db.accountDao().getAll().isEmpty())
    assertTrue(db.transactionDao().getAll().isEmpty())
    assertTrue(db.planningDao().getAllBudgets().isEmpty())
    assertTrue(db.planningDao().getAllGoals().isEmpty())
    assertTrue(db.planningDao().getAllDebts().isEmpty())
    assertTrue(db.planningDao().getAllRecurringRules().isEmpty())
  }

  @Test
  fun pruneAuditLogs_removesEntriesOlderThanSevenDays() = runBlocking {
    val now = 1_800_000_000_000L
    val sevenDaysMs = ExpenseRepository.AUDIT_LOG_MAX_AGE_MS
    val oldLog = AuditLogEntity(
      id = "log_old",
      action = "CREATE",
      entityType = "TX",
      entityId = "1",
      summary = "8 days old",
      createdAt = now - sevenDaysMs - 1_000L,
    )
    val boundaryLog = AuditLogEntity(
      id = "log_boundary",
      action = "CREATE",
      entityType = "TX",
      entityId = "2",
      summary = "Exactly 7 days old",
      createdAt = now - sevenDaysMs,
    )
    val freshLog = AuditLogEntity(
      id = "log_fresh",
      action = "UPDATE",
      entityType = "TX",
      entityId = "3",
      summary = "1 hour old",
      createdAt = now - 3_600_000L,
    )
    db.auditDao().upsertLogs(listOf(oldLog, boundaryLog, freshLog))

    repo.pruneAuditLogs(now)

    val remaining = db.auditDao().getAllAuditLogs().map { it.id }
    assertEquals(listOf("log_fresh", "log_boundary"), remaining)
  }

  @Test
  fun pruneAuditLogs_keepsOnlyNewestHundredEntriesWithinSevenDays() = runBlocking {
    val now = 1_800_000_000_000L
    val logs = (1..125).map { idx ->
      AuditLogEntity(
        id = "log_%03d".format(idx),
        action = "UPSERT",
        entityType = "TRANSACTION",
        entityId = "tx_$idx",
        summary = "Entry $idx",
        createdAt = now - (125 - idx) * 1_000L,
      )
    }
    db.auditDao().upsertLogs(logs)

    repo.pruneAuditLogs(now)

    val all = db.auditDao().getAllAuditLogs()
    assertEquals(100, all.size)
    assertEquals("log_125", all.first().id)
    assertEquals("log_026", all.last().id)

    val observed = db.auditDao().observeAuditLogs().first()
    assertEquals(100, observed.size)
  }

  @Test
  fun logAudit_automaticallyTrimsOverHundred() = runBlocking {
    val now = System.currentTimeMillis()
    val seedLogs = (1..100).map { idx ->
      AuditLogEntity(
        id = "seed_%03d".format(idx),
        action = "CREATE",
        entityType = "TX",
        entityId = "$idx",
        summary = "Seed $idx",
        createdAt = now - (101 - idx) * 100L,
      )
    }
    db.auditDao().upsertLogs(seedLogs)

    repo.logAudit("UPDATE", "TX", "101", "Newest entry")

    val all = db.auditDao().getAllAuditLogs()
    assertEquals(100, all.size)
    assertEquals("Newest entry", all.first().summary)
    assertTrue(all.none { it.id == "seed_001" })
  }
}
