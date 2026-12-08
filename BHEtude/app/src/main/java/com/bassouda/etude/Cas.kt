package com.bassouda.etude

import java.math.BigInteger

/** Nombre rationnel exact (fraction). */
class Frac private constructor(val n: BigInteger, val d: BigInteger) {
    companion object {
        val ZERO: Frac = make(BigInteger.ZERO, BigInteger.ONE)
        val ONE: Frac = make(BigInteger.ONE, BigInteger.ONE)

        fun make(n: BigInteger, d: BigInteger): Frac {
            if (d.signum() == 0) throw ArithmeticException("division par zéro")
            var nn = n
            var dd = d
            if (dd.signum() < 0) { nn = nn.negate(); dd = dd.negate() }
            val g = nn.gcd(dd)
            if (g.signum() != 0 && g != BigInteger.ONE) { nn = nn.divide(g); dd = dd.divide(g) }
            return Frac(nn, dd)
        }
        fun of(v: Long): Frac = make(BigInteger.valueOf(v), BigInteger.ONE)
        fun of(a: Long, b: Long): Frac = make(BigInteger.valueOf(a), BigInteger.valueOf(b))

        fun parse(s: String): Frac? {
            val t = s.trim().replace(',', '.')
            try {
                if (t.contains('/')) {
                    val p = t.split("/")
                    if (p.size != 2) return null
                    val a = parse(p[0])
                    val b = parse(p[1])
                    return if (a == null || b == null || b.isZero()) null else a / b
                }
                val neg = t.startsWith("-")
                val u = t.trimStart('-', '+')
                val dot = u.indexOf('.')
                val digits = if (dot < 0) u else u.substring(0, dot) + u.substring(dot + 1)
                val scale = if (dot < 0) 0 else u.length - dot - 1
                if (digits.isEmpty() || !digits.all { it.isDigit() }) return null
                val num = BigInteger(digits)
                return make(if (neg) num.negate() else num, BigInteger.TEN.pow(scale))
            } catch (e: Exception) {
                return null
            }
        }

        /** Fraction proche d'un nombre décimal (dénominateur limité), ou null. */
        fun approx(x: Double, maxDen: Long): Frac? {
            if (x.isNaN() || x.isInfinite() || Math.abs(x) > 1e9) return null
            var h1 = 1L
            var h0 = 0L
            var k1 = 0L
            var k0 = 1L
            var b = Math.abs(x)
            for (i in 0 until 20) {
                val a = Math.floor(b).toLong()
                val h2 = a * h1 + h0
                val k2 = a * k1 + k0
                if (k2 > maxDen) break
                h0 = h1; h1 = h2; k0 = k1; k1 = k2
                if (Math.abs(Math.abs(x) - h1.toDouble() / k1) < 1e-10) break
                val frac = b - a
                if (frac < 1e-12) break
                b = 1.0 / frac
            }
            if (k1 == 0L) return null
            if (Math.abs(Math.abs(x) - h1.toDouble() / k1) > 1e-7) return null
            return of(if (x < 0) -h1 else h1, k1)
        }
    }

    operator fun plus(o: Frac): Frac = make(n * o.d + o.n * d, d * o.d)
    operator fun minus(o: Frac): Frac = make(n * o.d - o.n * d, d * o.d)
    operator fun times(o: Frac): Frac = make(n * o.n, d * o.d)
    operator fun div(o: Frac): Frac = make(n * o.d, d * o.n)
    operator fun unaryMinus(): Frac = make(n.negate(), d)
    fun isZero(): Boolean = n.signum() == 0
    fun isOne(): Boolean = n == BigInteger.ONE && d == BigInteger.ONE
    fun isInt(): Boolean = d == BigInteger.ONE
    fun sign(): Int = n.signum()
    fun abs(): Frac = make(n.abs(), d)
    fun toDouble(): Double = n.toDouble() / d.toDouble()
    fun pow(k: Int): Frac = if (k >= 0) make(n.pow(k), d.pow(k)) else make(d.pow(-k), n.pow(-k))
    override fun equals(other: Any?): Boolean = other is Frac && n == other.n && d == other.d
    override fun hashCode(): Int = n.hashCode() * 31 + d.hashCode()
    override fun toString(): String = if (isInt()) n.toString() else n.toString() + "/" + d.toString()
    fun tex(): String = if (isInt()) n.toString() else (if (n.signum() < 0) "-" else "") + "\\frac{" + n.abs().toString() + "}{" + d.toString() + "}"
}

sealed class E
class Num(val v: Frac) : E()
class Var(val name: String) : E()
class Add(val a: E, val b: E) : E()
class Mul(val a: E, val b: E) : E()
class Pow(val a: E, val b: E) : E()
class Fn(val name: String, val a: E) : E()

/** Lecture d'une expression (déjà passée par Calc.prep : sans espaces). */
class Ex(private val s: String) {
    private var i = 0
    private val funs = listOf("racine", "asin", "acos", "atan", "sqrt", "sin", "cos", "tan", "exp", "log", "abs", "ln")

