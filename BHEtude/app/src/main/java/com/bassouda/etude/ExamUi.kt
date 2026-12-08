package com.bassouda.etude

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.CountDownTimer
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Mode examen : questions à choix multiples et questions ouvertes, chronomètre, note sur 20 et correction détaillée. */
class ExamUi(private val a: MainActivity) {
    class Q(val q: String, val answer: String, val choices: List<String>?)

    private var timer: CountDownTimer? = null
    private var dlg: AlertDialog? = null
    private var pending: List<Q> = emptyList()
    private var qs: List<Q> = emptyList()
    private var ans = ArrayList<String>()
    private var idx = 0
    private var startMs = 0L
    private var totalMs = 0L
    private var curInput: EditText? = null
    private lateinit var head: TextView
    private lateinit var qBox: LinearLayout
    private lateinit var nextB: Button

    private fun lab(t: String): TextView {
        val v = TextView(a)
        v.text = t
        v.setTextColor(Theme.text)
        v.setPadding(0, a.dp(10), 0, a.dp(2))
        return v
    }

    private fun lastResult(): String {
        return try {
            val h = JSONArray(Store.p.getString("exam_hist", "[]") ?: "[]")
            if (h.length() == 0) "" else "Dernier examen : " + h.getJSONObject(h.length() - 1).getInt("n") + "/20"
        } catch (e: Exception) { "" }
    }

