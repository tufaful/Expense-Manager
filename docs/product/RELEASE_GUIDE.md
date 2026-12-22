# Release & Download Guide

Whether you are **downloading Expense Manager for your phone** or **publishing a new release on GitHub or Google Play**, this guide gives you every step clearly.

---

## 1. Choosing the Right Download for Your Phone

All downloads use the same app identity (`com.tufaful.expensemanager`), require Android 7.0 or newer (`minSdk = 24`), and declare **zero `INTERNET` permission**.

| File | OCR Engine | Best Choice For You If... |
| :--- | :--- | :--- |
| **`expense-manager-<tag>-playstore.aab`** | Full Offline | You are uploading to or installing from the **Google Play Store** (Play automatically delivers only the slice your device needs). |
| **`expense-manager-<tag>-offline-arm64-v8a.apk`** | Full Offline (built-in) | You have a modern 64-bit Android phone and want instant offline OCR (**recommended direct download**). |
| **`expense-manager-<tag>-offline-armeabi-v7a.apk`** | Full Offline (built-in) | You use an older 32-bit Android phone and want built-in offline OCR. |
| **`expense-manager-<tag>-offline-universal.apk`** | Full Offline (built-in) | You are unsure which CPU your phone uses or want to install on an emulator. |
| **`expense-manager-<tag>-lite-playservices.apk`** | Play Services (on-demand) | You want the **smallest direct APK**; Google Play Services downloads the OCR module once on your first receipt scan (if you are offline, your photo stays saved with a Retry button). |

> **Tip before switching variants:** Export a fresh `.emzip` backup from **More → Backup & Restore** so your records and receipt photos are always protected.

---

## 2. Google Play Data Safety & Permissions Disclosures

When submitting your app in **Google Play Console → App Content**, use these exact answers so your listing matches the app's real behavior:

- **App Title:** `Expense Manager` (15 characters, Play policy compliant)
- **Does the app collect or share user data?** **No.** The app has no `INTERNET` permission, no ads, and no analytics; your financial data, receipts, and backups stay strictly on your device.
- **Permissions You May Request From Users:**
  - `CAMERA` (optional, on demand): Only when you tap to scan a paper receipt.
  - `RECORD_AUDIO` (optional, on demand): Only when you tap voice transaction entry.
  - `POST_NOTIFICATIONS` (optional, API 33+): Only for offline budget, debt, and recurring reminders.
  - `USE_BIOMETRIC` / `VIBRATE`: For local biometric unlock and optional keypad feedback.
  - **Gallery Selection:** Uses Android's zero-permission **Photo Picker** (`PickVisualMedia`)—no broad photo or storage permissions are ever requested.
- **Cloud Auto-Backup Opt-Out:** OS auto-backup is turned off (`android:allowBackup="false"`, paired with `backup_rules.xml` and `data_extraction_rules.xml`) so sensitive financial records never upload to unencrypted cloud storage.

---

## 3. Setting Up Automated GitHub Releases

Your repository includes three ready-to-use GitHub Actions workflows in `.github/workflows/` (all running on **JDK 21**):

1. **`generate-keystore.yml` (1-Click Keystore Helper):** Run manually under **Actions → Generate Release Keystore Helper** to generate your upload keystore and copy-ready secret values directly in your browser. Save the backup `.jks` artifact somewhere safe—you will need it for every future Play Store update.
2. **`android-ci.yml` (Continuous Integration):** Runs automatically on every push or pull request to `main` / `master`. It executes all unit & Robolectric tests, checks that the Lite OCR variant compiles cleanly, builds the offline Debug APK, and runs Android Lint.
3. **`android-release.yml` (Multi-Artifact Releases):** Push a version tag (e.g., `git tag v1.0.1 && git push origin v1.0.1`) or run manually from **Actions → Android Release**. It tests everything and publishes all 5 R8-shrunk signed release files along with a size comparison table.

### Secrets You Need to Add

Open **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Value |
| :--- | :--- |
| `SIGNING_KEYSTORE_BASE64` | Base64 text of your upload keystore (`base64 -w 0 my-upload-key.jks`) |
| `STORE_PASSWORD` | Your upload keystore password |
| `KEY_PASSWORD` | Password for the `upload` key alias |

> If these secrets are not added yet, the release workflow falls back to a clearly labeled `debug-UNOPTIMIZED.apk` with a warning banner so you never mistake a debug build for a production release. Never commit `.jks`, `.keystore`, or `.env` files to Git.

---

## 4. Commands You Can Run Locally

```bash
# Run every unit & Robolectric test (accounting, exports, security, path safety)
./gradlew :app:testDebugUnitTest

# Confirm the Lite Play Services OCR variant compiles
./gradlew :app:compileDebugKotlin -PocrMode=lite

# Build the default Full Offline Debug APK
./gradlew :app:assembleDebug

# Run Android Lint checks
./gradlew :app:lintDebug

# Build R8-shrunk Offline split APKs + Universal APK (needs your upload keystore)
./gradlew :app:assembleRelease -PocrMode=offline -PreleaseShrink=true -PsplitAbi=true

# Build R8-shrunk Lite Play Services APK (needs your upload keystore)
./gradlew :app:assembleRelease -PocrMode=lite -PreleaseShrink=true -PsplitAbi=false

# Build R8-shrunk Google Play Store AAB (needs your upload keystore)
./gradlew :app:bundleRelease -PocrMode=offline -PreleaseShrink=true
```