    fun parse(): E {
        val v = expr()
        if (i < s.length) throw Exception("je ne comprends pas « " + s.substring(i) + " »")
        return v
    }
    private fun peek(): Char = if (i < s.length) s[i] else '\u0000'

    private fun expr(): E {
        var v = term()
        var go = true
        while (go) {
            val c = peek()
            if (c == '+') { i++; v = Add(v, term()) }
            else if (c == '-') { i++; v = Add(v, Cas.neg(term())) }
            else go = false
        }
        return v
    }

    private fun term(): E {
        var v = power()
        var go = true
        while (go) {
            val c = peek()
            if (c == '*') { i++; v = Mul(v, power()) }
            else if (c == '/') { i++; v = Mul(v, Pow(power(), Cas.num(-1))) }
            else if (c == '(' || c.isLetter()) { v = Mul(v, power()) }
            else go = false
        }
        return v
    }

    private fun power(): E {
        val c = peek()
        if (c == '-') { i++; return Cas.neg(power()) }
        if (c == '+') { i++; return power() }
        val b = atom()
        if (peek() == '^') {
            i++
            val ex = power()
            return if (b is Var && b.name == "e") Fn("exp", ex) else Pow(b, ex)
        }
        return b
    }

    private fun letters(name: String): E {
        var res: E? = null
        for (ch in name) {
            val v: E = Var(ch.toString())
            res = if (res == null) v else Mul(res, v)
        }
        return res ?: Cas.num(1)
    }

    private fun atom(): E {
        val c = peek()
        if (c == '(') {
            i++
            val v = expr()
            if (peek() != ')') throw Exception("il manque une parenthèse")
            i++
            return v
        }
        if (c.isDigit() || c == '.') {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            val f = Frac.parse(s.substring(st, i)) ?: throw Exception("nombre incorrect")
            return Num(f)
        }
        if (c.isLetter()) {
            val st = i
            while (i < s.length && s[i].isLetter()) i++
            val name = s.substring(st, i)
            if (peek() == '(') {
                var found: String? = null
                for (f in funs) if (found == null && name.endsWith(f)) found = f
                if (found != null) {
                    i++
                    val arg = expr()
                    if (peek() != ')') throw Exception("il manque une parenthèse")
                    i++
                    val fn: E = Fn(if (found == "racine") "sqrt" else found, arg)
                    val prefix = name.dropLast(found.length)
                    return if (prefix.isEmpty()) fn else Mul(letters(prefix), fn)
                }
            }
            if (name == "pi") return Var("pi")
            return letters(name)
        }
        throw Exception("le calcul est incomplet")
    }
}

/** Polynôme en x à coefficients rationnels. c[i] = coefficient de x^i. */
class Poly private constructor(val c: List<Frac>) {
    companion object {
        fun of(l: List<Frac>): Poly {
            val m = ArrayList<Frac>(l)
            while (m.isNotEmpty() && m[m.size - 1].isZero()) m.removeAt(m.size - 1)
            return Poly(m)
        }
        fun constant(v: Frac): Poly = of(listOf(v))
        val X: Poly = of(listOf(Frac.ZERO, Frac.ONE))

        fun fromE(e: E): Poly? {
            return when (e) {
                is Num -> constant(e.v)
                is Var -> if (e.name == "x") X else null
                is Add -> {
                    val a = fromE(e.a)
                    val b = fromE(e.b)
                    if (a == null || b == null) null else a + b
                }
                is Mul -> {
                    val a = fromE(e.a)
                    val b = fromE(e.b)
                    if (a == null || b == null) null else a * b
                }
                is Pow -> {
                    val ex = e.b
                    val base = fromE(e.a)
                    if (base == null || ex !is Num || !ex.v.isInt()) null
                    else {
                        val k = ex.v.n.toInt()
                        if (k >= 0) { if (k > 60) null else base.pow(k) }
                        else if (base.deg == 0) constant(base.c[0].pow(k))
                        else null
                    }
                }
                is Fn -> null
            }
        }
    }

    val deg: Int get() = c.size - 1
    fun isZero(): Boolean = c.isEmpty()

