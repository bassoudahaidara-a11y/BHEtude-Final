package com.bassouda.etude

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Salon Internet : fonctionne partout (5 km, 500 km...), sans compte et sans serveur à créer.
 * Les messages passent par un relais MQTT public gratuit, mais ils sont chiffrés (AES-256) avec un secret
 * qui n'est que dans le code d'invitation : le relais ne peut pas les lire.
 */
class Mqtt(private val host: String, private val topic: String, secret: String, private val me: String, private val ui: Listener) {
    interface Listener {
        fun onMessage(from: String, text: String)
        fun onState(text: String)
    }

    companion object {
        private val BROKERS = listOf("broker.emqx.io", "broker.hivemq.com")
        private val RND = SecureRandom()

        fun newSecret(n: Int): String {
            val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
            val sb = StringBuilder()
            for (i in 0 until n) sb.append(chars[RND.nextInt(chars.length)])
            return sb.toString()
        }

        private fun open(h: String, timeout: Int): SSLSocket {
            val plain = Socket()
            plain.connect(InetSocketAddress(h, 8883), timeout)
            val s = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plain, h, 8883, true) as SSLSocket
            val sp = s.sslParameters
            sp.endpointIdentificationAlgorithm = "HTTPS"
            s.sslParameters = sp
            s.soTimeout = timeout
            s.startHandshake()
            return s
        }

        /** Choisit le premier relais gratuit joignable. */
        fun pick(): String {
            for (h in BROKERS) {
                try {
                    val s = open(h, 6000)
                    s.close()
                    return h
                } catch (e: Exception) {
                }
            }
            throw Exception("aucun relais gratuit n'est joignable. Vérifie ta connexion internet.")
        }

