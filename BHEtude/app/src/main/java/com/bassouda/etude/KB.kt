package com.bassouda.etude

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Base de connaissances du moteur BH : tu y ajoutes des fichiers, des notes et des réponses,
 * et le moteur hors ligne s'en sert pour répondre et résumer. Rien à réinstaller.
 */
object KB {
    class Doc(val id: String, val title: String, val words: Int, val date: Long, val kind: String)
    class Hit(val title: String, val text: String, val score: Double)
    private class Pass(val title: String, val text: String, val stems: Set<String>)

    private lateinit var dir: File
    private lateinit var prefs: SharedPreferences
    private var cache: List<Pass>? = null
    private var df: HashMap<String, Int> = HashMap()

    fun init(c: Context) {
        dir = File(c.filesDir, "kb")
        dir.mkdirs()
        prefs = Store.p
    }

    private fun arr(key: String): JSONArray = try { JSONArray(prefs.getString(key, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }

    fun list(): List<Doc> {
        val a = arr("kb_idx")
        val out = ArrayList<Doc>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(Doc(o.getString("id"), o.getString("t"), o.optInt("w"), o.optLong("d"), o.optString("k")))
        }
        return out
    }

    fun count(): Int = arr("kb_idx").length()

    fun totalWords(): Long {
        var n = 0L
        for (d in list()) n += d.words
        return n
    }

    fun add(title: String, text: String, kind: String): String {
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        File(dir, id + ".txt").writeText(text, Charsets.UTF_8)
        val words = text.trim().split(Regex("\\s+")).size
        val old = arr("kb_idx")
        val n = JSONArray()
        n.put(JSONObject().put("id", id).put("t", title).put("w", words).put("d", System.currentTimeMillis()).put("k", kind))
        for (i in 0 until old.length()) n.put(old.get(i))
        prefs.edit().putString("kb_idx", n.toString()).apply()
        cache = null
        return id
    }

    fun text(id: String): String = try { File(dir, id + ".txt").readText(Charsets.UTF_8) } catch (e: Exception) { "" }

    fun delete(id: String) {
        File(dir, id + ".txt").delete()
        val old = arr("kb_idx")
        val n = JSONArray()
        for (i in 0 until old.length()) if (old.getJSONObject(i).getString("id") != id) n.put(old.get(i))
        prefs.edit().putString("kb_idx", n.toString()).apply()
        cache = null
    }

    // ----- réponses apprises -----
    fun teach(q: String, a: String) {
        val old = arr("kb_qa")
        old.put(JSONObject().put("q", q).put("a", a))
        prefs.edit().putString("kb_qa", old.toString()).apply()
    }

    fun taughtCount(): Int = arr("kb_qa").length()

    fun taught(q: String): String? {
        val qs = Local.tokens(q).map { Local.stem(it) }.toSet()
        if (qs.isEmpty()) return null
        val a = arr("kb_qa")
        var best: String? = null
        var bv = 0.0
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val ts = Local.tokens(o.getString("q")).map { Local.stem(it) }.toSet()
            if (ts.isEmpty()) continue
            val inter = qs.count { ts.contains(it) }
            val r = inter.toDouble() / maxOf(qs.size, ts.size)
            if (r > bv) { bv = r; best = o.getString("a") }
        }
        return if (bv >= 0.6) best else null
    }

    // ----- recherche -----
    private fun build(): List<Pass> {
        val c = cache
        if (c != null) return c
        val out = ArrayList<Pass>()
        df = HashMap()
        for (d in list()) {
            val ss = Local.sentences(text(d.id))
            for (i in ss.indices) {
                val st = Local.tokens(ss[i]).map { Local.stem(it) }.toSet()
                if (st.isEmpty()) continue
                val txt = if (i + 1 < ss.size && ss[i].length < 120) ss[i] + " " + ss[i + 1] else ss[i]
                out.add(Pass(d.title, txt, st))
                for (s in st) df[s] = (df[s] ?: 0) + 1
            }
        }
        cache = out
        return out
    }

    fun search(q: String, max: Int): List<Hit> {
        val qs = Local.tokens(q).map { Local.stem(it) }.toSet()
        if (qs.isEmpty()) return emptyList()
        val ps = build()
        val n = ps.size.toDouble()
        val scored = ArrayList<Hit>()
        for (p in ps) {
            var sc = 0.0
            var m = 0
            for (s in qs) if (p.stems.contains(s)) { sc += Math.log(1.0 + n / (1.0 + (df[s] ?: 0))); m++ }
            if (m == 0) continue
            if (qs.size >= 3 && m * 2 < qs.size) continue
            sc *= (1.0 + m.toDouble() / qs.size)
            scored.add(Hit(p.title, p.text, sc))
        }
        val res = ArrayList<Hit>()
        for (h in scored.sortedByDescending { it.score }) {
            if (res.size >= max) break
            if (res.none { it.text.take(40) == h.text.take(40) }) res.add(h)
        }
        return res
    }

    private val DEFQ = Regex("(?i)(c'est quoi|qu'est-ce que|qu'est ce que|définition de|definition de|que veut dire|que signifie)\\s+(.*)")

    fun answer(q: String): String {
        val t = taught(q)
        if (t != null) return "## Réponse apprise\n" + t
        if (count() == 0) return "Ma base est vide. Ajoute des fichiers ou des notes avec 🧠 Ma base de connaissances."
        val sb = StringBuilder()
        val dq = DEFQ.find(q.trim().trimEnd('?', ' '))
        if (dq != null) {
            val term = Local.norm(dq.groupValues[2]).replace(Regex("^(un |une |le |la |les |l'|d'|du |de la |des )"), "").trim()
            if (term.length >= 3) {
                val found = ArrayList<String>()
                for (d in list()) for (p in Local.definitions(text(d.id))) {
                    if (Local.norm(p.first).contains(term) && found.size < 3) found.add("**" + p.first + "** : " + p.second + " (source : " + d.title + ")")
                }
                if (found.isNotEmpty()) {
                    sb.append("## Définition\n")
                    for (f in found) sb.append("- ").append(f).append("\n")
                }
            }
        }
        val hits = search(q, 4)
        if (hits.isNotEmpty()) {
            sb.append(if (sb.isEmpty()) "## Ce que dit ma base\n" else "\n## Autres passages\n")
            for (h in hits) sb.append("- ").append(h.text).append(" (source : ").append(h.title).append(")\n")
        }
        if (sb.isEmpty()) return "Je n'ai rien trouvé sur ça dans ma base. Essaie avec d'autres mots, ou ajoute un document qui en parle."
        return sb.toString()
    }
}
