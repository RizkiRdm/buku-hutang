package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.*
import com.example.ui.pdf.InvoicePdfGenerator
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.*
import java.text.SimpleDateFormat
import java.util.*

sealed class Screen {
    object Dashboard : Screen()
    object Customers : Screen()
    object Products : Screen()
    object Trash : Screen()
    object Settings : Screen()
    data class CustomerDetail(val customerId: String) : Screen()
    data class AddTransaction(val preSelectedCustomerId: String? = null) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("buku_utang_prefs", Context.MODE_PRIVATE)

        setContent {
            var themeChoice by remember {
                mutableStateOf(prefs.getString("theme", "system") ?: "system")
            }

            val darkTheme = when (themeChoice) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            MyApplicationTheme(darkTheme = darkTheme) {
                MainContainer(
                    themeChoice = themeChoice,
                    onThemeChange = { newTheme ->
                        themeChoice = newTheme
                        prefs.edit().putString("theme", newTheme).apply()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainContainer(
    themeChoice: String,
    onThemeChange: (String) -> Unit,
    appViewModel: AppViewModel = viewModel()
) {
    val context = LocalContext.current
    var screenStack by remember { mutableStateOf(listOf<Screen>(Screen.Dashboard)) }
    val currentScreen = screenStack.last()

    fun navigateTo(screen: Screen) {
        screenStack = screenStack + screen
    }

    fun navigateBack() {
        if (screenStack.size > 1) {
            screenStack = screenStack.dropLast(1)
        }
    }

    BackHandler(enabled = screenStack.size > 1) {
        navigateBack()
    }

    // Backup SAF Launchers
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            appViewModel.exportBackup(
                context = context,
                uri = it,
                onSuccess = { Toast.makeText(context, "Ekspor backup berhasil!", Toast.LENGTH_LONG).show() },
                onError = { e -> Toast.makeText(context, "Gagal ekspor: ${e.message}", Toast.LENGTH_LONG).show() }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            appViewModel.importBackup(
                context = context,
                uri = it,
                onSuccess = { Toast.makeText(context, "Impor backup berhasil!", Toast.LENGTH_LONG).show() },
                onError = { e -> Toast.makeText(context, "Gagal impor: ${e.message}", Toast.LENGTH_LONG).show() }
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        bottomBar = {
            if (currentScreen !is Screen.AddTransaction) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tonalElevation = 8.dp
                ) {
                    val items = listOf(
                        Triple(Screen.Dashboard, Icons.Filled.Home, "Beranda"),
                        Triple(Screen.Customers, Icons.Filled.Person, "Pelanggan"),
                        Triple(Screen.Products, Icons.Filled.ShoppingCart, "Produk"),
                        Triple(Screen.Trash, Icons.Filled.Delete, "Sampah"),
                        Triple(Screen.Settings, Icons.Filled.Settings, "Pengaturan")
                    )

                    items.forEach { (scr, icon, label) ->
                        val isSel = when (scr) {
                            Screen.Dashboard -> currentScreen is Screen.Dashboard
                            Screen.Customers -> currentScreen is Screen.Customers || currentScreen is Screen.CustomerDetail
                            Screen.Products -> currentScreen is Screen.Products
                            Screen.Trash -> currentScreen is Screen.Trash
                            Screen.Settings -> currentScreen is Screen.Settings
                            else -> false
                        }

                        NavigationBarItem(
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) },
                            selected = isSel,
                            onClick = {
                                if (currentScreen::class != scr::class) {
                                    screenStack = listOf(scr)
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    fadeIn() togetherWith fadeOut()
                },
                label = "ScreenTransition"
            ) { target ->
                when (target) {
                    is Screen.Dashboard -> DashboardView(
                        viewModel = appViewModel,
                        onNavigateToCustomers = { screenStack = listOf(Screen.Customers) },
                        onNavigateToAddTx = { navigateTo(Screen.AddTransaction()) },
                        onNavigateToCustomerDetail = { id -> navigateTo(Screen.CustomerDetail(id)) }
                    )
                    is Screen.Customers -> CustomersView(
                        viewModel = appViewModel,
                        onCustomerClick = { id -> navigateTo(Screen.CustomerDetail(id)) }
                    )
                    is Screen.Products -> ProductsView(
                        viewModel = appViewModel
                    )
                    is Screen.Trash -> TrashView(
                        viewModel = appViewModel
                    )
                    is Screen.Settings -> SettingsView(
                        themeChoice = themeChoice,
                        onThemeChange = onThemeChange,
                        onExportBackup = { exportLauncher.launch("BukuUtang_Backup.json") },
                        onImportBackup = { importLauncher.launch("application/json") }
                    )
                    is Screen.CustomerDetail -> CustomerDetailView(
                        customerId = target.customerId,
                        viewModel = appViewModel,
                        onBack = { navigateBack() },
                        onAddTx = { navigateTo(Screen.AddTransaction(target.customerId)) }
                    )
                    is Screen.AddTransaction -> AddTransactionView(
                        preSelectedCustomerId = target.preSelectedCustomerId,
                        viewModel = appViewModel,
                        onBack = { navigateBack() }
                    )
                }
            }
        }
    }
}

// ==========================================
// 1. DASHBOARD VIEW
// ==========================================
@Composable
fun StatCard(
    title: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = valueColor)
        }
    }
}

@Composable
fun DashboardView(
    viewModel: AppViewModel,
    onNavigateToCustomers: () -> Unit,
    onNavigateToAddTx: () -> Unit,
    onNavigateToCustomerDetail: (String) -> Unit
) {
    val metrics by viewModel.dashboardMetrics.collectAsState()
    val processedCustomers by viewModel.processedCustomers.collectAsState(emptyList())
    var showAddProductDialog by remember { mutableStateOf(false) }

    if (showAddProductDialog) {
        AddProductDialog(
            viewModel = viewModel,
            onDismiss = { showAddProductDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            // App Bar Logo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BukuUtang",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = CircleShape
                ) {
                    Icon(
                        Icons.Filled.Home,
                        contentDescription = "Home",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
            }
        }

        item {
            // Summary Hero Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "TOTAL PIUTANG AKTIF",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = formatRupiah(metrics.totalOutstandingDebt),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp),
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bulan Ini",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                            )
                            Text(
                                text = formatRupiah(metrics.outstandingThisMonth),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pelanggan Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                            )
                            Text(
                                text = "${metrics.activeCustomers} Orang",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            // Quick Stats Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    title = "Transaksi Pending",
                    value = metrics.unfinishedTransactions.toString(),
                    modifier = Modifier.weight(1f)
                )
                // Overdue count is computed as customers who have hasOver30DaysBadge
                val overdueCount = processedCustomers.count { it.hasOver30DaysBadge }
                StatCard(
                    title = "Overdue (>30 Hari)",
                    value = overdueCount.toString(),
                    valueColor = if (overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            // Quick Actions Section
            Column {
                Text(
                    text = "AKSI CEPAT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNavigateToAddTx,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Catat Utang", color = MaterialTheme.colorScheme.onSecondary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { showAddProductDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tambah Barang", color = MaterialTheme.colorScheme.onSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            // Overdue list or Debtors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PIUTANG TERLAMA",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Lihat Semua",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onNavigateToCustomers() }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            val topDebtors = processedCustomers.filter { it.remainingDebt > 0 }.take(4)
            if (topDebtors.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada piutang lho. Bagus!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topDebtors.forEach { debtor ->
                        val dateText = if (debtor.lastTransactionDate > 0L) {
                            SimpleDateFormat("dd/MM/yy", Locale("id", "ID")).format(Date(debtor.lastTransactionDate))
                        } else {
                            "-"
                        }
                        OverdueItem(
                            initials = debtor.customer.name.take(2).uppercase(),
                            name = debtor.customer.name,
                            days = "Tx Terakhir: $dateText",
                            amount = formatRupiah(debtor.remainingDebt),
                            isOverdue = debtor.hasOver30DaysBadge,
                            onClick = { onNavigateToCustomerDetail(debtor.customer.id) }
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun OverdueItem(
    initials: String,
    name: String,
    days: String,
    amount: String,
    isOverdue: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.secondary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = initials, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(text = name, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = days, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (isOverdue) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = ">30 Hari",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            Text(text = amount, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

// ==========================================
// 2. CUSTOMERS VIEW
// ==========================================
@Composable
fun CustomersView(
    viewModel: AppViewModel,
    onCustomerClick: (String) -> Unit
) {
    val search by viewModel.customerSearchQuery.collectAsState()
    val filter by viewModel.customerFilter.collectAsState()
    val customers by viewModel.processedCustomers.collectAsState(emptyList())
    var showCreateDialog by remember { mutableStateOf(false) }

    if (showCreateDialog) {
        CreateCustomerDialog(viewModel = viewModel, onDismiss = { showCreateDialog = false })
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Customer")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Daftar Pelanggan",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 16.dp)
            )

            // Search Bar
            OutlinedTextField(
                value = search,
                onValueChange = { viewModel.customerSearchQuery.value = it },
                placeholder = { Text("Cari nama pelanggan...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Filter Chips Scroll
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val filters = listOf(
                    CustomerFilterType.ALL to "Semua",
                    CustomerFilterType.ACTIVE to "Belum Lunas",
                    CustomerFilterType.FINISHED to "Lunas",
                    CustomerFilterType.OVER_30_DAYS to "Overdue (>30 Hari)"
                )
                items(filters) { (fType, label) ->
                    FilterChip(
                        selected = filter == fType,
                        onClick = { viewModel.customerFilter.value = fType },
                        label = { Text(label) },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Customer List
            if (customers.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tidak ada pelanggan ditemukan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().weight(1f)
                ) {
                    items(customers) { debtor ->
                        val dateText = if (debtor.lastTransactionDate > 0L) {
                            SimpleDateFormat("dd/MM/yy", Locale("id", "ID")).format(Date(debtor.lastTransactionDate))
                        } else {
                            "-"
                        }
                        OverdueItem(
                            initials = debtor.customer.name.take(2).uppercase(),
                            name = debtor.customer.name,
                            days = "Terakhir: $dateText",
                            amount = formatRupiah(debtor.remainingDebt),
                            isOverdue = debtor.hasOver30DaysBadge,
                            onClick = { onCustomerClick(debtor.customer.id) }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
    }
}

// ==========================================
// 3. PRODUCTS VIEW
// ==========================================
@Composable
fun ProductsView(
    viewModel: AppViewModel
) {
    val search by viewModel.productSearchQuery.collectAsState()
    val products by viewModel.processedProducts.collectAsState(emptyList())
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddProductDialog(viewModel = viewModel, onDismiss = { showAddDialog = false })
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Product")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Manajemen Barang",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 16.dp)
            )

            OutlinedTextField(
                value = search,
                onValueChange = { viewModel.productSearchQuery.value = it },
                placeholder = { Text("Cari barang...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (products.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada barang.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().weight(1f)
                ) {
                    items(products) { product ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(product.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Beli: ${formatRupiah(product.purchasePrice)} | Jual: ${formatRupiah(product.retailPrice)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (product.wholesalePrice != null) {
                                        Text(
                                            "Grosir: ${formatRupiah(product.wholesalePrice)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteProduct(product) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete Product", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
    }
}

// ==========================================
// 4. TRASH VIEW
// ==========================================
@Composable
fun TrashView(
    viewModel: AppViewModel
) {
    val trashItems by viewModel.trashTransactions.collectAsState(emptyList())
    var showEmptyConfirm by remember { mutableStateOf(false) }

    if (showEmptyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            title = { Text("Kosongkan Trash?") },
            text = { Text("Semua transaksi di dalam trash akan dihapus permanen secara permanen.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.emptyAllTrash()
                    showEmptyConfirm = false
                }) {
                    Text("Ya, Kosongkan", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tempat Sampah",
                style = MaterialTheme.typography.titleLarge
            )
            if (trashItems.isNotEmpty()) {
                Button(
                    onClick = { showEmptyConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Kosongkan", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            text = "Transaksi yang dihapus akan disimpan di sini selama 30 hari sebelum dihapus permanen.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (trashItems.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tempat sampah kosong.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().weight(1f)
            ) {
                items(trashItems) { trash ->
                    val deletedDate = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date(trash.deletedAt))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(trash.customerName, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Total: ${formatRupiah(trash.transaction.total)}", fontSize = 13.sp)
                            Text("Dihapus pada: $deletedDate", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.restoreTransaction(trash.transaction.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Pulihkan", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondary)
                                }
                                Button(
                                    onClick = { viewModel.permanentlyDeleteTransaction(trash.transaction.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hapus", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }
    }
}

// ==========================================
// 5. SETTINGS VIEW
// ==========================================
@Composable
fun SettingsView(
    themeChoice: String,
    onThemeChange: (String) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Pengaturan",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = 16.dp)
        )

        // Theme preference
        Text(
            text = "TEMA APLIKASI",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                listOf(
                    "system" to "Mengikuti Sistem",
                    "light" to "Mode Terang",
                    "dark" to "Mode Gelap"
                ).forEach { (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeChange(mode) }
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label)
                        RadioButton(selected = themeChoice == mode, onClick = { onThemeChange(mode) })
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Backup Restore preference
        Text(
            text = "CADANGKAN & PULIHKAN DATA",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Semua transaksi, barang, dan pelanggan disimpan secara lokal. Ekspor data cadangan ke file JSON untuk dipindahkan ke perangkat lain.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onExportBackup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ekspor JSON", fontSize = 12.sp)
                    }
                    Button(
                        onClick = onImportBackup,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Impor JSON", fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // System localization info card
        Text(
            text = "INFORMASI SISTEM",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Mata Uang", fontSize = 13.sp)
                    Text("Rupiah (IDR)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Format Tanggal", fontSize = 13.sp)
                    Text("Hari, Tanggal Bulan Tahun", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Masa Penyimpanan Trash", fontSize = 13.sp)
                    Text("30 Hari", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

// ==========================================
// 6. CUSTOMER DETAIL VIEW (TIMELINE & GENERATE PDF)
// ==========================================
@Composable
fun CustomerDetailView(
    customerId: String,
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onAddTx: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var customer by remember { mutableStateOf<Customer?>(null) }
    val timeline by viewModel.getCustomerTimeline(customerId).collectAsState(emptyList())
    val transactions by viewModel.allTransactions.collectAsState(emptyList())
    val allItems by viewModel.allTransactionItems.collectAsState(emptyList())
    val allPayments by viewModel.allPayments.collectAsState(emptyList())

    var selectedTxForPayment by remember { mutableStateOf<TransactionEntity?>(null) }
    var payAmount by remember { mutableStateOf("") }

    // Fetch customer details
    LaunchedEffect(customerId) {
        customer = viewModel.getCustomerById(customerId)
    }

    if (customer == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val customerTxs = transactions.filter { it.customerId == customerId && it.deletedAt == null }
    val totalDebt = customerTxs.sumOf { it.total }
    val totalPaid = customerTxs.sumOf { it.paid }
    val remaining = customerTxs.filter { it.status == "ACTIVE" }.sumOf { it.remaining }

    // Dialog Record Payment
    if (selectedTxForPayment != null) {
        val tx = selectedTxForPayment!!
        Dialog(onDismissRequest = { selectedTxForPayment = null }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("Catat Pembayaran", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Sisa Utang Transaksi: ${formatRupiah(tx.remaining)}", fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = payAmount,
                        onValueChange = { payAmount = it },
                        label = { Text("Jumlah Bayar (Rupiah)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { payAmount = tx.remaining.toString() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Bayar Lunas", color = MaterialTheme.colorScheme.onSecondary, fontSize = 12.sp)
                        }
                        Button(
                            onClick = {
                                val amt = payAmount.toLongOrNull() ?: 0L
                                if (amt > 0L && amt <= tx.remaining) {
                                    viewModel.addPayment(tx.id, amt)
                                    payAmount = ""
                                    selectedTxForPayment = null
                                } else {
                                    Toast.makeText(context, "Jumlah bayar tidak valid atau melebihi sisa!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("Simpan", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTx,
                containerColor = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Tambah Transaksi")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // Header Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Profil Pelanggan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = {
                    // Pre-compile items & payments map for this customer's PDF generator
                    val mappedItems = customerTxs.associate { it.id to (allItems.filter { item -> item.transactionId == it.id }) }
                    val mappedPayments = customerTxs.associate { it.id to (allPayments.filter { pay -> pay.transactionId == it.id }) }

                    InvoicePdfGenerator.generateAndShareInvoice(
                        context = context,
                        customer = customer!!,
                        transactions = customerTxs,
                        allItems = mappedItems,
                        allPayments = mappedPayments
                    )
                }) {
                    Icon(Icons.Filled.Share, contentDescription = "Bagikan Invoice PDF", tint = MaterialTheme.colorScheme.primary)
                }
            }

            // Customer Summary Cards
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(customer!!.name, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp), color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("ID: ${customer!!.id.take(8).uppercase()}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f))

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Sisa Piutang", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                            Text(formatRupiah(remaining), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        }
                        Column {
                            Text("Total Dibayar", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                            Text(formatRupiah(totalPaid), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Timeline header
            Text(
                text = "LINI MASA AKTIVITAS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            )

            if (timeline.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Belum ada aktivitas pada pelanggan ini.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().weight(1f).padding(horizontal = 16.dp)
                ) {
                    items(timeline) { item ->
                        TimelineRow(
                            item = item,
                            viewModel = viewModel,
                            onPaymentClick = {
                                scope.launch {
                                    val tx = viewModel.getTransactionById(item.transactionId)
                                    if (tx != null) {
                                        selectedTxForPayment = tx
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineRow(
    item: TimelineItem,
    viewModel: AppViewModel,
    onPaymentClick: () -> Unit
) {
    val dateText = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID")).format(Date(item.timestamp))
    val isFinished = item.statusText == "Lunas"

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        // Line graphic
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(end = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(
                        color = when (item.type) {
                            TimelineType.TRANSACTION -> MaterialTheme.colorScheme.primary
                            TimelineType.PAYMENT -> Color(0xFF16A34A)
                            TimelineType.FINISHED -> Color(0xFFEAB308)
                        },
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(80.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }

        // Card Details
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = dateText,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(item.details, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (item.type == TimelineType.TRANSACTION) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isFinished) {
                            Button(
                                onClick = onPaymentClick,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(32.dp).weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Bayar", fontSize = 11.sp)
                            }
                        }

                        // Finished Button condition
                        var txRemaining by remember { mutableStateOf(1L) }
                        LaunchedEffect(item.transactionId) {
                            txRemaining = viewModel.getTransactionById(item.transactionId)?.remaining ?: 1L
                        }

                        if (txRemaining == 0L && !isFinished) {
                            Button(
                                onClick = { viewModel.finishTransaction(item.transactionId) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(32.dp).weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Finish", fontSize = 11.sp, color = Color.White)
                            }
                        }

                        if (isFinished) {
                            Button(
                                onClick = { viewModel.unfinishTransaction(item.transactionId) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(32.dp).weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Batal Lunas", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSecondary)
                            }
                        }

                        Button(
                            onClick = { viewModel.softDeleteTransaction(item.transactionId) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(32.dp).weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Hapus", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 7. ADD TRANSACTION FORM VIEW
// ==========================================
@Composable
fun AddTransactionView(
    preSelectedCustomerId: String?,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var customerName by remember { mutableStateOf("") }
    val customers by viewModel.allCustomers.collectAsStateWithLifecycle(initialValue = emptyList())
    val products by viewModel.allProducts.collectAsStateWithLifecycle(initialValue = emptyList())
    val units by viewModel.allUnits.collectAsStateWithLifecycle(initialValue = emptyList())

    // Transaction draft items list
    var draftItems by remember { mutableStateOf(listOf<TransactionItemInput>()) }

    // Dialog Tambah Barang draft states
    var showAddItemDialog by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var itemQty by remember { mutableStateOf("1") }
    var itemUnit by remember { mutableStateOf("pcs") }
    var useWholesale by remember { mutableStateOf(false) }
    var customPriceText by remember { mutableStateOf("") }

    // Pre-fill customer name if preselected
    LaunchedEffect(preSelectedCustomerId) {
        if (preSelectedCustomerId != null) {
            val cust = viewModel.getCustomerById(preSelectedCustomerId)
            if (cust != null) {
                customerName = cust.name
            }
        }
    }

    if (showAddItemDialog) {
        Dialog(onDismissRequest = { showAddItemDialog = false }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Tambahkan Barang", style = MaterialTheme.typography.titleLarge)

                    // Autocomplete Product selection
                    var prodSearch by remember { mutableStateOf("") }
                    val matchingProds = products.filter { it.name.contains(prodSearch, ignoreCase = true) }

                    if (selectedProduct == null) {
                        OutlinedTextField(
                            value = prodSearch,
                            onValueChange = { prodSearch = it },
                            placeholder = { Text("Cari barang...") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matchingProds.take(4).forEach { prod ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedProduct = prod
                                            customPriceText = prod.retailPrice.toString()
                                        }
                                        .padding(12.dp)
                                ) {
                                    Text(prod.name, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        // Product selected details
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(selectedProduct!!.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { selectedProduct = null }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Pilih ulang")
                            }
                        }

                        // Qty input
                        OutlinedTextField(
                            value = itemQty,
                            onValueChange = { itemQty = it },
                            label = { Text("Jumlah (Quantity)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Unit input (reusable suggest)
                        OutlinedTextField(
                            value = itemUnit,
                            onValueChange = { itemUnit = it },
                            label = { Text("Satuan (pcs, bks, dus, dll.)") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        // Suggest unit chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val defaultUnits = listOf("pcs", "bks", "dus", "kg", "liter")
                            val finalUnits = (units.map { it.name } + defaultUnits).distinct()
                            items(finalUnits) { ut ->
                                SuggestionChip(
                                    onClick = { itemUnit = ut },
                                    label = { Text(ut) }
                                )
                            }
                        }

                        // Price settings (Wholesale toggle or manual override)
                        if (selectedProduct!!.wholesalePrice != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Gunakan Harga Grosir?", fontSize = 13.sp)
                                Switch(
                                    checked = useWholesale,
                                    onCheckedChange = {
                                        useWholesale = it
                                        customPriceText = if (it) {
                                            selectedProduct!!.wholesalePrice.toString()
                                        } else {
                                            selectedProduct!!.retailPrice.toString()
                                        }
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customPriceText,
                            onValueChange = { customPriceText = it },
                            label = { Text("Harga Satuan (Edit Manual jika perlu)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val qtyVal = itemQty.toDoubleOrNull() ?: 1.0
                                val priceVal = customPriceText.toLongOrNull() ?: 0L
                                if (qtyVal > 0.0 && priceVal >= 0L) {
                                    draftItems = draftItems + TransactionItemInput(
                                        productId = selectedProduct!!.id,
                                        productNameSnapshot = selectedProduct!!.name,
                                        quantity = qtyVal,
                                        unitName = itemUnit,
                                        unitPriceSnapshot = priceVal
                                    )
                                    // Reset Dialog
                                    selectedProduct = null
                                    itemQty = "1"
                                    itemUnit = "pcs"
                                    useWholesale = false
                                    customPriceText = ""
                                    showAddItemDialog = false
                                } else {
                                    Toast.makeText(context, "Jumlah atau harga tidak valid!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Tambahkan")
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // App Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Catat Transaksi Utang", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Customer selection Autocomplete
        var focusedCustomerInput by remember { mutableStateOf(false) }
        val matchedCusts = customers.filter { it.name.contains(customerName, ignoreCase = true) }

        OutlinedTextField(
            value = customerName,
            onValueChange = { customerName = it },
            label = { Text("Nama Pelanggan") },
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (customerName.trim().isNotEmpty() && !customers.any { it.name.equals(customerName.trim(), ignoreCase = true) }) {
            // Display suggestion to create on save automatically
            Text(
                text = "Pelanggan baru akan dibuat otomatis saat disimpan.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Product selection panel
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Daftar Belanja", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { showAddItemDialog = true },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tambah Barang", fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Draft items List
        if (draftItems.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Belum ada barang belanjaan. Silakan tambahkan barang.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize().weight(1f)
            ) {
                items(draftItems) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.productNameSnapshot, fontWeight = FontWeight.Bold)
                                Text(
                                    "${item.quantity} ${item.unitName} x ${formatRupiah(item.unitPriceSnapshot)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val sub = (item.quantity * item.unitPriceSnapshot).toLong()
                                Text(formatRupiah(sub), fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(onClick = { draftItems = draftItems - item }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Total Summary Footer
        val totalAmount = draftItems.sumOf { (it.quantity * it.unitPriceSnapshot).toLong() }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("TOTAL UTANG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.8f))
                    Text(formatRupiah(totalAmount), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp), color = MaterialTheme.colorScheme.onSecondary)
                }
                Button(
                    onClick = {
                        if (customerName.trim().isEmpty()) {
                            Toast.makeText(context, "Nama pelanggan wajib diisi!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (draftItems.isEmpty()) {
                            Toast.makeText(context, "Harap tambahkan minimal 1 barang belanja!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        viewModel.createTransaction(
                            customerName = customerName,
                            items = draftItems,
                            onComplete = {
                                Toast.makeText(context, "Transaksi utang berhasil disimpan!", Toast.LENGTH_LONG).show()
                                onBack()
                            }
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Simpan Transaksi", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==========================================
// 8. CUSTOM COMPONENT DIALOGS
// ==========================================

@Composable
fun CreateCustomerDialog(viewModel: AppViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Tambah Pelanggan Baru", style = MaterialTheme.typography.titleLarge)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Pelanggan") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.trim().isNotEmpty()) {
                                viewModel.addCustomer(name)
                                onDismiss()
                            } else {
                                Toast.makeText(context, "Nama tidak boleh kosong!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }
}

@Composable
fun AddProductDialog(viewModel: AppViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var buyPrice by remember { mutableStateOf("") }
    var sellPrice by remember { mutableStateOf("") }
    var wholesalePrice by remember { mutableStateOf("") }
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Tambah Barang Baru", style = MaterialTheme.typography.titleLarge)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = buyPrice,
                    onValueChange = { buyPrice = it },
                    label = { Text("Harga Beli (Rupiah)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = sellPrice,
                    onValueChange = { sellPrice = it },
                    label = { Text("Harga Jual Retail (Rupiah)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = wholesalePrice,
                    onValueChange = { wholesalePrice = it },
                    label = { Text("Harga Grosir (Opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val bPrice = buyPrice.toLongOrNull() ?: 0L
                            val sPrice = sellPrice.toLongOrNull() ?: 0L
                            val wPrice = wholesalePrice.toLongOrNull()

                            if (name.trim().isNotEmpty() && sPrice > 0L) {
                                viewModel.addProduct(name, bPrice, sPrice, wPrice)
                                onDismiss()
                            } else {
                                Toast.makeText(context, "Nama barang dan harga jual retail wajib diisi!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }
}
