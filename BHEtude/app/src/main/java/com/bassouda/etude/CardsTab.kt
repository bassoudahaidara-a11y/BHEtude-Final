package com.bassouda.etude

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/** Cartes de révision avec la méthode des boîtes (Leitner) : les cartes difficiles reviennent plus souvent. */
class CardsTab(private val a: MainActivity) {
    private val box = LinearLayout(a)
    private var queue = ArrayList<Int>()
    private var pos = 0
    private var revealed = false
    private var reviewing = false
    private val days = longArrayOf(0L, 1L, 3L, 7L, 21L)

    fun build(): View {
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(20))
        val s = ScrollView(a)
        s.addView(box)
        render()
        return s
    }

    private fun due(): ArrayList<Int> {
        val c = Store.cards()
        val now = System.currentTimeMillis()
        val l = ArrayList<Int>()
        for (i in 0 until c.length()) if (c.getJSONObject(i).getLong("due") <= now) l.add(i)
        return l
    }

    private fun mastered(): Int {
        val c = Store.cards()
        var n = 0
        for (i in 0 until c.length()) if (c.getJSONObject(i).getInt("box") >= 5) n++
        return n
    }

    fun render() {
        box.removeAllViews()
        box.addView(a.label("Cartes de révision"))
        val total = Store.cards().length()
        val d = due()
        if (reviewing && pos < queue.size) { review(); return }
        if (reviewing) { reviewing = false; a.toast("Session terminée, bravo ! 🎉") }
        val info = TextView(a)
        info.setTextColor(Color.WHITE)
        info.textSize = 16f
        info.text = "Total : " + total + " carte(s)\nÀ revoir maintenant : " + d.size + "\nMaîtrisées : " + mastered()
        info.setPadding(0, 0, 0, a.dp(8))
        box.addView(info)
        if (d.size > 0) box.addView(a.btn("▶ Réviser (" + d.size + ")") { queue = d; pos = 0; revealed = false; reviewing = true; render() })
        box.addView(a.btn("➕ Créer des cartes depuis ma leçon", 0xFF1B8A5A.toInt()) { createFromLesson() })
        if (total > 0) box.addView(a.btn("🗑 Tout effacer", a.CARD) {
            AlertDialog.Builder(a).setTitle("Effacer toutes les cartes ?")
                .setPositiveButton("Effacer") { _, _ -> Store.saveCards(org.json.JSONArray()); render() }
                .setNegativeButton("Annuler", null).show()
        })
        val t = a.out()
        t.text = "Comment ça marche : réponds à la carte, puis dis si c'était difficile, bien ou facile. " +
            "Les cartes difficiles reviennent vite, les faciles reviennent après plusieurs jours. Tu retiens mieux avec peu de temps chaque jour."
        box.addView(t)
    }

    private fun review() {
        val c = Store.cards()
        val o = c.getJSONObject(queue[pos])
        val head = TextView(a)
        head.setTextColor(0xFF8FB8FF.toInt())
        head.text = "Carte " + (pos + 1) + " sur " + queue.size + "  ·  boîte " + o.getInt("box") + "/5"
        box.addView(head)
        val face = RichOut(a)
        face.text = "**Question**\n\n" + o.getString("q") + (if (revealed) "\n\n---\n\n**Réponse**\n\n" + o.getString("a") else "")
        box.addView(face.view)
        if (!revealed) {
            val r = a.row()
            r.addView(a.btn("👁 Voir la réponse") { revealed = true; render() }, a.w1())
            r.addView(a.btn("🔊", a.CARD) { a.speak(o.getString("q")) }, a.w1())
            box.addView(r)
        } else {
            val r = a.row()
            r.addView(a.btn("😕 Difficile", 0xFFC0392B.toInt()) { rate(0) }, a.w1())
            r.addView(a.btn("🙂 Bien") { rate(1) }, a.w1())
            r.addView(a.btn("😄 Facile", 0xFF1B8A5A.toInt()) { rate(2) }, a.w1())
            box.addView(r)
            box.addView(a.btn("🔊 Lire la réponse", a.CARD) { a.speak(o.getString("a")) })
        }
        box.addView(a.btn("⏹ Arrêter", a.CARD) { reviewing = false; render() })
    }

    private fun rate(r: Int) {
        val c = Store.cards()
        val o = c.getJSONObject(queue[pos])
        var b = o.getInt("box")
        b = if (r == 0) 1 else if (r == 1) minOf(5, b + 1) else minOf(5, b + 2)
        val now = System.currentTimeMillis()
        val next = if (r == 0) now + 10 * 60000L else now + days[b - 1] * 86400000L
        o.put("box", b)
        o.put("due", next)
        Store.saveCards(c)
        Store.addStat("cards", 1L)
        Store.gain(if (r == 0) 1 else 2)
        pos++
        revealed = false
        render()
    }

    private fun localCards(src: String): String =
        Local.cloze(src, 12).joinToString("\n") { it.q + " :: " + it.a }

    fun createFromLesson() {
        val src = a.lessonBox.text.toString().trim()
        if (src.length < 40) { a.toast("Ajoute d'abord une leçon dans l'onglet Leçon."); return }
        val on = a.useOnline()
        a.toast(if (on) "Je crée tes cartes avec l'IA…" else "Je crée tes cartes hors ligne…")
        a.bg({
            if (on) {
                try {
                    Groq.ask(a.SYS + " Réponds uniquement par des lignes brutes.",
                        "Crée 10 cartes de révision à partir de cette leçon. Une carte par ligne, au format exact : Question :: Réponse. Pas de numérotation, pas de titre.\n\nLEÇON :\n" + Local.condense(src, 5000))
                } catch (e: Exception) { localCards(src) }
            } else localCards(src)
        }) { r ->
            if (r.startsWith("Erreur")) a.toast(r)
            else {
                val c = Store.cards()
                val have = HashSet<String>()
                for (i in 0 until c.length()) have.add(c.getJSONObject(i).getString("q"))
                var added = 0
                for (line in r.split("\n")) {
                    val p = line.split("::")
                    if (p.size < 2) continue
                    val q = p[0].replace(Regex("^(\\d+[.)]\\s+|[-*•]\\s+)"), "").trim()
                    val ans = p.drop(1).joinToString("::").trim()
                    if (q.length < 3 || ans.isEmpty() || have.contains(q)) continue
                    c.put(JSONObject().put("q", q).put("a", ans).put("box", 1).put("due", System.currentTimeMillis()))
                    have.add(q)
                    added++
                }
                Store.saveCards(c)
                Store.gain(5)
                a.toast(if (added > 0) added.toString() + " carte(s) ajoutée(s) ✅" else "Aucune nouvelle carte (déjà créées ou leçon trop courte).")
                render()
            }
        }
    }
}
