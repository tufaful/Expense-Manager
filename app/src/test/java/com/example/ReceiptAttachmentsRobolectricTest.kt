package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AccountEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.DefaultSeeder
import com.example.data.local.ExpenseDatabase
import com.example.data.repository.ExpenseRepository
import com.example.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReceiptAttachmentsRobolectricTest {

  private lateinit var db: ExpenseDatabase
  private lateinit var repo: ExpenseRepository
  private lateinit var receiptsDir: File
  private val bdt = CurrencyEntity(id = "curr_bdt", code = "BDT", name = "Bangladeshi Taka", symbol = "৳", decimalPlaces = 2, isBase = true)
  private val cash = AccountEntity(id = "acc_cash", name = "Cash", accountType = "CASH", currencyId = "curr_bdt")

  @Before
  fun setup(): Unit = runBlocking {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    receiptsDir = File(ctx.filesDir, "receipts").apply { mkdirs() }
    db = Room.inMemoryDatabaseBuilder(ctx, ExpenseDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db.currencyDao().upsertAll(listOf(bdt))
    db.categoryDao().upsertAll(DefaultSeeder.defaultCategories)
    db.settingsDao().upsert(AppSettingsEntity(onboardingDone = true, baseCurrencyId = bdt.id))
    repo = ExpenseRepository(db)
    repo.saveAccount(cash).getOrThrow()
  }

  @After
  fun tearDown() {
    db.close()
    receiptsDir.deleteRecursively()
  }

  @Test
  fun saveAndSyncMultipleReceipts_addsKeepsAndRemovesCorrectly() = runBlocking {
    val f1 = File(receiptsDir, "r1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
    val f2 = File(receiptsDir, "r2.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
    val f3 = File(receiptsDir, "r3.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }

    val tx = repo.saveTransaction(
      type = TransactionType.EXPENSE,
      amountMinor = 50_000L,
      accountId = cash.id,
      categoryId = "cat_food",
      dateMillis = System.currentTimeMillis(),
      description = "Grocery bills",
      attachmentPaths = listOf(f1.absolutePath, f2.absolutePath, f3.absolutePath),
      syncAttachments = true,
    ).getOrThrow()

    assertEquals(
      listOf(f1.absolutePath, f2.absolutePath, f3.absolutePath).sorted(),
      db.transactionDao().getAttachmentsForTransaction(tx.id).map { it.filePath }.sorted(),
    )

    // Remove f2 via editor sync
    repo.saveTransaction(
      id = tx.id,
      type = TransactionType.EXPENSE,
      amountMinor = 50_000L,
      accountId = cash.id,
      categoryId = "cat_food",
      dateMillis = tx.transactionDate,
      description = "Grocery bills",
      attachmentPaths = listOf(f1.absolutePath, f3.absolutePath),
      syncAttachments = true,
    ).getOrThrow()

    val afterSync = db.transactionDao().getAttachmentsForTransaction(tx.id)
    assertEquals(listOf(f1.absolutePath, f3.absolutePath).sorted(), afterSync.map { it.filePath }.sorted())
    assertFalse(f2.exists())
    assertTrue(f1.exists())
    assertTrue(f3.exists())

    // Delete f1 individually from detail viewer
    val att1 = afterSync.first { it.filePath == f1.absolutePath }
    repo.deleteAttachment(att1.id, receiptsDir)
    val finalAtts = db.transactionDao().getAttachmentsForTransaction(tx.id)
    assertEquals(listOf(f3.absolutePath), finalAtts.map { it.filePath })
    assertFalse(f1.exists())
    assertTrue(f3.exists())
  }
}
