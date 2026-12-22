# Financial Business Rules

1. **Exact Minor-Unit Arithmetic:** All monetary values are stored as signed `Long` minor units (e.g., `100` = `1.00` for 2-decimal currencies). Multi-currency conversions use `BigDecimal` with `RoundingMode.HALF_EVEN` to avoid floating-point drift.
2. **Authoritative Account Balances:** `account_balance = opening_balance_minor + SUM(ledger_entries.signed_amount_minor)`. Deleted (`deleted_at != null`) transactions are excluded from active ledger postings.
3. **Progressive Running Balances (Passbook Accuracy):**
   - Running balances are always computed in **strict chronological order** (`transactionDate ASC`, tie-broken deterministically), regardless of the user's current UI display sort (e.g., Newest First or Highest Amount).
   - **Account Filter Active:** Displays the exact native-currency passbook balance of the selected account after each transaction (accounting for source debits/fees and destination credits on transfers).
   - **Attribute Filter Active (Category, Type, Search, or Min Amount):** Displays the chronologically cumulative net balance across the matching filtered records alongside the primary account's post-transaction balance.
   - **Unfiltered (All Accounts):** Displays the running total portfolio net worth in base currency (`SUM` of all active non-deleted accounts' balances at that point in time) plus per-account balance context (including both source and destination balances for transfers).
4. **Transfers:** Debit source account (`-amount - fee`), credit destination account (`+destinationAmount`). Principal transfer amounts are excluded from operating income/expense KPIs and reports; fees remain recorded as expenses.
5. **Refunds:** Credit the receiving account and offset expenses so reporting reflects net spend (`expense - refund`).
6. **Compensating Reversals:** Historical transactions are never destructively mutated to fake a cancellation. Reversing creates an `ADJUSTMENT` transaction with inverted ledger postings linked via `related_transaction_id` and marks the original `is_reversed = true`.
7. **Split Transactions:** Single receipts can be divided across multiple `(category_id, subcategory_id, amount_minor, note)` split rows stored in `transaction_splits`. Report category/subcategory analytics and exports expand split lines accurately without double-counting parent totals.
8. **Savings Goals:** Goal contributions track progress separately without inflating operating income.
9. **Debts & Receivables:** Borrowed/repaid principal posts as `DEBT_PRINCIPAL` (excluded from income/expense KPIs). Interest paid posts as `EXPENSE`; interest received posts as `INCOME`.
10. **Budgets & Rollover:** Supports multi-category junction mapping (`budget_categories`), customizable warning thresholds, and rollover carryovers (`rollover_carry_minor`).
11. **Recurring Rules:** Deterministic `ruleId_yyyyMMdd` occurrence keys paired with a SQLite `UNIQUE` constraint strictly prevent duplicate occurrence generation on retry or catch-up.
12. **Category Hierarchy:** Root categories have `parent_id = NULL`; subcategories must reference an active root category of matching `INCOME`/`EXPENSE` type. Maximum hierarchy depth = 2.
