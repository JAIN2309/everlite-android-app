package com.example.everlite.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.everlite.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 📄 PdfManager
 * Generates professional, corporate-styled PDFs with branding.
 * ✅ Automatically opens the file after saving.
 */
@Singleton
class PdfManager @Inject constructor(
    @ApplicationContext private val context: Context
) {

    // Configuration Constants
    private val pageWidth = 595 // A4 width in points (approx)
    private val pageHeight = 842 // A4 height in points
    private val margin = 50
    private val headerHeight = 100f

    /**
     * Helper to generate a professional, sanitized filename.
     */
    fun generateFileName(title: String, typePrefix: String): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())

        val safeTitle = title.trim()
            .replace(Regex("[^a-zA-Z0-9\\s]"), "")
            .replace("\\s+".toRegex(), "_")
            .take(30)
            .ifBlank { "Untitled" }

        return "Everlite_${typePrefix}_${safeTitle}_$timestamp.pdf"
    }

    suspend fun createAndSavePdf(fileName: String, title: String, content: String, reportType: String): Boolean {
        return withContext(Dispatchers.IO) {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            drawHeader(canvas, reportType)

            // --- 3. Draw Document Title ---
            val titlePaint = TextPaint().apply {
                color = Color.BLACK
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }

            var yPosition = headerHeight + 40f
            val elipTitle = if (title.length > 40) title.take(37) + "..." else title
            canvas.drawText(elipTitle, margin.toFloat(), yPosition, titlePaint)
            yPosition += 40f

            // --- 4. Draw Separator Line ---
            val linePaint = Paint().apply {
                color = Color.LTGRAY
                strokeWidth = 1f
            }
            canvas.drawLine(margin.toFloat(), yPosition - 20f, (pageWidth - margin).toFloat(), yPosition - 20f, linePaint)

            // --- 5. Draw Content ---
            val contentPaint = TextPaint().apply {
                color = Color.DKGRAY
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                isAntiAlias = true
            }

            val textWidth = pageWidth - (2 * margin)
            val staticLayout = StaticLayout.Builder.obtain(
                content, 0, content.length, contentPaint, textWidth
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.5f)
                .setIncludePad(false)
                .build()

            canvas.save()
            canvas.translate(margin.toFloat(), yPosition)
            staticLayout.draw(canvas)
            canvas.restore()

            drawFooter(canvas)

            pdfDocument.finishPage(page)

            // 7. Save AND Open the file
            try {
                val savedUri = savePdfToStorage(pdfDocument, fileName)
                pdfDocument.close()

                if (savedUri != null) {
                    // ✅ Auto-open the file
                    openPdfFile(savedUri)
                    true
                } else {
                    false
                }
            } catch (e: IOException) {
                e.printStackTrace()
                pdfDocument.close()
                false
            }
        }
    }

    private fun drawHeader(canvas: Canvas, reportType: String) {
        val logoBitmap = try {
            ContextCompat.getDrawable(context, R.drawable.ic_logo)?.toBitmap(width = 40, height = 40)
        } catch (e: Exception) {
            ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground)?.toBitmap(width = 40, height = 40)
        }

        if (logoBitmap != null) {
            canvas.drawBitmap(logoBitmap, margin.toFloat(), margin.toFloat(), null)
        }

        val appNamePaint = Paint().apply {
            color = Color.parseColor("#3F51B5")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val textX = margin + 50f
        val textY = margin + 28f

        canvas.drawText("Everlite", textX, textY, appNamePaint)

        val subTextPaint = Paint().apply {
            color = Color.GRAY
            textSize = 10f
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(reportType, (pageWidth - margin).toFloat(), textY, subTextPaint)
    }

    private fun drawFooter(canvas: Canvas) {
        val footerPaint = Paint().apply {
            color = Color.LTGRAY
            textSize = 9f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
        }

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val footerText = "Generated by Everlite App • $timestamp • Confidential"

        canvas.drawText(footerText, (pageWidth / 2).toFloat(), (pageHeight - margin).toFloat(), footerPaint)
    }

    /**
     * Saves PDF and returns the URI of the file.
     */
    private fun savePdfToStorage(pdfDocument: PdfDocument, fileName: String): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ (MediaStore)
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }

            val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
            uri?.let {
                context.contentResolver.openOutputStream(it)?.use { outputStream ->
                    pdfDocument.writeTo(outputStream)
                }
                return it // Return the Uri
            }
        } else {
            // Android 9 and below (File System)
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) downloadsDir.mkdirs()
            val file = File(downloadsDir, fileName)
            FileOutputStream(file).use { outputStream ->
                pdfDocument.writeTo(outputStream)
            }
            return Uri.fromFile(file) // Return file Uri
        }
        return null
    }

    /**
     * ✅ Auto-Open Logic
     * Launches an Intent to view the PDF file.
     */
    private suspend fun openPdfFile(uri: Uri) {
        withContext(Dispatchers.Main) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    flags = Intent.FLAG_ACTIVITY_NO_HISTORY or
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_ACTIVITY_NEW_TASK
                }

                // Check if there is an app to handle this
                val chooser = Intent.createChooser(intent, "Open PDF")
                chooser.flags = Intent.FLAG_ACTIVITY_NEW_TASK // Required for context.startActivity
                context.startActivity(chooser)

            } catch (e: Exception) {
                Toast.makeText(context, "PDF Saved. Install a PDF Viewer to open.", Toast.LENGTH_LONG).show()
            }
        }
    }
}