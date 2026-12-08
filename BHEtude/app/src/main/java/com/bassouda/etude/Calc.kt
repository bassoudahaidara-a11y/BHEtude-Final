package com.bassouda.etude

/** Calculatrice et résolution d'équations (1er et 2e degré) avec les étapes, sans internet. */
object Calc {
    private const val D = "\$\$"

    class P(private val s: String, private val x: Double) {
        private var i = 0
        fun parse(): Double {
            val v = expr()
            skip()
            if (i < s.length) throw Exception("je ne comprends pas « " + s.substring(i) + " »")
            return v
        }
        private fun skip() { while (i < s.length && s[i] == ' ') i++ }
        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        private fun expr(): Double {
            var v = term()
            var go = true
            while (go) {
                skip()
                val c = peek()
                if (c == '+') { i++; v += term() }
                else if (c == '-') { i++; v -= term() }
                else go = false
            }
            return v
        }
        private fun term(): Double {
            var v = power()
            var go = true
            while (go) {
                skip()
                val c = peek()
                if (c == '*') { i++; v *= power() }
                else if (c == '/') { i++; val d = power(); if (d == 0.0) throw Exception("division par zéro"); v /= d }
                else if (c == '(' || c.isLetter()) { v *= power() }
                else go = false
            }
            return v
        }
        private fun power(): Double {
            skip()
            val c = peek()
            if (c == '-') { i++; return -power() }
            if (c == '+') { i++; return power() }
            val b = atom()
            skip()
            if (peek() == '^') { i++; return Math.pow(b, power()) }
            return b
        }
        private fun atom(): Double {
            skip()
            val c = peek()
            if (c == '(') {
                i++
                val v = expr()
                skip()
                if (peek() != ')') throw Exception("il manque une parenthèse")
                i++
                return v
            }
            if (c.isDigit() || c == '.') {
                val st = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                return s.substring(st, i).toDoubleOrNull() ?: throw Exception("nombre incorrect")
            }
            if (c.isLetter()) {
                val st = i
                while (i < s.length && s[i].isLetter()) i++
                val name = s.substring(st, i)
                if (name == "x") return x
                if (name == "pi") return Math.PI
                if (name == "e") return Math.E
                skip()
                if (peek() != '(') throw Exception("« " + name + " » n'est pas connu")
                i++
                val a = expr()
                skip()
                if (peek() != ')') throw Exception("il manque une parenthèse")
                i++
                return fn(name, a)
            }
            throw Exception("le calcul est incomplet")
        }
        private fun fn(name: String, a: Double): Double {
            if (name == "sqrt" || name == "racine") { if (a < 0) throw Exception("racine d'un nombre négatif"); return Math.sqrt(a) }
            if (name == "sin") return Math.sin(if (s.contains("pi")) a else Math.toRadians(a))
            if (name == "cos") return Math.cos(if (s.contains("pi")) a else Math.toRadians(a))
            if (name == "tan") return Math.tan(if (s.contains("pi")) a else Math.toRadians(a))
            if (name == "ln") return Math.log(a)
            if (name == "log") return Math.log10(a)
            if (name == "abs") return Math.abs(a)
            if (name == "exp") return Math.exp(a)
            throw Exception("la fonction « " + name + " » est inconnue")
        }
    }

    private val WORDS = listOf("zéro" to "0", "un" to "1", "deux" to "2", "trois" to "3", "quatre" to "4", "cinq" to "5",
        "six" to "6", "sept" to "7", "huit" to "8", "neuf" to "9", "dix" to "10")

    fun prep(q: String): String {
        var s = " " + q.lowercase().trim() + " "
        s = s.replace(Regex("^\\s*(combien (font|fait|vaut)|calcule|calculer|résous|resous|résoudre|résout)\\s*:?\\s*"), " ")
        val ops = listOf(" est égal à " to " = ", " égale " to " = ", " égal " to " = ", " multiplié par " to " * ", " fois " to " * ",
            " divisé par " to " / ", " plus " to " + ", " moins " to " - ", " au carré" to "^2", " au cube" to "^3", " puissance " to " ^ ",
            "racine carrée de " to " sqrt", "racine de " to " sqrt")
        for (o in ops) s = s.replace(o.first, o.second)
        for (w in WORDS) s = s.replace(" " + w.first + " ", " " + w.second + " ")
        val sy = listOf("×" to "*", "÷" to "/", "−" to "-", "–" to "-", "²" to "^2", "³" to "^3", "√" to "sqrt", "π" to "pi", "," to ".", "?" to "")
        for (o in sy) s = s.replace(o.first, o.second)
        s = Regex("sqrt\\s*([0-9.]+)").replace(s) { "sqrt(" + it.groupValues[1] + ")" }
        return s.replace(" ", "").trimEnd('=')
    }

    fun looksMath(q: String): Boolean {
        if (Adv.isCommand(q)) return true
        val s = prep(q)
        if (s.isEmpty() || !s.any { it.isDigit() }) return false
        return Regex("[0-9x)][-+*/^=(][0-9x(]|sqrt|\\^").containsMatchIn(s)
    }