    operator fun plus(o: Poly): Poly {
        val n = maxOf(c.size, o.c.size)
        val r = ArrayList<Frac>()
        for (i in 0 until n) r.add((if (i < c.size) c[i] else Frac.ZERO) + (if (i < o.c.size) o.c[i] else Frac.ZERO))
        return of(r)
    }
    operator fun times(o: Poly): Poly {
        if (isZero() || o.isZero()) return of(emptyList())
        val r = MutableList(c.size + o.c.size - 1) { Frac.ZERO }
        for (i in c.indices) for (j in o.c.indices) r[i + j] = r[i + j] + c[i] * o.c[j]
        return of(r)
    }
    fun pow(k: Int): Poly {
        var r = constant(Frac.ONE)
        for (i in 0 until k) r = r * this
        return r
    }
    fun deriv(): Poly {
        val r = ArrayList<Frac>()
        for (i in 1 until c.size) r.add(c[i] * Frac.of(i.toLong()))
        return of(r)
    }
    fun integ(): Poly {
        val r = ArrayList<Frac>()
        r.add(Frac.ZERO)
        for (i in c.indices) r.add(c[i] / Frac.of((i + 1).toLong()))
        return of(r)
    }
    fun eval(x: Frac): Frac {
        var r = Frac.ZERO
        for (i in c.indices.reversed()) r = r * x + c[i]
        return r
    }
    fun evalD(x: Double): Double {
        var r = 0.0
        for (i in c.indices.reversed()) r = r * x + c[i].toDouble()
        return r
    }
    fun divmod(b: Poly): Pair<Poly, Poly> {
        val r = ArrayList<Frac>(c)
        val q = MutableList(maxOf(0, deg - b.deg + 1)) { Frac.ZERO }
        while (r.size >= b.c.size && r.isNotEmpty()) {
            val coef = r[r.size - 1] / b.c[b.c.size - 1]
            val shift = r.size - b.c.size
            q[shift] = coef
            for (i in b.c.indices) r[shift + i] = r[shift + i] - coef * b.c[i]
            while (r.isNotEmpty() && r[r.size - 1].isZero()) r.removeAt(r.size - 1)
        }
        return Pair(of(q), of(r))
    }
    fun toE(): E {
        if (c.isEmpty()) return Num(Frac.ZERO)
        var res: E? = null
        for (i in c.indices.reversed()) {
            val co = c[i]
            if (co.isZero()) continue
            val xp: E? = if (i == 0) null else if (i == 1) Var("x") else Pow(Var("x"), Num(Frac.of(i.toLong())))
            val term: E = if (xp == null) Num(co) else if (co.isOne()) xp else Mul(Num(co), xp)
            res = if (res == null) term else Add(res, term)
        }
        return res ?: Num(Frac.ZERO)
    }
}

/** Mini-calcul formel : simplification, dérivées, primitives, impression LaTeX, racines. */
object Cas {
    fun num(l: Long): E = Num(Frac.of(l))
    fun neg(e: E): E = Mul(num(-1), e)

    fun terms(e: E, out: ArrayList<E>) { if (e is Add) { terms(e.a, out); terms(e.b, out) } else out.add(e) }
    fun factors(e: E, out: ArrayList<E>) { if (e is Mul) { factors(e.a, out); factors(e.b, out) } else out.add(e) }

    fun has(e: E, v: String): Boolean = when (e) {
        is Num -> false
        is Var -> e.name == v
        is Add -> has(e.a, v) || has(e.b, v)
        is Mul -> has(e.a, v) || has(e.b, v)
        is Pow -> has(e.a, v) || has(e.b, v)
        is Fn -> has(e.a, v)
    }

    fun str(e: E): String = when (e) {
        is Num -> e.v.toString()
        is Var -> e.name
        is Add -> "(" + str(e.a) + "+" + str(e.b) + ")"
        is Mul -> "(" + str(e.a) + "*" + str(e.b) + ")"
        is Pow -> "(" + str(e.a) + "^" + str(e.b) + ")"
        is Fn -> e.name + "(" + str(e.a) + ")"
    }

    // ----- évaluation numérique (radians) -----
    fun ev(e: E, env: Map<String, Double>): Double = when (e) {
        is Num -> e.v.toDouble()
        is Var -> if (e.name == "pi") Math.PI else if (e.name == "e") Math.E else (env[e.name] ?: throw Exception("la variable « " + e.name + " » n'a pas de valeur"))
        is Add -> ev(e.a, env) + ev(e.b, env)
        is Mul -> ev(e.a, env) * ev(e.b, env)
        is Pow -> Math.pow(ev(e.a, env), ev(e.b, env))
        is Fn -> fnv(e.name, ev(e.a, env))
    }

    fun evx(e: E, x: Double): Double = ev(e, mapOf("x" to x))

    private fun fnv(name: String, a: Double): Double = when (name) {
        "sin" -> Math.sin(a)
        "cos" -> Math.cos(a)
        "tan" -> Math.tan(a)
        "asin" -> Math.asin(a)
        "acos" -> Math.acos(a)
        "atan" -> Math.atan(a)
        "ln" -> Math.log(a)
        "log" -> Math.log10(a)
        "exp" -> Math.exp(a)
        "sqrt" -> Math.sqrt(a)
        "abs" -> Math.abs(a)
        else -> throw Exception("la fonction « " + name + " » est inconnue")
    }

