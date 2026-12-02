package com.bassouda.etude

import android.app.AlertDialog
import android.graphics.Color
import android.os.CountDownTimer
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Menu des outils : bibliothèque, calculatrice, minuteur d'étude, statistiques. */
class Tools(private val a: MainActivity) {
    private var timer: CountDownTimer? = null
    private var timeLabel: TextView? = null
    private var remaining = "25:00"
    private var phase = ""
    private var phaseMin = 0

    fun menu() {
        val items = arrayOf("📚 Bibliothèque de leçons", "🧮 Calculatrice et équations", "⏱ Minuteur d'étude", "📊 Mes statistiques", "⚙ Réglages")
        AlertDialog.Builder(a).setTitle("Menu").setItems(items) { _, w ->
            when (w) {
                0 -> library("")
                1 -> calculator()
                2 -> pomodoro()
                3 -> stats()
                else -> a.askKey()
            }
        }.show()
    }

    // ----- Bibliothèque -----
    private fun library(filter: String) {
        val lib = Store.lib()
        val idx = ArrayList<Int>()
        val names = ArrayList<String>()
        val f = Local.norm(filter)
        for (i in 0 until lib.length()) {
            val o = lib.getJSONObject(i)
            if (f.isEmpty() || Local.norm(o.getString("t")).contains(f) || Local.norm(o.getString("x")).contains(f)) {
                idx.add(i)
                names.add("📄 " + o.getString("t"))
            }
        }
        val b = AlertDialog.Builder(a).setTitle(if (filter.isEmpty()) "Bibliothèque" else "Recherche : " + filter)
        if (names.isEmpty()) b.setMessage(if (filter.isEmpty()) "Aucune leçon enregistrée.\nÉcris ou importe une leçon, puis touche « Enregistrer »." else "Rien trouvé.")
        else b.setItems(names.toTypedArray()) { _, w -> openLesson(idx[w]) }
        b.setPositiveButton("💾 Enregistrer la leçon actuelle") { _, _ -> saveCurrent() }
        b.setNeutralButton("🔎 Chercher") { _, _ -> search() }
        b.setNegativeButton("Fermer", null)
        b.show()
    }

    private fun search() {
        val e = EditText(a)
        e.hint = "Un mot du titre ou de la leçon"
        AlertDialog.Builder(a).setTitle("Chercher").setView(e)
            .setPositiveButton("Chercher") { _, _ -> library(e.text.toString().trim()) }
            .setNegativeButton("Annuler", null).show()
    }

    fun saveCurrent() {
        val t = a.lessonBox.text.toString().trim()
        if (t.length < 10) { a.toast("Rien à enregistrer : la leçon est vide."); return }
        val e = EditText(a)
        e.hint = "Titre de la leçon"
        e.setText(t.lineSequence().first().take(40))
        AlertDialog.Builder(a).setTitle("Enregistrer la leçon").setView(e)
            .setPositiveButton("Enregistrer") { _, _ ->
                Store.addLesson(e.text.toString().trim().ifEmpty { "Sans titre" }, t)
                Store.addStat("lessons", 1L)
                Store.gain(5)
                a.toast("Leçon enregistrée ✅")
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun openLesson(i: Int) {
        val o = Store.lib().getJSONObject(i)
        AlertDialog.Builder(a).setTitle(o.getString("t")).setMessage(o.getString("x").take(300) + "…")
            .setPositiveButton("Ouvrir") { _, _ -> a.lessonBox.setText(o.getString("x")); a.show(0) }
            .setNegativeButton("Supprimer") { _, _ -> Store.deleteLesson(i); a.toast("Leçon supprimée"); library("") }
            .setNeutralButton("Fermer", null).show()
    }

    // ----- Calculatrice -----
    private fun calculator() {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8))
        val inp = a.edit("Ex. : 2x+3=7   (5+3)*2   x^2-5x+6=0", 2)
        val out = RichOut(a)
        out.text = "Écris un calcul ou une équation, ou touche 🎤 et dis-la (« deux x plus trois égale sept »). Je réponds sans internet, avec les étapes."
        val r = a.row()
        r.addView(a.btn("🎤") { a.dictate(inp) }, a.w1())
        r.addView(a.btn("Résoudre") {
            val res = Calc.solve(inp.text.toString())
            if (res.startsWith("ERR")) out.text = "⚠️ " + res.removePrefix("ERR").trim()
            else { out.text = res; Store.gain(2) }
        }, a.w1())
        col.addView(inp)
        col.addView(r)
        col.addView(out.view)
        val sv = ScrollView(a)
        sv.addView(col)
        AlertDialog.Builder(a).setTitle("Calculatrice").setView(sv).setNegativeButton("Fermer", null).show()
    }

