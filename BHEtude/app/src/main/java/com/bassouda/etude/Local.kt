package com.bassouda.etude

import java.text.Normalizer

/**
 * « Moteur BH » : le cerveau local de l'application. Il fonctionne sans internet et sans clé.
 * Ce n'est pas un réseau de neurones : il analyse ton texte (mots importants, phrases clés, définitions)
 * pour résumer, créer des questions, des cartes, corriger et chercher dans ta leçon.
 */
object Local {
    private val STOP = setOf("le", "la", "les", "un", "une", "des", "du", "de", "et", "ou", "au", "aux", "en", "dans", "sur", "sous",
        "par", "pour", "avec", "sans", "ce", "cet", "cette", "ces", "sa", "son", "ses", "leur", "leurs", "qui", "que", "quoi", "dont",
        "est", "sont", "être", "été", "était", "sera", "ont", "avons", "avez", "il", "elle", "ils", "elles", "nous", "vous", "lui",
        "pas", "plus", "très", "aussi", "mais", "donc", "car", "comme", "tout", "tous", "toute", "toutes", "peut", "peuvent", "fait",
        "faire", "ainsi", "alors", "entre", "chaque", "cela", "sont", "avoir", "the", "and", "for", "with", "this", "that")

    class QA(val q: String, val a: String)
    private class Stat(val freq: Map<String, Int>, val surface: Map<String, String>)

    fun norm(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun stem(w: String): String {
        val n = norm(w)
        return if (n.length > 4 && n.endsWith("s")) n.dropLast(1) else n
    }

    private fun tokens(s: String): List<String> =
        s.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.length > 2 && !STOP.contains(it) }

    fun sentences(t: String): List<String> =
        t.replace("\r", "").split(Regex("(?<=[.!?…])\\s+|\\n+"))
            .map { it.trim().trimStart('-', '•', '*', ' ') }
            .filter { it.length >= 15 }

    private fun stat(t: String): Stat {
        val f = HashMap<String, Int>()
        val sf = HashMap<String, String>()
        for (w in tokens(t)) {
            val k = stem(w)
            f[k] = (f[k] ?: 0) + 1
            if (!sf.containsKey(k)) sf[k] = w
        }
        return Stat(f, sf)
    }

    fun keywords(t: String, n: Int): List<String> {
        val st = stat(t)
        return st.freq.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .take(n).map { st.surface[it.key] ?: it.key }
    }

    private fun score(s: String, st: Stat): Double {
        val ks = tokens(s).map { stem(it) }
        if (ks.isEmpty()) return 0.0
        var sc = 0.0
        for (k in ks) sc += (st.freq[k] ?: 0).toDouble()
        return sc / Math.sqrt(ks.size.toDouble())
    }

    fun summary(t: String, n: Int): List<String> {
        val ss = sentences(t)
        if (ss.size <= n) return ss
        val st = stat(t)
        val top = ss.indices.sortedByDescending { score(ss[it], st) * (if (it == 0) 1.3 else 1.0) }.take(n).sorted()
        return top.map { ss[it] }
    }

    /** Réduit un très long texte en gardant les phrases les plus importantes (pour ne pas saturer l'IA en ligne). */
    fun condense(t: String, max: Int): String {
        if (t.length <= max) return t
        val ss = sentences(t)
        if (ss.isEmpty()) return t.take(max)
        val st = stat(t)
        val order = ss.indices.sortedByDescending { score(ss[it], st) }
        val keep = HashSet<Int>()
        var total = 0
        for (i in order) {
            if (total + ss[i].length > max) continue
            keep.add(i)
            total += ss[i].length + 1
        }
        return ss.indices.filter { keep.contains(it) }.joinToString("\n") { ss[it] }
    }

    private val DEF = Regex("^(.{3,45}?)\\s+(est|sont|désigne|désignent|signifie|correspond à|correspondent à|s'appelle|se définit comme|consiste à)\\s+(.+)\$", RegexOption.IGNORE_CASE)