    /** Valeur exacte (fraction) d'une expression sans variable, ou null. */
    fun exactVal(e: E): Frac? = when (e) {
        is Num -> e.v
        is Var -> null
        is Add -> {
            val a = exactVal(e.a)
            val b = exactVal(e.b)
            if (a == null || b == null) null else a + b
        }
        is Mul -> {
            val a = exactVal(e.a)
            val b = exactVal(e.b)
            if (a == null || b == null) null else a * b
        }
        is Pow -> {
            val a = exactVal(e.a)
            val ex = e.b
            if (a == null || ex !is Num || !ex.v.isInt() || ex.v.n.abs() > BigInteger.valueOf(60)) null
            else if (a.isZero() && ex.v.sign() < 0) null
            else a.pow(ex.v.n.toInt())
        }
        is Fn -> {
            val a = if (e.name == "sqrt") exactVal(e.a) else null
            if (a == null || a.sign() < 0) null else sqrtExact(a)
        }
    }

    private fun sqrtExact(a: Frac): Frac? {
        if (a.n.bitLength() > 50 || a.d.bitLength() > 50) return null
        val sn = Math.round(Math.sqrt(a.n.toDouble()))
        val sd = Math.round(Math.sqrt(a.d.toDouble()))
        return if (sn * sn == a.n.toLong() && sd * sd == a.d.toLong()) Frac.of(sn, sd) else null
    }

    // ----- simplification -----
    private fun split(t: E): Pair<Frac, E?> {
        if (t is Num) return Pair(t.v, null)
        if (t is Mul && t.a is Num) return Pair((t.a as Num).v, t.b)
        return Pair(Frac.ONE, t)
    }

    fun simp(e: E): E = when (e) {
        is Add -> simpAdd(e)
        is Mul -> simpMul(e)
        is Pow -> simpPow(e)
        is Fn -> foldFn(Fn(e.name, simp(e.a)))
        else -> e
    }

    private fun foldFn(f: Fn): E {
        val a = f.a
        if (a is Num) {
            if (f.name == "exp" && a.v.isZero()) return num(1)
            if (f.name == "ln" && a.v.isOne()) return num(0)
            if (f.name == "sin" && a.v.isZero()) return num(0)
            if (f.name == "cos" && a.v.isZero()) return num(1)
            if (f.name == "sqrt") { val r = exactVal(f); if (r != null) return Num(r) }
        }
        return f
    }

    private fun simpAdd(e: Add): E {
        val ts = ArrayList<E>()
        terms(e, ts)
        val flat = ArrayList<E>()
        for (t0 in ts) terms(simp(t0), flat)
        val keys = ArrayList<String>()
        val coefs = ArrayList<Frac>()
        val cores = ArrayList<E>()
        var constant = Frac.ZERO
        for (t in flat) {
            val sp = split(t)
            val core = sp.second
            if (core == null) { constant = constant + sp.first; continue }
            val k = str(core)
            val idx = keys.indexOf(k)
            if (idx >= 0) coefs[idx] = coefs[idx] + sp.first
            else { keys.add(k); coefs.add(sp.first); cores.add(core) }
        }
        var res: E? = null
        for (i in keys.indices) {
            if (coefs[i].isZero()) continue
            val term: E = if (coefs[i].isOne()) cores[i] else Mul(Num(coefs[i]), cores[i])
            res = if (res == null) term else Add(res, term)
        }
        if (res == null) return Num(constant)
        return if (constant.isZero()) res else Add(res, Num(constant))
    }

    private fun simpMul(e: Mul): E {
        val fs0 = ArrayList<E>()
        factors(e, fs0)
        val fs = ArrayList<E>()
        for (f0 in fs0) factors(simp(f0), fs)
        var c = Frac.ONE
        val bases = ArrayList<E>()
        val exps = ArrayList<E>()
        for (f in fs) {
            if (f is Num) { c = c * f.v; continue }
            val b: E = if (f is Pow) f.a else f
            val ex: E = if (f is Pow) f.b else num(1)
            val k = str(b)
            var found = -1
            for (i in bases.indices) if (found < 0 && str(bases[i]) == k && exps[i] is Num && ex is Num) found = i
            if (found >= 0) exps[found] = Num((exps[found] as Num).v + (ex as Num).v)
            else { bases.add(b); exps.add(ex) }
        }
        if (c.isZero()) return num(0)
        var res: E? = null
        for (i in bases.indices) {
            val ex = exps[i]
            if (ex is Num && ex.v.isZero()) continue
            val p: E = if (ex is Num && ex.v.isOne()) bases[i] else Pow(bases[i], ex)
            res = if (res == null) p else Mul(res, p)
        }
        if (res == null) return Num(c)
        return if (c.isOne()) res else Mul(Num(c), res)
    }

    private fun simpPow(e: Pow): E {
        val a = simp(e.a)
        val b = simp(e.b)
        if (b is Num) {
            if (b.v.isZero()) return num(1)
            if (b.v.isOne()) return a
            if (a is Num && b.v.isInt() && b.v.n.abs() <= BigInteger.valueOf(60) && !(a.v.isZero() && b.v.sign() < 0)) return Num(a.v.pow(b.v.n.toInt()))
            if (a is Pow) {
                val ab = a.b
                if (ab is Num) return simpPow(Pow(a.a, Num(ab.v * b.v)))
            }
        }
        if (a is Num && a.v.isOne()) return num(1)
        return Pow(a, b)
    }

