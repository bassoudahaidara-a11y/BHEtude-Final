package com.bassouda.etude

import java.math.BigInteger

/** Mathématiques avancées hors ligne : calcul exact, dérivées, primitives, limites, systèmes, statistiques, matrices… */
object Adv {
    private const val D = "\$\$"
    private val NUM = Regex("-?\\d+(?:[.,]\\d+)?")
    private const val P = "(\\d+(?:[.,]\\d+)?)"

    const val HELP = "## Ce que je sais faire sans internet\n" +
        "- **Calcul exact** : `3/4+5/6`, `2^10`, `sqrt(144)`\n" +
        "- **Équations** : `2x+3=7`, `x^2-5x+6=0`, `x^3-6x^2+11x-6=0`, `sin(x)=0.5`\n" +
        "- **Inéquations** : `x^2-4>0`\n" +
        "- **Systèmes** : `x+y=5; x-y=1`\n" +
        "- **Dérivée** : `dérive x^3*sin(x)`, `dérivée seconde de x^4`\n" +
        "- **Primitive et intégrale** : `primitive de 3x^2+2`, `intègre x^2 de 0 à 3`\n" +
        "- **Limite** : `limite de (x^2-1)/(x-1) quand x tend vers 1`\n" +
        "- **Factoriser, développer** : `factorise x^2-5x+6`, `développe (x+1)^3`\n" +
        "- **Statistiques** : `moyenne 12 15 9 18` (nombres séparés par des espaces)\n" +
        "- **Nombres** : `5!`, `C(10,3)`, `pgcd(12,18)`, `décompose 360`, `255 en binaire`\n" +
        "- **Pourcentages** : `20% de 150`, `80 remise de 15%`\n" +
        "- **Matrices** : `déterminant [[1,2],[3,4]]`, `inverse [[2,1],[1,1]]`\n" +
        "- **Courbes** : écris une fonction puis touche 📈 Tracer"

    fun parse(s: String): E = Ex(Calc.prep(s)).parse()

    fun stripF(s: String): String =
        s.trim().replace(Regex("^(?:f|g|h|y)\\s*(?:\\(\\s*x\\s*\\))?\\s*=\\s*", RegexOption.IGNORE_CASE), "")

    private val GRAPH = Regex("^(?:trace|tracer|courbe|graphe|graphique|plot|dessine|dessiner)\\s*(?:la courbe de|la courbe|le graphe de|le graphique de|la fonction|de)?\\s*(.+)\$", RegexOption.IGNORE_CASE)

    fun graphExprs(raw: String): List<String>? {
        val m = GRAPH.find(raw.trim()) ?: return null
        val l = m.groupValues[1].split(";").map { stripF(it) }.filter { it.isNotBlank() }
        return if (l.isEmpty()) null else l
    }

    private val CMD = Regex("^\\s*(?:dérive|derive|dérivée|derivee|dérivation|differencie|différencie|d/dx|primitive|intègre|integre|intégrale|integrale|∫|limite|lim|factorise|factoriser|factorisation|développe|developpe|développer|developper|simplifie|simplifier|réduis|reduis|trace|tracer|courbe|graphe|moyenne|médiane|mediane|variance|écart|ecart|statistique|stats|décompose|decompose|pgcd|ppcm|diviseurs|déterminant|determinant|inverse|transpos)", RegexOption.IGNORE_CASE)

    fun isCommand(q: String): Boolean = CMD.containsMatchIn(q) || q.contains("[[") ||
        Regex("\\d\\s*!").containsMatchIn(q) || Regex("\\d\\s*%").containsMatchIn(q) ||
        Regex("\\b[ca]\\s*\\(\\s*\\d+\\s*[,;]\\s*\\d+\\s*\\)").containsMatchIn(q)

    /** Texte Markdown, « ERR … » si erreur, ou null si ce n'est pas une commande avancée. */
    fun solve(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        val l = t.lowercase()
        try {
            if (graphExprs(t) != null) return "ERR Pour tracer une courbe, ouvre ☰ Menu > Calculatrice, écris ta fonction puis touche 📈 Tracer."
            return stats(l) ?: numberTheory(l) ?: percent(l) ?: matrix(l) ?: calculus(l) ?: system(l) ?: inequality(l) ?: exact(l)
        } catch (e: Exception) {
            return "ERR " + (e.message ?: "calcul impossible")
        }
    }

    private fun dbl(s: String): Double = s.replace(',', '.').toDouble()

    // ---------- calcul exact ----------
    private fun exact(l: String): String? {
        val s = Calc.prep(l)
        if (!Regex("[+*/^()-]").containsMatchIn(s)) return null
        val v: Frac = try {
            Cas.exactVal(Ex(s).parse()) ?: return null
        } catch (e: Exception) {
            return null
        }
        return "## Résultat exact\n`" + s + "` = **" + v.toString() + "**" + (if (!v.isInt()) "  ≈ " + Calc.fmt(v.toDouble()) else "")
    }

