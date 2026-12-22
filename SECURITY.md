# Security Policy

**Expense Manager** is built as a strictly offline personal finance application with zero network access (`INTERNET` permission is intentionally omitted from `AndroidManifest.xml`).

## Security Controls Implemented

- **PIN Authentication**: User PINs are hashed with salted `PBKDF2WithHmacSHA256` (`SecurityManager`) and verified using constant-time byte comparison, protected by exponential failed-attempt lockouts.
- **Biometric Unlock & Session Timeout**: Hardware-backed `BiometricPrompt` integration paired with DataStore-persisted lifecycle auto-lock timeouts.
- **Encrypted Backups**: Password-protected backups (`.emzip`, `.embackup`) use PBKDF2 key derivation paired with `AES/GCM/NoPadding` authenticated encryption.
- **CSV Formula Neutralization**: Exported CSV text fields sanitize spreadsheet formula prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`) to prevent CSV/Excel injection attacks.
- **Screen & OS Backup Protections**: Optional `FLAG_SECURE` screen-capture blocking and explicit OS auto-backup exclusion (`android:allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`).

## Reporting a Vulnerability

If you discover a security issue (for example, in backup encryption, PIN validation, SQLite/migration handling, or export sanitization), please avoid disclosing exploit details publicly in an issue tracker. Instead, open a private security advisory on GitHub or report details directly to the repository maintainer with reproduction steps and affected components.