    // ----- dérivation -----
    fun d(e: E, v: String): E = simp(dd(e, v))

    private fun dd(e: E, v: String): E = when (e) {
        is Num -> num(0)
        is Var -> if (e.name == v) num(1) else num(0)
        is Add -> Add(dd(e.a, v), dd(e.b, v))
        is Mul -> Add(Mul(dd(e.a, v), e.b), Mul(e.a, dd(e.b, v)))
        is Pow -> {
            val ex = e.b
            if (ex is Num) Mul(Mul(ex, Pow(e.a, Num(ex.v - Frac.ONE))), dd(e.a, v))
            else if (!has(e.a, v)) Mul(Mul(e, Fn("ln", e.a)), dd(e.b, v))
            else Mul(e, Add(Mul(dd(e.b, v), Fn("ln", e.a)), Mul(e.b, Mul(dd(e.a, v), Pow(e.a, num(-1))))))
        }
        is Fn -> {
            val u = dd(e.a, v)
            val half = Num(Frac.of(1, 2))
            val outer: E = when (e.name) {
                "sin" -> Fn("cos", e.a)
                "cos" -> neg(Fn("sin", e.a))
                "tan" -> Add(num(1), Pow(Fn("tan", e.a), num(2)))
                "ln" -> Pow(e.a, num(-1))
                "exp" -> e
                "sqrt" -> Mul(half, Pow(e.a, Num(Frac.of(-1, 2))))
                "log" -> Pow(Mul(e.a, Fn("ln", num(10))), num(-1))
                "abs" -> Mul(e.a, Pow(Fn("abs", e.a), num(-1)))
                "asin" -> Pow(Add(num(1), neg(Pow(e.a, num(2)))), Num(Frac.of(-1, 2)))
                "acos" -> neg(Pow(Add(num(1), neg(Pow(e.a, num(2)))), Num(Frac.of(-1, 2))))
                "atan" -> Pow(Add(num(1), Pow(e.a, num(2))), num(-1))
                else -> throw Exception("je ne sais pas dériver « " + e.name + " »")
            }
            Mul(outer, u)
        }
    }

    fun rules(e: E): List<String> {
        val out = LinkedHashSet<String>()
        fun walk(x: E) {
            when (x) {
                is Add -> { out.add("Somme : on dérive terme par terme"); walk(x.a); walk(x.b) }
                is Mul -> {
                    if (has(x.a, "x") && has(x.b, "x")) out.add("Produit : (u·v)' = u'·v + u·v'")
                    walk(x.a); walk(x.b)
                }
                is Pow -> {
                    val ex = x.b
                    if (ex is Num) { if (ex.v.sign() < 0) out.add("Inverse : (1/u)' = −u'/u²") else out.add("Puissance : (uⁿ)' = n·uⁿ⁻¹·u'") }
                    else out.add("Puissance variable : on utilise exp et ln")
                    walk(x.a)
                }
                is Fn -> {
                    out.add(when (x.name) {
                        "sin" -> "(sin u)' = u'·cos u"
                        "cos" -> "(cos u)' = −u'·sin u"
                        "tan" -> "(tan u)' = u'·(1 + tan² u)"
                        "ln" -> "(ln u)' = u'/u"
                        "exp" -> "(eᵘ)' = u'·eᵘ"
                        "sqrt" -> "(√u)' = u'/(2√u)"
                        else -> "Fonction usuelle"
                    })
                    if (x.a !is Var) out.add("Chaîne : (f∘u)' = u'·f'(u)")
                    walk(x.a)
                }
                else -> {}
            }
        }
        walk(e)
        return out.toList()
    }

    // ----- primitives -----
    private fun linear(e: E): Pair<Frac, Frac>? {
        val p = Poly.fromE(e) ?: return null
        if (p.deg != 1) return null
        return Pair(p.c[1], p.c[0])
    }

    private fun integCore(c: E): E? {
        if (c is Pow) {
            val ex = c.b
            if (ex !is Num) return null
            val lin = linear(c.a) ?: return null
            val a = lin.first
            if (ex.v == Frac.of(-1)) return Mul(Num(Frac.ONE / a), Fn("ln", Fn("abs", c.a)))
            val n1 = ex.v + Frac.ONE
            return Mul(Num(Frac.ONE / (n1 * a)), Pow(c.a, Num(n1)))
        }
        if (c is Var) {
            if (c.name != "x") return null
            return Mul(Num(Frac.of(1, 2)), Pow(c, num(2)))
        }
        if (c is Fn) {
            val lin = linear(c.a) ?: return null
            val a = lin.first
            val ia = Frac.ONE / a
            return when (c.name) {
                "sin" -> Mul(Num(-ia), Fn("cos", c.a))
                "cos" -> Mul(Num(ia), Fn("sin", c.a))
                "exp" -> Mul(Num(ia), c)
                "tan" -> Mul(Num(-ia), Fn("ln", Fn("abs", Fn("cos", c.a))))
                "sqrt" -> Mul(Num(Frac.of(2, 3) / a), Pow(c.a, Num(Frac.of(3, 2))))
                "ln" -> if (a.isOne() && lin.second.isZero()) Add(Mul(Var("x"), c), neg(Var("x"))) else null
                else -> null
            }
        }
        return null
    }