    // ---------- statistiques ----------
    private fun median(l: List<Double>): Double {
        if (l.isEmpty()) return Double.NaN
        val n = l.size
        return if (n % 2 == 1) l[n / 2] else (l[n / 2 - 1] + l[n / 2]) / 2
    }

    private fun stats(l: String): String? {
        if (!Regex("^(moyenne|médiane|mediane|mode|variance|écart|ecart|statistique|statistiques|stats)").containsMatchIn(l)) return null
        val xs = NUM.findAll(l).map { dbl(it.value) }.toList()
        if (xs.size < 2) return "ERR Donne au moins deux nombres, séparés par des espaces ou des points-virgules."
        val n = xs.size
        val s = xs.sorted()
        var sum = 0.0
        for (v in xs) sum += v
        val mean = sum / n
        var ss = 0.0
        for (v in xs) ss += (v - mean) * (v - mean)
        val counts = HashMap<Double, Int>()
        for (v in xs) counts[v] = (counts[v] ?: 0) + 1
        val maxC = counts.values.maxOrNull() ?: 1
        val modes = counts.filter { it.value == maxC }.keys.sorted()
        val q1 = median(s.subList(0, n / 2))
        val q3 = median(s.subList(if (n % 2 == 1) n / 2 + 1 else n / 2, n))
        val sb = StringBuilder("## Statistiques\n| Indicateur | Valeur |\n| --- | --- |\n")
        sb.append("| Effectif | ").append(n).append(" |\n")
        sb.append("| Somme | ").append(Calc.fmt(sum)).append(" |\n")
        sb.append("| Moyenne | ").append(Calc.fmt(mean)).append(" |\n")
        sb.append("| Médiane | ").append(Calc.fmt(median(s))).append(" |\n")
        sb.append("| Mode | ").append(if (maxC == 1) "aucun (toutes les valeurs sont différentes)" else modes.joinToString(", ") { Calc.fmt(it) }).append(" |\n")
        sb.append("| Minimum | ").append(Calc.fmt(s[0])).append(" |\n")
        sb.append("| Maximum | ").append(Calc.fmt(s[n - 1])).append(" |\n")
        sb.append("| Étendue | ").append(Calc.fmt(s[n - 1] - s[0])).append(" |\n")
        if (!q1.isNaN() && !q3.isNaN()) sb.append("| Q1 ; Q3 | ").append(Calc.fmt(q1)).append(" ; ").append(Calc.fmt(q3)).append(" |\n")
        sb.append("| Variance (population) | ").append(Calc.fmt(ss / n)).append(" |\n")
        sb.append("| Écart-type (population) | ").append(Calc.fmt(Math.sqrt(ss / n))).append(" |\n")
        if (n > 1) sb.append("| Écart-type (échantillon) | ").append(Calc.fmt(Math.sqrt(ss / (n - 1)))).append(" |\n")
        return sb.toString()
    }

    // ---------- nombres ----------
    private fun big(s: String): String =
        if (s.length <= 40) s else s.substring(0, 1) + "," + s.substring(1, 8) + " × 10^" + (s.length - 1) + "  (" + s.length + " chiffres)"

