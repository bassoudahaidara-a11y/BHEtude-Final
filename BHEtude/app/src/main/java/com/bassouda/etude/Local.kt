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

    fun stem(w: String): String {
        val n = norm(w)
        return if (n.length > 4 && n.endsWith("s")) n.dropLast(1) else n
    }

    fun tokens(s: String): List<String> =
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
        for (s in summaryPro(t, 5)) sb.append("- ").append(s).append("\n")
        val kw = keywords(t, 8)
        if (kw.isNotEmpty()) sb.append("\n**Mots clés :** ").append(kw.joinToString(", ")).append("\n")
        return sb.toString()
    }

    private fun jacc(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val i = a.count { b.contains(it) }
        return i.toDouble() / (a.size + b.size - i)
    }

    private val CUES = listOf("en résumé", "en conclusion", "il faut retenir", "à retenir", "important", "essentiel", "principal",
        "définition", "donc", "ainsi", "par conséquent", "c'est pourquoi", "règle", "théorème", "formule", "propriété")

    private fun sscore(s: String, st: Stat, idx: Int, total: Int): Double {
        var sc = score(s, st)
        val l = norm(s)
        if (CUES.any { l.contains(norm(it)) }) sc *= 1.25
        if (idx == 0) sc *= 1.3 else if (idx < total / 10) sc *= 1.1
        if (idx == total - 1) sc *= 1.1
        if (DEF.containsMatchIn(s)) sc *= 1.2
        if (s.length < 40) sc *= 0.7
        if (s.length > 260) sc *= 0.8
        return sc
    }

    /** Résumé amélioré : phrases importantes (position, mots clés, définitions), sans répétition, dans l'ordre du texte. */
    fun summaryPro(t: String, n: Int): List<String> {
        val ss = sentences(t)
        if (ss.size <= n) return ss
        val st = stat(t)
        val sc = ss.indices.map { sscore(ss[it], st, it, ss.size) }
        val top = sc.maxOrNull() ?: 1.0
        val mx = if (top > 0.0) top else 1.0
        val stems = ss.map { s -> tokens(s).map { stem(it) }.toSet() }
        val chosen = ArrayList<Int>()
        val pool = ss.indices.toMutableList()
        while (chosen.size < n && pool.isNotEmpty()) {
            var best = pool[0]
            var bv = -1e9
            for (i in pool) {
                var red = 0.0
                for (j in chosen) red = maxOf(red, jacc(stems[i], stems[j]))
                val v = 0.75 * sc[i] / mx - 0.25 * red
                if (v > bv) { bv = v; best = i }
            }
            chosen.add(best)
            pool.remove(best)
        }
        return chosen.sorted().map { ss[it] }
    }

    private fun parts(t: String): List<String> {
        val lines = t.replace("\r", "").split("\n")
        val res = ArrayList<String>()
        val cur = StringBuilder()
        val headRe = Regex("^(chapitre|partie|section|[0-9]+[.)]|[IVX]+[.)])", RegexOption.IGNORE_CASE)
        for (ln in lines) {
            val s = ln.trim()
            val head = s.isNotEmpty() && s.length < 70 && !s.endsWith(".") && !s.endsWith(",") &&
                (s.startsWith("#") || headRe.containsMatchIn(s) || (s == s.uppercase() && s.any { it.isLetter() }))
            if (head && cur.length > 600) { res.add(cur.toString()); cur.setLength(0) }
            cur.append(ln).append("\n")
        }
        if (cur.isNotBlank()) res.add(cur.toString())
        val merged = ArrayList<String>()
        for (p in res) {
            if (merged.isNotEmpty() && p.length < 250) merged[merged.size - 1] = merged[merged.size - 1] + "\n" + p else merged.add(p)
        }
        var out: List<String> = merged
        if (out.size <= 1) {
            val ss = sentences(t)
            val n = ((ss.size + 9) / 10).coerceIn(1, 12)
            if (ss.size >= 8 && n > 1) {
                val size = (ss.size + n - 1) / n
                val g = ArrayList<String>()
                var i = 0
                while (i < ss.size) {
                    g.add(ss.subList(i, minOf(i + size, ss.size)).joinToString(" "))
                    i += size
                }
                out = g
            } else out = listOf(t)
        }
        if (out.size > 15) {
            val per = (out.size + 14) / 15
            out = out.chunked(per).map { it.joinToString("\n") }
        }
        return out
    }

    fun byParts(t: String): String {
        val ps = parts(t)
        val sb = StringBuilder("## Vue d'ensemble\n")
        for (s in summaryPro(t, 4)) sb.append("- ").append(s).append("\n")
        for (i in ps.indices) {
            val first = ps[i].trim().lines().firstOrNull() ?: ""
            val title = if (first.length in 3..70 && !first.endsWith(".")) first.trimStart('#', ' ') else keywords(ps[i], 3).joinToString(", ")
            sb.append("\n## Partie ").append(i + 1).append(" : ").append(title).append("\n")
            for (s in summaryPro(ps[i], 3)) sb.append("- ").append(s).append("\n")
        }
        return sb.toString()
    }

    /** 1 = court, 2 = moyen, 3 = détaillé, 4 = par parties. */
    fun summaryLevel(t: String, level: Int): String {
        return summaryByParts(t, if (level == 4) 2 else level)
    }

    private fun summaryLevelOld(t: String, level: Int): String {
        if (level == 4) return byParts(t)
        val n = if (level == 1) 3 else if (level == 2) 6 else 10
        val sb = StringBuilder()
        val main = summaryPro(t, 1)
        if (main.isNotEmpty()) sb.append("## Idée principale\n").append(main[0]).append("\n\n")
        sb.append("## Résumé").append(if (level == 1) " court" else if (level == 3) " détaillé" else "").append("\n")
        val sum = summaryPro(t, n)
        for (s in sum) sb.append("- ").append(s).append("\n")
        val kw = keywords(t, if (level == 1) 5 else 10)
        if (kw.isNotEmpty()) sb.append("\n**Mots clés :** ").append(kw.joinToString(", ")).append("\n")
        if (level >= 2) {
            val defs = definitions(t).take(5)
            if (defs.isNotEmpty()) {
                sb.append("\n## À retenir\n")
                for (d in defs) sb.append("- **").append(d.first).append("** : ").append(d.second).append("\n")
            }
            val nums = sentences(t).filter { Regex("\\b(1[0-9]{3}|20[0-9]{2})\\b|[0-9]+ ?%").containsMatchIn(it) }.take(4)
            if (nums.isNotEmpty()) {
                sb.append("\n## Dates et chiffres\n")
                for (s in nums) sb.append("- ").append(s).append("\n")
            }
        }
        val w0 = t.trim().split(Regex("\\s+")).size
        val w1 = sum.joinToString(" ").split(Regex("\\s+")).size
        sb.append("\nTexte de ").append(w0).append(" mots résumé en ").append(w1).append(" mots.")
        return sb.toString()
    }

    private fun partTitle(p: String): String {
        val first = p.trim().lines().firstOrNull()?.trim() ?: ""
        val head = first.length in 3..70 && !first.endsWith(".") && !first.endsWith(",") && first.split(" ").size <= 10
        val t = if (head) first.trimStart('#', ' ') else ""
        return if (t.isNotEmpty() && t.any { it.isLetter() }) t else keywords(p, 3).joinToString(", ")
    }

    /** Découpe en parties, mais garde la même part pour chaque partie : la fin de la leçon n'est jamais sacrifiée. */
    fun condenseBalanced(t: String, max: Int): String {
        if (t.length <= max) return t
        val ps = parts(t)
        if (ps.size <= 1) return condense(t, max)
        val per = max / ps.size
        val sb = StringBuilder()
        for (i in ps.indices) sb.append("[Partie ").append(i + 1).append("]\n").append(condense(ps[i], per)).append("\n\n")
        return sb.toString()
    }

    /** Résumé de CHAQUE partie, puis un résumé général en bas. level : 1 court, 2 moyen, 3 détaillé. */
    fun summaryByParts(t: String, level: Int): String {
        val ps = parts(t)
        val sb = StringBuilder()
        val perPart = if (level == 1) 1 else if (level == 2) 2 else 4
        if (ps.size > 1) {
            sb.append("## 📚 Résumé partie par partie\n")
            for (i in ps.indices) {
                val n = sentences(ps[i]).size
                sb.append("\n### Partie ").append(i + 1).append(" : ").append(partTitle(ps[i])).append("\n")
                val k = minOf(perPart + (if (n > 12) 1 else 0), maxOf(1, n))
                for (s in summaryPro(ps[i], k)) sb.append("- ").append(s).append("\n")
                if (level >= 2) {
                    val kw = keywords(ps[i], 4)
                    if (kw.isNotEmpty()) sb.append("**Mots clés :** ").append(kw.joinToString(", ")).append("\n")
                }
            }
            sb.append("\n")
        }
        sb.append("## 🧭 Résumé général\n")
        val all = sentences(t)
        val target = maxOf(if (level == 1) 3 else if (level == 2) 5 else 8, minOf(ps.size, 8))
        val picked = LinkedHashSet<String>()
        if (ps.size > 1) for (p in ps) {
            val b = summaryPro(p, 1)
            if (b.isNotEmpty()) picked.add(b[0])
        }
        for (s in summaryPro(t, target * 2)) {
            if (picked.size >= target) break
            picked.add(s)
        }
        for (s in picked.sortedBy { all.indexOf(it) }) sb.append("- ").append(s).append("\n")
        val kw = keywords(t, if (level == 1) 5 else 10)
        if (kw.isNotEmpty()) sb.append("\n**Mots clés de la leçon :** ").append(kw.joinToString(", ")).append("\n")
        if (level >= 2) {
            val defs = definitions(t).take(5)
            if (defs.isNotEmpty()) {
                sb.append("\n## À retenir\n")
                for (d in defs) sb.append("- **").append(d.first).append("** : ").append(d.second).append("\n")
            }
            val nums = sentences(t).filter { Regex("\\b(1[0-9]{3}|20[0-9]{2})\\b|[0-9]+ ?%").containsMatchIn(it) }.take(4)
            if (nums.isNotEmpty()) {
                sb.append("\n## Dates et chiffres\n")
                for (s in nums) sb.append("- ").append(s).append("\n")
            }
        }
        val w0 = t.trim().split(Regex("\\s+")).size
        sb.append("\nLeçon de ").append(w0).append(" mots, résumée en ").append(ps.size).append(" partie(s).")
        return sb.toString()
    }

    /** Explication de CHAQUE partie, puis une explication générale. */
    fun explainByParts(t: String): String {
        val ps = parts(t)
        val sb = StringBuilder("## 📖 Explication partie par partie\n")
        for (i in ps.indices) {
            val p = ps[i]
            if (ps.size > 1) sb.append("\n### Partie ").append(i + 1).append(" : ").append(partTitle(p)).append("\n")
            val key = summaryPro(p, 3)
            if (key.isNotEmpty()) sb.append("**L'idée :** ").append(key[0]).append("\n")
            val defs = definitions(p).take(3)
            if (defs.isNotEmpty()) {
                sb.append("**À comprendre :**\n")
                for (d in defs) sb.append("- **").append(d.first).append("** : ").append(d.second).append("\n")
            } else if (key.size > 1) {
                sb.append("**À comprendre :**\n")
                for (s in key.drop(1)) sb.append("- ").append(s).append("\n")
            }
            val ex = examples(p).take(2)
            if (ex.isNotEmpty()) {
                sb.append("**Exemple de la leçon :**\n")
                for (e in ex) sb.append("- ").append(e).append("\n")
            }
            val kw = keywords(p, 4)
            if (kw.isNotEmpty()) sb.append("**À retenir :** ").append(kw.joinToString(", ")).append("\n")
        }
        sb.append("\n## 🧭 Explication générale\n")
        val main = summaryPro(t, 1)
        if (main.isNotEmpty()) sb.append("**Idée principale :** ").append(main[0]).append("\n")
        if (ps.size > 1) sb.append("**Le fil de la leçon :** ").append(ps.joinToString(" → ") { partTitle(it) }).append("\n")
        val kw = keywords(t, 8)
        if (kw.isNotEmpty()) sb.append("**Mots clés :** ").append(kw.joinToString(", ")).append("\n")
        sb.append("\nExplication faite hors ligne par le moteur BH, à partir de ton texte. En ligne, l'IA ajoute des analogies et des exemples inventés.")
        return sb.toString()
    }

    /** Exemples de CHAQUE partie, puis les exemples à retenir. */
    fun examplesByParts(t: String): String {
        val ps = parts(t)
        val sb = StringBuilder("## 💡 Exemples partie par partie\n")
        val best = ArrayList<String>()
        for (i in ps.indices) {
            val p = ps[i]
            if (ps.size > 1) sb.append("\n### Partie ").append(i + 1).append(" : ").append(partTitle(p)).append("\n")
            val ex = examples(p).take(3)
            val fo = formulas(p).take(2)
            if (ex.isNotEmpty()) for (e in ex) { sb.append("- ").append(e).append("\n"); best.add(e) }
            if (fo.isNotEmpty()) {
                sb.append("**Formules et calculs :**\n")
                for (f in fo) { sb.append("- ").append(f).append("\n"); best.add(f) }
            }
            if (ex.isEmpty() && fo.isEmpty()) {
                val q = cloze(p, 1)
                sb.append("Pas d'exemple écrit dans cette partie. Pour t'entraîner : ")
                if (q.isNotEmpty()) sb.append(q[0].q) else sb.append("explique cette partie avec tes mots.")
                sb.append("\n")
            }
        }
        sb.append("\n## 🧭 Exemples à retenir\n")
        if (best.isEmpty()) sb.append("Ta leçon ne contient pas d'exemple écrit. Connecte-toi à internet : l'IA inventera des exemples concrets pour chaque partie.\n")
        else for (e in best.take(3)) sb.append("- ").append(e).append("\n")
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
        "resume", "resume2", "resume4" -> summaryByParts(t, 2)
        "resume1" -> summaryByParts(t, 1)
        "resume3" -> summaryByParts(t, 3)
        "explique" -> explainByParts(t)
        "exemples" -> examplesByParts(t)
        "fiche" -> fiche(t)
        else -> explainByParts(t)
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
        val learned = KB.taught(q)
        if (learned != null) return "## Réponse apprise\n" + learned
        val kbOn = KB.count() > 0
        if (Calc.looksMath(q)) {
            val r = Calc.solve(q)
            if (!r.startsWith("ERR")) return r
        }
        if (lesson.isBlank() && kbOn) return KB.answer(q)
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
        if (kbOn) return KB.answer(q)
        return "Je n'ai pas trouvé la réponse dans ta leçon. Essaie avec d'autres mots, ou connecte-toi à internet pour que l'IA en ligne réponde."
    }
}
