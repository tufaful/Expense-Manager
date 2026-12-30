# Feature Guide & Product Specification (PRD & SRS)

This guide gives you a clear tour of every screen and capability inside **Expense Manager**—designed around speed, accuracy, and total offline privacy.

## Design & Privacy Experience
- **Platform:** Native Android app (Kotlin, Jetpack Compose, Material Design 3, Room SQLite; supports Android 7.0+ / `minSdk = 24`, `targetSdk = 37`).
- **Look & Feel:** Authentic Android Material 3 Light (`#0B57D0` accent, `#F6F8FC` / `#FFFFFF` tonal surfaces) and Dark (`#A8C7FA` accent, `#0F131A` / `#161B24`), adapting smoothly with a bottom `NavigationBar` on phones and a side `NavigationRail` on tablets/foldables.
- **Your Privacy First:** 100% offline with zero `INTERNET` permission, zero ads, and seamless **English / বাংলা** switching (including optional Bengali numerals `১২৩`).

---

## What You Will Find in Each Section

### 1. Overview (Home Dashboard)
- See your total balance right at the top—with a quick toggle to hide amounts when someone is nearby—alongside your Income, Net Expense, Net Cash Flow, and Savings Rate.
- Switch time periods or custom date ranges to review Today's Expense, Net After Debt, your accounts carousel, budget progress, savings goals, 6-month cash flow chart, category donut chart, upcoming bills, and debt reminders.

### 2. Ledger (Your Running Passbook)
- **Clean, Default-Hidden Filters:** Keep your transaction feed clutter-free until you tap **Filter** to narrow down by Type, Account, Category, or Minimum Amount. A badge reminds you whenever filters are active.
- **True Chronological Running Balance on Every Row:** No matter how you sort your list, you see the exact balance after each transaction:
  - *Single Account Filter*: Your exact passbook balance for that account in its native currency.
  - *Attribute Filter (Category / Type / Search / Min Amount)*: Your cumulative net running total across matching entries plus account balance context.
  - *All Accounts (Unfiltered)*: Your total portfolio net worth in your base currency plus per-account balance notes (`Source → Destination` on transfers).
- **Everyday Recovery & Control:** Sort entries, multi-select to soft-delete in bulk, tap **Undo** right away, restore or **Empty Trash** permanently, inspect double-entry lines, issue refunds, or create compensating reversals without erasing history.

### 3. Accounts, Categories & Lookups
- Create Cash, Bank, MFS, Savings, Credit Card, or Custom accounts with opening balances, quick balance reconciliations, archive/restore controls, and per-account histories (account currency stays protected once transactions exist).
- Mark a **Default Account** for instant entry (used automatically when Dashboard is on **`All`**), and **long-press & drag** active accounts to reorder them. Dashboard account tabs display **`All`** on the left followed by newest-to-oldest (or your custom order).
- Organize Income and Expense using 2-level **Parent → Subcategory** lists, and start cleanly with zero fake demo transactions.
- Customize your own **Payees/Payers**, **Payment Methods**, and **Statuses** anytime inside **More → Lookups**, while **Audit Log** automatically retains up to **7 days or 100 entries**.

### 4. Plan & Financial Calendar
- **Budgets:** Create multi-category budgets in any currency (with automatic FX conversion and refund offsets), alert thresholds, and optional rollover carryovers.
- **Savings Goals:** Create/edit goals and track deposits and overdraft-protected withdrawals without artificially inflating your operating income.
- **Debts & Receivables:** Keep loan principal separate from interest paid or received, track installment schedules, pick due dates, and toggle overdue/upcoming reminders.
- **Recurring Rules:** Set daily, weekly, monthly, yearly, or custom **Every N Days** schedules with custom next-due dates, pause/resume controls, catch-up posting, and duplicate protection (`ruleId_yyyyMMdd`).
- **Financial Calendar:** See your transactions, recurring bills, debt due dates, and custom events together on one monthly calendar.

### 5. Reports, Drill-Downs & Complete Exports
- **Default-Hidden 3-Step Filters:** Tap **Filters** to open the segmented drawer (**1. Date → 2. Account → 3. More**) with 10 filter dimensions and removable active filter chips.
- **One-Tap Drill-Downs:** Tap any of the 5 Summary cards (*Income*, *Expense*, *Avg Daily Spend*, *Net Cash Flow*, *Highest Expense Day*) or any row across all 9 grouping views (*Category*, *Subcategory*, *Account*, *Day*, *Week*, *Month*, *Payee*, *Payment Method*, *Status*) to jump straight into matching transactions—then tap any row to open its editor directly.
- **Full-Field Localized Exports:** Share or save complete **CSV** (UTF-8 BOM), 3-sheet **Excel (`.xlsx`)**, or paginated **PDF / Print** reports (with full বাংলা rendering) including your Summary, Grouped Breakdown, and all 26 transaction fields plus splits.

### 6. Smart Transaction Editor, Widgets & Reminders
- **Splits, Built-In Calculator & Discard Protection:** Split one receipt across multiple categories, evaluate math right in the amount field, pick dates/times safely across timezones with full rotation state preservation, and rely on discard confirmation (with swipe-down dismiss disabled) whenever edits are unsaved.
- **Voice & Multi-Receipt Photos:** Speak entries in English or বাংলা, attach **up to 10 receipt photos** via Camera or zero-permission `PickMultipleVisualMedia` Photo Picker, remove individual photos cleanly, and inspect them anytime in the full-screen **swipeable pinch-to-zoom viewer**—kept lightweight with no heavy OCR bundle.
- **Widgets, Reminders & About:** Pin localized **Balance Summary** and **Budget Progress** widgets to your home screen, rely on bilingual offline **WorkManager** notifications, and review your app details on the clean, version-free **About** screen.
