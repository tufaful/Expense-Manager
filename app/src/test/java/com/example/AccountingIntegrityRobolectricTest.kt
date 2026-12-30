package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.data.repository.ExpenseRepository
import com.example.domain.model.DebtType
import com.example.domain.model.RecurrenceType
import com.example.domain.model.TransactionType
import com.example.domain.service.AnalyticsCalculator
import com.example.domain.service.ReportFilterEngine
import com.example.domain.service.ReportGroupBy
import com.example.domain.util.MoneyMath
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountingIntegrityRobolectricTest {

  private lateinit var db: ExpenseDatabase
  private lateinit var repo: ExpenseRepository

  private val bdt = CurrencyEntity(id = "curr_bdt", code = "BDT", name = "Bangladeshi Taka", symbol = "৳", decimalPlaces = 2, isBase = true)
  private val usd = CurrencyEntity(id = "curr_usd", code = "USD", name = "US Dollar", symbol = "$", decimalPlaces = 2, isBase = false)

  @Before
  fun setup() = runBlocking {
    val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    db = Room.inMemoryDatabaseBuilder(ctx, ExpenseDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db.currencyDao().upsertAll(listOf(bdt, usd))
    db.currencyDao().upsertRate(CurrencyRateEntity(id = "r_usd_bdt", fromCurrencyId = usd.id, toCurrencyId = bdt.id, rate = "120.00"))
    db.categoryDao().upsertAll(DefaultSeeder.defaultCategories)
    db.settingsDao().upsert(AppSettingsEntity(onboardingDone = true, baseCurrencyId = bdt.id))
    repo = ExpenseRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun fullDoubleEntryFlow_balancesNetWorthSplitsRefundsTransfersAndGroupParity() = runBlocking {
    val now = System.currentTimeMillis()
    val cash = AccountEntity(id = "acc_cash", name = "Cash", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 100_000L) // ৳1,000
    val bank = AccountEntity(id = "acc_bank", name = "Bank", accountType = "BANK", currencyId = bdt.id, openingBalanceMinor = 500_000L) // ৳5,000
    val usdWallet = AccountEntity(id = "acc_usd", name = "USD Card", accountType = "BANK", currencyId = usd.id, openingBalanceMinor = 1_000L) // $10 = ৳1,200
    repo.saveAccount(cash)
    repo.saveAccount(bank)
    repo.saveAccount(usdWallet)

    // 1. Income +৳2,000 into Bank -> Bank = ৳7,000
    repo.saveTransaction(
      type = TransactionType.INCOME,
      amountMinor = 200_000L,
      accountId = bank.id,
      categoryId = "cat_salary",
      subcategoryId = "sub_monthly_sal",
      dateMillis = now - 5_000L,
      description = "Salary",
    ).getOrThrow()

    // 2. Split Expense ৳600 from Cash (৳400 Groceries + ৳200 Transport) -> Cash = ৳400
    repo.saveTransaction(
      type = TransactionType.EXPENSE,
      amountMinor = 60_000L,
      accountId = cash.id,
      categoryId = "cat_food",
      subcategoryId = "sub_groceries",
      dateMillis = now - 4_000L,
      description = "Mart split",
      splits = listOf(
        TransactionSplitEntity(transactionId = "", categoryId = "cat_food", subcategoryId = "sub_groceries", amountMinor = 40_000L),
        TransactionSplitEntity(transactionId = "", categoryId = "cat_transport", subcategoryId = "sub_bus", amountMinor = 20_000L),
      ),
    ).getOrThrow()

    // 3. Refund +৳100 back to Cash -> Cash = ৳500
    repo.saveTransaction(
      type = TransactionType.REFUND,
      amountMinor = 10_000L,
      accountId = cash.id,
      categoryId = "cat_food",
      dateMillis = now - 3_000L,
      description = "Cashback",
    ).getOrThrow()

    // 4. Transfer ৳1,500 Bank -> Cash with ৳15 fee -> Bank = 7000 - 1515 = ৳5,485, Cash = 500 + 1500 = ৳2,000
    repo.saveTransaction(
      type = TransactionType.TRANSFER,
      amountMinor = 150_000L,
      accountId = bank.id,
      destinationAccountId = cash.id,
      feeMinor = 1_500L,
      dateMillis = now - 2_000L,
      description = "ATM withdraw",
    ).getOrThrow()

    // 5. Cross-currency Transfer $5 (500 minor) USD Card -> Cash (no explicit destAmount -> auto converts at 120 = ৳600)
    // USD = $10 - $5 = $5 (500 minor = ৳600), Cash = 2000 + 600 = ৳2,600
    repo.saveTransaction(
      type = TransactionType.TRANSFER,
      amountMinor = 500L,
      accountId = usdWallet.id,
      destinationAccountId = cash.id,
      dateMillis = now - 1_000L,
      description = "USD to BDT",
    ).getOrThrow()

    val accounts = db.accountDao().getAll()
    val ledger = db.transactionDao().getAllLedger()
    val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
    val splits = db.transactionDao().getAllSplits().groupBy { it.transactionId }
    val currencies = mapOf(bdt.id to bdt, usd.id to usd)
    val rateLookup: (String, String) -> String? = { f, t -> if (f == usd.id && t == bdt.id) "120.00" else null }

    val balances = AnalyticsCalculator.computeAllAccountBalances(accounts, ledger)
    assertEquals(260_000L, balances[cash.id])
    assertEquals(548_500L, balances[bank.id])
    assertEquals(500L, balances[usdWallet.id])

    val netWorth = AnalyticsCalculator.computeTotalNetWorthBase(accounts, balances, currencies, bdt, rateLookup)
    // 260,000 + 548,500 + (500 * 120 = 60,000) = 868,500
    assertEquals(868_500L, netWorth)

    // Period summary: Income=200,000; GrossExp=60,000+1,500=61,500; Refund=10,000; NetExp=51,500; NetFlow=148,500
    val summary = AnalyticsCalculator.computePeriodSummary(txs, now - 10_000L, now + 10_000L, currencies, bdt)
    assertEquals(200_000L, summary.incomeBaseMinor)
    assertEquals(61_500L, summary.expenseBaseMinor)
    assertEquals(10_000L, summary.refundBaseMinor)
    assertEquals(51_500L, summary.netExpenseBaseMinor)
    assertEquals(148_500L, summary.netCashFlowBaseMinor)

    // Today expense matches net expense (includes transfer fee & refund offset)
    val todayExp = AnalyticsCalculator.computeTodayExpenseBaseMinor(txs, now, currencies, bdt)
    assertEquals(51_500L, todayExp)

    // Grouped totals across DAY / STATUS match PeriodSummary income & netExpense (transfer fees included)
    val catMap = db.categoryDao().getAll().associateBy { it.id }
    val accMap = accounts.associateBy { it.id }
    val dayRows = ReportFilterEngine.groupTransactions(txs, ReportGroupBy.DAY, accMap, catMap, false, splits, currencies, bdt)
    assertEquals(summary.incomeBaseMinor, dayRows.sumOf { it.incomeBaseMinor })
    assertEquals(summary.netExpenseBaseMinor, dayRows.sumOf { it.expenseBaseMinor })
    assertEquals(summary.netCashFlowBaseMinor, dayRows.sumOf { it.netBaseMinor })

    // Category breakdown sums splits accurately (40k Food, 20k Transport)
    val expCats = AnalyticsCalculator.computeCategoryBreakdown(txs, catMap.values.toList(), TransactionType.EXPENSE, now - 10_000L, now + 10_000L, splits, currencies, bdt)
    assertEquals(40_000L, expCats.first { it.categoryId == "cat_food" }.amountMinor)
    assertEquals(20_000L, expCats.first { it.categoryId == "cat_transport" }.amountMinor)

    // Final chronological running balance snapshot matches authoritative account balances & net worth
    val running = AnalyticsCalculator.computeLedgerRunningBalances(accounts, txs, ledger, currencies, bdt, rateLookup)
    val lastTx = txs.maxByOrNull { it.transactionDate }!!
    assertEquals(500L, running[lastTx.id]!!.sourceAccountBalanceMinor)
    assertEquals(260_000L, running[lastTx.id]!!.destinationAccountBalanceMinor)
    assertEquals(868_500L, running[lastTx.id]!!.totalNetWorthBaseMinor)
  }

  @Test
  fun excessRefund_yieldsZeroNetExpenseAndPositiveNetCashFlow() {
    val now = System.currentTimeMillis()
    val txs = listOf(
      TransactionEntity(id = "e1", transactionType = TransactionType.EXPENSE.name, amountMinor = 20_000L, currencyId = bdt.id, baseAmountMinor = 20_000L, accountId = "a1", transactionDate = now),
      TransactionEntity(id = "r1", transactionType = TransactionType.REFUND.name, amountMinor = 50_000L, currencyId = bdt.id, baseAmountMinor = 50_000L, accountId = "a1", transactionDate = now),
    )
    val summary = AnalyticsCalculator.computePeriodSummary(txs, now - 1000L, now + 1000L, mapOf(bdt.id to bdt), bdt)
    assertEquals(0L, summary.netExpenseBaseMinor)
    assertEquals(30_000L, summary.netCashFlowBaseMinor)
  }

  @Test
  fun reversalsReconciliationsAndTrashRestore_preserveExactSignedLedger() = runBlocking {
    val now = System.currentTimeMillis()
    val acc = AccountEntity(id = "acc_main", name = "Main", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 100_000L)
    repo.saveAccount(acc)

    // Negative reconciliation: 100,000 -> 75,000 (-25,000)
    repo.reconcileAccountBalance(acc.id, 75_000L, "Audit cash count").getOrThrow()
    assertEquals(75_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    // Soft delete & restore that negative adjustment -> must stay 75,000 (NOT jump to 125,000!)
    val adjTx = db.transactionDao().getAll().first { it.transactionType == TransactionType.ADJUSTMENT.name }
    repo.softDeleteTransaction(adjTx.id)
    assertEquals(100_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))
    repo.restoreTransaction(adjTx.id).getOrThrow()
    assertEquals(75_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    // Income +40,000 -> 115,000, then Reverse -> 75,000
    val incTx = repo.saveTransaction(
      type = TransactionType.INCOME,
      amountMinor = 40_000L,
      accountId = acc.id,
      categoryId = "cat_salary",
      dateMillis = now,
      description = "Bonus",
    ).getOrThrow()
    assertEquals(115_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    repo.reverseTransaction(incTx.id).getOrThrow()
    assertEquals(75_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    // Soft-delete & restore the reversal ADJUSTMENT tx -> must remain 75,000 (negative compensating entry restored!)
    val revAdj = db.transactionDao().getAll().first { it.relatedTransactionId == incTx.id }
    repo.softDeleteTransaction(revAdj.id)
    assertEquals(115_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))
    repo.restoreTransaction(revAdj.id).getOrThrow()
    assertEquals(75_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))
  }

  @Test
  fun debtPrincipalVsInterest_savingsAndTrashRestore_workAccurately() = runBlocking {
    val now = System.currentTimeMillis()
    val acc = AccountEntity(id = "acc_d", name = "Bank", accountType = "BANK", currencyId = bdt.id, openingBalanceMinor = 200_000L)
    repo.saveAccount(acc)

    // Payable Debt ৳500 -> pay ৳300 principal + ৳20 interest
    val debt = DebtEntity(id = "debt_pay", debtType = DebtType.PAYABLE.name, counterpartyName = "Supplier", principalMinor = 50_000L, currencyId = bdt.id)
    repo.saveDebt(debt)
    repo.recordDebtPayment(debt.id, principalAmountMinor = 30_000L, interestAmountMinor = 2_000L, accountId = acc.id, note = "Part 1").getOrThrow()

    // Bank: 200,000 - 30,000 - 2,000 = 168,000
    assertEquals(168_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    // Period summary: Debt principal (30k) excluded, Interest (2k) counted as EXPENSE!
    val txs = db.transactionDao().getAll().filter { it.deletedAt == null }
    val summary = AnalyticsCalculator.computePeriodSummary(txs, now - 60_000L, now + 60_000L, mapOf(bdt.id to bdt), bdt)
    assertEquals(0L, summary.incomeBaseMinor)
    assertEquals(2_000L, summary.netExpenseBaseMinor)

    // Trash & restore PAYABLE DEBT_PRINCIPAL -> must stay -30,000 (Bank returns to 168,000, NOT 228,000!)
    val principalTx = txs.first { it.transactionType == TransactionType.DEBT_PRINCIPAL.name }
    repo.softDeleteTransaction(principalTx.id)
    assertEquals(198_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))
    repo.restoreTransaction(principalTx.id).getOrThrow()
    assertEquals(168_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))

    // Savings Goal contribution/withdrawal does NOT alter operating income/expense or bank cash balance
    val goal = SavingsGoalEntity(id = "g1", name = "Emergency", targetMinor = 100_000L, currencyId = bdt.id)
    repo.saveGoal(goal)
    repo.recordSavingsContribution(goal.id, 60_000L, isWithdrawal = false, note = "Save").getOrThrow()
    repo.recordSavingsContribution(goal.id, 10_000L, isWithdrawal = true, note = "Use").getOrThrow()
    val updatedGoal = db.planningDao().getGoalById(goal.id)!!
    assertEquals(50_000L, updatedGoal.currentMinor)
    assertEquals(168_000L, AnalyticsCalculator.computeAccountBalance(acc, db.transactionDao().getAllLedger()))
  }

  @Test
  fun multiCurrencyBudgetWithRefundsAndRecurringIdempotency_workAccurately() = runBlocking {
    val now = System.currentTimeMillis()
    val bdtAcc = AccountEntity(id = "acc_bdt_b", name = "BDT", accountType = "CASH", currencyId = bdt.id, openingBalanceMinor = 500_000L)
    repo.saveAccount(bdtAcc)

    // Budget in USD ($100 = 10,000 minor) for Food
    val usdBudget = BudgetEntity(id = "b_usd", name = "Food USD", limitMinor = 10_000L, currencyId = usd.id, categoryId = "cat_food")
    repo.saveBudget(usdBudget)

    // Expense ৳3,000 (= $25 at 120 BDT/USD -> 2,500 USD minor) + Refund ৳600 (= $5 -> 500 USD minor)
    repo.saveTransaction(type = TransactionType.EXPENSE, amountMinor = 300_000L, accountId = bdtAcc.id, categoryId = "cat_food", dateMillis = now, description = "Dinner").getOrThrow()
    repo.saveTransaction(type = TransactionType.REFUND, amountMinor = 60_000L, accountId = bdtAcc.id, categoryId = "cat_food", dateMillis = now, description = "Partial refund").getOrThrow()

    val statuses = AnalyticsCalculator.computeBudgetStatuses(
      budgets = db.planningDao().getAllBudgets(),
      transactions = db.transactionDao().getAll(),
      now = now,
      currencies = mapOf(bdt.id to bdt, usd.id to usd),
      baseCurrency = bdt,
      latestRateLookup = { f, t -> if (f == usd.id && t == bdt.id) "120.00" else null },
    )
    assertEquals(10_000L, statuses.single().limitMinor)
    assertEquals(2_000L, statuses.single().spentMinor) // $25 - $5 = $20.00 (2,000 minor)
    assertFalse(statuses.single().isExceeded)

    // Recurring rule idempotency
    val rule = RecurringRuleEntity(
      id = "rec_rent",
      title = "Internet Bill",
      transactionType = TransactionType.EXPENSE.name,
      amountMinor = 50_000L,
      currencyId = bdt.id,
      accountId = bdtAcc.id,
      categoryId = "cat_utilities",
      recurrenceType = RecurrenceType.MONTHLY.name,
      startDate = now,
      nextDueDate = now,
    )
    repo.saveRecurringRule(rule)
    assertTrue(repo.postRecurringOccurrence(rule.id).isSuccess)
    // Next due date moved forward by 1 month; attempting duplicate key on same date is impossible
    val updatedRule = db.planningDao().getRecurringRuleById(rule.id)!!
    assertTrue(updatedRule.nextDueDate > now)
    assertEquals(1, db.planningDao().getAllOccurrences().size)
  }

  @Test
  fun repository_enforcesAccountCurrencyLockBaseSwitchRecalculationSavingsOverdraftAndEmptyTrash(): Unit = runBlocking {
    val now = System.currentTimeMillis()
    val usdAcc = AccountEntity(id = "acc_lock", name = "USD Wallet", accountType = "CASH", currencyId = usd.id, openingBalanceMinor = 5_000L)
    repo.saveAccount(usdAcc).getOrThrow()

    // Record $10 expense -> converted at 120 BDT/USD = 120,000 BDT minor
    val tx = repo.saveTransaction(
      type = TransactionType.EXPENSE,
      amountMinor = 1_000L,
      accountId = usdAcc.id,
      categoryId = "cat_food",
      dateMillis = now,
      description = "Snack",
    ).getOrThrow()
    assertEquals(120_000L, tx.baseAmountMinor)

    // Attempt to change account currency while transactions exist -> rejected
    val currencySwitch = repo.saveAccount(usdAcc.copy(currencyId = bdt.id))
    assertTrue(currencySwitch.isFailure)

    // Switch base currency to USD -> existing tx recalculates baseAmountMinor to native USD 1,000 minor and rate = "1"
    repo.saveCurrency(usd, makeBase = true)
    val reloadedTx = db.transactionDao().getById(tx.id)!!
    assertEquals(1_000L, reloadedTx.baseAmountMinor)
    assertEquals("1", reloadedTx.exchangeRate)

    // Savings overdraft rejected
    val goal = SavingsGoalEntity(id = "g_over", name = "Trip", targetMinor = 50_000L, currentMinor = 10_000L, currencyId = bdt.id)
    repo.saveGoal(goal)
    val overdraft = repo.recordSavingsContribution(goal.id, amountMinor = 15_000L, isWithdrawal = true, note = "Too much")
    assertTrue(overdraft.isFailure)
    assertEquals(10_000L, db.planningDao().getGoalById(goal.id)!!.currentMinor)

    // Trash + emptyTrash deletes trashed records & receipt files cleanly while keeping active records
    val receiptsDir = java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "test_receipts").apply { mkdirs() }
    val trashedReceipt = java.io.File(receiptsDir, "trashed.jpg").apply { writeText("img") }
    val trashedTx = repo.saveTransaction(
      type = TransactionType.EXPENSE,
      amountMinor = 500L,
      accountId = usdAcc.id,
      categoryId = "cat_food",
      dateMillis = now - 500L,
      description = "To trash",
      attachmentPaths = listOf(trashedReceipt.absolutePath),
      syncAttachments = true,
    ).getOrThrow()
    repo.softDeleteTransaction(trashedTx.id)
    assertTrue(db.transactionDao().getById(trashedTx.id)?.deletedAt != null)

    repo.emptyTrash(receiptsDir)
    assertNull(db.transactionDao().getById(trashedTx.id))
    assertFalse(trashedReceipt.exists())
    assertNotNull(db.transactionDao().getById(tx.id))
    receiptsDir.deleteRecursively()
  }
}