    private fun numberTheory(l: String): String? {
        val t = l.trim()
        val fm = Regex("^(?:calcule\\s*)?(\\d{1,4})\\s*!\$").find(t)
        if (fm != null) {
            var r = BigInteger.ONE
            for (i in 2..fm.groupValues[1].toInt()) r = r.multiply(BigInteger.valueOf(i.toLong()))
            return "## Factorielle\n" + fm.groupValues[1] + "! = **" + big(r.toString()) + "**"
        }
        val cm = Regex("^(?:calcule\\s*)?(c|comb|combinaison|binomial|a|arrangement)\\s*\\(\\s*(\\d+)\\s*[,;]\\s*(\\d+)\\s*\\)\$").find(t)
        if (cm != null) {
            val n = cm.groupValues[2].toInt()
            val k = cm.groupValues[3].toInt()
            if (k > n || n > 2000) return "ERR Il faut k ≤ n (et n ≤ 2000)."
            val isComb = cm.groupValues[1].startsWith("c") || cm.groupValues[1] == "binomial"
            var r = BigInteger.ONE
            if (isComb) {
                val kk = minOf(k, n - k)
                for (i in 0 until kk) r = r.multiply(BigInteger.valueOf((n - i).toLong())).divide(BigInteger.valueOf((i + 1).toLong()))
                return "## Combinaison\nC(" + n + ", " + k + ") = **" + big(r.toString()) + "**\n\n(Nombre de façons de choisir " + k + " éléments parmi " + n + ", sans tenir compte de l'ordre.)"
            }
            for (i in 0 until k) r = r.multiply(BigInteger.valueOf((n - i).toLong()))
            return "## Arrangement\nA(" + n + ", " + k + ") = **" + big(r.toString()) + "**\n\n(Nombre de façons de choisir " + k + " éléments parmi " + n + " en tenant compte de l'ordre.)"
        }
        val pm = Regex("^(?:calcule\\s*)?(?:le\\s+)?(pgcd|ppcm)\\s*(?:de|\\()?\\s*(\\d+)\\s*(?:,|;|et)\\s*(\\d+)\\s*\\)?\$").find(t)
        if (pm != null) {
            val a = BigInteger(pm.groupValues[2])
            val b = BigInteger(pm.groupValues[3])
            val g = a.gcd(b)
            if (g.signum() == 0) return "ERR Les deux nombres sont nuls."
            return if (pm.groupValues[1] == "pgcd") "## PGCD\nPGCD(" + a + ", " + b + ") = **" + g + "**"
            else "## PPCM\nPPCM(" + a + ", " + b + ") = **" + a.multiply(b).divide(g) + "**  (car PPCM × PGCD = " + a + " × " + b + ")"
        }
        val dm = Regex("^(?:décompose|decompose|factorise|factoriser|factorisation de)\\s*(?:en facteurs premiers\\s*)?(?:le nombre\\s*)?(\\d+)\$").find(t)
        if (dm != null) {
            var n = dm.groupValues[1].toLong()
            if (n < 2 || n > 1000000000000L) return "ERR Donne un entier entre 2 et 10^12."
            val orig = n
            val parts = ArrayList<String>()
            var p = 2L
            while (p * p <= n) {
                var m = 0
                while (n % p == 0L) { n /= p; m++ }
                if (m > 0) parts.add(if (m == 1) p.toString() else p.toString() + "^" + m)
                p += if (p == 2L) 1 else 2
            }
            if (n > 1) parts.add(n.toString())
            return "## Décomposition en facteurs premiers\n" + orig + " = **" + parts.joinToString(" × ") + "**" + (if (parts.size == 1 && !parts[0].contains("^")) "\n\n" + orig + " est un nombre premier." else "")
        }
        val vm = Regex("^(?:liste des\\s*)?diviseurs?\\s*(?:de\\s*)?(\\d+)\$").find(t)
        if (vm != null) {
            val n = vm.groupValues[1].toLong()
            if (n < 1 || n > 1000000000L) return "ERR Donne un entier entre 1 et 10^9."
            val ds = ArrayList<Long>()
            var i = 1L
            while (i * i <= n) { if (n % i == 0L) { ds.add(i); if (i != n / i) ds.add(n / i) }; i++ }
            return "## Diviseurs de " + n + "\n" + ds.sorted().joinToString(", ") + "\n\n(" + ds.size + " diviseurs)"
        }
        if (t.contains("premier") && !t.contains("décompose") && !t.contains("decompose")) {
            val nm = Regex("(\\d+)").find(t)
            if (nm != null) {
                val b = BigInteger(nm.groupValues[1])
                if (b.compareTo(BigInteger.valueOf(2)) < 0) return "## Nombre premier ?\n" + b + " n'est pas premier."
                if (b.isProbablePrime(40)) return "## Nombre premier ?\n**" + b + " est un nombre premier** ✅"
                var dvs = BigInteger.valueOf(2)
                while (dvs.multiply(dvs) <= b && b.mod(dvs).signum() != 0) dvs = dvs.add(BigInteger.ONE)
                return "## Nombre premier ?\n**" + b + " n'est pas premier** ❌ : il est divisible par " + dvs + "."
            }
        }
        val bm = Regex("^(\\d+)\\s*(?:en|vers)\\s*(binaire|hexadécimal|hexadecimal|octal)\$").find(t)
        if (bm != null) {
            val n = BigInteger(bm.groupValues[1])
            val radix = if (bm.groupValues[2] == "binaire") 2 else if (bm.groupValues[2] == "octal") 8 else 16
            return "## Changement de base\n" + n + " (décimal) = **" + n.toString(radix).uppercase() + "** (base " + radix + ")"
        }
        val bd = Regex("^(binaire|hexadécimal|hexadecimal|octal)\\s*([0-9a-f]+)\\s*en\\s*(?:décimal|decimal)\$").find(t)
        if (bd != null) {
            val radix = if (bd.groupValues[1] == "binaire") 2 else if (bd.groupValues[1] == "octal") 8 else 16
            val v = BigInteger(bd.groupValues[2], radix)
            return "## Changement de base\n" + bd.groupValues[2].uppercase() + " (base " + radix + ") = **" + v + "** (décimal)"
        }
        val mm = Regex("^(\\d+)\\s*(?:mod|modulo)\\s*(\\d+)\$").find(t)
        if (mm != null) {
            val a = BigInteger(mm.groupValues[1])
            val b = BigInteger(mm.groupValues[2])
            if (b.signum() == 0) return "ERR Division par zéro."
            return "## Modulo\n" + a + " = " + b + " × " + a.divide(b) + " + " + a.mod(b) + "\n\nReste : **" + a.mod(b) + "**"
        }
        return null
    }

