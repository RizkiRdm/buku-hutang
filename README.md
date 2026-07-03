# 📖 BukuUtang — Modern Debt Ledger Application

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Room DB](https://img.shields.io/badge/Database-Room-1E1B4B)](https://developer.android.com/training/data-storage/room)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](https://opensource.org/licenses/MIT)

**BukuUtang** is a beautiful, offline-first personal and small business (warung) debt ledger application. Designed for speed, convenience, and absolute offline privacy, it lets you manage customers, products, transactions, payments, and settlements effortlessly. It also includes an Indonesian-localized interface, PDF invoice generation, soft-deletes with trash management, and complete JSON-based database backup & import capabilities.

---

## ✨ Features Breakdown

### 1. 📊 Interactive Dashboard
*   **Key Metrics**: Real-time stats on total active debts, completed transactions, and total customers.
*   **Customer Snapshot**: Quick-scroll lists of customers sorted dynamically by active debt levels.
*   **Quick Actions**: Add products, customers, or transactions on the fly.

### 2. 👥 Customer & Debt Ledger Management
*   **Activity Timeline (*Lini Masa Aktivitas*)**: Chronological stream of transactions and payments per customer.
*   **Comprehensive Filtering**: Search and segment customers easily.
*   **Activity Logging**: Clear audit trail of when debts were recorded or payments were made.

### 3. 🛍️ Product Catalog & Unit Inventory
*   **Flexible Pricing**: Track purchase prices, retail prices, and wholesale pricing.
*   **Snapshotted Inventory**: Saves details like item names and units (e.g., kg, pack, pcs) at the time of purchase to safeguard historical records against catalog updates.

### 4. 📝 Advanced Custom Transaction Creator
*   **Multi-Item Transactions**: Compose debts with multiple products, customizable quantities, and dynamically created unit types.
*   **Auto-Calculations**: Auto-generates subtotals and overall balances instantly as you build the invoice.

### 5. 💳 Dual Payment Modes & Settlement
*   **Partial Payments**: Log installment payments with a chronological history.
*   **Full Settlement**: Mark debts as resolved when outstanding balances reach 0.

### 6. 📄 Shareable Indonesian PDF Invoices
*   **Local Currency Formatting**: Formats figures cleanly into Indonesian Rupiah (IDR).
*   **Instant PDF Generator**: Uses native Android `PdfDocument` APIs to render precise ledger invoices.
*   **Seamless Sharing**: Uses `FileProvider` to safely package and share invoices via WhatsApp, Email, or messaging apps instantly.

### 7. 🗑️ Soft-Delete & Recycle Bin
*   **Safe Trashing**: Soft-deletes transactions to prevent accidental data loss.
*   **Full Recovery**: Restore items from the Trash tab or permanently purge them.
*   **Auto-Cleanup**: Automatically cleans up old trashed records based on custom duration parameters.

### 8. 💾 Manual JSON Backup & Synchronization
*   **Local Backups**: Compile your entire database state (customers, products, transactions, units, items, payments) into a single, clean JSON string.
*   **Instant Restore**: Paste a backup JSON string to restore or sync state across devices with zero internet requirements.

### 9. 🎨 Modern Dynamic Themes
*   **Dynamic Theme Toggle**: Instantly switch between explicit Light, Eye-friendly Dark, or System Adaptive theme modes.
*   **Material Design 3 (M3)**: Beautiful indigo color accents with smooth animations, generous padding, and robust tactile ripples.

---

## 🛠️ Technical Stack

*   **Runtime Environment**: Android API 24+ (Min SDK 24, Target SDK 36)
*   **UI Framework**: Jetpack Compose (Kotlin DSL), leveraging Material Design 3 and Edge-to-Edge safe-area layouts.
*   **Asynchronous Model**: Kotlin Coroutines & Reactive Flows (`Flow`, `StateFlow`) for asynchronous, lightweight, and thread-safe operations.
*   **Data Layer**:
    *   **Room DB (SQL-backed)**: Local database engine with high-performance indexes.
    *   **Repository Pattern**: Clean decoupling between data access layer (DAO) and UI logic.
    *   **SharedPreferences**: Local state persistence for UI configurations (e.g., app theme).
*   **PDF Generation**: Android `PdfDocument` + `Canvas` rendering.
*   **Packaging & Compiler**: Gradle Kotlin DSL (`.gradle.kts`), compiled with Kotlin 2.x+ and Kotlin Symbol Processing (KSP).

---

## 🏗️ Architecture & Flow

The app implements a modern **MVVM (Model-View-ViewModel)** architecture built around a **Single-View Navigation State Holder** for an instantaneous, zero-delay feeling.

```
       [ Jetpack Compose UI (MainActivity) ]
                       ▲
                       │ Collects UI State & Triggers Actions
                       ▼
            [ ViewModel (AppViewModel) ]
                       ▲
                       │ Decoupled Business Logic
                       ▼
           [ Repository (AppRepository) ]
                       ▲
                       │ Database Query Orchestration
                       ▼
          [ Database Layer (Room DB / DAOs) ]
```

### File Layout

```
app/src/main/java/com/example/
├── MainActivity.kt                  # Entry point, custom screen-state router, all UI views
├── data/
│   ├── AppDatabase.kt               # Room Database declaration
│   ├── AppDao.kt                    # High-efficiency SQLite queries
│   ├── AppRepository.kt             # Clean data mapping and transaction orchestrator
│   └── Entities.kt                  # Room database schemas (Customer, Product, etc.)
└── ui/
    ├── pdf/
    │   └── InvoicePdfGenerator.kt   # Native PDF creator and intent-sharing engine
    └── theme/
        ├── Color.kt                 # Material 3 Color scheme values
        ├── Theme.kt                 # Theme wrapper (Light/Dark mode)
        └── Type.kt                  # Typography rules (Inter, Roboto-styled)
```

---

## 🚀 How to Run the Project

### Prerequisites
*   Android Studio (Ladybug or newer)
*   JDK 17 or higher
*   An Android device or Emulator running Android 7.0 (API 24) or above

### Installation
1.  **Clone the Repository**:
    ```bash
    git clone https://github.com/yourusername/BukuUtang.git
    cd BukuUtang
    ```
2.  **Open in Android Studio**:
    *   Select `File > Open` and navigate to the project root directory.
    *   Wait for Gradle to finish sync and resolve dependencies.
3.  **Build and Install**:
    *   Connect your physical device via USB Debugging or start an Emulator.
    *   Click **Run** (`Shift + F10`) to compile and launch.

---

## 🎨 Creative Theme & Custom Adaptive Icon

BukuUtang is built with a striking, high-contrast **Indigo visual theme**:
*   **Backgrounds**: Light and dark shades that prioritize readability in outdoor market conditions.
*   **Custom Adaptive Icon**: Fully compliant with Android adaptive design.
    *   **Foreground**: A clean white ledger book with horizontal lines representing lists of debt, accented by a primary indigo checkmark representing resolved ledger balances and trustworthy records.
    *   **Background**: Deep `#4F46E5` indigo canvas background.

---

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.
