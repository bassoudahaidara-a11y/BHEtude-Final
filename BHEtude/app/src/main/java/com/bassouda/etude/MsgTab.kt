package com.bassouda.etude

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Messagerie de proximité : gratuite, sans internet, sans serveur (quelques dizaines de mètres). */
class MsgTab(private val a: MainActivity) : Near.Listener {
    private val prefs = a.getSharedPreferences("bh", Activity.MODE_PRIVATE)
    private val box = LinearLayout(a)
    private lateinit var scroll: ScrollView
    private var me = prefs.getString("pseudo", "") ?: ""
    private var near: Near? = null
    private var mode = 0
    private var salon = ""
    private var host = false
    private val found = LinkedHashMap<String, Pair<String, String>>()
    private val bubbles = StringBuilder()
    private var log: RichOut? = null
    private var input: EditText? = null

    fun build(): View {
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(a.dp(14), a.dp(6), a.dp(14), a.dp(20))
        scroll = ScrollView(a)
        scroll.addView(box)
        render()
        return scroll
    }

    private fun toast(s: String) { Toast.makeText(a, s, Toast.LENGTH_LONG).show() }

    fun stop() {
        near?.stop()
        near = null
        mode = 0
        found.clear()
    }

    private fun render() {
        box.removeAllViews()
        log = null
        input = null
        box.addView(a.label("Messagerie de proximité"))
        if (me.isEmpty()) pseudoForm() else if (mode == 0) home() else if (mode == 1) search() else room()
    }

    private fun pseudoForm() {
        val t = a.out()
        t.text = "Choisis ton pseudo : c'est le nom que tes amis verront."
        box.addView(t)
        val p = a.edit("Ton pseudo (3 caractères minimum)", 1)
        box.addView(p)
        box.addView(a.btn("Valider mon pseudo") {
            val n = p.text.toString().lowercase().replace(Regex("[^a-z0-9_-]"), "")
            if (n.length < 3) toast("Pseudo trop court : 3 lettres ou chiffres minimum.")
            else { me = n; prefs.edit().putString("pseudo", n).apply(); render() }
        })
    }

    private fun home() {
        val who = TextView(a)
        who.text = "Mon pseudo : @" + me
        who.setTextColor(Color.WHITE)
        who.setPadding(0, 0, 0, a.dp(6))
        box.addView(who)
        val r = a.row()
        r.addView(a.btn("➕ Créer un salon") { createDialog() }, a.w1())
        r.addView(a.btn("🔍 Rejoindre", 0xFF1B8A5A.toInt()) { startSearch() }, a.w1())
        box.addView(r)
        val t = a.out()
        t.text = "Salon de proximité : gratuit, sans internet et sans serveur.\n\n" +
            "• Les téléphones doivent être proches (quelques dizaines de mètres).\n" +
            "• Bluetooth, Wi-Fi et localisation activés.\n" +
            "• L'application BH Étude sur chaque téléphone.\n" +
            "• Celui qui crée le salon accepte ou refuse chaque personne : le salon est protégé."
        box.addView(t)
    }

