# Privacy Policy — Expense Manager (খরচ ব্যবস্থাপক)

**Last updated:** December 29, 2026  
**App Name:** Expense Manager  
**Package ID:** `com.tufaful.expensemanager`  
**Developer:** tufaful  
**Source & Support:** https://github.com/tufaful/Expense-Manager

---

## English

**Expense Manager** is built to be **100% offline**. Your financial data belongs exclusively to you and stays strictly on your Android device.

### 1. Data Collection & Sharing
- **Zero Network Access:** The app intentionally does **not** declare the `android.permission.INTERNET` permission in its manifest.
- **No Personal Data Collected or Shared:** We do not collect, transmit, sell, rent, or share any personal or financial data with any server, cloud database, analytics provider, or advertising network.
- **No Accounts or Ads:** There are no user sign-ups, subscriptions, ads, or third-party tracking SDKs.

### 2. Local Data Storage
All records you create—including accounts, transactions, budgets, savings goals, debts, recurring rules, custom lookups, receipt photos, audit logs (automatically capped to the latest 7 days or 100 entries), and app preferences—are stored **locally on your device** using Android Room (SQLite), DataStore, and private app storage (`filesDir/receipts/`).

- Android OS cloud auto-backup is disabled (`android:allowBackup="false"` with explicit exclusion rules) so sensitive financial records are never silently copied to unencrypted cloud storage.
- If you create a backup (`.emzip` / `.embackup`) or export a report (CSV, Excel `.xlsx`, PDF), you choose where to save or share that file. Password-protected backups use **AES-256-GCM** encryption (`PBKDF2WithHmacSHA256` key derivation).

### 3. Device Permissions
Permissions are optional, requested only when you tap the matching feature, and used strictly on-device:
- **`CAMERA`** — Only to capture receipt photos attached to your transactions.
- **`RECORD_AUDIO`** — Only for voice-to-text transaction entry via Android's speech recognition service.
- **`POST_NOTIFICATIONS`** (Android 13+) — Only to display offline budget, debt, and recurring bill reminders.
- **`USE_BIOMETRIC` / `VIBRATE`** — Only for optional local fingerprint/face unlock and keypad haptic feedback.
- **Gallery Photo Selection** — Uses Android's zero-permission **Photo Picker** (`PickMultipleVisualMedia`). The app never requests broad storage permissions such as `READ_EXTERNAL_STORAGE` or `READ_MEDIA_IMAGES`.

### 4. Security & Data Control
- You can protect the app with a local **PIN Lock** (salted `PBKDF2WithHmacSHA256` hash with cooldown lockout), **Biometric Unlock**, auto-lock timer, and **Screen Protection** (`FLAG_SECURE`).
- Because no data is stored on our servers, **you have complete control to delete your data** anytime by moving items to Trash and deleting permanently, clearing the app's storage in Android Settings, or uninstalling the app.

### 5. Children's Privacy
Expense Manager is a general-purpose personal finance utility and does not knowingly collect any personal information from anyone, including children under 13.

### 6. Changes & Contact
If this policy is updated for future features, the updated version will be published here with a new "Last updated" date.

For questions or privacy inquiries, please open an issue on GitHub:  
https://github.com/tufaful/Expense-Manager/issues

---

## বাংলা (Bengali)

**Expense Manager (খরচ ব্যবস্থাপক)** সম্পূর্ণ **১০০% অফলাইন** ব্যক্তিগত হিসাব ব্যবস্থাপক অ্যাপ। আপনার সব আর্থিক তথ্য কেবল আপনার অ্যান্ড্রয়েড ডিভাইসেই সংরক্ষিত থাকে।

### ১. তথ্য সংগ্রহ ও শেয়ারিং
- **শূন্য ইন্টারনেট অনুমতি:** এই অ্যাপের `AndroidManifest.xml`-এ `INTERNET` পারমিশন ইচ্ছাকৃতভাবেই রাখা হয়নি।
- **কোনো তথ্য সংগ্রহ বা শেয়ার করা হয় না:** কোনো সার্ভার, ক্লাউড ডাটাবেস, অ্যানালিটিক্স বা বিজ্ঞাপন নেটওয়ার্কে আপনার কোনো ব্যক্তিগত বা আর্থিক তথ্য পাঠানো, বিক্রি বা শেয়ার করা হয় না।
- **অ্যাকাউন্ট বা বিজ্ঞাপন নেই:** কোনো লগইন, সাইন-আপ, বিজ্ঞাপন বা থার্ড-পার্টি ট্র্যাকার নেই।