    /** Primitive (sans constante) ou null. */
    fun integ(e: E): E? {
        val p = Poly.fromE(e)
        if (p != null) return simp(p.integ().toE())
        val ts = ArrayList<E>()
        terms(simp(e), ts)
        var res: E? = null
        for (t in ts) {
            val sp = split(t)
            val core = sp.second
            val part: E = if (core == null) Mul(Num(sp.first), Var("x")) else {
                val ic = integCore(core) ?: return null
                Mul(Num(sp.first), ic)
            }
            res = if (res == null) part else Add(res, part)
        }
        return if (res == null) null else simp(res)
    }

    // ----- impression LaTeX -----
    fun tex(e: E): String = when (e) {
        is Num -> e.v.tex()
        is Var -> if (e.name == "pi") "\\pi" else e.name
        is Add -> texAdd(e)
        is Mul -> texMul(e)
        is Pow -> texPow(e)
        is Fn -> texFn(e)
    }

    private fun isNeg(t: E): Boolean {
        if (t is Num) return t.v.sign() < 0
        if (t is Mul && t.a is Num) return (t.a as Num).v.sign() < 0
        return false
    }

    private fun absTerm(t: E): E {
        if (t is Num) return Num(t.v.abs())
        if (t is Mul && t.a is Num) {
            val c = (t.a as Num).v.abs()
            return if (c.isOne()) t.b else Mul(Num(c), t.b)
        }
        return t
    }

    private fun texAdd(e: Add): String {
        val ts = ArrayList<E>()
        terms(e, ts)
        val sb = StringBuilder()
        for (i in ts.indices) {
            val t = ts[i]
            if (i == 0) sb.append(tex(t))
            else if (isNeg(t)) sb.append(" - ").append(tex(absTerm(t)))
            else sb.append(" + ").append(tex(t))
        }
        return sb.toString()
    }

    private fun texFactor(f: E): String = if (f is Add) "\\left(" + tex(f) + "\\right)" else tex(f)

    private fun texMul(e: Mul): String {
        val fs = ArrayList<E>()
        factors(e, fs)
        var c = Frac.ONE
        val numF = ArrayList<String>()
        val denF = ArrayList<String>()
        for (f in fs) {
            if (f is Num) { c = c * f.v; continue }
            if (f is Pow) {
                val ex = f.b
                if (ex is Num && ex.v.sign() < 0) {
                    val pos = -ex.v
                    denF.add(if (pos.isOne()) texFactor(f.a) else texPow(Pow(f.a, Num(pos))))
                    continue
                }
            }
            numF.add(texFactor(f))
        }
        val sign = if (c.sign() < 0) "-" else ""
        val ca = c.abs()
        val numC = if (ca.n == BigInteger.ONE && numF.isNotEmpty()) "" else ca.n.toString()
        val denC = if (ca.d == BigInteger.ONE) "" else ca.d.toString()
        val num = numC + numF.joinToString(" ")
        val den = denC + denF.joinToString(" ")
        return if (den.isEmpty()) sign + num else sign + "\\frac{" + (if (num.isEmpty()) "1" else num) + "}{" + den + "}"
    }

    private fun texPow(e: Pow): String {
        val a = e.a
        val b = e.b
        if (b is Num && b.v == Frac.of(1, 2)) return "\\sqrt{" + tex(a) + "}"
        if (b is Num && b.v.sign() < 0) {
            val pos = -b.v
            return "\\frac{1}{" + (if (pos.isOne()) tex(a) else texPow(Pow(a, Num(pos)))) + "}"
        }
        val paren = a is Add || a is Mul || a is Pow || a is Fn || (a is Num && (a.v.sign() < 0 || !a.v.isInt()))
        val base = if (paren) "\\left(" + tex(a) + "\\right)" else tex(a)
        return base + "^{" + tex(b) + "}"
    }

    private fun texFn(e: Fn): String {
        val inner = tex(e.a)
        return when (e.name) {
            "sqrt" -> "\\sqrt{" + inner + "}"
            "exp" -> "e^{" + inner + "}"
            "abs" -> "\\left|" + inner + "\\right|"
            "ln" -> "\\ln\\left(" + inner + "\\right)"
            "log" -> "\\log\\left(" + inner + "\\right)"
            "asin" -> "\\arcsin\\left(" + inner + "\\right)"
            "acos" -> "\\arccos\\left(" + inner + "\\right)"
            "atan" -> "\\arctan\\left(" + inner + "\\right)"
            else -> "\\" + e.name + "\\left(" + inner + "\\right)"
        }
    }

