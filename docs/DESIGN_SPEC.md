# Personal Debt Tracker - Design & Architecture Specification

## 1. Information Architecture
```text
Root (Bottom Navigation)
├── Dashboard
│   ├── Total Outstanding Debt
│   ├── Active Customers
│   ├── Unfinished Transactions
│   ├── Outstanding This Month
│   └── Quick Actions (Add Transaction, Add Product)
├── Customers
│   ├── Search & Filter (All, Active, Finished, >30 Days)
│   ├── Customer List (Name, Remaining Debt, Last Tx Date, >30 Days Badge)
│   └── Customer Detail
│       ├── Activity Timeline (Tx, Payment, Finished)
│       ├── Payment Dialog
│       └── Transaction Detail
├── Products
│   ├── Search
│   ├── Product List (Name, Purchase, Retail, Wholesale Price)
│   └── Product Detail (Create/Edit)
├── Trash
│   ├── Soft Deleted Transactions
│   └── Auto-delete status
└── Settings
    ├── Theme (System, Light, Dark)
    ├── Date Format
    ├── Currency
    ├── Delete Confirmation Toggle
    ├── Trash Lifetime
    └── Backup & Restore (JSON/Database)
```

## 2. User Flow
- **Add Transaction**: Dashboard/Customers -> TAP FAB -> Select/Create Customer -> Add Products (Search -> Auto-fill Retail Price -> Option for Wholesale -> Edit manually) -> Auto-generate Timestamp -> Save.
- **Record Payment**: Customer Detail -> TAP Transaction / TAP FAB -> Input Amount (Partial/Full) -> Save -> Update Remaining.
- **Finish Transaction**: Customer Detail -> TAP Transaction -> If Remaining == 0, Show "Finish" button -> TAP Finish -> Lock transaction.
- **Generate Invoice**: Customer Detail -> TAP "Generate Invoice" -> Generate PDF -> Open Share Intent.

## 3. Complete Room Database Schema
**Customer**
- `id` (String, UUID, Primary Key)
- `name` (String, Index)
- `createdAt` (Long)
- `updatedAt` (Long)

**Product**
- `id` (String, UUID, Primary Key)
- `name` (String, Index)
- `purchasePrice` (Double)
- `retailPrice` (Double)
- `wholesalePrice` (Double?)
- `createdAt` (Long)
- `updatedAt` (Long)

**Unit**
- `id` (String, UUID, Primary Key)
- `name` (String, Unique Index)

**Transaction**
- `id` (String, UUID, Primary Key)
- `customerId` (String, Foreign Key to Customer, Index)
- `total` (Double)
- `paid` (Double)
- `remaining` (Double)
- `status` (Enum: ACTIVE, FINISHED)
- `createdAt` (Long, Timestamp)
- `updatedAt` (Long)
- `deletedAt` (Long?) - *For Soft Delete*

**TransactionItem**
- `id` (String, UUID, Primary Key)
- `transactionId` (String, Foreign Key to Transaction(Cascade), Index)
- `productId` (String, Foreign Key to Product(No Action), Index)
- `productNameSnapshot` (String)
- `quantity` (Double)
- `unitId` (String, Foreign Key to Unit(No Action), Index)
- `unitPriceSnapshot` (Double)
- `subtotal` (Double)

**Payment**
- `id` (String, UUID, Primary Key)
- `transactionId` (String, Foreign Key to Transaction(Cascade), Index)
- `amount` (Double)
- `createdAt` (Long)

## 4. Entity Relationship Diagram (ERD)
```mermaid
erDiagram
    CUSTOMER ||--o{ TRANSACTION : has
    TRANSACTION ||--o{ TRANSACTION_ITEM : contains
    TRANSACTION ||--o{ PAYMENT : tracks
    PRODUCT ||--o{ TRANSACTION_ITEM : referenced_by
    UNIT ||--o{ TRANSACTION_ITEM : used_in

    CUSTOMER {
        String id PK
        String name
    }
    TRANSACTION {
        String id PK
        String customerId FK
        Double total
        Double paid
        Double remaining
        String status
        Long deletedAt
    }
    TRANSACTION_ITEM {
        String id PK
        String transactionId FK
        String productId FK
        String unitId FK
        String productNameSnapshot
        Double unitPriceSnapshot
    }
    PAYMENT {
        String id PK
        String transactionId FK
        Double amount
    }
    PRODUCT {
        String id PK
        String name
        Double retailPrice
    }
    UNIT {
        String id PK
        String name
    }
```

## 5. Screen-by-Screen UI Specification
1. **Dashboard**: Minimal top app bar, 2x2 grid for metrics cards (Total Piutang, Customer Aktif, Belum Lunas, Piutang Bulan Ini). Extended FAB (Tulis Transaksi).
2. **Customers**: Search bar at the top, scrollable chip row for filters (Semua, Aktif, Finished, >30 Hari). LazyColumn for customer cards. Standard FAB (+).
3. **Customer Detail**: Large top app bar collapsing to small. Header with total debt. Timeline using custom draw modifiers (vertical line with dots). Grouped by date (StickyHeader).
4. **Transaction Form**: Full-screen dialog or standard screen. Customer auto-complete field. List of added items. "Add Item" button opens a bottom sheet with Product search.
5. **Invoice PDF**: Generated via Android `PdfDocument`. Layout drawn on Canvas matching Anthropic's clean serif/sans-serif aesthetic, huge whitespace, gray dividers.

