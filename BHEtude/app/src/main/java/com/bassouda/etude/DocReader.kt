package com.bassouda.etude

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.util.zip.ZipInputStream

/** Lit des fichiers sans internet : PDF, Word, PowerPoint, OpenDocument, EPUB, HTML, texte, images. */
object DocReader {
    fun name(c: Context, uri: Uri): String {
        try {
            c.contentResolver.query(uri, null, null, null, null)?.use { cur ->
                val i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && cur.moveToFirst()) return cur.getString(i) ?: "document"
            }
        } catch (e: Exception) {
        }
        return uri.lastPathSegment ?: "document"
    }

    fun read(c: Context, uri: Uri, progress: (String) -> Unit): String {
        val ext = name(c, uri).lowercase().substringAfterLast('.', "")
        val text: String = when (ext) {
            "docx" -> docx(c, uri)
            "pptx" -> pptx(c, uri)
            "odt", "odp" -> odt(c, uri)
            "epub" -> epub(c, uri)
            "html", "htm", "xhtml" -> strip(plain(c, uri))
            "pdf" -> pdf(c, uri, progress)
            "jpg", "jpeg", "png", "webp", "bmp" -> image(c, uri)
            "doc", "ppt", "xls", "xlsx", "zip", "rar", "7z", "mp3", "mp4", "mkv", "avi", "apk" ->
                throw Exception("le type ." + ext + " n'est pas pris en charge (utilise PDF, Word .docx, PowerPoint .pptx, EPUB, texte ou image)")
            else -> plain(c, uri)
        }
        return text.replace("\r", "").trim().take(2000000)
    }

    private fun plain(c: Context, uri: Uri): String {
        val ins = c.contentResolver.openInputStream(uri) ?: throw Exception("fichier illisible")
        val b = ins.use { it.readBytes() }
        if (b.take(4000).any { it == 0.toByte() }) throw Exception("ce fichier n'est pas du texte")
        return String(b, Charsets.UTF_8)
    }

    private fun entries(c: Context, uri: Uri, want: (String) -> Boolean): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val ins = c.contentResolver.openInputStream(uri) ?: throw Exception("fichier illisible")
        ZipInputStream(ins).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && want(e.name)) out.add(Pair(e.name, String(z.readBytes(), Charsets.UTF_8)))
                z.closeEntry()
                e = z.nextEntry
            }
        }
        return out
    }

    private fun strip(s: String): String {
        var t = s.replace(Regex("(?s)<(script|style)[^>]*>.*?</\\1>"), " ")
        t = t.replace(Regex("(?i)</(p|div|h[1-6]|li|tr|section|article)>|<br\\s*/?>"), "\n")
        t = t.replace(Regex("<[^>]+>"), "")
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        t = Regex("&#(\\d+);").replace(t) { m -> m.groupValues[1].toIntOrNull()?.let { n -> String(Character.toChars(n)) } ?: "" }
        return t.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n\n").trim()
    }

    private fun docx(c: Context, uri: Uri): String {
        val xs = entries(c, uri) { it == "word/document.xml" }
        if (xs.isEmpty()) throw Exception("ce n'est pas un fichier Word .docx valide")
        val x = xs[0].second.replace("</w:p>", "\n").replace("</w:tc>", "\t").replace(Regex("<w:tab\\s*/>"), " ").replace(Regex("<w:br\\s*/>"), "\n")
        return strip(x)
    }

    private fun pptx(c: Context, uri: Uri): String {
        val re = Regex("ppt/slides/slide([0-9]+)\\.xml")
        val xs = entries(c, uri) { re.matches(it) }
        if (xs.isEmpty()) throw Exception("ce n'est pas un fichier PowerPoint .pptx valide")
        val sorted = xs.sortedBy { re.matchEntire(it.first)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
        val sb = StringBuilder()
        for (i in sorted.indices) {
            sb.append("## Diapositive ").append(i + 1).append("\n").append(strip(sorted[i].second.replace("</a:p>", "\n"))).append("\n\n")
        }
        return sb.toString()
    }

    private fun odt(c: Context, uri: Uri): String {
        val xs = entries(c, uri) { it == "content.xml" }
        if (xs.isEmpty()) throw Exception("ce n'est pas un fichier OpenDocument valide")
        return strip(xs[0].second.replace("</text:p>", "\n").replace("</text:h>", "\n\n"))
    }

    private fun epub(c: Context, uri: Uri): String {
        val xs = entries(c, uri) { it.endsWith(".xhtml") || it.endsWith(".html") || it.endsWith(".htm") }
        if (xs.isEmpty()) throw Exception("ce n'est pas un livre EPUB valide")
        return xs.sortedBy { it.first }.joinToString("\n\n") { strip(it.second) }
    }

    private fun pdf(c: Context, uri: Uri, progress: (String) -> Unit): String {
        val n = PdfText.pageCount(c, uri)
        val last = minOf(n, 120)
        val sb = StringBuilder()
        var from = 1
        while (from <= last) {
            val to = minOf(from + 29, last)
            sb.append(PdfText.read(c, uri, from, to, progress)).append("\n\n")
            from = to + 1
        }
        return sb.toString()
    }

    private fun image(c: Context, uri: Uri): String {
        val opt = BitmapFactory.Options()
        opt.inSampleSize = 2
        val bm = c.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opt) } ?: throw Exception("image illisible")
        return Ocr.read(bm)
    }
}
