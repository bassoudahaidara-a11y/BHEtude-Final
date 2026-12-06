package com.bassouda.etude

import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import org.json.JSONArray
import org.json.JSONObject

/**
 * Salons de discussion.
 *  - Salon Internet : partout dans le monde (5 km, 500 km…), gratuit, sans compte, messages chiffrés.
 *  - Salon de proximité : sans internet, Bluetooth + Wi-Fi direct, quelques dizaines de mètres.
 */
class MsgTab(private val a: MainActivity) : Near.Listener, Mqtt.Listener {
    private val prefs = a.getSharedPreferences("bh", Activity.MODE_PRIVATE)
    private val box = LinearLayout(a)
    private lateinit var scroll: ScrollView
    private var me = prefs.getString("pseudo", "") ?: ""
    private var near: Near? = null
    private var net: Mqtt? = null
    private var mode = 0
    private var salon = ""
    private var host = false
    private var roomId = ""
    private var state = ""
    private var announced = false
    private var hist = JSONArray()
    private var nets = try { JSONArray(prefs.getString("nets", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
    private val found = LinkedHashMap<String, Pair<String, String>>()
    private val bubbles = StringBuilder()
    private var log: RichOut? = null
    private var input: EditText? = null
    private var stateView: TextView? = null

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
        net?.stop()
        net = null
        mode = 0
        found.clear()
        bubbles.setLength(0)
        announced = false
    }

    private fun render() {
        box.removeAllViews()
        log = null
        input = null
        stateView = null
        box.addView(a.label("Salons"))
        if (me.isEmpty()) pseudoForm()
        else if (mode == 0) home()
        else if (mode == 1) search()
        else if (mode == 2) nearRoom()
        else netRoom()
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

    // ---------- accueil ----------
    private fun home() {
        val who = TextView(a)
        who.text = "Mon pseudo : @" + me
        who.setTextColor(Color.WHITE)
        who.setPadding(0, 0, 0, a.dp(6))
        box.addView(who)

        box.addView(a.label("🌍 Salon Internet : partout, même à 5 km ou plus"))
        val r1 = a.row()
        r1.addView(a.btn("➕ Créer") { createNet() }, a.w1())
        r1.addView(a.btn("🔑 Rejoindre", 0xFF1B8A5A.toInt()) { joinNet() }, a.w1())
        box.addView(r1)
        val t1 = a.out()
        t1.text = "Gratuit, sans compte, sans rien à installer. Il faut internet (Wi-Fi ou données) sur chaque téléphone. " +
            "Les messages sont chiffrés avec le code du salon : partage ce code seulement avec tes amis."
        box.addView(t1)
        if (nets.length() > 0) {
            box.addView(a.label("Mes salons Internet (appui long pour supprimer)"))
            for (i in 0 until nets.length()) {
                val o = nets.getJSONObject(i)
                val code = o.getString("c")
                val b = a.btn("🌍  " + o.getString("n"), a.CARD) { openNet(code) }
                b.setOnLongClickListener {
                    AlertDialog.Builder(a).setTitle("Supprimer « " + o.getString("n") + " » de ta liste ?")
                        .setPositiveButton("Supprimer") { _, _ -> removeNet(code); render() }
                        .setNegativeButton("Annuler", null).show()
                    true
                }
                box.addView(b)
            }
        }

        box.addView(a.label("📡 Salon sans internet : environ 30 à 100 m"))
        val r2 = a.row()
        r2.addView(a.btn("➕ Créer") { createNear() }, a.w1())
        r2.addView(a.btn("🔍 Rejoindre", 0xFF1B8A5A.toInt()) { startSearch() }, a.w1())
        box.addView(r2)
        box.addView(a.btn("🩺 Tester mon téléphone", a.CARD) { diag() })
        val t2 = a.out()
        t2.text = "Bluetooth et Wi-Fi direct : aucun internet, mais la portée est de quelques dizaines de mètres seulement (jamais 5 km). " +
            "Pour de plus grandes distances, utilise le salon Internet."
        box.addView(t2)
    }

    // ---------- salon Internet ----------
    private fun createNet() {
        val e = EditText(a)
        e.hint = "Nom du salon (ex. Maths 3e)"
        AlertDialog.Builder(a).setTitle("Créer un salon Internet").setView(e)
            .setPositiveButton("Créer") { _, _ ->
                val name = e.text.toString().trim().ifEmpty { "Mon salon" }
                toast("Je prépare le salon…")
                a.bg({ Mqtt.pick() }) { h ->
                    if (h.startsWith("Erreur")) toast(h)
                    else {
                        val code = Mqtt.invite(h, Mqtt.newSecret(14), Mqtt.newSecret(20), name)
                        saveNet(code, name)
                        openNet(code)
                        shareCode(code, name)
                    }
                }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun joinNet() {
        val e = EditText(a)
        e.hint = "Colle le code d'invitation (BH2-…)"
        AlertDialog.Builder(a).setTitle("Rejoindre un salon Internet").setView(e)
            .setPositiveButton("Rejoindre") { _, _ ->
                val o = Mqtt.parse(e.text.toString())
                if (o == null) toast("Code invalide : il commence par BH2-.")
                else {
                    val code = "BH2-" + Regex("BH2-([A-Za-z0-9_-]+)").find(e.text.toString())!!.groupValues[1]
                    saveNet(code, o.optString("n", "Salon"))
                    openNet(code)
                }
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun saveNet(code: String, name: String) {
        val arr = JSONArray()
        for (i in 0 until nets.length()) if (nets.getJSONObject(i).getString("c") != code) arr.put(nets.getJSONObject(i))
        arr.put(JSONObject().put("c", code).put("n", name))
        nets = arr
        prefs.edit().putString("nets", arr.toString()).apply()
    }

    private fun removeNet(code: String) {
        val arr = JSONArray()
        for (i in 0 until nets.length()) if (nets.getJSONObject(i).getString("c") != code) arr.put(nets.getJSONObject(i))
        nets = arr
        prefs.edit().putString("nets", arr.toString()).apply()
    }

    private fun openNet(code: String) {
        val o = Mqtt.parse(code)
        if (o == null) { toast("Code invalide."); return }
        stop()
        roomId = o.getString("r")
        salon = o.optString("n", "Salon")
        mode = 3
        state = "Connexion au salon…"
        announced = false
        hist = try { JSONArray(prefs.getString("h_" + roomId, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        bubbles.setLength(0)
        for (i in 0 until hist.length()) {
            val m = hist.getJSONObject(i)
            val mine = m.optBoolean("m")
            bubbles.append(Md.bubble(mine, if (mine) "" else m.optString("f"), m.optString("t")))
        }
        val m = Mqtt(o.getString("h"), "bh-etude/v1/" + roomId, o.getString("k"), me, this)
        net = m
        m.start()
        render()
    }

    private fun shareCode(code: String, name: String) {
        val msg = "Rejoins mon salon « " + name + " » sur BH Étude : onglet Salon > Internet > Rejoindre, puis colle ce code :\n" + code
        AlertDialog.Builder(a).setTitle("Code d'invitation").setMessage(code + "\n\nDonne ce code seulement à tes amis : celui qui l'a peut lire le salon.")
            .setPositiveButton("Partager") { _, _ ->
                val i = Intent(Intent.ACTION_SEND)
                i.type = "text/plain"
                i.putExtra(Intent.EXTRA_TEXT, msg)
                a.startActivity(Intent.createChooser(i, "Partager le code"))
            }
            .setNeutralButton("Copier") { _, _ ->
                val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("code", code))
                toast("Code copié")
            }
            .setNegativeButton("Fermer", null).show()
    }

    private fun netRoom() {
        box.addView(a.btn("← Quitter", a.CARD) { stop(); render() })
        box.addView(a.label("🌍 " + salon))
        val sv = TextView(a)
        sv.text = state
        sv.setTextColor(a.CYAN)
        stateView = sv
        box.addView(sv)
        val code = nets.let { arr ->
            var c = ""
            for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); val p = Mqtt.parse(o.getString("c")); if (p != null && p.optString("r") == roomId) c = o.getString("c") }
            c
        }
        val inv: (() -> Unit)? = if (code.isEmpty()) null else ({ shareCode(code, salon) })
        chatArea("Salon Internet chiffré. Invite tes amis avec le bouton 🔗 : ils peuvent être à 5 km ou à l'autre bout du monde.",
            { t -> sendNet(t) }, inv)
    }

    private fun sendNet(text: String) {
        val t = text.trim()
        val m = net ?: return
        if (t.isEmpty()) return
        a.bg({ m.send(t); "ok" }) { r ->
            if (r.startsWith("Erreur")) toast(r)
            else { addMsg(true, me, t); input?.setText("") }
        }
    }

    // ---------- discussion commune ----------
    private fun chatArea(initial: String, onSend: (String) -> Unit, invite: (() -> Unit)?) {
        val lg = RichOut(a)
        lg.onResized = { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
        log = lg
        lg.chat(if (bubbles.isEmpty()) Md.bubble(false, "", initial) else bubbles.toString())
        box.addView(lg.view)
        val inp = a.edit("Ton message…", 2)
        input = inp
        box.addView(inp)
        val r = a.row()
        r.addView(a.btn("🎤") { a.dictate(inp) }, a.w1())
        r.addView(a.btn("Envoyer") { onSend(inp.text.toString()) }, a.w1())
        if (invite != null) r.addView(a.btn("🔗 Inviter", a.CARD) { invite() }, a.w1())
        box.addView(r)
        box.addView(a.btn("📎 Envoyer mon résumé", 0xFF1B8A5A.toInt()) {
            val s = a.lessonOut.text
            if (s.length < 20) toast("Fais d'abord un résumé dans l'onglet Leçon.") else onSend(s)
        })
    }

    private fun addMsg(mine: Boolean, from: String, text: String) {
        bubbles.append(Md.bubble(mine, if (mine) "" else from, text))
        if (mode == 3 && roomId.isNotEmpty()) {
            hist.put(JSONObject().put("m", mine).put("f", from).put("t", text))
            while (hist.length() > 150) hist.remove(0)
            prefs.edit().putString("h_" + roomId, hist.toString()).apply()
        }
        log?.chat(bubbles.toString())
    }

    // ---------- salon de proximité ----------
    private fun createNear() {
        val e = EditText(a)
        e.hint = "Nom du salon (ex. Maths 3e)"
        AlertDialog.Builder(a).setTitle("Créer un salon de proximité").setView(e)
            .setPositiveButton("Créer") { _, _ ->
                val name = e.text.toString().replace("|", " ").trim().ifEmpty { "Mon salon" }
                a.askNearby { ok ->
                    if (!ok) toast("Autorise « Appareils à proximité » (Bluetooth) pour créer un salon. Touche « Tester mon téléphone ».")
                    else {
                        stop()
                        val n = Near(a, this)
                        n.me = me
                        near = n
                        host = true
                        salon = name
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
            if (!ok) toast("Autorise « Appareils à proximité » (Bluetooth) pour chercher un salon. Touche « Tester mon téléphone ».")
            else {
                stop()
                val n = Near(a, this)
                n.me = me
                near = n
                host = false
                found.clear()
                n.discover()
                mode = 1
                render()
            }
        }
    }

    private fun search() {
        val t = a.out()
        t.text = if (found.isEmpty()) "Recherche des salons proches…\n\nDemande à ton ami de créer son salon de proximité, puis reste près de lui."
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

    private fun nearRoom() {
        box.addView(a.btn("← Quitter le salon", a.CARD) { stop(); render() })
        val count = (near?.members() ?: 0) + 1
        box.addView(a.label("📡 " + salon + "  ·  " + count + " personne(s)"))
        chatArea(if (host) "Ton salon est ouvert. Dis à tes amis proches de toucher « Rejoindre »." else "Tu es dans le salon.",
            { t -> sendNear(t) }, null)
    }

    private fun sendNear(text: String) {
        val t = text.trim()
        val n = near ?: return
        if (t.isEmpty()) return
        if (n.members() == 0) { toast("Personne n'est encore connecté dans le salon."); return }
        n.send(t)
        addMsg(true, me, t)
        input?.setText("")
    }

    // ---------- test du téléphone ----------
    private fun diag() {
        val sb = StringBuilder()
        try {
            val bt = (a.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            sb.append(if (bt != null && bt.isEnabled) "✅ Bluetooth activé\n" else "❌ Bluetooth éteint\n")
        } catch (e: Exception) { sb.append("❓ Bluetooth : impossible à vérifier\n") }
        try {
            val w = a.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            sb.append(if (w.isWifiEnabled) "✅ Wi-Fi activé\n" else "❌ Wi-Fi éteint (il faut l'activer, même sans internet)\n")
        } catch (e: Exception) { sb.append("❓ Wi-Fi : impossible à vérifier\n") }
        try {
            val l = a.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            sb.append(if (l.isLocationEnabled) "✅ Localisation activée\n" else "❌ Localisation éteinte\n")
        } catch (e: Exception) { sb.append("❓ Localisation : impossible à vérifier\n") }
        val gp = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(a) == ConnectionResult.SUCCESS
        sb.append(if (gp) "✅ Services Google Play disponibles\n" else "❌ Services Google Play absents ou à mettre à jour\n")
        val names = ArrayList<Pair<String, String>>()
        if (Build.VERSION.SDK_INT >= 31) {
            names.add(Pair(android.Manifest.permission.BLUETOOTH_ADVERTISE, "Bluetooth (annoncer)"))
            names.add(Pair(android.Manifest.permission.BLUETOOTH_CONNECT, "Bluetooth (connecter)"))
            names.add(Pair(android.Manifest.permission.BLUETOOTH_SCAN, "Bluetooth (chercher)"))
        }
        if (Build.VERSION.SDK_INT >= 33) names.add(Pair(android.Manifest.permission.NEARBY_WIFI_DEVICES, "Appareils Wi-Fi à proximité"))
        names.add(Pair(android.Manifest.permission.ACCESS_FINE_LOCATION, "Localisation précise"))
        for (p in names) {
            val ok = a.checkSelfPermission(p.first) == PackageManager.PERMISSION_GRANTED
            sb.append(if (ok) "✅ " else "❌ ").append("Autorisation : ").append(p.second).append("\n")
        }
        sb.append("\nSi tout est ✅ et que ça échoue encore, le message d'erreur affiche un code : envoie-le-moi.")
        AlertDialog.Builder(a).setTitle("Test du téléphone").setMessage(sb.toString())
            .setPositiveButton("Demander les autorisations") { _, _ ->
                a.askNearby { ok -> toast(if (ok) "Autorisations OK ✅" else "Autorisations refusées ❌ : active-les dans Paramètres > Applications > BH Étude") }
            }
            .setNegativeButton("Fermer", null).show()
    }

    // ---------- retours de Near (proximité) ----------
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

    override fun onError(msg: String) { a.runOnUiThread { toast(msg) } }

    // ---------- retours communs (messages) et Internet (état) ----------
    override fun onMessage(from: String, text: String) {
        a.runOnUiThread { addMsg(false, from, text) }
    }

    override fun onState(text: String) {
        a.runOnUiThread {
            state = text
            stateView?.text = text
            if (text == "Connecté" && !announced) {
                announced = true
                val m = net
                if (m != null) a.bg({ m.send("👋 @" + me + " est dans le salon"); "ok" }) { }
            }
        }
    }
}
