# Expense Manager (খরচ ব্যবস্থাপক)

Take complete control of your personal finances **100% offline**—your records stay on your Android phone, never on a cloud server, with **zero `INTERNET` permission, zero ads, and zero trackers**.

Built for everyday clarity and accounting precision, Expense Manager pairs an authentic **Android Material 3 Light & Dark** interface with a true double-entry ledger, bilingual **English & বাংলা** support, multi-receipt photo attachments with zoom viewing, and full-field reports you can export anytime.

---

## Which Download Should You Choose?

If you are downloading from **GitHub Releases** (or installing from **Google Play Store**), pick the version that best fits your phone:

| Download File | Best For You If... |
| :--- | :--- |
| **`playstore.aab`** | You install from the **Google Play Store** (Play delivers only the files your phone needs for the smallest install size). |
| **`arm64-v8a.apk`** | You use a modern 64-bit Android phone (**recommended for direct downloads**). |
| **`armeabi-v7a.apk`** | You use an older 32-bit Android phone. |
| **`universal.apk`** | You are unsure about your phone's CPU type or are installing on an emulator. |

> All builds share the same app ID (`com.tufaful.expensemanager`), so you can keep your data safely when updating or switching between variants using your encrypted backups.

---

## What You Can Do

### Track Every Penny Accurately
- **Exact Double-Entry Accounting**: Every income, expense, transfer, refund, and adjustment updates your account balances using exact integer minor units (paisa/cents)—so you never encounter rounding errors.
- **Filter-Aware Progressive Running Balances**: See your true chronological balance right beneath every transaction row, no matter how you sort your list:
  - *Filter by one account*: View that account's exact passbook balance after each entry.
  - *Filter by category, type, search, or amount*: Track the cumulative running total of your matching transactions alongside the account balance.
  - *View all accounts*: Check your total portfolio net worth in your base currency plus per-account balances (`Source → Destination` on transfers).
- **Splits, Multi-Currency & 2-Level Categories**: Divide a single receipt across multiple categories, manage parent and subcategories (up to 2 levels), track multiple currencies with historical FX rates, and customize your own Payees/Payers, Payment Methods, and Statuses.
- **Safe Reversals & Trash Recovery**: Reverse a mistake cleanly without losing history, or recover/permanently clear soft-deleted entries anytime via **Undo**, **Trash**, or **Empty Trash** (your balances and signs always restore accurately).

### Plan Ahead & Stay on Schedule
- **Budgets with Rollover**: Set multi-category budgets in any currency (with automatic FX conversion and refund offsets), warning thresholds, and optional rollover carryovers.
- **Savings Goals**: Track deposits and overdraft-safe withdrawals toward your goals without artificially inflating your income.
- **Debts & Receivables**: Separate loan principal from interest paid or earned, track installments, and keep an eye on due dates with per-debt reminders.
- **Recurring Rules, Calendar & Reminders**: Automate daily, weekly, monthly, yearly, or custom N-day bills without duplicate entries, pause/resume schedules anytime, and view everything on your Financial Calendar with localized offline reminders.

### Analyze Your Spending & Export Everything
- **Clean, Default-Hidden Filters**: Both **Ledger** and **Reports** hide filter drawers until you tap **Filters**, giving you an uncluttered view of your numbers. In Reports, filter smoothly across 3 steps (`1. Date` → `2. Account` → `3. More`).
- **One-Tap Drill-Downs**: Tap any of the 5 Summary cards (*Income*, *Expense*, *Avg Daily Spend*, *Net Cash Flow*, *Highest Expense Day*) or any row in **Groups** (Category, Subcategory, Account, Day, Week, Month, Payee, Payment Method, Status) to jump directly to matching transactions—and tap any transaction to open its editor immediately.
- **Complete Exports (CSV, Excel `.xlsx`, PDF & Print)**:
  - **CSV**: Spreadsheet-safe UTF-8 BOM (formula-injection neutralized) with Period Summary, Grouped Breakdown, and all 26 transaction columns plus splits in English or বাংলা.
  - **Excel (`.xlsx`)**: 3 ready-to-use localized sheets (*Summary*, *Grouped Breakdown*, and 26-column *Transactions*).
  - **PDF & System Print**: Paginated A4 reports (with bundled Bengali font support) ready to save or print right from your phone.