    // ----- racines -----
    private fun safe(f: (Double) -> Double, x: Double): Double {
        return try {
            val v = f(x)
            if (v.isNaN() || v.isInfinite()) Double.NaN else v
        } catch (e: Exception) {
            Double.NaN
        }
    }

    private fun bisect(f: (Double) -> Double, a0: Double, b0: Double): Double {
        var a = a0
        var b = b0
        var fa = safe(f, a)
        for (i in 0 until 90) {
            val m = (a + b) / 2
            val fm = safe(f, m)
            if (fm.isNaN()) break
            if (fa * fm <= 0) b = m else { a = m; fa = fm }
        }
        return (a + b) / 2
    }

    private fun refineMin(f: (Double) -> Double, a0: Double, b0: Double): Double {
        var a = a0
        var b = b0
        for (i in 0 until 80) {
            val m1 = a + (b - a) / 3
            val m2 = b - (b - a) / 3
            if (Math.abs(safe(f, m1)) < Math.abs(safe(f, m2))) b = m2 else a = m1
        }
        return (a + b) / 2
    }

    private fun addRoot(out: ArrayList<Double>, r: Double) {
        for (x in out) if (Math.abs(x - r) < 1e-6) return
        out.add(r)
    }

    fun roots(f: (Double) -> Double, lo: Double, hi: Double, n: Int): List<Double> {
        val out = ArrayList<Double>()
        val h = (hi - lo) / n
        var x0 = lo
        var y0 = safe(f, x0)
        var yPrev = Double.NaN
        for (i in 1..n) {
            val x1 = lo + h * i
            val y1 = safe(f, x1)
            if (!y0.isNaN() && !y1.isNaN()) {
                if (y0 == 0.0) addRoot(out, x0)
                else if (y0 * y1 < 0) {
                    val r = bisect(f, x0, x1)
                    if (Math.abs(safe(f, r)) < 1e-6) addRoot(out, r)
                }
            }
            if (i >= 2 && !yPrev.isNaN() && !y0.isNaN() && !y1.isNaN()) {
                val a = Math.abs(yPrev)
                val b = Math.abs(y0)
                val c = Math.abs(y1)
                if (b < a && b <= c && b < 1e-3 * (1 + a)) {
                    val r = refineMin(f, x0 - h, x1)
                    if (Math.abs(safe(f, r)) < 1e-7) addRoot(out, r)
                }
            }
            yPrev = y0
            x0 = x1
            y0 = y1
        }
        return out.sorted()
    }

    fun rootsAuto(f: (Double) -> Double): List<Double> {
        val r = roots(f, -50.0, 50.0, 4000)
        if (r.isNotEmpty()) return r
        return roots(f, -1000.0, 1000.0, 20000)
    }

    // ----- polynômes : racines rationnelles, factorisation -----
    private fun divisors(n: Long): List<Long> {
        val r = ArrayList<Long>()
        var i = 1L
        while (i * i <= n) {
            if (n % i == 0L) { r.add(i); if (i != n / i) r.add(n / i) }
            i++
        }
        return r.sorted()
    }

    private fun findRatRoot(p: Poly): Frac? {
        var l = BigInteger.ONE
        for (c in p.c) l = l.divide(l.gcd(c.d)).multiply(c.d)
        val ints = p.c.map { (it * Frac.make(l, BigInteger.ONE)).n }
        val a0 = ints[0].abs()
        val an = ints[ints.size - 1].abs()
        if (a0.signum() == 0) return Frac.ZERO
        if (a0.bitLength() > 40 || an.bitLength() > 40) return null
        val ps = divisors(a0.toLong())
        val qs = divisors(an.toLong())
        for (q in qs) for (pp in ps) for (sg in intArrayOf(1, -1)) {
            val r = Frac.make(BigInteger.valueOf(pp * sg), BigInteger.valueOf(q))
            if (p.eval(r).isZero()) return r
        }
        return null
    }

    /** Racines rationnelles avec multiplicité, et polynôme restant. */
    fun ratRoots(p0: Poly): Pair<List<Pair<Frac, Int>>, Poly> {
        var p = p0
        val roots = ArrayList<Pair<Frac, Int>>()
        var z = 0
        while (p.c.isNotEmpty() && p.c[0].isZero()) { p = Poly.of(p.c.drop(1)); z++ }
        if (z > 0) roots.add(Pair(Frac.ZERO, z))
        var guard = 0
        while (p.deg >= 1 && guard < 40) {
            guard++
            val r = findRatRoot(p) ?: break
            val lin = Poly.of(listOf(-r, Frac.ONE))
            var m = 0
            while (p.deg >= 1 && p.eval(r).isZero()) { p = p.divmod(lin).first; m++ }
            roots.add(Pair(r, m))
        }
        return Pair(roots, p)
    }