    fun open() {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(20), a.dp(8), a.dp(20), a.dp(4))
        col.addView(lab("Sur quoi veux-tu être interrogé ?"))
        val rg = RadioGroup(a)
        val srcs = listOf("📖 Ma leçon ouverte", "🧠 Ma base de connaissances", "🗂 Mes cartes de révision")
        for (i in srcs.indices) {
            val rb = RadioButton(a)
            rb.text = srcs[i]
            rb.id = 200 + i
            rb.setTextColor(Theme.text)
            rg.addView(rb)
        }
        rg.check(200)
        col.addView(rg)
        val nL = lab("Questions : 10")
        val nS = SeekBar(a)
        nS.max = 15
        nS.progress = 5
        nS.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { nL.text = "Questions : " + (p + 5) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        val tL = lab("Durée : 15 minutes")
        val tS = SeekBar(a)
        tS.max = 55
        tS.progress = 10
        tS.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { tL.text = "Durée : " + (p + 5) + " minutes" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        col.addView(nL)
        col.addView(nS)
        col.addView(tL)
        col.addView(tS)
        val last = lastResult()
        if (last.isNotEmpty()) col.addView(lab(last))
        val sv = ScrollView(a)
        sv.addView(col)
        AlertDialog.Builder(a).setTitle("📝 Mode examen").setView(sv)
            .setPositiveButton("Commencer") { _, _ ->
                val source = rg.checkedRadioButtonId - 200
                val n = nS.progress + 5
                val min = tS.progress + 5
                a.toast("Je prépare ton examen…")
                a.bg({
                    val l = build(source, n)
                    if (l.isEmpty()) throw Exception("Je n'ai pas pu créer de questions.")
                    pending = l
                    "ok"
                }) { r -> if (r.startsWith("Erreur")) a.toast(r) else run(pending, min) }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun kbText(): String {
        val docs = KB.list()
        if (docs.isEmpty()) throw Exception("Ta base de connaissances est vide.")
        val sb = StringBuilder()
        for (d in docs) { if (sb.length > 300000) break; sb.append(KB.text(d.id)).append("\n") }
        return sb.toString()
    }

    private fun build(source: Int, n: Int): List<Q> {
        val out = ArrayList<Q>()
        if (source == 2) {
            val c = Store.cards()
            val pairs = ArrayList<Pair<String, String>>()
            for (i in 0 until c.length()) {
                val o = c.getJSONObject(i)
                pairs.add(Pair(o.getString("q"), o.getString("a")))
            }
            if (pairs.size < 3) throw Exception("Tu n'as pas assez de cartes (3 minimum). Crées-en depuis ta leçon.")
            for (p in pairs.shuffled().take(n)) {
                val others = pairs.filter { it.second != p.second && it.second.length < 90 }.map { it.second }.distinct().shuffled().take(3)
                val ch: List<String>? = if (p.second.length < 90 && others.size == 3) (others + p.second).shuffled() else null
                out.add(Q(p.first, p.second, ch))
            }
            return out
        }
        val text = if (source == 1) kbText() else a.lessonBox.text.toString()
        if (text.trim().length < 80) throw Exception("Le texte est trop court pour faire un examen : ajoute une leçon plus longue.")
        val kws = Local.keywords(text, 40)
        for (qa in Local.cloze(text, n * 2).shuffled()) {
            if (out.size >= n) break
            if (qa.q.startsWith("Complète")) {
                val dist = kws.filter { Local.norm(it) != Local.norm(qa.a) && it.length >= 4 }.distinct().shuffled().take(3)
                out.add(Q(qa.q, qa.a, if (dist.size == 3) (dist + qa.a).shuffled() else null))
            } else out.add(Q(qa.q, qa.a, null))
        }
        return out
    }

    private fun remaining(): Long = maxOf(0L, totalMs - (System.currentTimeMillis() - startMs))

    private fun mmss(ms: Long): String {
        val s = ms / 1000
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    private fun tick() {
        val r = remaining()
        head.text = "⏱ " + mmss(r) + "   ·   Question " + (idx + 1) + "/" + qs.size
        head.setTextColor(if (r < 60000L) 0xFFEF5350.toInt() else a.CYAN)
    }

    private fun run(list: List<Q>, min: Int) {
        qs = list
        ans = ArrayList()
        for (q in list) ans.add("")
        idx = 0
        totalMs = min * 60000L
        startMs = System.currentTimeMillis()
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(8))
        head = TextView(a)
        head.textSize = 16f
        head.typeface = Typeface.DEFAULT_BOLD
        col.addView(head)
        qBox = LinearLayout(a)
        qBox.orientation = LinearLayout.VERTICAL
        col.addView(qBox)
        val nav = a.row()
        nav.addView(a.btn("← Précédent", a.CARD) { save(); if (idx > 0) { idx--; render() } }, a.w1())
        nextB = a.btn("Suivant →") { save(); if (idx < qs.size - 1) { idx++; render() } else confirmFinish() }
        nav.addView(nextB, a.w1())
        col.addView(nav)
        val sv = ScrollView(a)
        sv.addView(col)
        val d = AlertDialog.Builder(a).setTitle("📝 Examen en cours").setView(sv).setCancelable(false)
            .setNegativeButton("Abandonner") { _, _ -> timer?.cancel() }.create()
        dlg = d
        d.show()
        render()
        timer = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(ms: Long) { tick() }
            override fun onFinish() { finish(true) }
        }.start()
    }

    private fun save() {
        val e = curInput
        if (e != null && idx < ans.size) ans[idx] = e.text.toString().trim()
    }

    private fun render() {
        qBox.removeAllViews()
        curInput = null
        val q = qs[idx]
        tick()
        val qt = TextView(a)
        qt.text = q.q
        qt.textSize = 17f
        qt.setTextColor(Theme.text)
        qt.setPadding(0, a.dp(10), 0, a.dp(10))
        qBox.addView(qt)
        val ch = q.choices
        if (ch != null) {
            for (c in ch) {
                val sel = ans[idx] == c
                qBox.addView(a.btn((if (sel) "✔ " else "") + c, if (sel) a.ACC else a.CARD) { ans[idx] = c; render() }, a.full())
            }
        } else {
            val e = a.edit("Ta réponse…", 4)
            e.setText(ans[idx])
            curInput = e
            qBox.addView(e)
            qBox.addView(a.btn("🎤 Dicter", a.CARD) { a.dictate(e) }, a.full())
        }
        nextB.text = if (idx == qs.size - 1) "✅ Terminer" else "Suivant →"
        val done = TextView(a)
        done.setTextColor(Theme.hint)
        done.text = "Répondu : " + ans.count { it.isNotBlank() } + " sur " + qs.size
        done.setPadding(0, a.dp(6), 0, a.dp(6))
        qBox.addView(done)
    }

    private fun confirmFinish() {
        val left = ans.count { it.isBlank() }
        AlertDialog.Builder(a).setTitle("Terminer l'examen ?")
            .setMessage(if (left > 0) "Il te reste " + left + " question(s) sans réponse." else "Tu as répondu à toutes les questions.")
            .setPositiveButton("Terminer") { _, _ -> finish(false) }
            .setNegativeButton("Continuer", null).show()
    }

    private fun cell(s: String): String {
        val t = s.replace("|", "/").replace("\n", " ").trim()
        return if (t.length > 90) t.take(90) + "…" else t
    }

    private fun finish(timeUp: Boolean) {
        save()
        timer?.cancel()
        dlg?.dismiss()
        val used = minOf(totalMs, System.currentTimeMillis() - startMs)
        var pts = 0.0
        val rows = StringBuilder()
        for (i in qs.indices) {
            val q = qs[i]
            val u = ans[i]
            val p: Double = if (u.isBlank()) 0.0
            else if (q.choices != null) (if (u == q.answer) 1.0 else 0.0)
            else { val g = Local.grade(u, q.answer); if (g == 2) 1.0 else if (g == 1) 0.5 else 0.0 }
            pts += p
            rows.append("| ").append(i + 1).append(" | ").append(cell(q.q)).append(" | ").append(if (u.isBlank()) "—" else cell(u))
                .append(" | ").append(cell(q.answer)).append(" | ").append(if (p >= 1.0) "✅ 1" else if (p > 0.0) "🟡 0,5" else "❌ 0").append(" |\n")
        }
        val note = Math.round(pts * 20.0 / qs.size).toInt()
        val level = if (note >= 16) "Excellent" else if (note >= 13) "Très bien" else if (note >= 10) "Bien" else if (note >= 7) "Passable" else "À retravailler"
        val sb = StringBuilder("## 📝 Résultat : ").append(note).append("/20 · ").append(level).append("\n")
        if (timeUp) sb.append("⏰ Le temps est écoulé.\n\n")
        sb.append("Points : ").append(Calc.fmt(pts)).append(" sur ").append(qs.size).append(" · Temps utilisé : ").append(mmss(used)).append(" sur ").append(mmss(totalMs)).append("\n\n")
        sb.append("| # | Question | Ta réponse | Bonne réponse | Points |\n| --- | --- | --- | --- | --- |\n").append(rows)
        sb.append("\nRelis les réponses ❌, puis refais l'examen : tu verras tes progrès.")
        Store.addStat("exams", 1L)
        if (note.toLong() > Store.stat("examBest")) Store.p.edit().putLong("s_examBest", note.toLong()).apply()
        Store.gain(note)
        try {
            val h = JSONArray(Store.p.getString("exam_hist", "[]") ?: "[]")
            h.put(JSONObject().put("d", System.currentTimeMillis()).put("n", note).put("q", qs.size))
            while (h.length() > 20) h.remove(0)
            Store.p.edit().putString("exam_hist", h.toString()).apply()
        } catch (e: Exception) { }
        val ro = RichOut(a)
        ro.text = sb.toString()
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8))
        col.addView(ro.view)
        val sv = ScrollView(a)
        sv.addView(col)
        AlertDialog.Builder(a).setTitle("Résultat de l'examen").setView(sv)
            .setPositiveButton("🔁 Refaire") { _, _ -> open() }
            .setNegativeButton("Fermer", null).show()
    }
}
