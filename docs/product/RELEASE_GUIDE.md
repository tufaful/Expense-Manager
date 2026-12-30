# Release & Download Guide

Whether you are **downloading Expense Manager for your phone** or **publishing a new release on GitHub or Google Play**, this guide gives you every step clearly.

---

## 1. Choosing the Right Download for Your Phone

All downloads use the same app identity (`com.tufaful.expensemanager`), require Android 7.0 or newer (`minSdk = 24`), and declare **zero `INTERNET` permission**.

| File | Best Choice For You If... |
| :--- | :--- |
| **`expense-manager-<tag>-playstore.aab`** | You are uploading to or installing from the **Google Play Store** (Play automatically delivers only the slice your device needs). |
| **`expense-manager-<tag>-arm64-v8a.apk`** | You have a modern 64-bit Android phone and want the smallest direct download (**recommended**). |
| **`expense-manager-<tag>-armeabi-v7a.apk`** | You use an older 32-bit Android phone. |
| **`expense-manager-<tag>-universal.apk`** | You are unsure which CPU your phone uses or want to install on an emulator. |

> **Tip before switching variants:** Export a fresh `.emzip` backup from **More → Backup & Restore** so your records and receipt photos are always protected.

---

## 2. Google Play Data Safety & Permissions Disclosures

When submitting your app in **Google Play Console → App Content**, use these exact answers so your listing matches the app's real behavior (for the full step-by-step Play Store checklist in Bengali, see the [Google Play Store Publishing Guide](PLAY_STORE_PUBLISHING_GUIDE.md)):

- **App Title:** `Expense Manager` (15 characters, Play policy compliant)
- **Privacy Policy URL (after enabling GitHub Pages on `/docs`):** `https://tufaful.github.io/Expense-Manager/privacy-policy.html` (source: [PRIVACY_POLICY.md](../../PRIVACY_POLICY.md))
- **Does the app collect or share user data?** **No.** The app has no `INTERNET` permission, no ads, and no analytics; your financial data, receipts, and backups stay strictly on your device.
- **Permissions You May Request From Users:**
  - `CAMERA` (optional, on demand): Only when you tap to take a receipt photo.
  - `RECORD_AUDIO` (optional, on demand): Only when you tap voice transaction entry.
  - `POST_NOTIFICATIONS` (optional, API 33+): Only for offline budget, debt, and recurring reminders.
  - `USE_BIOMETRIC` / `VIBRATE`: For local biometric unlock and optional keypad feedback.
  - **Gallery Selection:** Uses Android's zero-permission **Photo Picker** (`PickMultipleVisualMedia`)—no broad photo or storage permissions are ever requested.
- **Cloud Auto-Backup Opt-Out:** OS auto-backup is turned off (`android:allowBackup="false"`, paired with `backup_rules.xml` and `data_extraction_rules.xml`) so sensitive financial records never upload to unencrypted cloud storage.

---

## 3. Setting Up Automated GitHub Releases

Your repository includes three ready-to-use GitHub Actions workflows in `.github/workflows/` (all running on **JDK 21**):

1. **`generate-keystore.yml` (1-Click Keystore Helper):** Run manually under **Actions → Generate Release Keystore Helper** to generate your upload keystore and copy-ready secret values directly in your browser. Save the backup `.jks` artifact somewhere safe—you will need it for every future Play Store update.
2. **`android-ci.yml` (Continuous Integration):** Runs automatically on every push or pull request to `main` / `master`. It executes all unit & Robolectric tests, builds the Debug APK, and runs Android Lint.
3. **`android-release.yml` (Multi-Artifact Releases):** Push a version tag (e.g., `git tag v1.0.1 && git push origin v1.0.1`) or run manually from **Actions → Android Release**. It tests everything and publishes all 4 R8-shrunk signed release files (`arm64-v8a`, `armeabi-v7a`, `universal`, and `playstore.aab`) along with a size comparison table.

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
# Run every unit & Robolectric test (accounting, receipts, audit log retention, exports, security)
./gradlew :app:testDebugUnitTest

# Build the lightweight Debug APK
./gradlew :app:assembleDebug

# Run Android Lint checks
./gradlew :app:lintDebug

# Build R8-shrunk split APKs + Universal APK (needs your upload keystore)
./gradlew :app:assembleRelease -PreleaseShrink=true -PsplitAbi=true

# Build R8-shrunk Google Play Store AAB (needs your upload keystore)
./gradlew :app:bundleRelease -PreleaseShrink=true
```
