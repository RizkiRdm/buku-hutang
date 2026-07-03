package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class AppRepository(private val appDao: AppDao) {
    // Raw Flows from Database
    val allCustomers: Flow<List<Customer>> = appDao.getAllCustomersFlow()
    val allProducts: Flow<List<Product>> = appDao.getAllProductsFlow()
    val allUnits: Flow<List<UnitEntity>> = appDao.getAllUnitsFlow()
    val allTransactions: Flow<List<TransactionEntity>> = appDao.getAllTransactionsFlow()

    // Get customer by ID
    suspend fun getCustomerById(id: String): Customer? {
        return appDao.getCustomerById(id)
    }

    // Create or use existing customer
    suspend fun getOrCreateCustomer(name: String): Customer {
        val cleanedName = name.trim()
        val existing = appDao.getCustomerByName(cleanedName)
        if (existing != null) return existing
        
        val newCustomer = Customer(
            id = UUID.randomUUID().toString(),
            name = cleanedName,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        appDao.insertCustomer(newCustomer)
        return newCustomer
    }

    suspend fun insertCustomer(customer: Customer) {
        appDao.insertCustomer(customer)
    }

    // Products CRUD
    suspend fun insertProduct(product: Product) {
        appDao.insertProduct(product)
    }

    suspend fun deleteProduct(product: Product) {
        appDao.deleteProduct(product)
    }

    // Units
    suspend fun insertUnit(unit: UnitEntity) {
        appDao.insertUnit(unit)
    }

    // Create Transaction with Items
    suspend fun createTransaction(
        customerName: String,
        items: List<TransactionItemInput>
    ): TransactionEntity {
        val customer = getOrCreateCustomer(customerName)
        val txId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        var totalAmount = 0L
        val itemEntities = items.map { item ->
            val cleanedUnitName = item.unitName.trim().lowercase()
            // Retrieve or create Unit
            val existingUnits = appDao.getAllUnits()
            var existingUnit = existingUnits.firstOrNull { it.name.equals(cleanedUnitName, ignoreCase = true) }
            val unitId = if (existingUnit != null) {
                existingUnit.id
            } else {
                val newId = UUID.randomUUID().toString()
                appDao.insertUnit(UnitEntity(id = newId, name = cleanedUnitName))
                newId
            }

            val subtotal = (item.quantity * item.unitPriceSnapshot).toLong()
            totalAmount += subtotal

            TransactionItemEntity(
                id = UUID.randomUUID().toString(),
                transactionId = txId,
                productId = item.productId,
                productNameSnapshot = item.productNameSnapshot,
                quantity = item.quantity,
                unitId = unitId,
                unitPriceSnapshot = item.unitPriceSnapshot,
                subtotal = subtotal
            )
        }

        val transaction = TransactionEntity(
            id = txId,
            customerId = customer.id,
            total = totalAmount,
            paid = 0L,
            remaining = totalAmount,
            status = "ACTIVE",
            createdAt = now,
            updatedAt = now,
            deletedAt = null
        )

        appDao.insertTransaction(transaction)
        appDao.insertTransactionItems(itemEntities)
        return transaction
    }

    // Record Payment
    suspend fun addPayment(transactionId: String, amount: Long) {
        val transaction = appDao.getTransactionById(transactionId) ?: return
        val newPaid = transaction.paid + amount
        val newRemaining = (transaction.total - newPaid).coerceAtLeast(0L)

        val updatedTx = transaction.copy(
            paid = newPaid,
            remaining = newRemaining,
            updatedAt = System.currentTimeMillis()
        )
        appDao.insertTransaction(updatedTx)

        val payment = PaymentEntity(
            id = UUID.randomUUID().toString(),
            transactionId = transactionId,
            amount = amount,
            createdAt = System.currentTimeMillis()
        )
        appDao.insertPayment(payment)
    }

    // Finish Transaction
    suspend fun finishTransaction(transactionId: String) {
        val transaction = appDao.getTransactionById(transactionId) ?: return
        if (transaction.remaining == 0L) {
            val updatedTx = transaction.copy(
                status = "FINISHED",
                updatedAt = System.currentTimeMillis()
            )
            appDao.insertTransaction(updatedTx)
        }
    }

    // Unfinish Transaction
    suspend fun unfinishTransaction(transactionId: String) {
        val transaction = appDao.getTransactionById(transactionId) ?: return
        val updatedTx = transaction.copy(
            status = "ACTIVE",
            updatedAt = System.currentTimeMillis()
        )
        appDao.insertTransaction(updatedTx)
    }

    // Soft Delete
    suspend fun softDeleteTransaction(transactionId: String) {
        val transaction = appDao.getTransactionById(transactionId) ?: return
        val updatedTx = transaction.copy(
            deletedAt = System.currentTimeMillis()
        )
        appDao.insertTransaction(updatedTx)
    }

    // Restore from Trash
    suspend fun restoreTransaction(transactionId: String) {
        val transaction = appDao.getTransactionById(transactionId) ?: return
        val updatedTx = transaction.copy(
            deletedAt = null
        )
        appDao.insertTransaction(updatedTx)
    }

    // Permanently delete transaction
    suspend fun permanentlyDeleteTransaction(transactionId: String) {
        appDao.deleteTransactionItemsByTransactionId(transactionId)
        appDao.deletePaymentsByTransactionId(transactionId)
        appDao.deleteTransactionById(transactionId)
    }

    // Auto delete older than threshold
    suspend fun permanentlyDeleteOldTrash(days: Int) {
        val cutoff = System.currentTimeMillis() - (days * 24L * 60L * 60L * 1000L)
        appDao.permanentlyDeleteOldTrash(cutoff)
    }

    // Helper queries
    suspend fun getTransactionItems(txId: String) = appDao.getTransactionItems(txId)
    suspend fun getPayments(txId: String) = appDao.getPayments(txId)
    
    suspend fun getAllTransactionItems(): List<TransactionItemEntity> = appDao.getAllTransactionItems()
    suspend fun getAllPayments(): List<PaymentEntity> = appDao.getAllPayments()

    suspend fun getTransactionById(id: String): TransactionEntity? {
        return appDao.getTransactionById(id)
    }

    suspend fun getAllCustomers(): List<Customer> = appDao.getAllCustomers()
    suspend fun getAllProducts(): List<Product> = appDao.getAllProducts()
    suspend fun getAllUnits(): List<UnitEntity> = appDao.getAllUnits()
    suspend fun getAllTransactions(): List<TransactionEntity> = appDao.getAllTransactions()

    suspend fun insertTransaction(transaction: TransactionEntity) {
        appDao.insertTransaction(transaction)
    }

    suspend fun insertTransactionItems(items: List<TransactionItemEntity>) {
        appDao.insertTransactionItems(items)
    }

    suspend fun insertPayment(payment: PaymentEntity) {
        appDao.insertPayment(payment)
    }
}

data class TransactionItemInput(
    val productId: String,
    val productNameSnapshot: String,
    val quantity: Double,
    val unitName: String,
    val unitPriceSnapshot: Long
)
