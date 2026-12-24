package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AccountEntity
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CurrencyEntity
import com.example.data.local.DefaultSeeder
import com.example.data.local.ExpenseDatabase
import com.example.data.repository.ExpenseRepository
import com.example.ui.state.resolveAccountForEntry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountOrderingAndDefaultTest {

  private lateinit var db: ExpenseDatabase
  private lateinit var repo: ExpenseRepository

  private val bdt = CurrencyEntity(
    id = "curr_bdt",
    code = "BDT",
    name = "Bangladeshi Taka",
    symbol = "৳",
    decimalPlaces = 2,
    isBase = true,
  )

  @Before
  fun setup() = runBlocking {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    db = Room.inMemoryDatabaseBuilder(ctx, ExpenseDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db.currencyDao().upsertAll(listOf(bdt))
    db.categoryDao().upsertAll(DefaultSeeder.defaultCategories)
    db.settingsDao().upsert(AppSettingsEntity(onboardingDone = true, baseCurrencyId = bdt.id))
    repo = ExpenseRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun resolveAccountForEntry_respectsOpenAccountThenDefaultThenFirstActive() {
    val active = listOf("acc_new", "acc_mid", "acc_old")

    // Open account wins over default
    assertEquals(
      "acc_old",
      resolveAccountForEntry(preferredAccountId = "acc_old", activeAccountIds = active, defaultAccountId = "acc_mid"),
    )
    // Null (All tab) uses configured default
    assertEquals(
      "acc_mid",
      resolveAccountForEntry(preferredAccountId = null, activeAccountIds = active, defaultAccountId = "acc_mid"),
    )
    // Archived/unknown preferred falls back to default
    assertEquals(
      "acc_mid",
      resolveAccountForEntry(preferredAccountId = "acc_archived", activeAccountIds = active, defaultAccountId = "acc_mid"),
    )
    // Archived/unknown default falls back to first active
    assertEquals(
      "acc_new",
      resolveAccountForEntry(preferredAccountId = null, activeAccountIds = active, defaultAccountId = "acc_archived"),
    )
    // No default falls back to first active
    assertEquals(
      "acc_new",
      resolveAccountForEntry(preferredAccountId = null, activeAccountIds = active, defaultAccountId = null),
    )
    // Empty active list returns null
    assertNull(
      resolveAccountForEntry(preferredAccountId = "acc_new", activeAccountIds = emptyList(), defaultAccountId = "acc_new"),
    )
  }

  @Test
  fun newAccountsAppearFirst_andEditingPreservesOrder() = runBlocking {
    val a1 = AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id, createdAt = 100L)
    val a2 = AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = bdt.id, createdAt = 200L)
    val a3 = AccountEntity(id = "a3", name = "bKash", accountType = "MFS", currencyId = bdt.id, createdAt = 300L)

    repo.saveAccount(a1)
    repo.saveAccount(a2)
    repo.saveAccount(a3)

    // Newest created via saveAccount is inserted at front of active list
    assertEquals(listOf("a3", "a2", "a1"), db.accountDao().getAll().map { it.id })

    // Editing a1 should keep its sort position
    repo.saveAccount(a1.copy(name = "Wallet Cash"))
    val afterEdit = db.accountDao().getAll()
    assertEquals(listOf("a3", "a2", "a1"), afterEdit.map { it.id })
    assertEquals("Wallet Cash", afterEdit.last().name)
  }

  @Test
  fun reorderAccounts_persistsCustomSerialOrder_andKeepsArchivedAfterActive() = runBlocking {
    repo.saveAccount(AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id))
    repo.saveAccount(AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = bdt.id))
    repo.saveAccount(AccountEntity(id = "a3", name = "bKash", accountType = "MFS", currencyId = bdt.id))

    repo.reorderAccounts(listOf("a1", "a3", "a2"))
    assertEquals(listOf("a1", "a3", "a2"), db.accountDao().getAll().map { it.id })

    // Adding a brand new account after reordering places it right after All (front)
    repo.saveAccount(AccountEntity(id = "a4", name = "Nagad", accountType = "MFS", currencyId = bdt.id))
    assertEquals(listOf("a4", "a1", "a3", "a2"), db.accountDao().getAll().map { it.id })

    // Archiving a1 keeps it below active accounts
    repo.archiveOrDeleteAccount("a1")
    val afterArchive = db.accountDao().getAll()
    assertEquals(listOf("a4", "a3", "a2"), afterArchive.filter { it.isActive }.map { it.id })
  }

  @Test
  fun setDefaultAccount_persistsClearsAndClearsWhenArchived() = runBlocking {
    repo.saveAccount(AccountEntity(id = "a1", name = "Cash", accountType = "CASH", currencyId = bdt.id))
    repo.saveAccount(AccountEntity(id = "a2", name = "Bank", accountType = "BANK", currencyId = bdt.id))

    val setRes = repo.setDefaultAccount("a2")
    assertTrue(setRes.isSuccess)
    assertEquals("a2", db.settingsDao().getSettings()?.defaultAccountId)

    // Clearing works
    assertTrue(repo.setDefaultAccount(null).isSuccess)
    assertNull(db.settingsDao().getSettings()?.defaultAccountId)

    // Setting again and archiving/deleting clears default_account_id
    assertTrue(repo.setDefaultAccount("a2").isSuccess)
    repo.archiveOrDeleteAccount("a2")
    assertNull(db.settingsDao().getSettings()?.defaultAccountId)
  }
}
