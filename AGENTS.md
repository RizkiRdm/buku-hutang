# 🤖 AI Agent Guidelines for BukuUtang

Welcome! This document provides critical architectural maps, coding rules, database schemas, and API lists for BukuUtang. Read this first before writing, modifying, or refactoring code.

---

## 🎯 Project Pillars & Guardrails

1.  **Offline-First & Local-Only**:
    *   No network API requests or remote servers exist or should be added.
    *   All data flow is strictly managed locally via **Room DB** and backed up/restored manually via **JSON import/export**.
2.  **Strict Scope Discipline**:
    *   Execute exactly what is requested.
    *   Avoid adding unsolicited visuals, menus, or external library features.
    *   Preserve the Indonesian localization (`IDR/Rp`, Indonesian UI texts like `"LINI MASA AKTIVITAS"`, `"TAMBAH UTANG"`).
3.  **Visual Craftsmanship**:
    *   Use Material Design 3 guidelines explicitly.
    *   Maintain touch target sizes at **>= 48.dp** for all clickable items.
    *   Avoid hardcoded dimensions and layouts; use standard paddings (`16.dp`, `8.dp`) and responsive containers (`fillMaxWidth`, `Scaffold`).
    *   Ensure proper `WindowInsets` handling with `enableEdgeToEdge()`.

---

## 🗺️ Codebase Map & Key Components

```
app/src/main/java/com/example/
├── MainActivity.kt                  # Entrypoint, custom Screen state-holder & Jetpack Compose UI
├── data/
│   ├── Entities.kt                  # Database Entity schemas
│   ├── AppDao.kt                    # SQLite query mappings (Room)
│   ├── AppDatabase.kt               # Room Database configuration
│   └── AppRepository.kt             # Data mapping and query orchestration
└── ui/
    ├── pdf/
    │   └── InvoicePdfGenerator.kt   # Native sharing & PDF receipt render engine
    └── theme/
        ├── Color.kt                 # Material 3 Color definitions
        ├── Theme.kt                 # Adaptive Light/Dark Theme selector
        └── Type.kt                  # Typography definitions
```

---

## 🔄 Navigation Structure (Sealed Class Router)

BukuUtang utilizes a **custom state-based routing mechanism** inside a top-level state-holder in Jetpack Compose instead of traditional XML or Navigation Compose `NavHost` routes. This ensures instant rendering, state preservation, and immediate database reactivity.

### Screen Route Definitions (`MainActivity.kt`)
```kotlin
sealed class Screen {
    object Dashboard : Screen()
    object Customers : Screen()
    object Products : Screen()
    object Trash : Screen()
    object Settings : Screen()
    data class CustomerDetail(val customerId: String) : Screen()
    data class AddTransaction(val preSelectedCustomerId: String? = null) : Screen()
}
```

### State-Holder Implementation
In `MainContainer` inside `MainActivity.kt`, the active screen state is kept via:
```kotlin
var currentScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }
```
*   **Rules for Navigation Changes**:
    *   To transition between screens, pass a callback (e.g., `onNavigateToCustomers: () -> Unit`) down to your views and update the value of `currentScreen`.
    *   Do **NOT** implement standard Navigation Compose `NavHost` unless explicitly requested.

---

## 🗄️ Database & Schema Architecture

All database schemas are declared in `data/Entities.kt`. If you must alter or expand schemas, make sure you maintain compatibility or handle migrations correctly.

### 1. `Customer` (Table: `customers`)
*   **Primary Key**: `id: String` (UUID)
*   **Unique Index**: `name` (trimmed, unique index to avoid duplicates)
*   *Fields*: `name: String`, `createdAt: Long`, `updatedAt: Long`

### 2. `Product` (Table: `products`)
*   **Primary Key**: `id: String` (UUID)
*   **Unique Index**: `name`
*   *Fields*: `name: String`, `purchasePrice: Long`, `retailPrice: Long`, `wholesalePrice: Long?`, `createdAt: Long`, `updatedAt: Long`

