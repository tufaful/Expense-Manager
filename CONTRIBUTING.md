# Contributing to Expense Manager

Thank you for wanting to help improve **Expense Manager**! Because people rely on this app for their real money and private records, every change you contribute should protect accounting accuracy, offline privacy, and test reliability.

---

## Principles to Keep in Mind

1. **Keep It 100% Offline**
   - Do not add `INTERNET` or `ACCESS_NETWORK_STATE` permissions, analytics SDKs, ads, or cloud services.
   - Keep both the **Full Offline** (`-PocrMode=offline`) and **Lite Play Services** (`-PocrMode=lite`) OCR implementations working cleanly.
2. **Protect Exact Accounting**
   - Never use `Float` or `Double` for storing or calculating money.
   - Store amounts as signed `Long` minor units and use `MoneyMath` (`BigDecimal` with `RoundingMode.HALF_EVEN`) for currency conversion.
   - Whenever you write, edit, refund, reverse, delete, or restore a transaction, update `ledger_entries` atomically inside `db.withTransaction { ... }`.
3. **Preserve User Data Across Upgrades**
   - If you change `ExpenseDatabase`, increment `SCHEMA_VERSION` and add a safe, deterministic `Migration` so existing users never lose records.
   - Keep `.emzip` and `.embackup` restore compatibility intact in `BackupExportManager`.
4. **Build Accessible, Bilingual UI**
   - Follow the Material 3 Light and Dark semantic tokens in `MaterialTheme.colorScheme` and `FinanceTheme.colors` (avoid hardcoded hex colors in composables).
   - Add every user-facing string to both `EnStrings` and `BnStrings` in `AppStrings.kt`.
   - Give interactive controls at least `48.dp` touch targets, meaningful `contentDescription` labels, and `testTag` modifiers on primary actions.

---

## Checking Your Changes Before You Open a PR

Run these commands with **JDK 21** before submitting your pull request:

```bash
# Build the default Offline Debug APK
./gradlew assembleDebug

# Check that the Lite Play Services OCR mode still compiles
./gradlew :app:compileDebugKotlin -PocrMode=lite

# Run all accounting, export, security & Robolectric tests
./gradlew :app:testDebugUnitTest
```

Whenever you touch financial math, report filters, exports, encryption, or database migrations, please add or update tests in `app/src/test/java/com/example/` so future users stay protected.
