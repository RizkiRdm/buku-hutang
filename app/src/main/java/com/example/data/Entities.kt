package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [Index(value = ["name"], unique = true)]
)
data class Customer(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "products",
    indices = [Index(value = ["name"], unique = true)]
)
data class Product(
    @PrimaryKey val id: String,
    val name: String,
    val purchasePrice: Long,
    val retailPrice: Long,
    val wholesalePrice: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "units",
    indices = [Index(value = ["name"], unique = true)]
)
data class UnitEntity(
    @PrimaryKey val id: String,
    val name: String
)

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["customerId"])]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val total: Long,
    val paid: Long,
    val remaining: Long,
    val status: String, // "ACTIVE", "FINISHED"
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null // For soft delete
)

@Entity(
    tableName = "transaction_items",
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["productId"]),
        Index(value = ["unitId"])
    ]
)
data class TransactionItemEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val productId: String,
    val productNameSnapshot: String,
    val quantity: Double,
    val unitId: String,
    val unitPriceSnapshot: Long,
    val subtotal: Long
)

@Entity(
    tableName = "payments",
    indices = [Index(value = ["transactionId"])]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val amount: Long,
    val createdAt: Long
)
