# Security & Privacy Specification

- **Zero-Network Architecture:** `AndroidManifest.xml` intentionally omits `android.permission.INTERNET`. There are zero cloud endpoints, zero third-party SDK trackers, and zero advertisements.
- **PIN Authentication & Lockout Protection:**
  - PINs are hashed with salted `PBKDF2WithHmacSHA256` (100,000 iterations, 16-byte `SecureRandom` salt) and verified in constant time via `MessageDigest.isEqual` (`SecurityManager`). Plaintext PINs are cleared from memory arrays immediately and never stored or logged.
  - **Brute-Force Lockout:** After 5 consecutive failed PIN attempts, unlocking enforces exponential cooldown lockouts starting at 30 seconds (`30s -> 60s -> 120s -> 240s`, capped at `300s`). Failed attempt counters reset upon successful PIN or Biometric unlock.
- **Biometric Unlock:** Hardware-backed AndroidX `BiometricPrompt` integration (`BiometricHelper`, hosted in `FragmentActivity`).
- **Lifecycle Auto-Lock Timer:** Elapsed background time between `ON_STOP` and `ON_START` is tracked via Jetpack DataStore (`UserPrefsStore`) against the user's configured timeout.
- **Screen Protection:** Optional `FLAG_SECURE` via `WindowManager.LayoutParams` prevents screenshots, screen recording, and OS recent-apps thumbnail previews.
- **Encrypted Backups:** Password-protected backups (`.emzip` / `.embackup`) derive keys using `PBKDF2WithHmacSHA256` (120,000 iterations, 16-byte salt) paired with `AES/GCM/NoPadding` (256-bit key, 12-byte IV, 128-bit authentication tag) and embed a SHA-256 plaintext integrity digest (`EXPENSE_MANAGER_ENC_V1`).
- **Receipt Storage Confinement:** Bundled receipt attachments in backups undergo strict filename allowlisting (`isSafeReceiptFileName`), zip-bomb caps (`500` entries / `50 MB` uncompressed), and canonical directory containment (`filesDir/receipts/`) both during restore and UI rendering.
- **CSV / Excel Export Injection Neutralization:** All exported text cells starting with spreadsheet formula triggers (`=`, `+`, `-`, `@`, `\t`, `\r`) are sanitized with a leading `'` to prevent formula injection attacks when opened in spreadsheet tools.
- **OS Auto-Backup Opt-Out:** Explicitly disabled (`android:allowBackup="false"`) and excluded via `backup_rules.xml` and `data_extraction_rules.xml` so unencrypted cloud backups cannot leak sensitive local databases.
- **SQLite Encryption Scope:** Local SQLite persistence relies on Android's OS-level File-Based Encryption (FBE) alongside app-level PIN/Biometric gating, `FLAG_SECURE`, and AES-256-GCM encrypted backups; SQLCipher is not bundled.
- **Least-Privilege Permissions (Google Play Compliant):** Runtime permissions are requested strictly on demand only for `CAMERA` (receipt capture), `RECORD_AUDIO` (optional voice entry), and `POST_NOTIFICATIONS` (API 33+ reminders). Gallery selection uses the zero-permission Android Photo Picker (`ActivityResultContracts.PickVisualMedia`), with zero storage or dynamic code loading permissions.