    // ---------- pourcentages ----------
    private fun percent(l: String): String? {
        val m1 = Regex(P + "\\s*%\\s*(?:de|d')\\s*" + P).find(l)
        if (m1 != null) {
            val p = dbl(m1.groupValues[1])
            val x = dbl(m1.groupValues[2])
            return "## Pourcentage\n" + Calc.fmt(p) + " % de " + Calc.fmt(x) + " = " + Calc.fmt(x) + " × " + Calc.fmt(p) + " ÷ 100 = **" + Calc.fmt(x * p / 100) + "**"
        }
        val up = "augmenté|augmente|augmenter|augmentation|hausse|majoré|majoration"
        val dn = "diminué|diminue|diminuer|diminution|baisse|remise|réduction|reduction|rabais|solde"
        for (kind in 0..1) {
            val words = if (kind == 0) up else dn
            var x: Double? = null
            var p: Double? = null
            val a = Regex(P + "\\s*(?:" + words + ")\\s*(?:de|d')?\\s*" + P + "\\s*%").find(l)
            val b = Regex("(?:" + words + ")\\s*(?:de|d')?\\s*" + P + "\\s*%\\s*(?:sur|de|à|d')?\\s*" + P).find(l)
            if (a != null) { x = dbl(a.groupValues[1]); p = dbl(a.groupValues[2]) }
            else if (b != null) { p = dbl(b.groupValues[1]); x = dbl(b.groupValues[2]) }
            if (x != null && p != null) {
                val k = if (kind == 0) 1 + p / 100 else 1 - p / 100
                val change = x * p / 100
                return "## " + (if (kind == 0) "Augmentation" else "Diminution") + " de " + Calc.fmt(p) + " %\n" +
                    "- Variation : " + Calc.fmt(x) + " × " + Calc.fmt(p) + " ÷ 100 = " + Calc.fmt(change) + "\n" +
                    "- Coefficient multiplicateur : " + Calc.fmt(k) + "\n" +
                    "- **Nouvelle valeur : " + Calc.fmt(x) + " × " + Calc.fmt(k) + " = " + Calc.fmt(x * k) + "**"
            }
        }
        if (l.contains("quel pourcentage") || l.contains("pourcentage de")) {
            val ns = NUM.findAll(l).map { dbl(it.value) }.toList()
            if (ns.size == 2 && ns[1] != 0.0) return "## Pourcentage\n" + Calc.fmt(ns[0]) + " ÷ " + Calc.fmt(ns[1]) + " × 100 = **" + Calc.fmt(ns[0] / ns[1] * 100) + " %**"
        }
        return null
    }

    // ---------- matrices ----------
    private fun parseMatrix(l: String): List<List<Frac>>? {
        val rows = Regex("\\[([^\\[\\]]+)\\]").findAll(l).map { it.groupValues[1] }.toList()
        if (rows.isEmpty()) return null
        val out = ArrayList<List<Frac>>()
        for (r in rows) {
            val cells = r.split(Regex("[,;\\s]+")).filter { it.isNotBlank() }.map { Frac.parse(it) ?: throw Exception("« " + it + " » n'est pas un nombre") }
            out.add(cells)
        }
        val w = out[0].size
        if (out.any { it.size != w }) throw Exception("toutes les lignes doivent avoir le même nombre de nombres")
        return out
    }

    private fun det(m: List<List<Frac>>): Frac {
        val n = m.size
        if (n == 1) return m[0][0]
        if (n == 2) return m[0][0] * m[1][1] - m[0][1] * m[1][0]
        var s = Frac.ZERO
        for (j in 0 until n) {
            val minor = ArrayList<List<Frac>>()
            for (i in 1 until n) {
                val row = ArrayList<Frac>()
                for (k in 0 until n) if (k != j) row.add(m[i][k])
                minor.add(row)
            }
            val t = m[0][j] * det(minor)
            s = if (j % 2 == 0) s + t else s - t
        }
        return s
    }

    private fun inverse(m: List<List<Frac>>): List<List<Frac>>? {
        val n = m.size
        val a = Array(n) { i -> Array(2 * n) { j -> if (j < n) m[i][j] else if (j - n == i) Frac.ONE else Frac.ZERO } }
        for (c in 0 until n) {
            var p = -1
            for (r in c until n) if (p < 0 && !a[r][c].isZero()) p = r
            if (p < 0) return null
            val tmp = a[c]
            a[c] = a[p]
            a[p] = tmp
            val pv = a[c][c]
            for (j in 0 until 2 * n) a[c][j] = a[c][j] / pv
            for (r in 0 until n) {
                if (r != c && !a[r][c].isZero()) {
                    val f = a[r][c]
                    for (j in 0 until 2 * n) a[r][j] = a[r][j] - f * a[c][j]
                }
            }
        }
        return List(n) { i -> List(n) { j -> a[i][n + j] } }
    }

    private fun table(m: List<List<Frac>>): String {
        val sb = StringBuilder()
        for (i in m.indices) {
            sb.append("| ").append(m[i].joinToString(" | ") { it.toString() }).append(" |\n")
            if (i == 0) sb.append("|").append(" --- |".repeat(m[0].size)).append("\n")
        }
        return sb.toString()
    }

