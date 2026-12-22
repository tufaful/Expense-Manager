# Security & Privacy Guide

You should never have to trade your financial privacy to track your spending. Here is exactly how **Expense Manager** keeps your data safe on your phone:

- **Zero-Network Guarantee:** The app's `AndroidManifest.xml` intentionally omits `android.permission.INTERNET`. There are no remote servers, no ads, no third-party analytics, and no account sign-ups. *(Even in the optional **Lite Play Services** build, the app itself has zero `INTERNET` permission—Google Play Services handles the one-time OCR model download in its own system process.)*
- **Your PIN & Lockout Protection:**
  - When you create a PIN, it is hashed with salted `PBKDF2WithHmacSHA256` (100,000 iterations, 16-byte `SecureRandom` salt) and checked in constant time (`MessageDigest.isEqual`). Your raw PIN is cleared from memory right away and is never saved or logged.
  - After 5 wrong attempts in a row, the app enforces an increasing cooldown (`30s → 60s → 120s → 240s`, up to `300s`). Unlocking with the correct PIN or your biometric resets the counter immediately.
- **Biometric Unlock:** Unlock effortlessly with your phone's hardware-backed fingerprint or face prompt (`BiometricPrompt`).
- **Automatic Session Lock:** When you switch away from the app, elapsed background time is tracked securely via DataStore (`UserPrefsStore`). Once it passes the timeout you chose, your app locks automatically.
- **Screenshot & Preview Blocking:** Turn on **Screen Protection** (`FLAG_SECURE`) to hide your balances from screenshots, screen recording, and Android's recent-apps switcher.
- **Password-Encrypted Backups:** When you set a password for your `.emzip` or `.embackup` file, your backup is locked with `PBKDF2WithHmacSHA256` (120,000 iterations, 16-byte salt) and **AES-256-GCM** authenticated encryption (`EXPENSE_MANAGER_ENC_V1`) with a SHA-256 integrity check so any tampering is rejected before restore.
- **Safe Receipt Storage:** When you restore a backup, receipt photos are checked against strict filename rules, zip-bomb limits (`500` entries / `50 MB` uncompressed), and confined strictly inside the app's private `filesDir/receipts/` folder.
- **Safe Spreadsheets When You Export:** Any CSV text field starting with formula characters (`=`, `+`, `-`, `@`, `\t`, `\r`) is prefixed with `'` so opening your export in Excel or Google Sheets cannot trigger unwanted formulas.
- **No Unencrypted Cloud Copies:** Android auto-backup is explicitly disabled (`android:allowBackup="false"`, paired with `backup_rules.xml` and `data_extraction_rules.xml`) so your financial database is never silently uploaded to cloud storage.
- **On-Device Database Security Scope:** Your local SQLite database is protected by Android's built-in File-Based Encryption (FBE) plus the app's PIN/Biometric lock, `FLAG_SECURE`, and AES-256-GCM backups (SQLCipher is not bundled).
- **Minimal Permissions Only:** You are only asked for `CAMERA` (when you scan a receipt), `RECORD_AUDIO` (when you use voice entry), and `POST_NOTIFICATIONS` (API 33+ reminders). Choosing a receipt from your gallery uses Android's zero-permission **Photo Picker** (`PickVisualMedia`).
