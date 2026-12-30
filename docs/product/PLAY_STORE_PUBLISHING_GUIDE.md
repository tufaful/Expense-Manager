# Google Play Store প্রকাশের সম্পূর্ণ স্টেপ-বাই-স্টেপ গাইড

এই গাইডে **Expense Manager (`com.tufaful.expensemanager`)** অ্যাপটিকে শূন্য থেকে **Google Play Store**-এ প্রকাশ করার প্রতিটি বাকি ধাপ সহজ বাংলায় ও কপি-পেস্ট রেডি তথ্যসহ সাজানো হয়েছে।

---

## আগে থেকেই যা প্রস্তুত করা আছে ✅

- অ্যাপ আইডেন্টিটি ও ভার্সন: `com.tufaful.expensemanager`, `versionCode = 1`, `versionName = "1.0.0"`, `minSdk = 24`, `targetSdk = 37`
- Google Play নীতিমালা-সম্মত পারমিশন:
  - কোনো `INTERNET` পারমিশন নেই (বিজ্ঞাপন, ট্র্যাকার বা ক্লাউড সিঙ্ক নেই)
  - কোনো `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` নেই (জিরো-পারমিশন `PickMultipleVisualMedia` Photo Picker)
  - `CAMERA` (`required="false"`), `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `USE_BIOMETRIC`, `VIBRATE` — কেবল প্রয়োজনের সময় চাওয়া হয়
  - কোনো Dynamic Code Loading বা Foreground Service নেই; `android:allowBackup="false"` কনফিগার করা
- Adaptive ও legacy launcher icon প্রস্তুত (`Expense Manager` — ১৫ অক্ষর)
- Bilingual Privacy Policy ফাইল (`PRIVACY_POLICY.md` ও GitHub Pages-রেডি `docs/privacy-policy.html`) এবং অ্যাপের **About** স্ক্রিনে তার লিংক যুক্ত করা হয়েছে
- `app/proguard-rules.pro` এবং GitHub Actions রিলিজ ওয়ার্কফ্লো (`.github/workflows/android-release.yml`) R8-shrunk সাইন করা **`.aab`** বিল্ড করার জন্য প্রস্তুত
- সব ইউনিট ও Robolectric টেস্ট পাস এবং ডেমো ডাটা ও ভারী OCR সরিয়ে অ্যাপ হালকা করা হয়েছে

---

## ধাপ ১: GitHub Pages দিয়ে লাইভ Privacy Policy URL চালু করুন

Google Play Console-এ একটি লাইভ, পাবলিক **HTTPS Privacy Policy URL** দেওয়া বাধ্যতামূলক। আপনার রিপোজিটরিতে `docs/privacy-policy.html` আগে থেকেই প্রস্তুত রাখা হয়েছে।

1. GitHub-এ আপনার রিপোজিটরি খুলুন: `https://github.com/tufaful/Expense-Manager`
2. **Settings → Pages** মেনুতে যান।
3. **Build and deployment → Source** থেকে **Deploy from a branch** নির্বাচন করুন।
4. **Branch** হিসেবে `main` এবং ফোল্ডার হিসেবে **`/docs`** বেছে **Save** চাপুন।
5. ১–২ মিনিট পর নিচের URL ব্রাউজারে খুলে যাচাই করুন:
   ```text
   https://tufaful.github.io/Expense-Manager/privacy-policy.html
   ```
6. পেজটি খুলে ইংরেজি ও বাংলা দুটি অংশই ঠিকঠাক দেখালে এই URL-টি কপি করে রাখুন — এটি Play Console এবং অ্যাপের **About** স্ক্রিনের সাথে হুবহু মিলে যাবে।

---

## ধাপ ২: Upload Keystore (`.jks`) তৈরি ও GitHub Secrets সেট করুন

প্লে স্টোরে আপলোডের জন্য সাইন করা `.aab` তৈরি করতে একটি **Upload Keystore** প্রয়োজন।

1. GitHub রিপোজিটরির **Actions** ট্যাবে যান।
2. বাম পাশে **Generate Release Keystore Helper** ওয়ার্কফ্লোটি সিলেক্ট করে **Run workflow** চাপুন।
3. রান শেষ হলে:
   - তৈরি হওয়া `.jks` আর্টিফ্যাক্টটি ডাউনলোড করে **কমপক্ষে ২টি নিরাপদ জায়গায়** (যেমন: পাসওয়ার্ড ম্যানেজার / প্রাইভেট অফলাইন ড্রাইভ) সংরক্ষণ করুন। *(এই কী হারিয়ে গেলে বা বদলে গেলে ভবিষ্যতে Play Store-এ আপডেট দেওয়া কঠিন হয়ে যাবে।)*
   - ওয়ার্কফ্লো লগ/সামারি থেকে ৩টি ভ্যালু কপি করুন।