    fun fmt(d: Double): String {
        if (d.isNaN() || d.isInfinite()) return "?"
        if (Math.abs(d - Math.rint(d)) < 1e-9) return Math.rint(d).toLong().toString()
        return String.format(java.util.Locale.US, "%.6f", d).trimEnd('0').trimEnd('.')
    }

    private fun poly(a: Double, b: Double, c: Double): String {
        val sb = StringBuilder()
        val parts = listOf(Pair(a, "x^2"), Pair(b, "x"), Pair(c, ""))
        for (p in parts) {
            val v = p.first
            if (Math.abs(v) < 1e-9) continue
            val m = Math.abs(v)
            val num = if (p.second.isNotEmpty() && Math.abs(m - 1) < 1e-9) "" else fmt(m)
            if (sb.isEmpty()) { if (v < 0) sb.append("-") } else sb.append(if (v < 0) " - " else " + ")
            sb.append(num).append(p.second)
        }
        return if (sb.isEmpty()) "0" else sb.toString()
    }

    /** Résultat en Markdown, ou texte commençant par « ERR » si ce n'est pas un calcul valide. */
    fun solve(input: String): String {
        val adv = Adv.solve(input)
        if (adv != null) return adv
        val s = prep(input)
        if (s.isEmpty()) return "ERR Écris un calcul ou une équation."
        try {
            val eq = s.indexOf('=')
            if (eq < 0) {
                val v = P(s, 0.0).parse()
                var r = "## Résultat\n`" + s + "` = **" + fmt(v) + "**"
                if (Regex("sin|cos|tan").containsMatchIn(s) && !s.contains("pi")) r += "\n\n(Angles en degrés.)"
                return r
            }
            if (s.indexOf('=', eq + 1) >= 0) return "ERR Une seule égalité à la fois."
            val l = s.substring(0, eq)
            val r = s.substring(eq + 1)
            if (l.isEmpty() || r.isEmpty()) return "ERR L'égalité est incomplète."
            if (!Regex("(?<![a-z])x(?![a-z])").containsMatchIn(s)) {
                val a = P(l, 0.0).parse()
                val b = P(r, 0.0).parse()
                return "## Vérification\n`" + s + "`\n\nGauche = **" + fmt(a) + "**, droite = **" + fmt(b) + "** → " +
                    (if (Math.abs(a - b) < 1e-9) "✅ c'est vrai" else "❌ c'est faux")
            }
            return equation(s, l, r)
        } catch (e: Exception) {
            return "ERR " + (e.message ?: "calcul impossible")
        }
    }

    private fun equation(s: String, l: String, r: String): String {
        fun f(x: Double): Double = P(l, x).parse() - P(r, x).parse()
        val c = f(0.0)
        val f1 = f(1.0)
        val fm = f(-1.0)
        val f2 = f(2.0)
        val a = (f1 + fm) / 2 - c
        val b = (f1 - fm) / 2
        if (Math.abs(f2 - (4 * a + 2 * b + c)) > 1e-6 * (1 + Math.abs(f2))) return Adv.solveEq(s, l, r)
        val sb = StringBuilder("## Équation\n")
        sb.append(D).append(s.replace("*", "\\cdot ")).append(D).append("\n")
        sb.append("On met tout du même côté :\n").append(D).append(poly(a, b, c)).append(" = 0").append(D).append("\n")
        val eps = 1e-9
        if (Math.abs(a) < eps) {
            if (Math.abs(b) < eps) {
                sb.append(if (Math.abs(c) < eps) "Toutes les valeurs de x conviennent." else "Aucune solution : l'équation est impossible.")
                return sb.toString()
            }
            val x = -c / b
            sb.append("On isole x :\n").append(D).append("x = \\frac{").append(fmt(-c)).append("}{").append(fmt(b)).append("} = ").append(fmt(x)).append(D)
            sb.append("\n**Solution : x = ").append(fmt(x)).append("**")
            return sb.toString()
        }
        val d = b * b - 4 * a * c
        sb.append("C'est une équation du 2e degré. On calcule le discriminant :\n")
        sb.append(D).append("\\Delta = b^2 - 4ac = ").append(fmt(d)).append(D).append("\n")
        if (d > eps) {
            val x1 = (-b - Math.sqrt(d)) / (2 * a)
            val x2 = (-b + Math.sqrt(d)) / (2 * a)
            sb.append("Δ > 0 : il y a deux solutions :\n").append(D).append("x = \\frac{-b \\pm \\sqrt{\\Delta}}{2a}").append(D)
            sb.append("\n**x₁ = ").append(fmt(minOf(x1, x2))).append("** et **x₂ = ").append(fmt(maxOf(x1, x2))).append("**")
        } else if (Math.abs(d) <= eps) {
            val x = -b / (2 * a)
            sb.append("Δ = 0 : une seule solution :\n").append(D).append("x = \\frac{-b}{2a} = ").append(fmt(x)).append(D)
            sb.append("\n**Solution : x = ").append(fmt(x)).append("**")
        } else {
            sb.append("Δ < 0 : **pas de solution réelle**.")
        }
        return sb.toString()
    }
}
