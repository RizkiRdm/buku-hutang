package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.*

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = AppRepository(db.appDao())

    // --- SEARCH / FILTER STATES ---
    val customerSearchQuery = MutableStateFlow("")
    val customerFilter = MutableStateFlow(CustomerFilterType.ALL) // ALL, ACTIVE, FINISHED, OVER_30_DAYS

    val productSearchQuery = MutableStateFlow("")

    // --- DATA FLOWS ---
    val allCustomers = repository.allCustomers
    val allProducts = repository.allProducts
    val allUnits = repository.allUnits
    val allTransactions = repository.allTransactions

    // Cache / flows of Items & Payments to perform fully reactive joining
    private val _allTransactionItems = MutableStateFlow<List<TransactionItemEntity>>(emptyList())
    val allTransactionItems = _allTransactionItems.asStateFlow()

    private val _allPayments = MutableStateFlow<List<PaymentEntity>>(emptyList())
    val allPayments = _allPayments.asStateFlow()

    init {
        viewModelScope.launch {
            // Regularly clean old trash on startup (e.g. 30 days)
            repository.permanentlyDeleteOldTrash(30)
            refreshDetails()
        }

        // Keep local lists of items & payments updated from DB flow
        viewModelScope.launch {
            allTransactions.collect {
                refreshDetails()
            }
        }
    }

    suspend fun refreshDetails() {
        _allTransactionItems.value = repository.getAllTransactionItems()
        _allPayments.value = repository.getAllPayments()
    }

    // --- DASHBOARD METRICS ---
    val dashboardMetrics = combine(
        allTransactions,
        allCustomers
    ) { txs, custs ->
        val activeTxs = txs.filter { it.deletedAt == null }
        
        val totalOutstanding = activeTxs.filter { it.status == "ACTIVE" }.sumOf { it.remaining }
        val activeCustomersCount = activeTxs.filter { it.status == "ACTIVE" && it.remaining > 0 }
            .map { it.customerId }
            .distinct()
            .size

        val unfinishedTxsCount = activeTxs.count { it.status == "ACTIVE" }

        // Start of current month
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startOfMonth = cal.timeInMillis

        val outstandingThisMonth = activeTxs.filter { it.status == "ACTIVE" && it.createdAt >= startOfMonth }.sumOf { it.remaining }

        DashboardMetrics(
            totalOutstandingDebt = totalOutstanding,
            activeCustomers = activeCustomersCount,
            unfinishedTransactions = unfinishedTxsCount,
            outstandingThisMonth = outstandingThisMonth
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())


    // --- CUSTOMERS LIST STATE (PROCESSED) ---
    val processedCustomers = combine(
        allCustomers,
        allTransactions,
        customerSearchQuery,
        customerFilter
    ) { custs, txs, search, filter ->
        val activeTxs = txs.filter { it.deletedAt == null }
        
        val list = custs.map { customer ->
            val customerTxs = activeTxs.filter { it.customerId == customer.id }
            val remainingDebt = customerTxs.filter { it.status == "ACTIVE" }.sumOf { it.remaining }
            val lastTxDate = customerTxs.maxOfOrNull { it.createdAt } ?: 0L

            val hasOver30Days = customerTxs.any {
                it.status == "ACTIVE" && 
                it.remaining > 0 && 
                (System.currentTimeMillis() - it.createdAt) > (30L * 24 * 60 * 60 * 1000)
            }

            val totalActiveCount = customerTxs.count { it.status == "ACTIVE" }
            val totalFinishedCount = customerTxs.count { it.status == "FINISHED" }

            ProcessedCustomer(
                customer = customer,
                remainingDebt = remainingDebt,
                lastTransactionDate = lastTxDate,
                hasOver30DaysBadge = hasOver30Days,
                activeCount = totalActiveCount,
                finishedCount = totalFinishedCount
            )
        }

        // Apply Search
        var filteredList = if (search.trim().isEmpty()) {
            list
        } else {
            list.filter {
                it.customer.name.contains(search, ignoreCase = true)
            }
        }

        // Apply Filter
        filteredList = when (filter) {
            CustomerFilterType.ALL -> filteredList
            CustomerFilterType.ACTIVE -> filteredList.filter { it.remainingDebt > 0 }
            CustomerFilterType.FINISHED -> filteredList.filter { it.remainingDebt == 0L && it.finishedCount > 0 && it.activeCount == 0 }
            CustomerFilterType.OVER_30_DAYS -> filteredList.filter { it.hasOver30DaysBadge }
        }

        filteredList.sortedByDescending { it.remainingDebt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    // --- TRASH LIST STATE ---
    val trashTransactions = combine(
        allTransactions,
        allCustomers
    ) { txs, custs ->
        txs.filter { it.deletedAt != null }.map { tx ->
            val customer = custs.firstOrNull { it.id == tx.customerId }
            TrashTransactionItem(
                transaction = tx,
                customerName = customer?.name ?: "Pelanggan Terhapus",
                deletedAt = tx.deletedAt ?: 0L
            )
        }.sortedByDescending { it.deletedAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    // --- PRODUCTS LIST STATE ---
    val processedProducts = combine(
        allProducts,
        productSearchQuery
    ) { prods, search ->
        if (search.trim().isEmpty()) {
            prods
        } else {
            prods.filter { it.name.contains(search, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    // --- CRUD FUNCTIONS ---

    suspend fun getCustomerById(id: String): Customer? {
        return repository.getCustomerById(id)
    }

    suspend fun getTransactionById(id: String): TransactionEntity? {
        return repository.getTransactionById(id)
    }

    fun addCustomer(name: String) {
        viewModelScope.launch {
            repository.getOrCreateCustomer(name)
        }
    }

    fun addProduct(name: String, purchasePrice: Long, retailPrice: Long, wholesalePrice: Long?) {
        viewModelScope.launch {
            val prod = Product(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                purchasePrice = purchasePrice,
                retailPrice = retailPrice,
                wholesalePrice = wholesalePrice,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.insertProduct(prod)
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            repository.deleteProduct(product)
        }
    }

    // CREATE TRANSACTION
    fun createTransaction(customerName: String, items: List<TransactionItemInput>, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            repository.createTransaction(customerName, items)
            refreshDetails()
            onComplete()
        }
    }

    // ADD PAYMENT
    fun addPayment(transactionId: String, amount: Long) {
        viewModelScope.launch {
            repository.addPayment(transactionId, amount)
            refreshDetails()
        }
    }

    // FINISH TRANSACTION
    fun finishTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.finishTransaction(transactionId)
            refreshDetails()
        }
    }

    // UNFINISH TRANSACTION
    fun unfinishTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.unfinishTransaction(transactionId)
            refreshDetails()
        }
    }

    // SOFT DELETE
    fun softDeleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.softDeleteTransaction(transactionId)
            refreshDetails()
        }
    }

    // RESTORE FROM TRASH
    fun restoreTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.restoreTransaction(transactionId)
            refreshDetails()
        }
    }

    // PERMANENT DELETE
    fun permanentlyDeleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.permanentlyDeleteTransaction(transactionId)
            refreshDetails()
        }
    }

    // RESTORE ALL TRASH OR EMPTY TRASH
    fun emptyAllTrash() {
        viewModelScope.launch {
            val trash = trashTransactions.value
            trash.forEach {
                repository.permanentlyDeleteTransaction(it.transaction.id)
            }
            refreshDetails()
        }
    }


    // --- CUSTOMER TIMELINE BUILDER ---
    fun getCustomerTimeline(customerId: String): Flow<List<TimelineItem>> = combine(
        allTransactions,
        allPayments
    ) { txs, payments ->
        val customerTxs = txs.filter { it.customerId == customerId && it.deletedAt == null }
        val timeline = mutableListOf<TimelineItem>()

        customerTxs.forEach { tx ->
            // New Transaction Event
            timeline.add(
                TimelineItem(
                    id = "tx_${tx.id}",
                    type = TimelineType.TRANSACTION,
                    title = "Transaksi Baru",
                    timestamp = tx.createdAt,
                    amount = tx.total,
                    transactionId = tx.id,
                    statusText = if (tx.status == "FINISHED") "Lunas" else "Belum Lunas",
                    details = "Total Belanja: ${formatRupiah(tx.total)}"
                )
            )

            // Payments Events
            val txPayments = payments.filter { it.transactionId == tx.id }
            txPayments.forEach { pay ->
                timeline.add(
                    TimelineItem(
                        id = "pay_${pay.id}",
                        type = TimelineType.PAYMENT,
                        title = "Pembayaran",
                        timestamp = pay.createdAt,
                        amount = pay.amount,
                        transactionId = tx.id,
                        statusText = "Bayar Sebagian",
                        details = "Dibayar: ${formatRupiah(pay.amount)}"
                    )
                )
            }

            // Finished Event (if finished)
            if (tx.status == "FINISHED") {
                timeline.add(
                    TimelineItem(
                        id = "finish_${tx.id}",
                        type = TimelineType.FINISHED,
                        title = "Transaksi Selesai (Lunas)",
                        timestamp = tx.updatedAt,
                        amount = 0L,
                        transactionId = tx.id,
                        statusText = "Selesai",
                        details = "Ditandai selesai oleh penjual"
                    )
                )
            }
        }

        timeline.sortedByDescending { it.timestamp }
    }


    // --- BACKUP & RESTORE (JSON) ---
    fun exportBackup(context: Context, uri: Uri, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        viewModelScope.launch {
            try {
                val outputStream: OutputStream? = context.contentResolver.openOutputStream(uri)
                if (outputStream == null) {
                    onError(Exception("Failed to open output stream"))
                    return@launch
                }

                val dbObj = JSONObject()

                // Gather data
                val customersList = repository.getAllCustomers()
                val productsList = repository.getAllProducts()
                val unitsList = repository.getAllUnits()
                val transactionsList = repository.getAllTransactions()
                val itemsList = repository.getAllTransactionItems()
                val paymentsList = repository.getAllPayments()

                // Map Customers
                val custArr = JSONArray()
                customersList.forEach { cust ->
                    custArr.put(JSONObject().apply {
                        put("id", cust.id)
                        put("name", cust.name)
                        put("createdAt", cust.createdAt)
                        put("updatedAt", cust.updatedAt)
                    })
                }
                dbObj.put("customers", custArr)

                // Map Products
                val prodArr = JSONArray()
                productsList.forEach { prod ->
                    prodArr.put(JSONObject().apply {
                        put("id", prod.id)
                        put("name", prod.name)
                        put("purchasePrice", prod.purchasePrice)
                        put("retailPrice", prod.retailPrice)
                        put("wholesalePrice", prod.wholesalePrice ?: JSONObject.NULL)
                        put("createdAt", prod.createdAt)
                        put("updatedAt", prod.updatedAt)
                    })
                }
                dbObj.put("products", prodArr)

                // Map Units
                val unitArr = JSONArray()
                unitsList.forEach { unit ->
                    unitArr.put(JSONObject().apply {
                        put("id", unit.id)
                        put("name", unit.name)
                    })
                }
                dbObj.put("units", unitArr)

                // Map Transactions
                val txArr = JSONArray()
                transactionsList.forEach { tx ->
                    txArr.put(JSONObject().apply {
                        put("id", tx.id)
                        put("customerId", tx.customerId)
                        put("total", tx.total)
                        put("paid", tx.paid)
                        put("remaining", tx.remaining)
                        put("status", tx.status)
                        put("createdAt", tx.createdAt)
                        put("updatedAt", tx.updatedAt)
                        put("deletedAt", tx.deletedAt ?: JSONObject.NULL)
                    })
                }
                dbObj.put("transactions", txArr)

                // Map Items
                val itemArr = JSONArray()
                itemsList.forEach { item ->
                    itemArr.put(JSONObject().apply {
                        put("id", item.id)
                        put("transactionId", item.transactionId)
                        put("productId", item.productId)
                        put("productNameSnapshot", item.productNameSnapshot)
                        put("quantity", item.quantity)
                        put("unitId", item.unitId)
                        put("unitPriceSnapshot", item.unitPriceSnapshot)
                        put("subtotal", item.subtotal)
                    })
                }
                dbObj.put("transaction_items", itemArr)

                // Map Payments
                val payArr = JSONArray()
                paymentsList.forEach { pay ->
                    payArr.put(JSONObject().apply {
                        put("id", pay.id)
                        put("transactionId", pay.transactionId)
                        put("amount", pay.amount)
                        put("createdAt", pay.createdAt)
                    })
                }
                dbObj.put("payments", payArr)

                outputStream.write(dbObj.toString(2).toByteArray())
                outputStream.flush()
                outputStream.close()
                onSuccess()
            } catch (e: Exception) {
                onError(e)
            }
        }
    }

    fun importBackup(context: Context, uri: Uri, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    onError(Exception("Failed to open input stream"))
                    return@launch
                }

                val reader = BufferedReader(InputStreamReader(inputStream))
                val sb = StringBuilder()
                var line: String? = reader.readLine()
                while (line != null) {
                    sb.append(line)
                    line = reader.readLine()
                }
                inputStream.close()

                val dbObj = JSONObject(sb.toString())

                // Import Customers
                val custArr = dbObj.optJSONArray("customers")
                if (custArr != null) {
                    for (i in 0 until custArr.length()) {
                        val obj = custArr.getJSONObject(i)
                        repository.insertCustomer(
                            Customer(
                                id = obj.getString("id"),
                                name = obj.getString("name"),
                                createdAt = obj.getLong("createdAt"),
                                updatedAt = obj.getLong("updatedAt")
                            )
                        )
                    }
                }

                // Import Products
                val prodArr = dbObj.optJSONArray("products")
                if (prodArr != null) {
                    for (i in 0 until prodArr.length()) {
                        val obj = prodArr.getJSONObject(i)
                        repository.insertProduct(
                            Product(
                                id = obj.getString("id"),
                                name = obj.getString("name"),
                                purchasePrice = obj.getLong("purchasePrice"),
                                retailPrice = obj.getLong("retailPrice"),
                                wholesalePrice = if (obj.isNull("wholesalePrice")) null else obj.getLong("wholesalePrice"),
                                createdAt = obj.getLong("createdAt"),
                                updatedAt = obj.getLong("updatedAt")
                            )
                        )
                    }
                }

                // Import Units
                val unitArr = dbObj.optJSONArray("units")
                if (unitArr != null) {
                    for (i in 0 until unitArr.length()) {
                        val obj = unitArr.getJSONObject(i)
                        repository.insertUnit(
                            UnitEntity(
                                id = obj.getString("id"),
                                name = obj.getString("name")
                            )
                        )
                    }
                }

                // Import Transactions
                val txArr = dbObj.optJSONArray("transactions")
                if (txArr != null) {
                    for (i in 0 until txArr.length()) {
                        val obj = txArr.getJSONObject(i)
                        repository.insertTransaction(
                            TransactionEntity(
                                id = obj.getString("id"),
                                customerId = obj.getString("customerId"),
                                total = obj.getLong("total"),
                                paid = obj.getLong("paid"),
                                remaining = obj.getLong("remaining"),
                                status = obj.getString("status"),
                                createdAt = obj.getLong("createdAt"),
                                updatedAt = obj.getLong("updatedAt"),
                                deletedAt = if (obj.isNull("deletedAt")) null else obj.getLong("deletedAt")
                            )
                        )
                    }
                }

                // Import Items
                val itemArr = dbObj.optJSONArray("transaction_items")
                if (itemArr != null) {
                    val list = mutableListOf<TransactionItemEntity>()
                    for (i in 0 until itemArr.length()) {
                        val obj = itemArr.getJSONObject(i)
                        list.add(
                            TransactionItemEntity(
                                id = obj.getString("id"),
                                transactionId = obj.getString("transactionId"),
                                productId = obj.getString("productId"),
                                productNameSnapshot = obj.getString("productNameSnapshot"),
                                quantity = obj.getDouble("quantity"),
                                unitId = obj.getString("unitId"),
                                unitPriceSnapshot = obj.getLong("unitPriceSnapshot"),
                                subtotal = obj.getLong("subtotal")
                            )
                        )
                    }
                    repository.insertTransactionItems(list)
                }

                // Import Payments
                val payArr = dbObj.optJSONArray("payments")
                if (payArr != null) {
                    for (i in 0 until payArr.length()) {
                        val obj = payArr.getJSONObject(i)
                        repository.insertPayment(
                            PaymentEntity(
                                id = obj.getString("id"),
                                transactionId = obj.getString("transactionId"),
                                amount = obj.getLong("amount"),
                                createdAt = obj.getLong("createdAt")
                            )
                        )
                    }
                }

                refreshDetails()
                onSuccess()
            } catch (e: Exception) {
                onError(e)
            }
        }
    }
}

// --- UTILITY FORMATTER ---
fun formatRupiah(amount: Long): String {
    return "Rp " + String.format("%,d", amount).replace(',', '.')
}

// --- DOMAIN MODELS ---
enum class CustomerFilterType {
    ALL, ACTIVE, FINISHED, OVER_30_DAYS
}

data class DashboardMetrics(
    val totalOutstandingDebt: Long = 0L,
    val activeCustomers: Int = 0,
    val unfinishedTransactions: Int = 0,
    val outstandingThisMonth: Long = 0L
)

data class ProcessedCustomer(
    val customer: Customer,
    val remainingDebt: Long,
    val lastTransactionDate: Long,
    val hasOver30DaysBadge: Boolean,
    val activeCount: Int,
    val finishedCount: Int
)

data class TrashTransactionItem(
    val transaction: TransactionEntity,
    val customerName: String,
    val deletedAt: Long
)

enum class TimelineType {
    TRANSACTION, PAYMENT, FINISHED
}

data class TimelineItem(
    val id: String,
    val type: TimelineType,
    val title: String,
    val timestamp: Long,
    val amount: Long,
    val transactionId: String,
    val statusText: String,
    val details: String
)
