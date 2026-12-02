package com.bassouda.etude

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

/** Lit un PDF sans Groq : d'abord le texte intégré (rapide, exact), sinon lecture des pages par OCR sur le téléphone. */
object PdfText {
    private var inited = false

    fun pageCount(c: Context, uri: Uri): Int {
        val pfd = c.contentResolver.openFileDescriptor(uri, "r") ?: return 0
        var n = 0
        pfd.use { f ->
            val rd = PdfRenderer(f)
            n = rd.pageCount
            rd.close()
        }
        return n
    }

    fun read(c: Context, uri: Uri, from: Int, to: Int, progress: (String) -> Unit): String {
        var text = ""
        try {
            if (!inited) { PDFBoxResourceLoader.init(c.applicationContext); inited = true }
            val ins = c.contentResolver.openInputStream(uri) ?: throw Exception("PDF illisible")
            ins.use { s ->
                val doc = PDDocument.load(s, MemoryUsageSetting.setupTempFileOnly())
                try {
                    val last = minOf(to, doc.numberOfPages)
                    val sb = StringBuilder()
                    val st = PDFTextStripper()
                    var p = from
                    while (p <= last && sb.length < 70000) {
                        progress("Lecture du PDF : page " + p + " sur " + last + "…")
                        st.startPage = p
                        st.endPage = minOf(p + 4, last)
                        sb.append(st.getText(doc)).append("\n")
                        p += 5
                    }
                    text = sb.toString()
                } finally {
                    doc.close()
                }
            }
        } catch (e: Throwable) {
            text = ""
        }
        val pages = maxOf(1, to - from + 1)
        if (text.trim().length >= 40 * minOf(pages, 3)) return tidy(text)
        return ocr(c, uri, from, to, progress)
    }

    private fun ocr(c: Context, uri: Uri, from: Int, to: Int, progress: (String) -> Unit): String {
        val pfd = c.contentResolver.openFileDescriptor(uri, "r") ?: throw Exception("PDF illisible")
        val sb = StringBuilder()
        pfd.use { f ->
            val rd = PdfRenderer(f)
            val last = minOf(to, rd.pageCount)
            var k = from - 1
            while (k < last && k < from - 1 + 40) {
                progress("Lecture du PDF scanné (hors ligne) : page " + (k + 1) + " sur " + last + "…")
                val pg = rd.openPage(k)
                val h = (1400f * pg.height / pg.width).toInt()
                val bm = Bitmap.createBitmap(1400, h, Bitmap.Config.ARGB_8888)
                bm.eraseColor(Color.WHITE)
                pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                pg.close()
                sb.append(Ocr.read(bm)).append("\n\n")
                bm.recycle()
                k++
            }
            rd.close()
        }
        return tidy(sb.toString())
    }

    private fun tidy(t: String): String =
        t.replace("\r", "").replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
}