    private fun matrix(l: String): String? {
        if (!l.contains("[[")) return null
        val wantDet = Regex("d[ée]terminant|\\bdet\\b").containsMatchIn(l)
        val wantInv = l.contains("inverse") || l.contains("inversion")
        val wantT = l.contains("transpos")
        if (!wantDet && !wantInv && !wantT) return null
        val m = parseMatrix(l) ?: return null
        val sq = m.size == m[0].size
        val sb = StringBuilder("## Matrice\n").append(table(m)).append("\n")
        if (wantDet) {
            if (!sq || m.size > 5) throw Exception("le déterminant demande une matrice carrée (5×5 maximum)")
            sb.append("**Déterminant = ").append(det(m).toString()).append("**\n\n")
        }
        if (wantInv) {
            if (!sq || m.size > 8) throw Exception("l'inverse demande une matrice carrée")
            val inv = inverse(m)
            if (inv == null) sb.append("Déterminant nul : la matrice n'est pas inversible.\n")
            else sb.append("Matrice inverse :\n").append(table(inv))
        }
        if (wantT) {
            val t = List(m[0].size) { j -> List(m.size) { i -> m[i][j] } }
            sb.append("Transposée :\n").append(table(t))
        }
        return sb.toString()
    }

    // ---------- analyse ----------
    private fun calculus(l: String): String? {
        val dm = Regex("^(?:dérive|derive|dérivée|derivee|dérivation|différencie|differencie)\\s*(seconde\\s*)?(?:de\\s+|la fonction\\s+)?(.+)\$").find(l)
        if (dm != null) return derivative(stripF(dm.groupValues[2]), dm.groupValues[1].isNotBlank())
        val dx = Regex("^d/dx\\s*(.+)\$").find(l)
        if (dx != null) return derivative(stripF(dx.groupValues[1]), false)
        val im = Regex("^(?:primitive|intègre|integre|intégrale|integrale|calcule l'intégrale|∫)\\s*(?:de\\s+)?(.+)\$").find(l)
        if (im != null) return integral(im.groupValues[1])
        val lm = Regex("^(?:limite|lim)\\s*(?:de\\s+)?(.+?)\\s*(?:quand|lorsque|en|pour)\\s*x\\s*(?:tend vers|→|->|=)\\s*(.+)\$").find(l)
        if (lm != null) return limit(stripF(lm.groupValues[1]), lm.groupValues[2])
        val fm = Regex("^(?:factorise|factoriser|factorisation de|factorisation)\\s*(?:de\\s+)?(.+)\$").find(l)
        if (fm != null) return factor(fm.groupValues[1])
        val em = Regex("^(?:développe|developpe|développer|developper)\\s*(?:de\\s+)?(.+)\$").find(l)
        if (em != null) return expand(em.groupValues[1])
        val sm = Regex("^(?:simplifie|simplifier|réduis|reduis|réduire)\\s*(?:de\\s+)?(.+)\$").find(l)
        if (sm != null) return simplify(sm.groupValues[1])
        return null
    }

    private fun variation(f1: E): String {
        val g: (Double) -> Double = { x -> Cas.evx(f1, x) }
        val rs = Cas.rootsAuto(g)
        if (rs.size > 8) return ""
        val sb = StringBuilder("\n## Variations\n")
        if (rs.isEmpty()) sb.append("f' ne s'annule pas (entre −50 et 50).\n")
        else sb.append("f' s'annule en : ").append(rs.joinToString(" ; ") { "x = " + Calc.fmt(it) }).append("\n")
        val bounds = ArrayList<Double>()
        bounds.add(Double.NEGATIVE_INFINITY)
        bounds.addAll(rs)
        bounds.add(Double.POSITIVE_INFINITY)
        for (i in 0 until bounds.size - 1) {
            val v = try { g(Cas.testPoint(bounds[i], bounds[i + 1])) } catch (e: Exception) { Double.NaN }
            if (v.isNaN()) continue
            sb.append("- f ").append(if (v > 0) "croît" else "décroît").append(" sur ").append(Cas.interval(bounds[i], bounds[i + 1])).append("\n")
        }
        return sb.toString()
    }

    private fun derivative(body: String, second: Boolean): String {
        val e = Cas.simp(parse(body))
        val f1 = Cas.d(e, "x")
        val sb = StringBuilder("## Dérivée\n")
        sb.append(D).append("f(x) = ").append(Cas.tex(e)).append(D).append("\n")
        val rules = Cas.rules(e)
        if (rules.isNotEmpty()) {
            sb.append("Règles utilisées :\n")
            for (r in rules) sb.append("- ").append(r).append("\n")
        }
        sb.append(D).append("f'(x) = ").append(Cas.tex(f1)).append(D).append("\n")
        if (second) {
            val f2 = Cas.d(f1, "x")
            sb.append(D).append("f''(x) = ").append(Cas.tex(f2)).append(D).append("\n")
        }
        sb.append(variation(f1))
        return sb.toString()
    }