    fun polyRoots(p: Poly): List<Double> {
        val rr = ratRoots(p)
        val rest = rr.second
        val out = ArrayList<Double>()
        for (x in rr.first) out.add(x.first.toDouble())
        if (rest.deg == 2) {
            val a = rest.c[2]
            val b = rest.c[1]
            val c = rest.c[0]
            val d = b * b - Frac.of(4) * a * c
            if (d.sign() >= 0) {
                val sd = Math.sqrt(d.toDouble())
                out.add((-b.toDouble() - sd) / (2 * a.toDouble()))
                out.add((-b.toDouble() + sd) / (2 * a.toDouble()))
            }
        } else if (rest.deg >= 3) {
            out.addAll(rootsAuto { x -> rest.evalD(x) })
        }
        return out.distinct().sorted()
    }

    fun primitive(p: Poly): Poly {
        var l = BigInteger.ONE
        for (c in p.c) l = l.divide(l.gcd(c.d)).multiply(c.d)
        val ints = p.c.map { (it * Frac.make(l, BigInteger.ONE)).n }
        var g = BigInteger.ZERO
        for (v in ints) g = g.gcd(v)
        if (g.signum() == 0) return p
        val sign = if (ints[ints.size - 1].signum() < 0) BigInteger.ONE.negate() else BigInteger.ONE
        return Poly.of(ints.map { Frac.make(it.divide(g).multiply(sign), BigInteger.ONE) })
    }

    /** Forme factorisée (E) et indicateur : une factorisation a-t-elle été trouvée ? */
    fun factorE(p: Poly): Pair<E, Boolean> {
        val rr = ratRoots(p)
        if (rr.first.isEmpty()) return Pair(p.toE(), false)
        var prod = Poly.constant(Frac.ONE)
        val parts = ArrayList<E>()
        for (x in rr.first) {
            val r = x.first
            val fac = Poly.of(listOf(Frac.make(r.n.negate(), BigInteger.ONE), Frac.make(r.d, BigInteger.ONE)))
            prod = prod * fac.pow(x.second)
            parts.add(if (x.second == 1) fac.toE() else Pow(fac.toE(), num(x.second.toLong())))
        }
        if (rr.second.deg >= 1) {
            val rp = primitive(rr.second)
            prod = prod * rp
            parts.add(rp.toE())
        }
        val k = p.c[p.c.size - 1] / prod.c[prod.c.size - 1]
        var res: E? = if (k.isOne()) null else Num(k)
        for (pt in parts) res = if (res == null) pt else Mul(res, pt)
        return Pair(res ?: num(1), true)
    }

    // ----- intervalles et signes -----
    fun testPoint(lo: Double, hi: Double): Double {
        if (lo.isInfinite() && hi.isInfinite()) return 0.0
        if (lo.isInfinite()) return hi - 1
        if (hi.isInfinite()) return lo + 1
        return (lo + hi) / 2
    }

    private fun fnum(x: Double): String = if (x.isInfinite()) (if (x > 0) "+∞" else "−∞") else Calc.fmt(x)

    fun interval(lo: Double, hi: Double): String = "]" + fnum(lo) + " ; " + fnum(hi) + "["

    /** Ensemble des x tels que g(x) op 0, écrit avec des intervalles. */
    fun solveSign(g: (Double) -> Double, rootsIn: List<Double>, op: String): String {
        val roots = rootsIn.sorted()
        val strict = op == "<" || op == ">"
        val want = op.startsWith(">")
        val n = roots.size
        val inc = ArrayList<Boolean>()
        for (i in 0..n) {
            val lo = if (i == 0) Double.NEGATIVE_INFINITY else roots[i - 1]
            val hi = if (i == n) Double.POSITIVE_INFINITY else roots[i]
            val v = safe(g, testPoint(lo, hi))
            inc.add(!v.isNaN() && (if (want) v > 0 else v < 0))
            if (i < n) inc.add(!strict)
        }
        val parts = ArrayList<String>()
        var i = 0
        while (i < inc.size) {
            if (!inc[i]) { i++; continue }
            var j = i
            while (j + 1 < inc.size && inc[j + 1]) j++
            parts.add(atomsToText(roots, i, j))
            i = j + 1
        }
        return if (parts.isEmpty()) "∅ (aucune solution)" else parts.joinToString(" ∪ ")
    }

    private fun atomsToText(roots: List<Double>, i: Int, j: Int): String {
        val n = roots.size
        if (i == j && i % 2 == 1) return "{" + fnum(roots[(i - 1) / 2]) + "}"
        val lo = if (i % 2 == 0) (if (i / 2 == 0) Double.NEGATIVE_INFINITY else roots[i / 2 - 1]) else roots[(i - 1) / 2]
        val hi = if (j % 2 == 0) (if (j / 2 == n) Double.POSITIVE_INFINITY else roots[j / 2]) else roots[(j - 1) / 2]
        val lb = if (i % 2 == 1) "[" else "]"
        val rb = if (j % 2 == 1) "]" else "["
        return lb + fnum(lo) + " ; " + fnum(hi) + rb
    }
}