4. **Settings → Secrets and variables → Actions → New repository secret**-এ গিয়ে ঠিক নিচের ৩টি Secret যোগ করুন:
   - `SIGNING_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`

> ⚠️ **নিরাপত্তা সতর্কতা:** কখনোই `.jks`, `.keystore` বা পাসওয়ার্ড GitHub রিপোজিটরিতে কমিট করবেন না।

---

## ধাপ ৩: সাইন করা Play Store `.aab` ও Release `.apk` তৈরি করুন

1. আপনার লোকাল কম্পিউটার থেকে একটি ভার্সন ট্যাগ পুশ করুন (অথবা **Actions → Android Release → Run workflow** চালান):
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
2. **Actions → Android Release** সফলভাবে শেষ হলে **Releases** (অথবা workflow Artifacts) থেকে নিচের ফাইলগুলো পাবেন:
   - **`expense-manager-v1.0.0-playstore.aab`** → এটি **Google Play Console**-এ আপলোড করবেন।
   - **`expense-manager-v1.0.0-arm64-v8a.apk`** → এটি আপনার আসল ফোনে ইনস্টল করে ফাইনাল টেস্ট করবেন।
   - `expense-manager-v1.0.0-armeabi-v7a.apk` ও `expense-manager-v1.0.0-universal.apk` → ডাইরেক্ট ডাউনলোডের জন্য।

3. সামারিতে কোনো সতর্কতা (`debug-UNOPTIMIZED.apk`) যেন না থাকে — নিশ্চিত করুন যে বিল্ডটি R8-shrunk সাইন করা রিলিজ আর্টিফ্যাক্ট।

---

## ধাপ ৪: আসল অ্যান্ড্রয়েড ফোনে Release APK ফাইনাল টেস্ট চেকলিস্ট

Play Console-এ আপলোডের আগে **`arm64-v8a.apk`** (R8-shrunk রিলিজ বিল্ড) একটি আসল ফোনে ইনস্টল করে নিচের প্রতিটি বিষয় একবার চালিয়ে দেখুন:

- [ ] অ্যাপ চালু, অনবোর্ডিং, ভাষা পরিবর্তন (`EN` ↔ `বাংলা`) ও লাইট/ডার্ক থিম।
- [ ] অ্যাকাউন্ট তৈরি, Default অ্যাকাউন্ট সেট ও লং-প্রেস ড্র্যাগ রি-অর্ডার।
- [ ] আয়/ব্যয়/স্থানান্তর/রিফান্ড/স্প্লিট সংরক্ষণ এবং লেজারের Running Balance।
- [ ] ক্যামেরা ও গ্যালারি (`Photo Picker`) দিয়ে একাধিক রসিদ যুক্ত, মুছে ফেলা ও ফুল-স্ক্রিন জুম ভিউ।
- [ ] ভয়েস এন্ট্রি (বাংলা ও ইংরেজি)।
- [ ] রিপোর্ট ফিল্টার, ড্রিল-ডাউন এবং CSV / Excel (`.xlsx`) / PDF / Print এক্সপোর্ট।
- [ ] পিন লক, বায়োমেট্রিক (ফিঙ্গারপ্রিন্ট/ফেস) আনলক ও `FLAG_SECURE` স্ক্রিনশট ব্লকিং।
- [ ] AES-256-GCM `.emzip` ব্যাকআপ তৈরি → অ্যাপ ডাটা ক্লিয়ার → ব্যাকআপ রিস্টোর (রসিদের ছবিসহ)।
- [ ] হোম স্ক্রিন উইজেট (Balance Summary & Budget Progress) এবং অফলাইন রিমাইন্ডার নোটিফিকেশন।
- [ ] **More → About → Privacy Policy** ট্যাপ করলে ব্রাউজারে আপনার লাইভ পেজ খোলে কি না।

> *কোনো ক্র্যাশ হলে সেটি সাধারণত `app/proguard-rules.pro`-এ একটি `-keep` রুল মিসিং থাকার কারণে হয়; তবেই কেবল ঠিক করে নতুন `.aab` বানান।*

