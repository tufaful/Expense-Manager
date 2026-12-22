# Security Policy

Your financial privacy is the foundation of **Expense Manager**. The app intentionally omits the `INTERNET` permission—your accounts, transactions, receipts, and backups stay strictly on your device.

## How Your Data Is Protected

- **PIN Lock With Brute-Force Protection**: Your PIN is hashed with salted `PBKDF2WithHmacSHA256` and verified using constant-time byte comparison, backed by exponential cooldown lockouts after repeated failed attempts.
- **Biometric Unlock & Auto-Lock**: Unlock securely with your device's hardware-backed `BiometricPrompt`, and let the lifecycle auto-lock timer protect your screen whenever you leave the app.
- **Encrypted Backups**: When you set a backup password, your `.emzip` or `.embackup` archive is protected with PBKDF2 key derivation and **AES-256-GCM** authenticated encryption plus tamper verification.
- **Safe Receipt & Export Handling**: Restored receipt attachments are strictly confined to the app's private receipts folder, and exported CSV text cells neutralize spreadsheet formula prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`) to protect you when opening files in Excel or Sheets.
- **Screen & Cloud Backup Privacy**: You can block screenshots and recent-app previews with `FLAG_SECURE`, and OS auto-backup is disabled so Android never copies your database to unencrypted cloud storage.

## Reporting a Security Issue

If you notice a vulnerability—whether in backup encryption, PIN locking, database migrations, receipt path handling, or export sanitization—please do not post exploit details in a public issue. Instead, open a private GitHub Security Advisory or contact the maintainer privately with steps to reproduce and the affected area so it can be fixed quickly.