    private fun createDialog() {
        val e = EditText(a)
        e.hint = "Nom du salon (ex. Maths 3e)"
        AlertDialog.Builder(a).setTitle("Créer un salon").setView(e)
            .setPositiveButton("Créer") { _, _ ->
                val name = e.text.toString().replace("|", " ").trim().ifEmpty { "Mon salon" }
                a.askNearby { ok ->
                    if (!ok) toast("Autorise le Bluetooth et les appareils à proximité pour créer un salon.")
                    else {
                        stop()
                        val n = Near(a, this)
                        n.me = me
                        near = n
                        host = true
                        salon = name
                        bubbles.setLength(0)
                        n.host(name)
                        mode = 2
                        render()
                    }
                }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun startSearch() {
        a.askNearby { ok ->
            if (!ok) toast("Autorise le Bluetooth et les appareils à proximité pour chercher un salon.")
            else {
                stop()
                val n = Near(a, this)
                n.me = me
                near = n
                found.clear()
                n.discover()
                mode = 1
                render()
            }
        }
    }

    private fun search() {
        val t = a.out()
        t.text = if (found.isEmpty()) "Recherche des salons proches…\n\nDemande à ton ami de créer son salon, puis reste près de lui."
        else "Touche un salon pour demander à le rejoindre :"
        box.addView(t)
        for (e in found.entries) {
            val id = e.key
            box.addView(a.btn("💬  " + e.value.first + "  (par @" + e.value.second + ")") {
                near?.join(id)
                toast("Demande envoyée, attends que l'hôte accepte…")
            })
        }
        box.addView(a.btn("← Annuler", a.CARD) { stop(); render() })
    }

    private fun room() {
        val n = near
        box.addView(a.btn("← Quitter le salon", a.CARD) { stop(); render() })
        val count = (n?.members() ?: 0) + 1
        box.addView(a.label("💬 " + salon + "  ·  " + count + " personne(s)"))
        val lg = RichOut(a)
        lg.onResized = { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
        log = lg
        lg.chat(if (bubbles.isEmpty()) Md.bubble(false, "", if (host) "Ton salon est ouvert. Dis à tes amis proches de toucher « Rejoindre »." else "Tu es dans le salon.") else bubbles.toString())
        box.addView(lg.view)
        val inp = a.edit("Ton message…", 2)
        input = inp
        box.addView(inp)
        val r = a.row()
        r.addView(a.btn("🎤") { a.dictate(inp) }, a.w1())
        r.addView(a.btn("Envoyer") { send(inp.text.toString()) }, a.w1())
        box.addView(r)
        box.addView(a.btn("📎 Envoyer mon résumé", 0xFF1B8A5A.toInt()) {
            val s = a.lessonOut.text
            if (s.length < 20) toast("Fais d'abord un résumé dans l'onglet Leçon.") else send(s)
        })
    }

    private fun send(text: String) {
        val t = text.trim()
        val n = near ?: return
        if (t.isEmpty()) return
        if (n.members() == 0) { toast("Personne n'est encore connecté dans le salon."); return }
        n.send(t)
        bubbles.append(Md.bubble(true, "", t))
        log?.chat(bubbles.toString())
        input?.setText("")
    }

    // ----- retours de Near -----
    override fun onSalonFound(id: String, salon: String, host: String) {
        found[id] = Pair(salon, host)
        if (mode == 1) render()
    }

    override fun onSalonLost(id: String) {
        found.remove(id)
        if (mode == 1) render()
    }

    override fun onJoinRequest(id: String, who: String, digits: String, accept: () -> Unit, reject: () -> Unit) {
        AlertDialog.Builder(a).setTitle("Nouvelle personne")
            .setMessage("@" + who + " veut rejoindre « " + salon + " ».\nCode de sécurité : " + digits + "\n(Le même code s'affiche sur son téléphone.)")
            .setPositiveButton("Accepter") { _, _ -> accept() }
            .setNegativeButton("Refuser") { _, _ -> reject() }
            .setCancelable(false).show()
    }

    override fun onConnected(id: String, who: String) {
        if (host) {
            toast("@" + who + " a rejoint le salon")
            bubbles.append(Md.bubble(false, "Salon", "@" + who + " a rejoint le salon."))
        } else {
            near?.stopSearch()
            salon = found[id]?.first ?: "Salon"
            bubbles.setLength(0)
            mode = 2
        }
        if (mode == 2) render()
    }

    override fun onDisconnected(id: String, who: String) {
        if (host) {
            toast("@" + who + " est parti")
            if (mode == 2) { bubbles.append(Md.bubble(false, "Salon", "@" + who + " est parti.")); render() }
        } else {
            toast("Tu as quitté le salon.")
            stop()
            render()
        }
    }

    override fun onMessage(from: String, text: String) {
        bubbles.append(Md.bubble(false, from, text))
        log?.chat(bubbles.toString())
    }

    override fun onError(msg: String) { toast(msg) }
}
