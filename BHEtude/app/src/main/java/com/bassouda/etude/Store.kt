package com.bassouda.etude

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Tout est enregistré sur le téléphone : bibliothèque, cartes, statistiques. */
object Store {
    lateinit var p: SharedPreferences
    fun init(c: Context) { p = c.getSharedPreferences("bh", Context.MODE_PRIVATE) }

    private fun arr(key: String): JSONArray = try { JSONArray(p.getString(key, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }

    fun lib(): JSONArray = arr("lib")
    fun addLesson(title: String, text: String) {
        val old = lib()
        val n = JSONArray()
        n.put(JSONObject().put("t", title).put("x", text).put("d", System.currentTimeMillis()))
        for (i in 0 until old.length()) n.put(old.get(i))
        p.edit().putString("lib", n.toString()).apply()
    }
    fun deleteLesson(i: Int) {
        val old = lib()
        val n = JSONArray()
        for (k in 0 until old.length()) if (k != i) n.put(old.get(k))
        p.edit().putString("lib", n.toString()).apply()
    }

    fun cards(): JSONArray = arr("cards")
    fun saveCards(a: JSONArray) { p.edit().putString("cards", a.toString()).apply() }

    fun stat(k: String): Long = p.getLong("s_" + k, 0L)
    fun addStat(k: String, v: Long) { p.edit().putLong("s_" + k, stat(k) + v).apply() }

    private fun today(): Long = System.currentTimeMillis() / 86400000L
    fun touchDay() {
        val t = today()
        val last = p.getLong("s_lastDay", -1L)
        if (last == t) return
        val streak = if (last == t - 1) stat("streak") + 1 else 1L
        p.edit().putLong("s_lastDay", t).putLong("s_streak", streak).putLong("s_best", maxOf(stat("best"), streak)).apply()
    }
    fun streakNow(): Long = if (p.getLong("s_lastDay", -1L) >= today() - 1) stat("streak") else 0L
    fun gain(xp: Int) {
        touchDay()
        addStat("xp", xp.toLong())
        val t = today()
        if (p.getLong("s_xpDate", -1L) != t) p.edit().putLong("s_xpDate", t).putLong("s_xpToday", 0L).apply()
        addStat("xpToday", xp.toLong())
    }
    fun xpToday(): Long = if (p.getLong("s_xpDate", -1L) == today()) stat("xpToday") else 0L
    fun dueCount(): Int {
        val c = cards()
        val now = System.currentTimeMillis()
        var n = 0
        for (i in 0 until c.length()) if (c.getJSONObject(i).getLong("due") <= now) n++
        return n
    }
    fun exportJson(): String {
        val o = JSONObject()
        o.put("v", 1)
        for (k in listOf("lib", "cards", "nets", "pseudo", "lesson")) o.put(k, p.getString(k, "") ?: "")
        val st = JSONObject()
        for (e in p.all.entries) {
            val v = e.value
            if (e.key.startsWith("s_") && v is Long) st.put(e.key, v)
        }
        o.put("stats", st)
        return o.toString()
    }
    fun importJson(t: String) {
        val o = JSONObject(t)
        if (o.optInt("v", 0) != 1) throw Exception("ce n'est pas une sauvegarde BH Étude")
        val ed = p.edit()
        for (k in listOf("lib", "cards", "nets", "pseudo", "lesson")) if (o.has(k)) ed.putString(k, o.getString(k))
        val st = o.optJSONObject("stats")
        if (st != null) {
            val ks = st.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                ed.putLong(k, st.getLong(k))
            }
        }
        ed.apply()
    }
    fun levelName(l: Long): String = when {
        l < 3 -> "Curieux"
        l < 6 -> "Élève appliqué"
        l < 10 -> "Chercheur"
        l < 15 -> "Expert"
        else -> "Maître BH"
    }
}