    // ----- Minuteur d'étude (25 min travail / 5 min pause) -----
    private fun pomodoro() {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(8))
        val tv = TextView(a)
        tv.textSize = 46f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(a.CYAN)
        tv.text = remaining
        timeLabel = tv
        val ph = TextView(a)
        ph.gravity = Gravity.CENTER
        ph.setTextColor(Color.WHITE)
        ph.text = "Travaille 25 minutes sans téléphone, puis repose-toi 5 minutes. Le minuteur continue même si tu fermes cette fenêtre."
        val r = a.row()
        r.addView(a.btn("▶ Étude 25 min") { start(25, "Étude") }, a.w1())
        r.addView(a.btn("☕ Pause 5 min", 0xFF1B8A5A.toInt()) { start(5, "Pause") }, a.w1())
        col.addView(tv)
        col.addView(ph)
        col.addView(r)
        col.addView(a.btn("⏹ Arrêter", a.CARD) { timer?.cancel(); timer = null; remaining = "25:00"; timeLabel?.text = remaining })
        AlertDialog.Builder(a).setTitle("Minuteur d'étude").setView(col)
            .setNegativeButton("Fermer", null).setOnDismissListener { timeLabel = null }.show()
    }

    private fun start(min: Int, name: String) {
        timer?.cancel()
        phase = name
        phaseMin = min
        timer = object : CountDownTimer(min * 60000L, 1000L) {
            override fun onTick(ms: Long) {
                val s = ms / 1000
                remaining = String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
                timeLabel?.text = remaining
            }
            override fun onFinish() {
                timer = null
                remaining = "00:00"
                timeLabel?.text = remaining
                if (phase == "Étude") {
                    Store.addStat("min", phaseMin.toLong())
                    Store.gain(phaseMin)
                    a.speak("Bravo ! Prends une pause de cinq minutes.")
                } else a.speak("La pause est finie. On reprend !")
                a.toast(if (phase == "Étude") "Étude terminée 🎉" else "Pause terminée")
            }
        }.start()
    }

    // ----- Statistiques -----
    private fun stats() {
        val xp = Store.stat("xp")
        val lvl = xp / 100 + 1
        val inLvl = (xp % 100).toInt()
        val bar = "▰".repeat(inLvl / 10) + "▱".repeat(10 - inLvl / 10)
        val cards = Store.cards()
        var master = 0
        for (i in 0 until cards.length()) if (cards.getJSONObject(i).getInt("box") >= 5) master++
        val tv = TextView(a)
        tv.setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(10))
        tv.textSize = 16f
        tv.setTextColor(Color.WHITE)
        tv.text = "🏆 Niveau " + lvl + " : " + Store.levelName(lvl) + "\n" + bar + "  " + inLvl + "/100 XP\n\n" +
            "🔥 Série : " + Store.streakNow() + " jour(s) (record " + Store.stat("best") + ")\n" +
            "📚 Leçons enregistrées : " + Store.lib().length() + "\n" +
            "🗂 Cartes : " + cards.length() + " (maîtrisées : " + master + ")\n" +
            "🔁 Cartes révisées : " + Store.stat("cards") + "\n" +
            "🎯 Questions réussies : " + Store.stat("qok") + " sur " + Store.stat("qtot") + "\n" +
            "⏱ Minutes d'étude : " + Store.stat("min")
        AlertDialog.Builder(a).setTitle("Mes statistiques").setView(tv).setPositiveButton("OK", null).show()
    }
}