    private fun integral(body0: String): String {
        var body = body0.trim().removeSuffix("dx").trim()
        var lo: String? = null
        var hi: String? = null
        val bm = Regex("^(.+?)\\s+(?:de|entre|from)\\s+(\\S+)\\s+(?:à|a|et|to)\\s+(\\S+)\$").find(body)
        if (bm != null) {
            body = bm.groupValues[1].trim().removeSuffix("dx").trim()
            lo = bm.groupValues[2]
            hi = bm.groupValues[3]
        }
        val e = Cas.simp(parse(stripF(body)))
        val prim = Cas.integ(e)
        val sb = StringBuilder()
        if (lo == null || hi == null) {
            if (prim == null) return "ERR Je ne sais pas encore trouver cette primitive (je sais : polynômes, puissances, sin, cos, tan, exp, ln, racines, 1/(ax+b)). Avec des bornes (« de 0 à 3 ») je calcule une valeur approchée."
            sb.append("## Primitive\n").append(D).append("\\int ").append(Cas.tex(e)).append("\\,dx = ").append(Cas.tex(prim)).append(" + C").append(D)
            return sb.toString()
        }
        val a = Cas.ev(parse(lo), emptyMap())
        val b = Cas.ev(parse(hi), emptyMap())
        sb.append("## Intégrale\n")
        sb.append(D).append("\\int_{").append(lo).append("}^{").append(hi).append("} ").append(Cas.tex(e)).append("\\,dx").append(D).append("\n")
        val poly = Poly.fromE(e)
        val fa = Frac.parse(lo)
        val fb = Frac.parse(hi)
        if (poly != null && fa != null && fb != null) {
            val pp = poly.integ()
            val v = pp.eval(fb) - pp.eval(fa)
            sb.append("Primitive : ").append(D).append("F(x) = ").append(Cas.tex(pp.toE())).append(D).append("\n")
            sb.append("**Valeur exacte : ").append(v.toString()).append("**").append(if (v.isInt()) "" else "  ≈ " + Calc.fmt(v.toDouble()))
            return sb.toString()
        }
        if (prim != null) {
            val v = Cas.ev(prim, mapOf("x" to b)) - Cas.ev(prim, mapOf("x" to a))
            sb.append("Primitive : ").append(D).append("F(x) = ").append(Cas.tex(prim)).append(D).append("\n")
            sb.append("**Valeur : F(").append(hi).append(") − F(").append(lo).append(") ≈ ").append(Calc.fmt(v)).append("**")
            return sb.toString()
        }
        val n = 2000
        val h = (b - a) / n
        var s = Cas.evx(e, a) + Cas.evx(e, b)
        for (i in 1 until n) s += Cas.evx(e, a + i * h) * (if (i % 2 == 1) 4 else 2)
        sb.append("Pas de primitive simple : valeur approchée par la méthode de Simpson.\n**Valeur ≈ ").append(Calc.fmt(s * h / 3)).append("**")
        return sb.toString()
    }

    private fun snap(v: Double): String {
        val f = Frac.approx(v, 1000) ?: return Calc.fmt(v)
        return if (f.isInt()) f.toString() else f.toString() + " ≈ " + Calc.fmt(v)
    }

    private fun lim(vals: List<Double>): String? {
        val a = vals[vals.size - 2]
        val b = vals[vals.size - 1]
        if (a.isNaN() || b.isNaN()) return null
        if (Math.abs(b) > 1e7 && Math.abs(b) > Math.abs(a) * 1.5) return if (b > 0) "+∞" else "−∞"
        if (Math.abs(b - a) < 1e-3 * (1 + Math.abs(b))) return snap(b)
        if (b - a > 1 && a > vals[0]) return "+∞"
        if (a - b > 1 && a < vals[0]) return "−∞"
        return null
    }

    private fun limit(body: String, tgt0: String): String {
        val e = parse(body)
        val t = tgt0.trim().lowercase()
        val f: (Double) -> Double = { x -> try { Cas.evx(e, x) } catch (ex: Exception) { Double.NaN } }
        val sb = StringBuilder("## Limite\n")
        if (t.contains("inf") || t.contains("∞")) {
            val pos = !(t.startsWith("-") || t.startsWith("−"))
            val xs = doubleArrayOf(1e3, 1e5, 1e7)
            val r = lim(xs.map { f(if (pos) it else -it) }) ?: "pas de limite évidente (la fonction oscille ou n'est pas définie)"
            sb.append(D).append("\\lim_{x \\to ").append(if (pos) "+" else "-").append("\\infty} f(x) = ").append(r).append(D)
            return sb.toString()
        }
        val a = Cas.ev(parse(t), emptyMap())
        val hs = doubleArrayOf(1e-3, 1e-5, 1e-7)
        val left = lim(hs.map { f(a - it) })
        val right = lim(hs.map { f(a + it) })
        val atA = f(a)
        if (left != null && left == right) {
            sb.append(D).append("\\lim_{x \\to ").append(Calc.fmt(a)).append("} f(x) = ").append(left).append(D)
            return sb.toString()
        }
        sb.append("À gauche de ").append(Calc.fmt(a)).append(" : ").append(left ?: "pas de limite").append("\n")
        sb.append("À droite de ").append(Calc.fmt(a)).append(" : ").append(right ?: "pas de limite").append("\n")
        sb.append("**Les deux côtés sont différents : la limite n'existe pas.**")
        return sb.toString()
    }

