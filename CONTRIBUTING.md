# Contributing to Expense Manager

Thank you for helping improve **Expense Manager**! Because this is an accounting and privacy-critical application, contributions must preserve strict correctness, offline guarantees, and test coverage.

---

## Core Engineering Principles

1. **Zero Network / Zero Telemetry**
   - Never add `INTERNET` or `ACCESS_NETWORK_STATE` permissions, external analytics SDKs, or cloud dependencies.
2. **Exact Monetary Accounting**
   - Never represent currency amounts using `Float` or `Double` for storage or arithmetic.
   - Always store amounts as signed `Long` minor units and use `MoneyMath` (`BigDecimal` with `RoundingMode.HALF_EVEN`) for exchange rate conversions.
   - Any transaction write, edit, refund, reversal, delete, or restore must atomically update `ledger_entries` inside `db.withTransaction { ... }`.
3. **Database & Backup Compatibility**
   - Schema modifications in `ExpenseDatabase` must increment `SCHEMA_VERSION` and provide a deterministic `Migration` preserving existing data.
   - Maintain backward compatibility for `.emzip` / `.embackup` restore parsing in `BackupExportManager`.
4. **UI, Accessibility & Localization**
   - Adhere to the Classic iOS Light & Pure OLED Dark semantic tokens in `FinanceTheme.colors` (avoid hardcoded hex colors in composables).
   - Add user-facing strings to both `EnStrings` and `BnStrings` inside `AppStrings.kt`.
   - Maintain minimum `48.dp` touch targets, `contentDescription` on interactive icons/images, and `testTag` modifiers on primary controls.

---

## Local Verification Workflow

Before opening a pull request, ensure the Android app builds cleanly and all JVM/Robolectric tests pass:

```bash
./gradlew assembleDebug
./gradlew :app:testDebugUnitTest
```

Add or update corresponding test cases in `app/src/test/java/com/example/` whenever changing domain math, report filters, export schemas, security crypto, or Room migrations.