### Save Time with Smart Entry & Personalize Your App
- **Multi-Receipt Photos & Full-Screen Zoom**: Attach multiple receipt photos per transaction (up to 10 at once via Android's zero-permission Photo Picker or Camera), remove any single receipt anytime, and tap any thumbnail to view full-screen with pinch-to-zoom and swipe navigation.
- **Bilingual Voice Entry & Inline Calculator**: Speak transactions in English or বাংলা (including word numbers like `হাজার`, `লাখ` and relative dates like `আজ` / `yesterday`), and calculate quick totals directly inside the amount field.
- **Custom Account Tabs, Default Account & Drag Reorder**: Browse your Dashboard with **`All`** pinned on the left and active accounts ordered **newest → oldest**—or **long-press and drag** cards in **Accounts** to set your own serial order. Mark one **Default Account** so quick entries pre-select it automatically whenever you are on `All`.
- **Safe Transaction Entry Modal**: Disable accidental swipe-down closes inside the income/expense editor, preserve in-progress edits on rotation, and confirm before discarding unsaved changes.
- **Interactive Dashboard Drill-Downs**: Tap any Dashboard metric row to inspect matching breakdowns, charts, and transactions without leaving your overview.
- **English / বাংলা UI, Material 3 Dark Mode & Widgets**: Switch languages or Bengali numerals (`১২৩`) anytime, enjoy calm Material 3 Light or Dark themes, hide balances everywhere cleanly, and pin localized balance & budget widgets to your home screen.

### Keep Your Data Private & Backed Up
- **Zero-Network Privacy & Clean Start**: No `INTERNET` permission, no cloud sync, no ads, no analytics tracking, and no pre-loaded demo transactions—only essential starter currencies, categories, and payment lookups.
- **App Lock, Screen Protection & Bounded Audit History**: Lock your finances with a salted PBKDF2 PIN (with brute-force cooldown protection), fingerprint/face unlock (`BiometricPrompt`), auto-lock timer, and optional screenshot blocking (`FLAG_SECURE`). Action logs auto-prune to at most **7 days or 100 entries**.
- **Encrypted Backups (`.emzip` / `.embackup`)**: Export your full database plus receipt photos—or just settings/categories—protected with **AES-256-GCM** encryption. You always see a preview of your records before anything is restored.

---

## Building From Source

If you want to compile or test the app yourself:

- **App ID**: `com.tufaful.expensemanager` (`namespace = "com.example"`)
- **Requirements**: JDK 21, Android SDK (`compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`)

```bash
# Build the lightweight Debug APK
./gradlew assembleDebug

# Run all accounting, export, security & Robolectric tests
./gradlew :app:testDebugUnitTest
```

For signed, R8-shrunk release builds (`arm64-v8a`, `armeabi-v7a`, `universal`, and `playstore.aab`), see the [Release Guide](docs/product/RELEASE_GUIDE.md).

---

## Explore All Guides

- **Getting Started & Daily Use**: [User Manual (English / বাংলা)](docs/product/USER_MANUAL.md)
- **Features & App Flow**: [Feature Guide & Specification](docs/product/PRD_AND_SRS.md)
- **How Your Numbers Are Calculated**: [Financial & Accounting Guide](docs/business-logic/FINANCIAL_BUSINESS_RULES.md)
- **Privacy, Lock & Encryption**: [Privacy Policy](PRIVACY_POLICY.md) • [Security & Privacy Guide](docs/security/SECURITY_AND_PRIVACY.md) • [Security Policy](SECURITY.md)
- **Backups & Exports**: [Backup & Export Guide](docs/backup/BACKUP_AND_EXPORT_SPEC.md)
- **Installing, Releasing & Verification**: [Play Store Guide (বাংলা)](docs/product/PLAY_STORE_PUBLISHING_GUIDE.md) • [Release Guide](docs/product/RELEASE_GUIDE.md) • [Test & Change Log](docs/product/TEST_BUILD_CHANGELOG.md)
- **Under the Hood (For Contributors)**: [System Architecture](docs/architecture/SYSTEM_ARCHITECTURE.md) • [Database Guide](docs/database/DATABASE_SPECIFICATION.md) • [Contributing Guide](CONTRIBUTING.md) • [Docs Index](docs/README.md)