        fun invite(h: String, room: String, key: String, name: String): String =
            "BH2-" + Base64.encodeToString(
                JSONObject().put("h", h).put("r", room).put("k", key).put("n", name).toString().toByteArray(Charsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        fun parse(code: String): JSONObject? {
            val m = Regex("BH2-([A-Za-z0-9_-]+)").find(code.trim()) ?: return null
            return try {
                val o = JSONObject(String(Base64.decode(m.groupValues[1], Base64.URL_SAFE), Charsets.UTF_8))
                if (!BROKERS.contains(o.optString("h")) || o.optString("r").isEmpty() || o.optString("k").isEmpty()) null else o
            } catch (e: Exception) {
                null
            }
        }
    }

    private val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(("bh-etude|" + secret).toByteArray(Charsets.UTF_8)), "AES")
    private val lock = Any()
    private val mine = HashSet<String>()
    @Volatile private var sock: SSLSocket? = null
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        Thread { loop() }.start()
    }

    fun stop() {
        running = false
        try { sock?.close() } catch (e: Exception) { }
        sock = null
    }

    private fun loop() {
        var fails = 0
        while (running) {
            try {
                ui.onState("Connexion au salon…")
                session()
                fails = 0
            } catch (e: Exception) {
                fails++
            }
            sock = null
            if (!running) break
            ui.onState("Connexion perdue, nouvelle tentative…")
            try { Thread.sleep(minOf(2000L * (fails + 1), 12000L)) } catch (e: InterruptedException) { }
        }
    }

    private fun writeRem(o: ByteArrayOutputStream, len: Int) {
        var x = len
        do {
            var d = x % 128
            x /= 128
            if (x > 0) d = d or 128
            o.write(d)
        } while (x > 0)
    }

    private fun remLen(ins: DataInputStream): Int {
        var m = 1
        var v = 0
        var more = true
        while (more) {
            val d = ins.readUnsignedByte()
            v += (d and 127) * m
            if ((d and 128) == 0) more = false else m *= 128
            if (m > 2097152) throw Exception("paquet incorrect")
        }
        return v
    }

    private fun session() {
        val s = open(host, 12000)
        val ins = DataInputStream(s.inputStream)
        val os = s.outputStream
        val cid = ("bh" + newSecret(10)).toByteArray(Charsets.UTF_8)
        val vb = ByteArrayOutputStream()
        vb.write(byteArrayOf(0, 4, 'M'.code.toByte(), 'Q'.code.toByte(), 'T'.code.toByte(), 'T'.code.toByte(), 4, 2, 0, 60))
        vb.write(cid.size shr 8)
        vb.write(cid.size and 255)
        vb.write(cid)
        val body = vb.toByteArray()
        val head = ByteArrayOutputStream()
        head.write(0x10)
        writeRem(head, body.size)
        synchronized(lock) { os.write(head.toByteArray()); os.write(body); os.flush() }

        val t = ins.readUnsignedByte()
        val n0 = remLen(ins)
        val ack = ByteArray(n0)
        ins.readFully(ack)
        if (t != 0x20 || n0 < 2 || ack[1].toInt() != 0) throw Exception("le relais a refusé la connexion")

        val tb = topic.toByteArray(Charsets.UTF_8)
        val sub = ByteArrayOutputStream()
        sub.write(0)
        sub.write(1)
        sub.write(tb.size shr 8)
        sub.write(tb.size and 255)
        sub.write(tb)
        sub.write(0)
        val sbytes = sub.toByteArray()
        val sh = ByteArrayOutputStream()
        sh.write(0x82)
        writeRem(sh, sbytes.size)
        synchronized(lock) { os.write(sh.toByteArray()); os.write(sbytes); os.flush() }

        sock = s
        s.soTimeout = 25000
        ui.onState("Connecté")
        while (running) {
            try {
                val b = ins.readUnsignedByte()
                val n = remLen(ins)
                val data = ByteArray(n)
                ins.readFully(data)
                handle(b, data)
            } catch (e: SocketTimeoutException) {
                synchronized(lock) { os.write(byteArrayOf(0xC0.toByte(), 0)); os.flush() }
            }
        }
        try { s.close() } catch (e: Exception) { }
    }

    private fun handle(b: Int, d: ByteArray) {
        if ((b shr 4) != 3 || d.size < 2) return
        val tl = ((d[0].toInt() and 0xFF) shl 8) or (d[1].toInt() and 0xFF)
        val qos = (b shr 1) and 3
        val off = 2 + tl + (if (qos > 0) 2 else 0)
        if (off > d.size) return
        val js = dec(String(d.copyOfRange(off, d.size), Charsets.UTF_8)) ?: return
        try {
            val o = JSONObject(js)
            val id = o.optString("i")
            val own = synchronized(mine) { mine.contains(id) }
            if (own) return
            ui.onMessage(o.optString("f"), o.optString("t"))
        } catch (e: Exception) {
        }
    }

    fun send(text: String) {
        val s = sock ?: throw Exception("pas encore connecté au salon, patiente quelques secondes.")
        val os = s.outputStream
        val tb = topic.toByteArray(Charsets.UTF_8)
        for (part in text.chunked(3000)) {
            val id = newSecret(12)
            synchronized(mine) { mine.add(id) }
            val json = JSONObject().put("f", me).put("t", part).put("i", id).toString()
            val payload = enc(json).toByteArray(Charsets.UTF_8)
            val body = ByteArrayOutputStream()
            body.write(tb.size shr 8)
            body.write(tb.size and 255)
            body.write(tb)
            body.write(payload)
            val bb = body.toByteArray()
            val h = ByteArrayOutputStream()
            h.write(0x30)
            writeRem(h, bb.size)
            synchronized(lock) { os.write(h.toByteArray()); os.write(bb); os.flush() }
        }
    }

    private fun enc(s: String): String {
        val iv = ByteArray(12)
        RND.nextBytes(iv)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = c.doFinal(s.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    private fun dec(s: String): String? {
        return try {
            val all = Base64.decode(s, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, all.copyOfRange(0, 12)))
            String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}
