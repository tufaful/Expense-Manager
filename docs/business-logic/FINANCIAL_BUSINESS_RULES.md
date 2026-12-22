# How Your Numbers Stay Accurate (Financial Rules)

Every balance, summary card, and budget inside **Expense Manager** follows strict double-entry accounting rules so you can trust what you see:

1. **No Rounding Drift:** Your amounts are stored as exact integer minor units (`Long`, e.g., `100` = `1.00` for 2-decimal currencies). Whenever you convert between currencies, the app uses `BigDecimal` with `RoundingMode.HALF_EVEN` instead of imprecise floating-point math.
2. **True Ledger-Backed Balances:** Every account balance equals `opening_balance + sum of active ledger entries`. Soft-deleted transactions in your Trash are immediately excluded from your live balances—and restoring them puts back the exact original sign (so negative reconciliations, reversals, and payable debt payments never flip sign).
3. **Chronological Running Balances (Passbook Style):**
   - No matter how you sort your Ledger (newest first, oldest first, highest amount), your running balance is always calculated in strict chronological order so it reads like a real bank passbook.
   - *When you filter by one account:* You see that account's exact balance in its own currency after each entry (including transfer fees and destination credits).
   - *When you filter by category, type, search, or amount:* You see the cumulative net total of your matching transactions alongside the account balance.
   - *When you view all accounts:* You see your total portfolio net worth in your base currency plus per-account balances (`Source → Destination` for transfers).
4. **Transfers Keep Income & Expense Clean:** When you move money between your own accounts, your source account is debited (`-amount - fee`) and your destination account is credited (`+destinationAmount`). Missing destination amounts on cross-currency transfers auto-convert using your saved FX rate. The transferred principal never inflates your income or spending totals, while any transfer fee accurately counts as an expense in your summaries, Today's Expense, and grouped reports.
5. **Refunds Reduce Your Net Expense Honestly:** Refunds credit your account and offset expenses so your net spending stays accurate (`expense - refund`, clamped at `0`). Even if your refunds exceed your expenses in a period, your **Net Cash Flow** still shows the real positive surplus (`income + refunds - expense`).
6. **Reversals Never Erase Your History:** When you reverse a transaction, the app marks the original as reversed and records a matching compensating `ADJUSTMENT` entry linked to it, keeping a transparent audit trail.
7. **Split Receipts Without Double Counting:** When you split one receipt across multiple categories, your reports and exports expand each split line under its true category/subcategory while keeping the parent total counted only once.
8. **Savings Goals Stay Separate From Income:** Putting money toward a savings goal tracks your progress without falsely raising your operating income or altering your bank cash balance.
9. **Debts Separate Principal From Interest:** Money you borrow or repay as loan principal posts as `DEBT_PRINCIPAL` (kept out of your income/expense KPIs). Only interest you pay counts as `EXPENSE`, and interest you receive counts as `INCOME`.
10. **Multi-Currency Budgets & Rollovers:** Budgets track across one or multiple categories, support warning thresholds and rollover carryovers, convert transactions into your budget's own currency automatically, and offset matching refunds accurately.
11. **No Duplicate Recurring Bills:** Each scheduled occurrence uses a unique deterministic key (`ruleId_yyyyMMdd`) enforced by SQLite, so retries or catch-up runs can never post the same bill twice.
12. **Clean 2-Level Categories:** Keep your categories tidy with parent categories and optional subcategories of matching `INCOME` or `EXPENSE` type (maximum depth = 2).