### 3. `UnitEntity` (Table: `units`)
*   **Primary Key**: `id: String` (UUID)
*   **Unique Index**: `name` (e.g., `kg`, `pack`, `pcs` - stored lowercase)
*   *Fields*: `name: String`

### 4. `TransactionEntity` (Table: `transactions`)
*   **Primary Key**: `id: String` (UUID)
*   **Foreign/Index Key**: `customerId: String`
*   *Fields*: `total: Long`, `paid: Long`, `remaining: Long`, `status: String` (`"ACTIVE"`, `"FINISHED"`), `createdAt: Long`, `updatedAt: Long`, `deletedAt: Long?` (Soft-delete timestamp; if non-null, indicates the transaction is in the **Trash**)

### 5. `TransactionItemEntity` (Table: `transaction_items`)
*   **Primary Key**: `id: String` (UUID)
*   **Foreign Keys**: `transactionId`, `productId`, `unitId`
*   *Fields*: `productNameSnapshot: String`, `quantity: Double`, `unitPriceSnapshot: Long`, `subtotal: Long`

### 6. `PaymentEntity` (Table: `payments`)
*   **Primary Key**: `id: String` (UUID)
*   **Foreign Key**: `transactionId`
*   *Fields*: `amount: Long`, `createdAt: Long`

---

## 🔌 Repository Layer (`AppRepository.kt`)

**CRITICAL RULE**: Do **NOT** call the `AppDao` database instance directly inside ViewModels or Composable views. All data interaction MUST go through the `AppRepository` layer.

### Key Public Flow Streams (State Reactive)
*   `allCustomers: Flow<List<Customer>>`
*   `allProducts: Flow<List<Product>>`
*   `allUnits: Flow<List<UnitEntity>>`
*   `allTransactions: Flow<List<TransactionEntity>>`

### Essential CRUD & Process Methods
*   `getOrCreateCustomer(name: String): Customer`: Sanitizes, checks existence, creates, and returns a unique customer instance.
*   `createTransaction(customerName: String, items: List<TransactionItemInput>): TransactionEntity`: Full transactional flow saving transactions and snapshotted transaction items synchronously.
*   `addPayment(transactionId: String, amount: Long)`: Registers a payment installment, calculates remaining debt balance, and triggers state flows.
*   `softDeleteTransaction(transactionId: String)`: Flags `deletedAt` with timestamp to put item in Trash.
*   `restoreTransaction(transactionId: String)`: Resets `deletedAt` to null, bringing it back to live records.
*   `permanentlyDeleteTransaction(transactionId: String)`: Cascades deletion of all associated items and payment entries.

---

## 🛠️ Testing & Verification Guidelines

1.  **Iterative Verification (Recommended)**:
    *   Always run `compile_applet` after changes to verify successful compilation.
    *   **Do NOT run `lint_applet` routinely** in Android as it performs a full slower Gradle lint; rely instead on `compile_applet` for code checking.
2.  **UI Tagging (MANDATORY)**:
    *   Every interactive component (Buttons, TextFields, Cards) must have a `Modifier.testTag("snake_case_tag")` assigned.
    *   Keep test tags simple and semantic (e.g., `add_customer_fab`, `customer_search_input`, `trash_restore_btn`).
3.  **Local Unit & JVM Tests**:
    *   Run local JVM Robolectric/Roborazzi tests via `gradle :app:testDebugUnitTest`.

---

## 💡 Code Modification Conventions

*   **Currency Formatter**: Use the package-level `formatRupiah(amount: Long)` utility for currency displays. Never format rupiah manually in strings.
*   **Imports**: If using Coroutine scopes, always import `kotlinx.coroutines.launch` or appropriate scope packages.
*   **State Collections**: Use standard Jetpack Compose state-collection methods (such as `.collectAsState(initial)`) inside Composables to preserve real-time responsiveness.
