# Wealth Manager

A privacy-first personal and household finance Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room**, and **Firebase Firestore**. Designed for families to track daily expenses, sync household spending live across two phones (Husband & Wife), and manage complete personal wealth—banks, properties, bank lockers, investments, loans, salary, insurance, and tax readiness—in one secure place.

---

## Key Features

### 1. Day-to-Day Expenses & Two-Phone Family Sync
- **Fast Quick-Entry Bar**: Log daily expenses and income with automatic title-case formatting, smart auto-categorization, duplicate-entry detection, voice quick-log, and on-device ML Kit receipt OCR scanning.
- **Multi-Member Household Tagging**: Tag and filter entries by **Husband**, **Wife**, **Self**, or custom family members, with optional **Expenses-Only Mode** and **Quick Open Expenses** bypass (log expenses without unlocking sensitive balances).
- **Automatic Instant Live Sync (Firebase Firestore + Google Sign-In)**:
  - Both spouses sign in with Google on their own phones and link once using a private 8-character household invite code.
  - Every expense added, edited, or deleted on either phone appears live on both phones in real time.
  - Owners can lock household invites once linked, and strict zero-trust Firestore rules isolate each household's data.
- **100% Offline AES-256 File Sync (Optional)**: Export and smart-merge encrypted `.dvexp` files over WhatsApp, Quick Share, or a shared Google Drive folder without using cloud sync.
- **Budgets, Bills, Subscriptions, Utilities & Reports**: Track category budgets, member spend limits, recurring bills, household utility attendance (milk/maid/newspaper), trip splits, and export CSV/PDF household reports.

### 2. Complete Wealth & Asset Portfolio
- **Bank Accounts & Wallets**: Savings, Current, Cash, App Wallets, and Credit Cards with interest slab calculations and balance tracking.
- **Property Portfolio**: Track residential, commercial, and land properties with purchase vs. current market value, appreciation, monthly rental income logging, annual property tax tracking & auto-rolling reminders, registry/title notes, and nominee audit integration.
- **Bank Lockers**: Record bank locker branch, locker number, size, annual rent, renewal reminders, linked account, key holder, and nominee details.
- **Investments & Bullion**: Mutual Funds, Stocks, FDs, RDs, Bonds, NPS, Sovereign Gold Bonds (SGB), Gold/Silver bullion, and Crypto holdings, with optional live price/NAV refresh and CSV/PDF portfolio statement import.
- **Loans & Liabilities**: Track EMIs, principal reductions, debt payoff comparisons, and live net-worth snapshots.

### 3. Salary, DA Arrears & Family Income
- Track salary slips, increments, DA arrears, and extra/miscellaneous income for Self and family members.

### 4. Vault, Insurance, Tax & Calculators
- **Insurance & Document Vault**: Store policy details, renewal reminders, nominee coverage audits, and compressed policy/document attachments.
- **Maintenance Logs**: Track Vehicle (Fuel, Service, PUC/Insurance) and Home maintenance logs with optional one-tap expense logging.
- **Tax & CA Pack**: Capital gains & dividend tracker, tax summary helpers, and SIP/FIRE/RD/EMI calculators.

### 5. Privacy & Security Architecture
- **Biometric & Vault PIN Lock**: Hardware-backed Fingerprint/Face/Device Lock with optional backup Vault PIN and Decoy mode.
- **Privacy Balance Masking**: One-tap eye toggle to hide sensitive amounts on screen.
- **AES-256-GCM Encrypted Backups**: User-owned encrypted backup/restore files stored locally or in your own Google Drive.
- **Zero-Trust Cloud Isolation**: Only linked household members authenticated via Google Sign-In can read or write shared household expenses; private wealth records stay strictly on-device in Room SQLite.

---

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge Window Insets
- **Local Storage**: AndroidX Room (SQLite) & Jetpack DataStore Preferences
- **Cloud Live Sync**: Firebase Authentication (Google Sign-In via Jetpack Credential Manager) & Cloud Firestore
- **Security**: AndroidX BiometricPrompt, AES-256-GCM (`VaultCryptoManager`)
- **Utilities**: ML Kit Text Recognition (on-device receipt OCR), PDFBox Android, Coil, OkHttp, Android App Widget (`QuickExpenseWidgetProvider`)

---

## Project Structure

```text
├── app/
│   ├── src/main/java/com/example/
│   │   ├── MainActivity.kt               # Root navigation, biometric gate, & auth-gated live sync wiring
│   │   ├── data/
│   │   │   ├── local/                    # Room database, entities, and DAOs
│   │   │   ├── cloud/                    # Firebase Auth (Credential Manager) & Firestore live sync repository
│   │   │   ├── preferences/              # DataStore user preferences & module toggles
│   │   │   ├── security/                 # Biometric helper, AES-256 crypto, backup & offline sync
│   │   │   ├── export/                   # CSV/PDF reports & portfolio statement parsers
│   │   │   └── network/                  # Live market/NAV/bullion quote client
│   │   ├── domain/                       # Calculators, household planning engine, & voice/receipt parser
│   │   ├── ui/
│   │   │   ├── screens/                  # Ledger, Expenses, Wealth, Salary, Vault, Settings & Sync dialogs
│   │   │   ├── components/               # FullBoxThemedDialog, category pickers, badges, & tab strips
│   │   │   ├── theme/                    # Material 3 themes, accent studio, & typography
│   │   │   └── viewmodel/                # DhanVaultViewModel & auth-gated FamilyLiveSyncViewModel
│   │   ├── notifications/                # Local bill & renewal reminder receivers
│   │   └── widget/                       # Quick Expense home screen widget
│   └── build.gradle.kts
├── firebase-blueprint.json               # Firestore schema blueprint
├── firestore.rules                       # Hardened zero-trust Firestore security rules
├── firestore.test.js                     # Automated emulator security rule tests
└── firebase.json                         # Single-database Firestore emulator configuration
```

---

## Getting Started

### Prerequisites
- Android Studio (Ladybug or newer) with JDK 11+
- Android SDK 36 (minSdk 24, targetSdk 36)
- A Firebase project with **Firestore** and **Google Sign-In** enabled (if using Live Cloud Sync)

### Build & Run
1. Clone the repository and open it in Android Studio.
2. Place your Firebase `google-services.json` in `app/` and ensure `app/src/main/res/values/firebase_applet_config.xml` specifies your `firestore_database_id`.
3. Build and install the debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

### Running Firestore Security Rules Tests
With Firebase CLI and Node.js installed:
```bash
firebase emulators:start --only firestore --project demo-no-project
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Privacy & Responsible Use Notice

Wealth Manager is a neutral personal and household accounting tool built strictly for lawful personal budgeting, asset tracking, and tax readiness. All sensitive wealth records are stored locally on the user's device, optional backups are encrypted with user-controlled AES-256 keys, and users are solely responsible for the accuracy of their records and compliance with applicable local financial and tax laws.
