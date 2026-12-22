# Release Readiness & Publishing Guide

This checklist covers everything required to publish **Expense Manager** (`com.tufaful.expensemanager`) cleanly to **GitHub Releases** and **Google Play Console**.

---

## 1. Application Identity & Build Targets

| Setting | Configured Value |
| :--- | :--- |
| **Application ID** | `com.tufaful.expensemanager` |
| **Namespace** | `com.example` |
| **App Title** | `Expense Manager` (15 characters, Play Store compliant) |
| **Minimum SDK** | `24` (Android 7.0) |
| **Target & Compile SDK** | `37` |
| **Local Database** | Room SQLite Schema v3 (`25` entities, deterministic migrations `1->2->3`) |
| **R8 Keep Rules** | `app/proguard-rules.pro` configured for Room, AppWidgets, WorkManager & ML Kit |

---

## 2. Google Play Policy & Data Safety Summary

Use these exact disclosures when filling out the **Google Play Console -> App Content -> Data Safety** and **Permissions** declarations:

- **Does the app collect or share user data?** **No.** `AndroidManifest.xml` declares zero `INTERNET` permission; all accounting data, receipts, and OCR processing remain strictly on-device.
- **Permissions Declared & Justification:**
  - `CAMERA` (Optional runtime): Used solely when the user scans a paper receipt for attachment and on-device ML Kit OCR.
  - `RECORD_AUDIO` (Optional runtime): Used solely when the user taps voice transaction input.
  - `POST_NOTIFICATIONS` (Optional runtime, API 33+): Used for offline WorkManager budget, debt, and recurring reminders.
  - `USE_BIOMETRIC` / `VIBRATE`: Used for local device biometric unlock and keypad haptic feedback.
  - **Photo Selection:** Uses the zero-permission Android **Photo Picker** (`PickVisualMedia`) — no broad media or external storage permissions requested.
- **OS Auto-Backup Exclusion:** `android:allowBackup="false"` paired with `backup_rules.xml` and `data_extraction_rules.xml` ensures sensitive financial databases are never uploaded to unencrypted cloud backups.

---

## 3. GitHub Repository Setup & CI/CD Secrets

Two automated GitHub Actions workflows live in `.github/workflows/`:

1. **`android-ci.yml` (Continuous Integration)**
   - Runs automatically on `push` and `pull_request` to `main` / `master`.
   - Executes `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`, and `./gradlew :app:lintDebug`, uploading test reports and Debug APK artifacts.

2. **`android-release.yml` (Release Builds & GitHub Releases)**
   - Triggered on version tags (e.g., `git tag v1.0.0 && git push origin v1.0.0`) or manually via **Actions -> Android Release -> Run workflow**.
   - Runs the full test suite and builds signed `.apk` + Play Store `.aab` bundles.

### Required GitHub Secrets for Signed Releases

To enable signed Release APK/AAB generation in GitHub Actions (**Settings -> Secrets and variables -> Actions**):

| Secret Name | How to Generate / Value |
| :--- | :--- |
| `SIGNING_KEYSTORE_BASE64` | Base64-encoded upload keystore: `base64 -w 0 my-upload-key.jks` |
| `STORE_PASSWORD` | Upload keystore password |
| `KEY_PASSWORD` | Password for key alias `upload` |

*(Never commit `.jks`, `.keystore`, or `.env` files to the repository—all are excluded in `.gitignore`.)*

---

## 4. Pre-Release Verification Commands

```bash
# Run all Unit & Robolectric Tests (accounting, exports, security, path confinement)
./gradlew :app:testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Run Android Lint verification
./gradlew :app:lintDebug

# Build Play Store Release Bundle (requires upload keystore / CI secrets)
./gradlew :app:bundleRelease
```
