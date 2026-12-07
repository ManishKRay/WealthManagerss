# Wealth Manager

A privacy-first personal and household finance Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room (SQLite)**, and **Google Drive API v3** backup & restore. Designed for individuals and families to track day-to-day expenses across multiple phones and manage complete personal wealth—banks, investments, properties, bank lockers, loans, salary, insurance policies, and tax readiness—in one secure, customizable app.

---

## Key Features

### 1. Day-to-Day Expenses & Family Multi-Phone Google Drive Sync
- **Fast Quick-Entry Bar**: Log daily expenses and income with automatic title-case formatting, smart auto-categorization, duplicate-entry detection, voice quick-log, and on-device ML Kit receipt OCR scanning.
- **Carry Forward & Fiscal Year Engine**: Optional month-to-month / day-to-day opening balance carry forward, one-tap carryforward recalculation, and configurable Fiscal Year (**April–March** or **January–December**).
- **Family Member Management (Add / Rename / Delete)**:
  - Add, rename, or delete family members (e.g., **Husband**, **Wife**, **Father**, **Mother**, or custom names).
  - Renaming a member automatically updates all past expenses and records.
  - Deleting a member automatically reassigns all of their expenses and records under **Self** (nothing is lost).
- **Family Member Protection Mode**: Lock Reset/Wipe, Restore, Account Disconnect, and Private Wealth access on a family member's phone while allowing them to freely log, edit, and sync daily expenses.
- **Expenses-Only Mode & Quick Open Expenses**: Optional clean mode hiding Wealth/Salary/Tools tabs, plus Quick Open Expenses from the lock screen or home-screen widget without unlocking sensitive bank/wealth balances.
- **Budgets, Bills, Subscriptions, Utilities & Reports**: Track category budgets, per-member spend limits, recurring bills, household utility attendance (milk/maid/newspaper), trip splits, custom/default categories, and export UTF-8 Excel (`.csv`) & PDF reports.

### 2. Dual-Account Google Drive Backup & Restore
All backups are saved directly in your own Google Drive inside the **`WealthManager_Backup/`** folder (never third-party cloud storage), with **zero manual backup passwords** required:
- **Account #1 — Expenses Google Drive (`wealthmanager_expenses_backup.json`)**:
  - Smart two-phone merge sync so multiple family phones linked to the same Expenses Gmail merge entries cleanly without overwriting each other.
  - Includes **Auto-Fetch & Sync Expenses on Drive** toggle, one-tap **Sync Now**, **Restore**, and top-bar quick sync button right beside Search.
- **Account #2 — Wealth, Salary & Policies Google Drive (`wealthmanager_wealth_vault.wmbackup`)**:
  - Backs up and restores full Wealth, Banks, Investments, Salary Slips, Insurance Policies, Loans, Properties, Lockers, Documents, Budgets, and Transactions.
  - Automatically **AES-256-GCM encrypted** with your linked Google account.
  - Supports **separate Gmail accounts** (to keep private Wealth separate from family Expenses) **or the same Gmail for both** (stored cleanly as two independent files).
  - Includes **Auto-Fetch Latest Drive Backup** toggle, **Back Up**, **Restore**, and **Save as Excel (`.csv`)**.

### 3. Complete Wealth & Asset Portfolio
- **Bank Accounts & Wallets**: Savings, Current, Cash, App Wallets, and Credit Cards with interest slab calculations and balance tracking.
- **Property Portfolio**: Track residential, commercial, and land properties with purchase vs. current market value, appreciation, monthly rental income, annual property tax reminders, registry/title notes, and nominee audit integration.
- **Bank Lockers**: Record bank branch, locker number, size, annual rent, renewal reminders, key holder, and nominee details.
- **Investments & Bullion**: Mutual Funds, Stocks, FDs, RDs, Bonds, NPS, Sovereign Gold Bonds (SGB), Gold/Silver bullion, and Crypto holdings with optional live NAV/price refresh and CSV/PDF portfolio statement import.
- **Loans & Liabilities**: Track EMIs, principal reductions, debt payoff comparisons, and net-worth snapshots.

### 4. Salary, DA Arrears & Family Income
- Track salary slips, increments, DA arrears, and extra/miscellaneous income for Self and family members.

### 5. Tools, Insurance Vault, Tax & Calculators
- **Insurance & Document Vault**: Store policy details, renewal reminders, nominee coverage audits, and compressed policy/document attachments.
- **Maintenance Logs**: Track Vehicle (Fuel, Service, PUC/Insurance) and Home maintenance logs with one-tap expense logging.
- **Tax & Calculators**: Capital gains & dividend tracker, CA tax summary exports, and SIP / FIRE / RD / EMI calculators.