    fun definitions(t: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (s in sentences(t)) {
            val m = DEF.find(s)
            if (m != null && s.length < 260) {
                var term = m.groupValues[1].trim()
                term = term.replace(Regex("^(le|la|les|l'|un|une|des|du|de la|d')\\s*", RegexOption.IGNORE_CASE), "")
                if (term.length >= 3 && term.split(" ").size <= 6) out.add(Pair(term, s))
                continue
            }
            val c = s.indexOf(':')
            if (c in 3..45 && s.length - c > 12) out.add(Pair(s.substring(0, c).trim(), s))
        }
        return out.distinctBy { it.first.lowercase() }
    }

    fun examples(t: String): List<String> = sentences(t).filter {
        val l = it.lowercase()
        l.contains("exemple") || l.startsWith("ex ") || l.startsWith("ex:")
    }

    fun formulas(t: String): List<String> = t.split("\n").map { it.trim() }.filter { ln ->
        ln.length in 3..90 && ln.contains("=") && ln.any { c -> c.isDigit() || c == 'x' || c == '²' } && ln.count { c -> c.isLetter() } < 40
    }.take(8)

    fun summaryMd(t: String): String {
        val sb = StringBuilder("## Résumé\n")
        for (s in summary(t, 5)) sb.append("- ").append(s).append("\n")
        val kw = keywords(t, 8)
        if (kw.isNotEmpty()) sb.append("\n**Mots clés :** ").append(kw.joinToString(", ")).append("\n")
        return sb.toString()
    }

    fun explain(t: String): String {
        val sb = StringBuilder()
        sb.append(summaryMd(t))
        val defs = definitions(t).take(6)
        if (defs.isNotEmpty()) {
            sb.append("\n## À retenir\n")
            for (d in defs) sb.append("- **").append(d.first).append("** : ").append(d.second).append("\n")
        }
        val ex = examples(t).take(3)
        if (ex.isNotEmpty()) {
            sb.append("\n## Exemples de ta leçon\n")
            for (e in ex) sb.append("- ").append(e).append("\n")
        }
        val fo = formulas(t)
        if (fo.isNotEmpty()) {
            sb.append("\n## Formules\n")
            for (f in fo) sb.append("- ").append(f).append("\n")
        }
        sb.append("\nExplication faite hors ligne par le moteur BH, à partir de ton texte.")
        return sb.toString()
    }

    fun fiche(t: String): String {
        val sb = StringBuilder("## Fiche de révision\n")
        val kw = keywords(t, 10)
        if (kw.isNotEmpty()) sb.append("\n**Mots clés :** ").append(kw.joinToString(" • ")).append("\n")
        val defs = definitions(t).take(8)
        if (defs.isNotEmpty()) {
            sb.append("\n| Notion | À retenir |\n| --- | --- |\n")
            for (d in defs) sb.append("| ").append(d.first.replace("|", "/")).append(" | ").append(d.second.replace("|", "/")).append(" |\n")
        }
        val fo = formulas(t)
        if (fo.isNotEmpty()) {
            sb.append("\n## Formules\n")
            for (f in fo) sb.append("- ").append(f).append("\n")
        }
        val qs = cloze(t, 5)
        if (qs.isNotEmpty()) {
            sb.append("\n## Pour t'entraîner\n")
            for (i in qs.indices) sb.append(i + 1).append(". ").append(qs[i].q).append("\n")
        }
        return sb.toString()
    }

    fun byKind(kind: String, t: String): String = when (kind) {
        "resume" -> summaryMd(t)
        "fiche" -> fiche(t)
        else -> explain(t)
    }

