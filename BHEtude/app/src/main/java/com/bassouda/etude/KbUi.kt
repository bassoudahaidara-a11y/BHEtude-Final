package com.bassouda.etude

import android.app.AlertDialog
import android.graphics.Color
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Écran « Ma base de connaissances » : ajouter des fichiers, des notes, des réponses, et interroger la base. */
class KbUi(private val a: MainActivity) {
    private var dlg: AlertDialog? = null

    fun open() {
        dlg?.dismiss()
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8))
        val info = TextView(a)
        info.setTextColor(Theme.text)
        info.text = "📚 " + KB.count() + " document(s) · " + KB.totalWords() + " mots · 🎓 " + KB.taughtCount() + " réponse(s) apprise(s)\n" +
            "Formats lus : PDF, Word (.docx), PowerPoint (.pptx), EPUB, texte, HTML, OpenDocument, images (texte lu hors ligne)."
        col.addView(info)
        val r = a.row()
        r.addView(a.btn("➕ Fichiers") { a.pickMany(30) }, a.w1())
        r.addView(a.btn("✏️ Note") { addNote() }, a.w1())
        r.addView(a.btn("🎓 Apprendre") { teach() }, a.w1())
        col.addView(r)
        col.addView(a.label("Poser une question à ma base"))
        val q = a.edit("Ex. : C'est quoi la photosynthèse ?", 2)
        val ans = RichOut(a)
        ans.text = "Ma base répond sans internet, avec les passages de tes documents."
        val r2 = a.row()
        r2.addView(a.btn("🎤") { a.dictate(q) }, a.w1())
        r2.addView(a.btn("🔎 Chercher") {
            val text = q.text.toString().trim()
            if (text.isEmpty()) ans.text = "Écris ou dis ta question."
            else {
                ans.text = "Je cherche…"
                a.bg({ KB.answer(text) }) { ans.text = it }
            }
        }, a.w1())
        col.addView(q)
        col.addView(r2)
        col.addView(ans.view)
        col.addView(a.label("Mes documents"))
        for (doc in KB.list()) col.addView(a.btn("📄 " + doc.title + " · " + doc.words + " mots", a.CARD) { docMenu(doc) })
        val sv = ScrollView(a)
        sv.addView(col)
        val d = AlertDialog.Builder(a).setTitle("🧠 Ma base de connaissances").setView(sv).setNegativeButton("Fermer", null).create()
        dlg = d
        d.show()
    }

    private fun docMenu(doc: KB.Doc) {
        val items = arrayOf("📖 Ouvrir dans Leçon", "🧩 Résumé", "🧩 Résumé par parties", "🗑 Supprimer")
        AlertDialog.Builder(a).setTitle(doc.title).setItems(items) { _, w ->
            when (w) {
                0 -> { a.lessonBox.setText(KB.text(doc.id).take(300000)); dlg?.dismiss(); a.show(0) }
                1, 2 -> {
                    dlg?.dismiss()
                    a.show(0)
                    a.lessonOut.text = "Je résume…"
                    a.bg({ Local.summaryLevel(KB.text(doc.id), if (w == 1) 2 else 4) }) { a.lessonOut.text = it }
                }
                else -> {
                    AlertDialog.Builder(a).setTitle("Supprimer « " + doc.title + " » ?")
                        .setPositiveButton("Supprimer") { _, _ -> KB.delete(doc.id); open() }
                        .setNegativeButton("Annuler", null).show()
                }
            }
        }.show()
    }

    private fun addNote() {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(16), a.dp(8), a.dp(16), 0)
        val t = a.edit("Titre", 1)
        val x = a.edit("Écris ou dicte ta note…", 5)
        col.addView(t)
        col.addView(x)
        col.addView(a.btn("🎤 Dicter", a.CARD) { a.dictate(x) })
        AlertDialog.Builder(a).setTitle("Ajouter une note").setView(col)
            .setPositiveButton("Ajouter") { _, _ ->
                val body = x.text.toString().trim()
                if (body.length < 5) a.toast("La note est vide.")
                else {
                    KB.add(t.text.toString().trim().ifEmpty { body.take(30) }, body, "note")
                    Store.gain(3)
                    a.toast("Note ajoutée à ma base ✅")
                    open()
                }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun teach() {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(16), a.dp(8), a.dp(16), 0)
        val q = a.edit("Quand on me demande…", 2)
        val r = a.edit("Je réponds…", 3)
        col.addView(q)
        col.addView(r)
        AlertDialog.Builder(a).setTitle("Apprendre une réponse au moteur").setView(col)
            .setPositiveButton("Apprendre") { _, _ ->
                val qq = q.text.toString().trim()
                val rr = r.text.toString().trim()
                if (qq.isEmpty() || rr.isEmpty()) a.toast("Remplis la question et la réponse.")
                else {
                    KB.teach(qq, rr)
                    Store.gain(3)
                    a.toast("Réponse apprise 🎓")
                    open()
                }
            }
            .setNegativeButton("Annuler", null).show()
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        a.toast("Lecture de " + uris.size + " fichier(s)…")
        a.bg({
            var ok = 0
            val bad = ArrayList<String>()
            for (u in uris) {
                val nm = DocReader.name(a, u)
                try {
                    val t = DocReader.read(a, u) { }
                    if (t.isBlank()) throw Exception("aucun texte trouvé")
                    KB.add(nm.substringBeforeLast('.'), t, nm.substringAfterLast('.', "").lowercase())
                    ok++
                } catch (e: Exception) {
                    bad.add(nm + " (" + (e.message ?: "erreur") + ")")
                }
            }
            "✅ " + ok + " fichier(s) ajouté(s) à ma base." + (if (bad.isNotEmpty()) "\n⚠️ Non lus : " + bad.joinToString("; ") else "")
        }) { r ->
            a.toast(r)
            Store.gain(5)
            open()
        }
    }
}