### 6. Personalization, Quick Settings & Security
- **Tabbed Settings**: Quick Settings (Currency, Biometric Lock, Quick Controls, Auto-Fetch Expenses Drive Backup, Privacy Mask), Backup & Export, Theme & Fonts (**Light / Dark / AMOLED**, custom **HSV Color Wheel Studio**, 6 bundled fonts), Data Management, Profile & Lock, and Modules.
- **Biometric, Vault PIN & Decoy Lock**: Hardware-backed Fingerprint/Face/Device Lock with optional PIN fallback, auto-lock timer, and Decoy vault mode.
- **Privacy Balance Masking**: One-tap eye toggle in the top bar to mask all currency amounts across the app.
- **Offline Reminders & Home Widget**: 100% local bill/EMI/policy notifications and a Quick Expense home-screen widget.

---

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge Window Insets
- **Local Persistence**: AndroidX Room (SQLite) & Jetpack DataStore Preferences
- **Google Drive Sync & Auth**: Google Play Services `Identity.getAuthorizationClient` (OAuth 2.0 `drive.file` & `userinfo.email` scopes) + Google Drive REST API v3 via OkHttp
- **Security**: AndroidX `BiometricPrompt`, AES-256-GCM (`VaultCryptoManager`), PBKDF2-HMAC-SHA256 PIN hashing
- **Utilities**: ML Kit Text Recognition (on-device receipt OCR), PDFBox Android, Coil, OkHttp, Android App Widget (`QuickExpenseWidgetProvider`)

---

## Project Structure

```text
├── app/
│   ├── src/main/java/com/example/
│   │   ├── MainActivity.kt               # Root navigation, biometric gate, top-bar Drive sync & consent launcher
│   │   ├── data/
│   │   │   ├── local/                    # Room database, entities, and DAOs
│   │   │   ├── drive/                    # Google Drive OAuth2 & Drive REST API v3 backup/merge manager
│   │   │   ├── preferences/              # DataStore user preferences, tab memory & module toggles
│   │   │   ├── security/                 # Biometric helper & AES-256-GCM vault encryption
│   │   │   ├── export/                   # Excel CSV / PDF reports & portfolio statement parsers
│   │   │   └── network/                  # Live market/NAV/bullion quote client
│   │   ├── domain/                       # Finance calculators, carryforward engine & voice/receipt parser
│   │   ├── ui/
│   │   │   ├── screens/                  # Ledger, Expenses, Wealth, Salary, Vault, Settings & Drive dialogs
│   │   │   ├── components/               # FullBoxThemedDialog, category pickers, HSV color picker & tab strips
│   │   │   ├── theme/                    # Material 3 themes, accent studio & bundled typography
│   │   │   └── viewmodel/                # DhanVaultViewModel & dual-account GoogleDriveSyncViewModel
│   │   ├── notifications/                # Local bill, EMI & policy renewal reminder receivers
│   │   └── widget/                       # Quick Expense home screen widget
│   └── build.gradle.kts
├── .github/workflows/build-apk.yml       # Signed Release APK build & automatic GitHub Releases workflow
└── gradle/libs.versions.toml             # Centralized Gradle Version Catalog
```

---

## Building & Releasing the APK

### Automated GitHub Release APK (GitHub Actions)
Pushing to GitHub automatically triggers `.github/workflows/build-apk.yml`, which verifies the registered signing certificate SHA-1, builds the signed APK, and publishes it under **GitHub → Releases**.

Configure these **GitHub Repository Secrets** (`Settings → Secrets and variables → Actions → New repository secret`):
1. **`DEBUG_KEYSTORE_BASE64`** *(Required)*: Base64 contents of the registered `debug.keystore` matching the OAuth Android client SHA-1 (`10:71:15:67:5C:98:74:DC:0B:DA:F0:05:51:F3:B9:C0:EB:00:95:1D`).
2. **`GOOGLE_SERVICES_JSON`** *(Required if `app/google-services.json` is not committed)*: Contents of `app/google-services.json`.

### Google Cloud OAuth & Drive API Setup
To enable Google Drive backup & restore for additional Gmail accounts or all users:
1. Enable **Google Drive API** in Google Cloud Console for your project.
2. In **Google Auth Platform → Audience**:
   - Add family/personal Gmail accounts under **Test users** (up to 100 accounts immediately), **or**
   - Complete **Branding** (app name, support email, app domain/privacy URL, developer contact) and click **Publish app** to allow any Gmail user.

### Local Build (Android Studio / Gradle)
- **Prerequisites**: Android Studio (Ladybug or newer), JDK 11/21, Android SDK 36 (`minSdk 24`, `targetSdk 36`).
- Place `debug.keystore` in the project root and `google-services.json` in `app/`, then run:
  ```bash
  ./gradlew :app:assembleDebug
  ```

---

## Privacy & Responsible Use Notice

Wealth Manager is a neutral personal and household accounting tool built strictly for lawful personal budgeting, asset tracking, and tax readiness. All financial records live locally on your device in Room SQLite, Google Drive backups stay strictly inside your own Google Drive (`WealthManager_Backup/`), and private Wealth vault backups are encrypted with AES-256-GCM before upload.
