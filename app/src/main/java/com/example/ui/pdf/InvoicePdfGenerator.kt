package com.example.ui.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.Customer
import com.example.data.PaymentEntity
import com.example.data.TransactionEntity
import com.example.data.TransactionItemEntity
import com.example.ui.viewmodel.formatRupiah
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object InvoicePdfGenerator {

    fun generateAndShareInvoice(
        context: Context,
        customer: Customer,
        transactions: List<TransactionEntity>,
        allItems: Map<String, List<TransactionItemEntity>>, // txId -> list of items
        allPayments: Map<String, List<PaymentEntity>> // txId -> list of payments
    ) {
        val pdfDocument = PdfDocument()
        // A4: 595 x 842 points
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        // Paints
        val brandPaint = Paint().apply {
            color = Color.parseColor("#4F46E5") // indigo-600
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F172A") // slate-900
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val textPaint = Paint().apply {
            color = Color.parseColor("#334155") // slate-700
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }

        val subtextPaint = Paint().apply {
            color = Color.parseColor("#64748B") // slate-500
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }

        val boldTextPaint = Paint().apply {
            color = Color.parseColor("#0F172A") // slate-900
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val dividerPaint = Paint().apply {
            color = Color.parseColor("#F1F5F9") // slate-100
            strokeWidth = 1f
        }

        val darkDividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1") // slate-300
            strokeWidth = 1f
        }

        var y = 50f

        // 1. Header (Logo & Brand)
        canvas.drawText("BukuUtang", 40f, y, brandPaint)
        
        val sdf = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID"))
        val dateStr = sdf.format(Date())
        canvas.drawText("Tanggal Cetak: $dateStr", 380f, y - 8f, subtextPaint)
        canvas.drawText("Tipe Dokumen: Laporan Piutang", 380f, y + 6f, subtextPaint)

        y += 40f
        canvas.drawLine(40f, y, 555f, y, darkDividerPaint)
        y += 25f

        // 2. Customer Info
        canvas.drawText("KEPADA YTH.", 40f, y, subtextPaint)
        y += 16f
        canvas.drawText(customer.name, 40f, y, titlePaint)
        y += 14f
        canvas.drawText("ID Pelanggan: ${customer.id.take(8).uppercase()}", 40f, y, subtextPaint)

        // Summary box
        val totalDebt = transactions.sumOf { it.total }
        val totalPaid = transactions.sumOf { it.paid }
        val totalRemaining = transactions.sumOf { it.remaining }

        y += 20f
        canvas.drawRect(40f, y, 555f, y + 50f, Paint().apply { color = Color.parseColor("#F8FAFC") })
        
        canvas.drawText("Ringkasan Piutang", 50f, y + 16f, subtextPaint)
        canvas.drawText("Total Piutang: ${formatRupiah(totalDebt)}", 50f, y + 36f, boldTextPaint)
        canvas.drawText("Total Dibayar: ${formatRupiah(totalPaid)}", 220f, y + 36f, textPaint)
        canvas.drawText("Sisa Hutang: ${formatRupiah(totalRemaining)}", 380f, y + 36f, Paint().apply {
            color = Color.parseColor("#DC2626")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        })

        y += 75f

        // 3. Transactions & Items Table
        canvas.drawText("RINCIAN TRANSAKSI", 40f, y, subtextPaint)
        y += 10f
        canvas.drawLine(40f, y, 555f, y, darkDividerPaint)
        y += 15f

        transactions.forEach { tx ->
            if (y > 760f) {
                // simple page check limit - if exceeds we stop drawing to avoid overflow in compact design
                return@forEach
            }

            val txDateStr = SimpleDateFormat("dd/MM/yy HH:mm", Locale("id", "ID")).format(Date(tx.createdAt))
            canvas.drawText("Transaksi: ${txDateStr} - [${tx.status}]", 40f, y, boldTextPaint)
            
            val statusColor = if (tx.status == "FINISHED") "#16A34A" else "#DC2626"
            canvas.drawText(tx.status, 480f, y, Paint().apply {
                color = Color.parseColor(statusColor)
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            })
            y += 15f

            // List of items for this transaction
            val items = allItems[tx.id] ?: emptyList()
            items.forEach { item ->
                if (y > 780f) return@forEach
                canvas.drawText("${item.productNameSnapshot} (${item.quantity} ${item.unitId})", 50f, y, textPaint)
                canvas.drawText("@ ${formatRupiah(item.unitPriceSnapshot)}", 250f, y, subtextPaint)
                canvas.drawText(formatRupiah(item.subtotal), 480f, y, textPaint)
                y += 14f
            }

            // List of payments for this transaction
            val payments = allPayments[tx.id] ?: emptyList()
            if (payments.isNotEmpty()) {
                canvas.drawText("Riwayat Pembayaran:", 60f, y, subtextPaint)
                y += 12f
                payments.forEach { payment ->
                    val payDate = SimpleDateFormat("dd/MM/yy", Locale("id", "ID")).format(Date(payment.createdAt))
                    canvas.drawText("- Paid on $payDate", 70f, y, subtextPaint)
                    canvas.drawText(formatRupiah(payment.amount), 480f, y, subtextPaint)
                    y += 12f
                }
            }

            // Transaction subtotal summaries
            canvas.drawText("Total Transaksi: ${formatRupiah(tx.total)} | Dibayar: ${formatRupiah(tx.paid)} | Sisa: ${formatRupiah(tx.remaining)}", 50f, y, subtextPaint)
            y += 10f
            canvas.drawLine(40f, y, 555f, y, dividerPaint)
            y += 18f
        }

        // 4. Footer
        y = 800f
        canvas.drawLine(40f, y, 555f, y, darkDividerPaint)
        y += 15f
        canvas.drawText("Terima kasih atas kerja samanya. Harap selesaikan pembayaran tepat waktu.", 40f, y, subtextPaint)
        canvas.drawText("Generated by BukuUtang App - Offline First Solutions", 400f, y, subtextPaint)

        pdfDocument.finishPage(page)

        // Save PDF to cache folder
        val cacheDir = context.cacheDir
        val pdfFile = File(cacheDir, "Invoice_${customer.name.replace(" ", "_")}.pdf")
        
        try {
            val fos = FileOutputStream(pdfFile)
            pdfDocument.writeTo(fos)
            pdfDocument.close()
            fos.flush()
            fos.close()

            // Trigger Share Intent using FileProvider
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, pdfFile)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Tagihan Piutang - ${customer.name}")
                putExtra(Intent.EXTRA_TEXT, "Halo ${customer.name}, berikut rincian tagihan piutang BukuUtang Anda.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Bagikan Invoice PDF"))

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