    private fun factor(body: String): String {
        val e = parse(stripF(body))
        val p = Poly.fromE(e) ?: return "ERR Je sais factoriser les polynômes en x (ex. x^2-5x+6)."
        if (p.deg < 1) return "ERR Ce n'est pas un polynôme en x."
        val fe = Cas.factorE(p)
        val sb = StringBuilder("## Factorisation\n")
        sb.append(D).append(Cas.tex(p.toE())).append(" = ").append(Cas.tex(fe.first)).append(D)
        if (!fe.second) {
            sb.append("\nAucune racine rationnelle : je ne peux pas factoriser davantage avec des nombres rationnels.")
            val rs = Cas.polyRoots(p)
            if (rs.isNotEmpty()) sb.append(" Racines réelles approchées : ").append(rs.joinToString(" ; ") { Calc.fmt(it) }).append(".")
        }
        return sb.toString()
    }

    private fun expand(body: String): String {
        val e = parse(stripF(body))
        val p = Poly.fromE(e)
        return "## Développement\n" + D + Cas.tex(Cas.simp(e)) + " = " + Cas.tex(if (p != null) p.toE() else Cas.simp(e)) + D
    }

    private fun simplify(body: String): String {
        val e = parse(stripF(body))
        val v = Cas.exactVal(e)
        if (v != null) return "## Simplification\n**" + v.toString() + "**" + (if (v.isInt()) "" else "  ≈ " + Calc.fmt(v.toDouble()))
        val p = Poly.fromE(e)
        return "## Simplification\n" + D + Cas.tex(if (p != null) p.toE() else Cas.simp(e)) + D
    }