## 6. Navigation Flow
Utilizing Jetpack Compose Navigation (`NavHost`).
- Single Activity Architecture.
- `BottomNavigation` persistent across primary routes.
- `NavType.StringType` for passing UUIDs.
- `BottomSheetNavigator` for contextual actions (e.g., adding payments).

## 7. Material Design 3 Components
- **TopAppBar**: `CenterAlignedTopAppBar` for main screens, `LargeTopAppBar` for Customer Detail.
- **Navigation**: `NavigationBar` and `NavigationBarItem`.
- **Buttons**: `FloatingActionButton`, `ExtendedFloatingActionButton` (Dashboard), `FilledTonalButton` (actions), `OutlinedButton` (secondary).
- **Cards**: `ElevatedCard` for main metrics, `OutlinedCard` for lists to keep UI flat.
- **Inputs**: `OutlinedTextField` with appropriate `keyboardOptions`.
- **Badges**: `Badge` component for >30 days alert.

## 8. State Management
- **Architecture**: MVVM (Model-View-ViewModel) + Clean Architecture.
- **UI State**: `StateFlow` in ViewModels exposing sealed classes (`UiState.Loading`, `UiState.Success`, `UiState.Error`).
- **Events**: `SharedFlow` for one-time events (e.g., Show Snackbar, Navigate).
- **Data Flow**: Room -> Repository (Flow) -> ViewModel (`stateIn`) -> Compose (`collectAsStateWithLifecycle`).

## 9. Validation Rules
- **Customer**: Name is mandatory before save. Prevent duplicate exact names via visual warning, but allow if user forces.
- **Product**: Name and Retail Price mandatory.
- **Transaction**: Must have >= 1 item. Subtotals and Totals > 0.
- **Payment**: `amount` > 0 AND `amount` <= `remaining`.
- **Finish**: Button only enabled if `remaining` == 0.0.

## 10. Empty States
- **Dashboard**: "Belum ada transaksi. Mulai catat piutang pertamamu." + Illustration.
- **Customers**: "Belum ada pelanggan." + Illustration.
- **Products**: "Belum ada barang tersimpan."
- **Trash**: "Tempat sampah kosong."

## 11. Error States
- **Invalid Input**: Inline error messages on `OutlinedTextField` (`isError = true`, `supportingText`).
- **Database Error**: Snackbar with generic friendly message ("Terjadi kesalahan saat menyimpan data").
- **PDF Generation Error**: Dialog explaining why (e.g., Storage permission if needed on older APIs, or file system error).

## 12. Edge Cases
- **Deleted Product**: If a product is deleted, historical transactions still show the `productNameSnapshot`.
- **Partial Payments Exceeding Total**: Validation prevents this at the UI and ViewModel level.
- **Price Changes**: Transaction items use `unitPriceSnapshot` to prevent historical totals from changing when product prices are updated.
- **Rounding Errors**: Use `Double` or `BigDecimal` for currency math to prevent floating-point loss. For IDR, `Double` is generally sufficient if rounded to 0 decimals, but `Long` (storing raw Rupiah value) is safer. *Recommendation: Store amounts as `Long`.*

## 13. Future Expansion Strategy
- **Layered Architecture**: Repository pattern ensures we can easily swap local Room DB with a remote Firebase/Supabase source in Phase 3.
- **Syncing**: Adding `updatedAt` and `isSynced` flags to entities later will allow conflict resolution.
- **Modularization**: Keep `feature-dashboard`, `feature-customers`, `core-database`, `core-ui` in separate packages or Gradle modules to scale.

## 14. Development Roadmap
- **Week 1**: Setup (Room, Navigation, Theme). Implement Core Database & Repositories.
- **Week 2**: Dashboard & Product Management (CRUD).
- **Week 3**: Customer Management & Transaction Core (Add Transaction, Snapshots).
- **Week 4**: Payment Flow, Timeline UI, Soft Delete.
- **Week 5**: PDF Generation, Export/Import Settings.
- **Week 6**: Polish (Empty states, animations, bug fixes).

## 15. Wireframe Descriptions
- **Dashboard Screen**:
  - Top: "Halo, Juragan!"
  - Grid: 4 outlined cards with primary colored numbers.
  - Bottom Right: Extended FAB "Catat Piutang".
- **Customer List**:
  - Top: Search bar.
  - Below: Scrollable row of filter chips.
  - List: Cards with Customer Name (bold), Remaining Debt (red text), Last transaction date (gray text).
- **Customer Detail**:
  - Header: Large name, bold total debt.
  - Timeline: Left vertical line. Items show Date, Product list snippet, and "+ Rp50.000" (green for payment) or "- Rp100.000" (red for debt).
- **Add Transaction**:
  - Dropdown/Search for Customer.
  - Column of items.
  - "Tambah Barang" button.
  - Bottom fixed bar: Total Amount and "Simpan" button.
