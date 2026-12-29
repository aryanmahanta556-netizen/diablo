package com.example.domain

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportedFileResult(
    val fileName: String,
    val shareFile: File,
    val mimeType: String,
    val savedLocation: String
)

/**
 * Generates authentic multi-page PDF documents (via Android PdfDocument) and
 * standards-compliant OOXML DOCX files (via ZipOutputStream). Zero bloat dependencies.
 */
object DocumentExporter {

    private fun safeBaseName(title: String): String {
        val cleaned = title.replace(Regex("[^A-Za-z0-9_\\- ]"), "").trim().replace(Regex("\\s+"), "_")
        return (if (cleaned.isBlank()) "DIABLO_Document" else cleaned).take(48)
    }

    private fun documentsDir(context: Context): File {
        val dir = File(context.filesDir, "documents")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportPdf(context: Context, title: String, content: String): ExportedFileResult {
        val fileName = "${safeBaseName(title)}_${System.currentTimeMillis() % 10000}.pdf"
        val outFile = File(documentsDir(context), fileName)

        val pageWidth = 595 // A4 pt
        val pageHeight = 842
        val margin = 48f
        val maxTextWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(10, 24, 52)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 32, 44)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val lineHeight = 16f

        val lines = wrapText(content, bodyPaint, maxTextWidth)
        val pdf = PdfDocument()
        var pageNum = 1
        var y = margin + 30f

        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas

        // Header accent line
        val accentPaint = Paint().apply { color = Color.rgb(229, 9, 20); strokeWidth = 2.5f }
        canvas.drawLine(margin, margin - 8f, pageWidth - margin, margin - 8f, accentPaint)
        canvas.drawText(title.take(62), margin, margin + 10f, titlePaint)

        for (line in lines) {
            if (y > pageHeight - margin) {
                pdf.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = margin + 10f
            }
            canvas.drawText(line, margin, y, bodyPaint)
            y += lineHeight
        }
        pdf.finishPage(page)

        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()

        val savedLocation = copyToDownloads(context, outFile, fileName, "application/pdf")
        return ExportedFileResult(fileName, outFile, "application/pdf", savedLocation)
    }

    fun exportDocx(context: Context, title: String, content: String): ExportedFileResult {
        val fileName = "${safeBaseName(title)}_${System.currentTimeMillis() % 10000}.docx"
        val outFile = File(documentsDir(context), fileName)

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docBody = buildString {
            append("""<w:p><w:r><w:rPr><w:b/><w:sz w:val="32"/></w:rPr><w:t>${escapeXml(title)}</w:t></w:r></w:p>""")
            content.split("\n").forEach { para ->
                val trimmed = para.trimEnd()
                if (trimmed.isEmpty()) {
                    append("<w:p/>")
                } else {
                    append("""<w:p><w:r><w:rPr><w:sz w:val="22"/></w:rPr><w:t xml:space="preserve">${escapeXml(trimmed)}</w:t></w:r></w:p>""")
                }
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $docBody
    <w:sectPr/>
  </w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml)
            writeZipEntry(zip, "_rels/.rels", relsXml)
            writeZipEntry(zip, "word/document.xml", documentXml)
        }

        val mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        val savedLocation = copyToDownloads(context, outFile, fileName, mime)
        return ExportedFileResult(fileName, outFile, mime, savedLocation)
    }

    fun shareFile(context: Context, result: ExportedFileResult) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.shareFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${result.fileName}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun copyToDownloads(context: Context, file: File, fileName: String, mimeType: String): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DIABLO")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    }
                    "Downloads/DIABLO/$fileName"
                } else {
                    "App Storage/documents/$fileName"
                }
            } else {
                "App Storage/documents/$fileName"
            }
        } catch (_: Exception) {
            "App Storage/documents/$fileName"
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            if (paragraph.isBlank()) {
                result.add("")
                return@forEach
            }
            val words = paragraph.split(" ")
            val line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line.clear()
                    line.append(candidate)
                } else {
                    if (line.isNotEmpty()) result.add(line.toString())
                    line.clear()
                    line.append(word)
                }
            }
            if (line.isNotEmpty()) result.add(line.toString())
        }
        return result
    }
}