    /** Questions : définitions + phrases à trous construites à partir de ta leçon. */
    fun cloze(t: String, n: Int): List<QA> {
        val res = ArrayList<QA>()
        val used = HashSet<String>()
        for (d in definitions(t).take(maxOf(1, n / 2))) {
            res.add(QA("C'est quoi « " + d.first + " » ?", d.second))
            used.add(d.second)
        }
        val st = stat(t)
        for (s in summary(t, maxOf(n * 2, 6))) {
            if (res.size >= n) break
            if (used.contains(s) || s.length > 240) continue
            var best: String? = null
            var bc = -1
            for (w in tokens(s)) {
                if (w.length < 5) continue
                val c = st.freq[stem(w)] ?: 0
                if (c > bc || (c == bc && w.length > (best?.length ?: 0))) { best = w; bc = c }
            }
            val b = best ?: continue
            val idx = s.lowercase().indexOf(b)
            if (idx < 0) continue
            res.add(QA("Complète : " + s.substring(0, idx) + "_____" + s.substring(idx + b.length), s.substring(idx, idx + b.length)))
            used.add(s)
        }
        return res
    }

    private fun lev(x: String, y: String): Int {
        var prev = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1)
            cur[0] = i
            for (j in 1..y.length) {
                val cost = if (x[i - 1] == y[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[y.length]
    }

    /** 2 = juste, 1 = presque, 0 = faux. */
    fun grade(user: String, answer: String): Int {
        val u = norm(user).trim()
        val a = norm(answer).trim()
        if (u.isEmpty()) return 0
        if (u == a) return 2
        val aw = tokens(answer).map { stem(it) }.toSet()
        if (a.split(" ").size > 2 && aw.isNotEmpty()) {
            val uw = tokens(user).map { stem(it) }.toSet()
            val r = aw.count { uw.contains(it) }.toDouble() / aw.size
            return if (r >= 0.6) 2 else if (r >= 0.35) 1 else 0
        }
        val d = lev(u, a)
        return if (d <= (if (a.length <= 6) 1 else 2)) 2 else if (u.contains(a) || a.contains(u)) 1 else 0
    }

    fun check(lesson: String, mine: String): String {
        val key = keywords(lesson, 12)
        if (key.isEmpty()) return "Ajoute d'abord une leçon plus longue pour que je puisse comparer."
        val mk = tokens(mine).map { stem(it) }.toSet()
        val have = key.filter { mk.contains(stem(it)) }
        val miss = key.filter { !mk.contains(stem(it)) }
        val ss = sentences(lesson)
        val words = mine.trim().split(Regex("\\s+")).size
        var note = Math.round(have.size.toDouble() / key.size * 10.0).toInt()
        if (words < 8) note = minOf(note, 4)
        val level = if (note >= 9) "Excellent" else if (note >= 7) "Très bien" else if (note >= 5) "Correct mais incomplet" else if (note >= 3) "À retravailler" else "Il manque l'essentiel"
        val sb = StringBuilder("## Note : ").append(note).append("/10 · ").append(level).append("\n")
        sb.append("Tu as repris ").append(have.size).append(" idée(s) importante(s) sur ").append(key.size).append(", en ").append(words).append(" mots.\n\n")
        sb.append("| Idée importante | Verdict | Ce que dit la leçon |\n| --- | --- | --- |\n")
        for (k in key) {
            val s = ss.firstOrNull { norm(it).contains(norm(k)) }?.take(110) ?: ""
            sb.append("| ").append(k).append(" | ").append(if (have.contains(k)) "✅ présent" else "❌ absent").append(" | ").append(s.replace("|", "/")).append(" |\n")
        }
        if (have.isNotEmpty()) sb.append("\n## Ce qui est bien\nTu parles bien de : ").append(have.joinToString(", ")).append(".\n")
        if (miss.isNotEmpty()) {
            sb.append("\n## Ce qui manque\n")
            for (m in miss.take(5)) {
                val s = ss.firstOrNull { norm(it).contains(norm(m)) }
                if (s != null) sb.append("- **").append(m).append("** : ").append(s).append("\n")
            }
        } else {
            sb.append("\nBravo, tu as repris toutes les idées importantes !\n")
        }
        val defs = definitions(lesson).filter { d -> miss.any { m -> norm(d.second).contains(norm(m)) } }.take(3)
        if (defs.isNotEmpty()) {
            sb.append("\n## Définitions à retenir\n")
            for (d in defs) sb.append("- **").append(d.first).append("** : ").append(d.second).append("\n")
        }
        sb.append("\n## Pour progresser\n")
        if (words < 20) sb.append("- Écris plus de phrases : explique avec tes mots, pas seulement avec des mots clés.\n")
        if (miss.isNotEmpty()) sb.append("- Relis les phrases ci-dessus, puis réécris ta compréhension.\n")
        sb.append("- Ajoute un exemple concret pris dans ta vie.\n- Teste-toi dans l'onglet Évaluer.\n")
        val qs = cloze(lesson, 3)
        if (qs.isNotEmpty()) {
            sb.append("\n## Vérifie-toi\n")
            for (i in qs.indices) sb.append(i + 1).append(". ").append(qs[i].q).append("\n")
        }
        sb.append("\nVérification faite hors ligne : elle compare les mots importants, elle ne juge pas le sens comme une vraie IA.")
        return sb.toString()
    }

    fun complete(lesson: String, mine: String): String {
        val key = keywords(lesson, 12)
        val mk = tokens(mine).map { stem(it) }.toSet()
        val miss = key.filter { !mk.contains(stem(it)) }
        val ss = sentences(lesson)
        val sb = StringBuilder("## Ta compréhension complétée\n").append(mine.trim()).append("\n\n")
        val add = ArrayList<String>()
        for (m in miss.take(5)) {
            val s = ss.firstOrNull { norm(it).contains(norm(m)) }
            if (s != null && !add.contains(s)) add.add(s)
        }
        if (add.isEmpty()) sb.append("Rien d'important ne manque. Bravo !")
        else {
            sb.append("## À ajouter pour être complet\n")
            for (s in add) sb.append("- ").append(s).append("\n")
        }
        return sb.toString()
    }

    fun reply(q: String, lesson: String): String {
        val l = norm(q)
        if (Calc.looksMath(q)) {
            val r = Calc.solve(q)
            if (!r.startsWith("ERR")) return r
        }
        if (lesson.isBlank()) return "Je suis en mode hors ligne. Ajoute une leçon dans l'onglet Leçon : je pourrai la résumer, te poser des questions, créer des cartes, ou résoudre un calcul."
        if (l.contains("resum") || l.contains("expliq")) return explain(lesson)
        if (l.contains("mot") && l.contains("cle")) return "**Mots clés :** " + keywords(lesson, 10).joinToString(", ")
        if (l.contains("interroge") || l.contains("question")) {
            val qs = cloze(lesson, 3)
            if (qs.isNotEmpty()) return "Voici une question : " + qs[0].q + "\n\nVa dans l'onglet Évaluer pour t'entraîner et être corrigé."
        }
        if (l.contains("exemple")) {
            val ex = examples(lesson)
            return if (ex.isNotEmpty()) "Exemples trouvés dans ta leçon :\n- " + ex.take(3).joinToString("\n- ")
            else "Je ne trouve pas d'exemple dans ta leçon. En ligne, l'IA peut en inventer plusieurs."
        }
        if (l.contains("revis")) return "Méthode simple : 1) lis le résumé, 2) crée des cartes dans l'onglet Cartes, 3) fais l'évaluation, 4) refais les cartes demain. Répéter à des jours différents fixe la mémoire."
        val qk = tokens(q).map { stem(it) }.toSet()
        if (qk.isNotEmpty()) {
            val found = sentences(lesson).map { s -> Pair(s, tokens(s).map { stem(it) }.count { qk.contains(it) }) }
                .filter { it.second > 0 }.sortedByDescending { it.second }.take(2)
            if (found.isNotEmpty()) return "Dans ta leçon :\n- " + found.joinToString("\n- ") { it.first }
        }
        return "Je n'ai pas trouvé la réponse dans ta leçon. Essaie avec d'autres mots, ou connecte-toi à internet pour que l'IA en ligne réponde."
    }
}