    // ---------- systèmes ----------
    private fun system(l0: String): String? {
        if (l0.count { it == '=' } < 2) return null
        val l = l0.replace(Regex("^(?:résous|resous|résoudre|calcule)?\\s*(?:le |ce )?(?:système|systeme)\\s*(?:d'équations)?\\s*:?\\s*"), "")
        var ps = l.split(";", "\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (ps.size < 2) ps = l.split(Regex("\\s+et\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (ps.size < 2 || ps.any { !it.contains('=') || it.count { c -> c == '=' } != 1 }) return null
        val vars = ArrayList<String>()
        for (v in listOf("x", "y", "z")) {
            if (ps.any { Regex("(?<![a-z])" + v + "(?![a-z])").containsMatchIn(it.replace("sqrt", "")) }) vars.add(v)
        }
        if (vars.size < 2 || vars.size > 3 || ps.size != vars.size) return null
        val n = vars.size
        fun env(vals: DoubleArray): Map<String, Double> {
            val m = HashMap<String, Double>()
            for (k in 0 until n) m[vars[k]] = vals[k]
            return m
        }
        val a = Array(n) { DoubleArray(n) }
        val b = DoubleArray(n)
        val sb = StringBuilder("## Système\n")
        for (i in 0 until n) {
            val sides = ps[i].split("=")
            val e = Add(parse(sides[0]), Cas.neg(parse(sides[1])))
            val c0 = Cas.ev(e, env(DoubleArray(n)))
            var total = c0
            for (j in 0 until n) {
                val u = DoubleArray(n)
                u[j] = 1.0
                a[i][j] = Cas.ev(e, env(u)) - c0
                total += a[i][j]
            }
            b[i] = -c0
            val ones = DoubleArray(n) { 1.0 }
            if (Math.abs(Cas.ev(e, env(ones)) - total) > 1e-6 * (1 + Math.abs(c0))) return "ERR Je sais résoudre les systèmes linéaires (pas de x², xy, etc.)."
            sb.append("- `").append(ps[i].replace(" ", "")).append("`\n")
        }
        val m = Array(n) { i -> DoubleArray(n + 1) { j -> if (j < n) a[i][j] else b[i] } }
        for (c in 0 until n) {
            var p = c
            for (r in c until n) if (Math.abs(m[r][c]) > Math.abs(m[p][c])) p = r
            if (Math.abs(m[p][c]) < 1e-12) return sb.append("\nLe système n'a pas de solution unique : soit aucune solution, soit une infinité.").toString()
            val tmp = m[c]
            m[c] = m[p]
            m[p] = tmp
            for (r in 0 until n) {
                if (r != c) {
                    val f = m[r][c] / m[c][c]
                    for (j in c..n) m[r][j] -= f * m[c][j]
                }
            }
        }
        sb.append("\nMéthode du pivot de Gauss.\n**Solution :** ")
        val sols = ArrayList<String>()
        for (i in 0 until n) {
            val v = m[i][n] / m[i][i]
            sols.add(vars[i] + " = " + snap(v))
        }
        sb.append(sols.joinToString(" ; ")).append("**".substring(0, 0)).append("")
        return sb.toString()
    }

    // ---------- inéquations ----------
    private fun inequality(l0: String): String? {
        val l = l0.replace("≤", "<=").replace("≥", ">=")
        val ops = Regex("<=|>=|<|>").findAll(l).toList()
        if (ops.size != 1) return null
        if (!Regex("(?<![a-z])x(?![a-z])").containsMatchIn(l)) return null
        val m = ops[0]
        val op = m.value
        val e = Add(parse(l.substring(0, m.range.first)), Cas.neg(parse(l.substring(m.range.last + 1))))
        val g: (Double) -> Double = { x -> Cas.evx(e, x) }
        val p = Poly.fromE(e)
        val roots = if (p != null && p.deg >= 1) Cas.polyRoots(p) else Cas.rootsAuto(g)
        val sb = StringBuilder("## Inéquation\n`").append(l.trim().replace(" ", "")).append("`\n\n")
        if (roots.isEmpty()) sb.append("Le signe de gauche − droite ne change jamais.\n")
        else sb.append("Gauche − droite s'annule en : ").append(roots.joinToString(" ; ") { "x = " + Calc.fmt(it) }).append("\n")
        sb.append("**Solution : x ∈ ").append(Cas.solveSign(g, roots, op)).append("**")
        return sb.toString()
    }

    // ---------- équations (degré ≥ 3 ou non polynomiales) ----------
    fun solveEq(s: String, l: String, r: String): String {
        val left = Ex(l).parse()
        val right = Ex(r).parse()
        val diff = Add(left, Cas.neg(right))
        val sb = StringBuilder("## Équation\n")
        sb.append(D).append(Cas.tex(Cas.simp(left))).append(" = ").append(Cas.tex(Cas.simp(right))).append(D).append("\n")
        val p = Poly.fromE(diff)
        if (p != null) {
            if (p.deg < 1) return if (p.isZero()) "Toutes les valeurs de x conviennent." else "Aucune solution : l'équation est impossible."
            sb.append("On met tout du même côté :\n").append(D).append(Cas.tex(p.toE())).append(" = 0").append(D).append("\n")
            sb.append("Degré : ").append(p.deg).append("\n")
            val fe = Cas.factorE(p)
            if (fe.second) sb.append("Factorisation :\n").append(D).append(Cas.tex(fe.first)).append(" = 0").append(D).append("\n")
            val rr = Cas.ratRoots(p)
            val sols = ArrayList<String>()
            for (x in rr.first) sols.add("x = " + x.first.toString() + (if (x.second > 1) " (racine d'ordre " + x.second + ")" else ""))
            val rest = rr.second
            if (rest.deg == 2) {
                val a = rest.c[2]
                val b = rest.c[1]
                val c = rest.c[0]
                val dl = b * b - Frac.of(4) * a * c
                if (dl.sign() > 0) {
                    val sd = Math.sqrt(dl.toDouble())
                    val x1 = (-b.toDouble() - sd) / (2 * a.toDouble())
                    val x2 = (-b.toDouble() + sd) / (2 * a.toDouble())
                    sb.append("Il reste un facteur du 2e degré avec Δ = ").append(dl.toString()).append(" > 0 :\n")
                    sb.append(D).append("x = \\frac{").append((-b).toString()).append(" \\pm \\sqrt{").append(dl.toString()).append("}}{").append((a * Frac.of(2)).toString()).append("}").append(D).append("\n")
                    sols.add("x ≈ " + Calc.fmt(minOf(x1, x2)))
                    sols.add("x ≈ " + Calc.fmt(maxOf(x1, x2)))
                } else if (dl.sign() < 0) {
                    sb.append("Il reste un facteur du 2e degré sans racine réelle (Δ < 0).\n")
                }
            } else if (rest.deg >= 3) {
                sb.append("Il reste un facteur de degré ").append(rest.deg).append(" sans racine rationnelle : racines calculées numériquement.\n")
                for (x in Cas.rootsAuto { t -> rest.evalD(t) }) sols.add("x ≈ " + Calc.fmt(x))
            }
            if (sols.isEmpty()) sb.append("**Aucune solution réelle.**") else sb.append("**Solutions : ").append(sols.joinToString(" ; ")).append("**")
            return sb.toString()
        }
        val g: (Double) -> Double = { x -> Cas.evx(diff, x) }
        val rs = Cas.rootsAuto(g)
        sb.append("Équation non polynomiale : résolution numérique (angles en radians).\n")
        if (rs.isEmpty()) sb.append("**Je n'ai trouvé aucune solution réelle** entre −50 et 50 (ni entre −1000 et 1000).")
        else {
            sb.append("**Solutions approchées : ").append(rs.take(12).joinToString(" ; ") { "x ≈ " + Calc.fmt(it) }).append("**")
            if (rs.size > 12) sb.append("\n(Il y en a d'autres : la fonction est sans doute périodique.)")
        }
        return sb.toString()
    }
}