---

## ধাপ ৫: Google Play Console অ্যাকাউন্ট ও অ্যাপ তৈরি

1. [Google Play Console](https://play.google.com/console)-এ সাইন-ইন করুন (এককালীন **$25** ডেভেলপার রেজিস্ট্রেশন ফি প্রয়োজন, যদি আগে অ্যাকাউন্ট না থাকে)।
2. **Create app** বাটনে ক্লিক করুন:
   - **App name:** `Expense Manager`
   - **Default language:** `English (United States)` (পরে `Bengali (bn-BD)` লিস্টিংও যোগ করতে পারবেন)
   - **App or game:** `App`
   - **Free or paid:** `Free`
   - Declarations চেকবক্সে টিক দিয়ে **Create app** চাপুন।

---

## ধাপ ৬: Store Listing তথ্য ও গ্রাফিক্স প্রস্তুত করুন

### কপি-পেস্ট রেডি টেক্সট (Google Play নীতিমালা-সম্মত)

- **App title (15 / 30 অক্ষর):**
  ```text
  Expense Manager
  ```
- **Short description — English (74 / 80 অক্ষর):**
  ```text
  Offline personal finance ledger with budgets, debts, reports, and backups.
  ```
- **Full description — English:**
  ```text
  Expense Manager is a fast, private, 100% offline personal finance app built with Material Design 3. Keep your income, expenses, budgets, savings goals, and debts completely on your device—with zero INTERNET permission, no ads, no accounts, and no trackers.

  Key Features:
  • Accurate Double-Entry Ledger: Track income, expenses, transfers, refunds, splits, and reversals with chronological running balances.
  • Custom Accounts & Ordering: Manage cash, bank, MFS, card, and savings accounts with multi-currency FX rates, default account selection, and drag-to-reorder tabs.
  • Budgets, Goals, Debts & Calendar: Set rollover budgets, track savings targets, separate loan principal from interest, automate recurring bills, and get offline reminders.
  • Interactive Reports & Full Exports: Filter across 3 simple steps, tap Summary or Group rows to drill down into transactions, and export CSV, Excel (.xlsx), or PDF/Print reports.
  • Multi-Receipt Photos & Voice Entry: Attach up to 10 receipt photos per transaction using Camera or Android's Photo Picker, remove photos anytime, view in full-screen pinch-to-zoom, and dictate entries in English or Bengali.
  • Strong Local Privacy & Backups: Protect records with PBKDF2 PIN lock, biometric unlock, screenshot blocking (FLAG_SECURE), and AES-256-GCM password-encrypted .emzip backups including receipts.
  • English & Bengali (বাংলা): Full bilingual interface with optional Bengali numerals and home screen widgets.
  ```
- **Short description — বাংলা (70 / 80 অক্ষর, `bn-BD` লোকেল যোগ করলে):**
  ```text
  অফলাইন আয়-ব্যয়, বাজেট, ঋণ, রিপোর্ট ও এনক্রিপ্টেড ব্যাকআপের হিসাবরক্ষক।
  ```

### প্রয়োজনীয় গ্রাফিক্স সাইজ
- **App Icon:** `512 × 512 px` PNG (৩২-বিট, সর্বোচ্চ `1 MB`, স্বচ্ছ ব্যাকগ্রাউন্ড ছাড়া)।
- **Feature Graphic:** `1024 × 500 px` PNG বা JPEG (কোনো "Free/#1/Best" ব্যাজ বা ডিভাইস ফ্রেম না দিয়ে পরিষ্কার ব্র্যান্ড ভিজ্যুয়াল)।
- **Phone Screenshots:** কমপক্ষে **২টি** (ভালো হয় ৪–৮টি), `16:9` বা `9:16` অনুপাত, প্রতিটি সাইড `320 px`–`3840 px` (যেমন: Overview, Ledger Running Balance, Reports, Transaction Editor, Budgets, Dark Mode)।
- **Tablet Screenshots (ঐচ্ছিক তবে সুপারিশকৃত):** ৭-ইঞ্চি ও ১০-ইঞ্চি স্ক্রিনশট (NavigationRail সাপোর্ট দেখানোর জন্য)।

---

## ধাপ ৭: Play Console → App Content ফর্মের হুবহু উত্তরসমূহ

**Policy and programs → App content** অংশে নিচের প্রতিটি ফর্ম পূরণ করুন:

| ফর্ম | যেভাবে পূরণ করবেন |
| :--- | :--- |
| **Privacy policy** | `https://tufaful.github.io/Expense-Manager/privacy-policy.html` |
| **App access** | **All functionality is available without special access** (লগইন বা অ্যাকাউন্ট লাগে না)। |
| **Ads** | **No, my app does not contain ads.** |
| **Content rating (IARC)** | Category: **Utility, Productivity, Communication, or Other** → সহিংসতা/জুয়া/ড্রাগ/শেয়ারিং/লোকেশন সব প্রশ্নে **No**। |
| **Target audience** | **18 and over** (বা `13–15, 16–17, 18+` — শিশুদের লক্ষ্য না করলে `18 and over` সবচেয়ে সহজ ও ঝামেলামুক্ত)। |
| **News apps** | **No** |
| **COVID-19 apps** | **No** |
| **Government apps** | **No** |
| **Financial features** | **My app doesn't provide any financial features** (যদি অপশন থাকে: শুধুমাত্র *Personal budgeting / expense tracking*, কোনো loan, banking, crypto বা payment processing নয়)। |
| **Data safety** | *Does your app collect or share any of the required user data types?* → **No.** (কোনো `INTERNET` পারমিশন নেই, সব ডাটা ফোনের লোকাল স্টোরেজে থাকে এবং অ্যাপ আনইনস্টল করলে মুছে যায়।) |
| **Permissions (`CAMERA`, `RECORD_AUDIO`, `POST_NOTIFICATIONS`)** | রিভিউয়ার চাইলে সংক্ষেপে লিখবেন: *Optional on-device permissions requested only when attaching a receipt photo, dictating a voice entry, or enabling offline reminders.* |

---

## ধাপ ৮: Closed Testing, `targetSdk = 37` চেক ও Production রিলিজ

1. **Test and release → Testing → Closed testing**-এ একটি ট্র্যাক তৈরি করুন এবং আপনার **`expense-manager-v1.0.0-playstore.aab`** আপলোড করুন।
   - *গুরুত্বপূর্ণ নোট:* আপলোডের সময় Play Console যদি **`targetSdk = 37`** নিয়ে কোনো API-লেভেল সতর্কতা বা ত্রুটি দেখায় (যেমন: কোনো রিজনে স্ট্যাবল API লেভেল ৩৬ পর্যন্ত চাওয়া হলে), তখন `app/build.gradle.kts`-এ `targetSdk` সামঞ্জস্য করে নতুন `.aab` বিল্ড করে আপলোড করবেন।
2. আপনার ডেভেলপার অ্যাকাউন্টটি **নতুন ব্যক্তিগত (Personal) অ্যাকাউন্ট** হলে Play Store শর্ত অনুযায়ী Production-এ যাওয়ার আগে **কমপক্ষে ১২ জন টেস্টারকে টানা ১৪ দিন** Closed Testing-এ যুক্ত রাখতে হবে।
3. Google Play-এর **Pre-launch report** দেখে নিশ্চিত হন কোনো ক্র্যাশ বা অ্যাক্সেসিবিলিটি ত্রুটি নেই।
4. সব ঠিক থাকলে **Apply for production** / **Create new release (Production)**-এ গিয়ে রিভিউয়ের জন্য পাঠিয়ে দিন।

---

## ধাপ ৯: ভবিষ্যতে অ্যাপ আপডেট করার নিয়ম

যেকোনো নতুন ফিচার বা বাগ ফিক্স প্রকাশ করতে:

1. `app/build.gradle.kts`-এ:
   - `versionCode` ১ বাড়ান (যেমন: `1` → `2`)
   - `versionName` আপডেট করুন (যেমন: `"1.0.0"` → `"1.0.1"`)
2. Git-এ কমিট ও পুশ করে নতুন ট্যাগ দিন:
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```
3. তৈরি হওয়া নতুন `expense-manager-v1.0.1-playstore.aab` ফাইলটি Play Console → Production → **Create new release**-এ আপলোড করে রিলিজ নোট লিখে রোলআউট করুন।
4. কোনো রিলিজ আপলোডের আগে ডেটাবেস স্কিমা বদলালে অবশ্যই Room `Migration` এবং নতুন টেস্ট যুক্ত রাখতে ভুলবেন না।