### ২. স্থানীয় ডাটা সংরক্ষণ
আপনার অ্যাকাউন্ট, লেনদেন, বাজেট, সঞ্চয় লক্ষ্য, ঋণ, পৌনঃপুনিক বিল, কাস্টম তালিকা, রসিদের ছবি, অডিট লগ (সর্বোচ্চ ৭ দিন বা ১০০টি এন্ট্রি) এবং সেটিংস—সবকিছু কেবল আপনার ফোনের প্রাইভেট স্টোরেজে (Room SQLite, DataStore ও `filesDir/receipts/`) সংরক্ষিত থাকে।

- আনএনক্রিপ্টেড ক্লাউড কপি ঠেকাতে Android অটো-ব্যাকআপ বন্ধ (`android:allowBackup="false"`) রাখা হয়েছে।
- আপনি ব্যাকআপ (`.emzip` / `.embackup`) বা রিপোর্ট (CSV, Excel `.xlsx`, PDF) এক্সপোর্ট করলে সেটি কোথায় সংরক্ষণ বা শেয়ার করবেন তা সম্পূর্ণ আপনার নিয়ন্ত্রণে। পাসওয়ার্ডযুক্ত ব্যাকআপ **AES-256-GCM** এনক্রিপশন ব্যবহার করে।

### ৩. ডিভাইস পারমিশন
সব পারমিশন ঐচ্ছিক এবং সংশ্লিষ্ট ফিচার ব্যবহার করার সময়ই কেবল চাওয়া হয়:
- **`CAMERA`** — কেবল লেনদেনে রসিদের ছবি তোলার জন্য।
- **`RECORD_AUDIO`** — কেবল ভয়েস দিয়ে লেনদেন লেখার জন্য।
- **`POST_NOTIFICATIONS`** (Android 13+) — কেবল অফলাইন বাজেট, ঋণ ও বিল রিমাইন্ডারের জন্য।
- **`USE_BIOMETRIC` / `VIBRATE`** — কেবল লোকাল ফিঙ্গারপ্রিন্ট/ফেস আনলক ও ঐচ্ছিক ভাইব্রেশন ফিডব্যাকের জন্য।
- **গ্যালারি থেকে ছবি নির্বাচন:** Android-এর জিরো-পারমিশন **Photo Picker** (`PickMultipleVisualMedia`) ব্যবহার করা হয়—কোনো `READ_EXTERNAL_STORAGE` বা `READ_MEDIA_IMAGES` পারমিশন চাওয়া হয় না।

### ৪. নিরাপত্তা ও ডাটা মুছে ফেলার অধিকার
- আপনি পিন লক (লকআউট সুরক্ষাসহ), বায়োমেট্রিক আনলক, অটো-লক ও স্ক্রিনশট সুরক্ষা (`FLAG_SECURE`) চালু রাখতে পারবেন।
- যেহেতু কোনো তথ্য আমাদের সার্ভারে থাকে না, তাই ট্র্যাশ থেকে স্থায়ীভাবে মুছে, Android Settings থেকে অ্যাপের Storage Clear করে বা অ্যাপ আনইনস্টল করলেই সব তথ্য সম্পূর্ণ মুছে যাবে।

### ৫. শিশুদের গোপনীয়তা
এই অ্যাপটি কোনো ব্যক্তি বা ১৩ বছরের কম বয়সী শিশুদের কাছ থেকে সচেতনভাবে কোনো ব্যক্তিগত তথ্য সংগ্রহ করে না।

### ৬. পরিবর্তন ও যোগাযোগ
ভবিষ্যতে নীতিমালায় কোনো পরিবর্তন এলে নতুন তারিখসহ এই পেজেই প্রকাশ করা হবে।

যেকোনো প্রশ্ন বা গোপনীয়তা-সংক্রান্ত যোগাযোগের জন্য GitHub Issues-এ বার্তা দিন:  
https://github.com/tufaful/Expense-Manager/issues
