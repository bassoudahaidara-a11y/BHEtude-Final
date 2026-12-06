package com.bassouda.etude

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    val BG = 0xFF08122B.toInt()
    val CARD = 0xFF12224A.toInt()
    val ACC = 0xFF2F80ED.toInt()
    val CYAN = 0xFF00D4FF.toInt()
    val SYS = Prompts.SYS

    private lateinit var prefs: SharedPreferences
    lateinit var lessonBox: EditText
    lateinit var lessonOut: RichOut
    private lateinit var videoView: VideoView
    private lateinit var understandBox: EditText
    private lateinit var understandOut: RichOut
    private lateinit var quizLog: RichOut
    private lateinit var quizAnswer: EditText
    private lateinit var speakCheck: CheckBox
    private lateinit var badge: TextView
    private lateinit var cardsTab: CardsTab
    private lateinit var msgTab: MsgTab
    val tools: Tools by lazy { Tools(this) }
    private val tabs = ArrayList<View>()
    private val tabBtns = ArrayList<Button>()
    private var tts: TextToSpeech? = null
    private var ttsOk = false
    private var recognizer: SpeechRecognizer? = null
    private var pendingTarget: EditText? = null
    private var videoUri: Uri? = null
    private var quiz = JSONArray()
    private val logSb = StringBuilder()
    private lateinit var daily: TextView
    private var ttsRate = 0.95f
    var curTab = 0
    var onDictated: ((EditText) -> Unit)? = null
    @Volatile var netOk = true
    var forceOffline = false
    private var nearbyCb: ((Boolean) -> Unit)? = null
    private var nearbyEssential: List<String> = emptyList()
    private var lq: List<Local.QA> = emptyList()
    private var lqI = 0
    private var lqScore = 0
    private var lqGood = 0
    private var lqMode = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        prefs = Store.p
        Groq.key = prefs.getString("key", "") ?: ""
        forceOffline = prefs.getBoolean("offline", false)
        Md.fontPx = prefs.getInt("fs", 16)
        ttsRate = prefs.getInt("sr", 95) / 100f
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) { tts?.language = Locale.FRENCH; tts?.setSpeechRate(ttsRate); ttsOk = true }
        }
        cardsTab = CardsTab(this)
        msgTab = MsgTab(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(BG)
        root.setOnApplyWindowInsetsListener { v, ins ->
            val i = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            ins
        }
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(16), dp(10), dp(16), dp(6))
        val tcol = LinearLayout(this)
        tcol.orientation = LinearLayout.VERTICAL
        val title = TextView(this)
        title.text = "BH Étude"
        title.textSize = 24f
        title.setTextColor(CYAN)
        title.typeface = Typeface.DEFAULT_BOLD
        badge = TextView(this)
        badge.textSize = 11f
        tcol.addView(title)
        daily = TextView(this)
        daily.textSize = 11f
        daily.setTextColor(0xFF8FB8FF.toInt())
        tcol.addView(badge)
        tcol.addView(daily)
        head.addView(tcol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(btn("☰ Menu", CARD) { tools.menu() })
        root.addView(head)

        val frame = FrameLayout(this)
        tabs.add(lessonTab())
        tabs.add(understandTab())
        tabs.add(quizTab())
        tabs.add(cardsTab.build())
        tabs.add(msgTab.build())
        for (t in tabs) frame.addView(t, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        lessonBox.setText(prefs.getString("lesson", "") ?: "")
        Coach(this).attach(frame)
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val bar = LinearLayout(this)
        val names = listOf("📖\nLeçon", "✍️\nCompris", "🎯\nÉvaluer", "🗂\nCartes", "💬\nSalon")
        for (i in names.indices) {
            val tb = btn(names[i], CARD) { show(i) }
            tb.textSize = 11f
            tb.minHeight = 0
            tb.setPadding(0, dp(6), 0, dp(6))
            tabBtns.add(tb)
            bar.addView(tb, w1())
        }
        root.addView(bar)
        setContentView(root)
        show(0)
        initNet()
        updateBadge()
        if (Groq.key.isBlank() && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply()
            askKey()
        }
    }

    // ---------- réseau et mode ----------
    private fun initNet() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            netOk = cm.activeNetwork != null
            Md.offline = !netOk
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: Network) { netOk = true; Md.offline = false; runOnUiThread { updateBadge() } }
                override fun onLost(n: Network) { netOk = false; Md.offline = true; runOnUiThread { updateBadge() } }
            })
        } catch (e: Exception) {
        }
    }

    fun useOnline(): Boolean = !forceOffline && netOk && Groq.key.isNotBlank()

    fun updateBadge() {
        if (!::badge.isInitialized) return
        val orange = 0xFFFFB74D.toInt()
        if (forceOffline) { badge.text = "🟠 Mode hors ligne choisi · moteur BH local"; badge.setTextColor(orange) }
        else if (!netOk) { badge.text = "🟠 Pas d'internet · moteur BH local"; badge.setTextColor(orange) }
        else if (Groq.key.isBlank()) { badge.text = "🟠 Pas de clé Groq · moteur BH local"; badge.setTextColor(orange) }
        else { badge.text = "🟢 IA en ligne connectée"; badge.setTextColor(0xFF66BB6A.toInt()) }
        updateHeader()
    }

    fun updateHeader() {
        if (!::daily.isInitialized) return
        daily.text = "🔥 " + Store.streakNow() + " j · ⭐ " + Store.xpToday() + "/30 · 🗂 " + Store.dueCount() + " à revoir"
    }

    override fun onResume() {
        super.onResume()
        updateBadge()
    }

    fun toast(s: String) { Toast.makeText(this, s, Toast.LENGTH_LONG).show() }

    // ---------- helpers UI ----------
    fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    fun shape(c: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(c)
        g.cornerRadius = dp(14).toFloat()
        return g
    }
    fun btn(text: String, color: Int = ACC, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.textSize = 14f
        val dark = Color.rgb((Color.red(color) * 0.78f).toInt(), (Color.green(color) * 0.78f).toInt(), (Color.blue(color) * 0.78f).toInt())
        val g = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(color, dark))
        g.cornerRadius = dp(16).toFloat()
        b.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), g, null)
        b.setOnClickListener { onClick() }
        return b
    }
    fun w1(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        p.setMargins(dp(3), dp(4), dp(3), dp(4))
        return p
    }
    fun row(): LinearLayout = LinearLayout(this)
    fun page(): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(14), dp(6), dp(14), dp(20))
        return l
    }
    fun wrap(l: LinearLayout): View { val s = ScrollView(this); s.addView(l); return s }
    fun label(t: String): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = 18f
        v.setTextColor(CYAN)
        v.typeface = Typeface.DEFAULT_BOLD
        v.setPadding(0, dp(6), 0, dp(8))
        return v
    }
    fun edit(hint: String, lines: Int): EditText {
        val e = EditText(this)
        e.hint = hint
        e.setHintTextColor(0xFF8899BB.toInt())
        e.setTextColor(Color.WHITE)
        e.minLines = lines
        e.gravity = Gravity.TOP
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        e.background = shape(CARD)
        e.setPadding(dp(12), dp(12), dp(12), dp(12))
        return e
    }
    fun out(): TextView {
        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.textSize = 16f
        t.setTextIsSelectable(true)
        t.background = shape(CARD)
        t.setPadding(dp(12), dp(12), dp(12), dp(12))
        t.setLineSpacing(0f, 1.15f)
        return t
    }
    fun show(i: Int) {
        curTab = i
        updateHeader()
        for (k in tabs.indices) tabs[k].visibility = if (k == i) View.VISIBLE else View.GONE
        for (k in tabBtns.indices) tabBtns[k].background = shape(if (k == i) ACC else CARD)
        tabs[i].alpha = 0f
        tabs[i].animate().alpha(1f).setDuration(200).start()
    }

    fun askKey() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val k = EditText(this)
        k.hint = "Clé Groq (gsk_…), facultative"
        k.setSingleLine(true)
        k.setText(Groq.key)
        val off = CheckBox(this)
        off.text = "Mode hors ligne permanent (moteur BH local)"
        off.isChecked = forceOffline
        val fsL = TextView(this)
        fsL.text = "Taille du texte : " + Md.fontPx
        val fs = SeekBar(this)
        fs.max = 14
        fs.progress = (Md.fontPx - 12).coerceIn(0, 14)
        fs.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { fsL.text = "Taille du texte : " + (p + 12) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        val srL = TextView(this)
        srL.text = "Vitesse de la voix : " + (ttsRate * 100).toInt() + " %"
        val sr = SeekBar(this)
        sr.max = 80
        sr.progress = ((ttsRate * 100).toInt() - 60).coerceIn(0, 80)
        sr.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { srL.text = "Vitesse de la voix : " + (p + 60) + " %" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        box.addView(k)
        box.addView(off)
        box.addView(fsL)
        box.addView(fs)
        box.addView(srL)
        box.addView(sr)
        AlertDialog.Builder(this).setTitle("Réglages").setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                Groq.key = k.text.toString().trim()
                forceOffline = off.isChecked
                Md.fontPx = fs.progress + 12
                ttsRate = (sr.progress + 60) / 100f
                tts?.setSpeechRate(ttsRate)
                prefs.edit().putString("key", Groq.key).putBoolean("offline", forceOffline)
                    .putInt("fs", Md.fontPx).putInt("sr", (ttsRate * 100).toInt()).apply()
                updateBadge()
                if (Groq.key.isEmpty() || forceOffline) toast("Réglages enregistrés. Le moteur BH hors ligne sera utilisé.")
                else {
                    toast("Test de la clé en cours…")
                    bg({ Groq.test() }) { r -> toast(r) }
                }
            }
            .setNegativeButton("Plus tard", null).show()
    }

    fun bg(work: () -> String, done: (String) -> Unit) {
        Thread {
            val r = try { work() } catch (e: Exception) { "Erreur : " + (e.message ?: "inconnue") }
            runOnUiThread { done(r) }
        }.start()
    }

    fun speak(text: String) {
        val say = Md.speakable(text)
        if (ttsOk && say.isNotBlank()) tts?.speak(say.take(3900), TextToSpeech.QUEUE_FLUSH, null, "bh")
    }

    fun stopSpeak() { tts?.stop() }

    // ---------- sauvegarde ----------
    fun startExport() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/json"
        i.putExtra(Intent.EXTRA_TITLE, "sauvegarde-bh-etude.json")
        startActivityForResult(i, 20)
    }

    fun startImport() { pick("*/*", 21) }

    private fun writeBackup(uri: Uri) {
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray(Charsets.UTF_8)) }
            toast("Sauvegarde enregistrée ✅")
        } catch (e: Exception) {
            toast("Sauvegarde impossible : " + (e.message ?: "erreur"))
        }
    }

    private fun readBackup(uri: Uri) {
        try {
            val t = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw Exception("fichier illisible")
            Store.importJson(t)
            toast("Sauvegarde restaurée ✅ Ferme puis rouvre l'application pour tout voir.")
            updateHeader()
        } catch (e: Exception) {
            toast("Restauration impossible : " + (e.message ?: "fichier incorrect"))
        }
    }

    // ---------- Onglet 1 : leçon ----------
    private fun lessonTab(): View {
        val l = page()
        l.addView(label("Ma leçon"))
        lessonBox = edit("Écris, dicte ou colle ton cours ici, ou importe un PDF, une image, une vidéo…", 6)
        l.addView(lessonBox)
        val r1 = row()
        r1.addView(btn("📄 PDF") { pick("application/pdf", 10) }, w1())
        r1.addView(btn("🖼 Image") { pick("image/*", 11) }, w1())
        r1.addView(btn("🎬 Vidéo") { pick("video/*", 12) }, w1())
        l.addView(r1)
        videoView = VideoView(this)
        videoView.visibility = View.GONE
        l.addView(videoView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        l.addView(btn("📸 Expliquer cet instant de la vidéo", 0xFF1B8A5A.toInt()) { explainFrame() })
        val r2 = row()
        r2.addView(btn("Résumé") { ai("resume", "Fais un résumé clair et structuré de cette leçon.") }, w1())
        r2.addView(btn("Explique + exemples") { ai("explique", "Explique cette leçon comme un bon professeur, étape par étape, avec au moins trois exemples concrets et simples.") }, w1())
        l.addView(r2)
        val r3 = row()
        r3.addView(btn("Fiche de révision") { ai("fiche", "Fais une fiche de révision : un tableau des notions à retenir, les formules importantes, et un mini-exemple pour chacune.") }, w1())
        r3.addView(btn("🔊 Lire la réponse") { speak(lessonOut.text) }, w1())
        l.addView(r3)
        val r4 = row()
        r4.addView(btn("🎤 Dicter", ACC) { dictate(lessonBox) }, w1())
        r4.addView(btn("🔊 Lire ma leçon", ACC) { speak(lessonBox.text.toString()) }, w1())
        l.addView(r4)
        val r5 = row()
        r5.addView(btn("💾 Enregistrer", CARD) { tools.saveCurrent() }, w1())
        r5.addView(btn("🗂 Créer cartes", CARD) { cardsTab.createFromLesson() }, w1())
        r5.addView(btn("📤 Partager", CARD) { shareLesson() }, w1())
        l.addView(r5)
        lessonOut = RichOut(this)
        l.addView(lessonOut.view)
        return wrap(l)
    }

    private fun shareLesson() {
        val t = (if (lessonOut.text.length > 20) lessonOut.text else lessonBox.text.toString()).trim()
        if (t.isEmpty()) { toast("Rien à partager."); return }
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, t)
        startActivity(Intent.createChooser(i, "Partager"))
    }

    private fun ai(kind: String, instr: String) {
        val src = lessonBox.text.toString().trim()
        if (src.isEmpty()) { lessonOut.text = "Ajoute d'abord une leçon (texte, PDF, image ou vidéo)."; return }
        val on = useOnline()
        lessonOut.text = if (on) "Je réfléchis…" else "Je travaille hors ligne…"
        bg({
            if (on) {
                try { Groq.ask(SYS, instr + "\n\nLEÇON :\n" + Local.condense(src, 6000)) }
                catch (e: Exception) { Local.byKind(kind, src) + "\n\n(L'IA en ligne n'a pas répondu : " + (e.message ?: "erreur") + ". Voici la réponse du moteur BH hors ligne.)" }
            } else Local.byKind(kind, src)
        }) { lessonOut.text = it; Store.gain(3) }
    }

    private fun pick(mime: String, code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = mime
        startActivityForResult(i, code)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (res != RESULT_OK || uri == null) return
        when (req) { 10 -> importPdf(uri); 11 -> importImage(uri); 12 -> importVideo(uri); 20 -> writeBackup(uri); 21 -> readBackup(uri) }
    }

    private fun gotText(r: String, what: String) {
        if (r.startsWith("Erreur")) lessonOut.text = r
        else if (r.isBlank()) lessonOut.text = "Aucun texte lisible trouvé. Essaie avec un document plus net."
        else { lessonBox.setText(r); lessonOut.text = what + " importé. Choisis maintenant Résumé ou Explique + exemples."; Store.gain(2) }
    }

    private fun importPdf(uri: Uri) {
        lessonOut.text = "Ouverture du PDF…"
        bg({ PdfText.pageCount(this, uri).toString() }) { r ->
            val n = r.toIntOrNull()
            if (n == null) lessonOut.text = r
            else if (n <= 25) readPdf(uri, 1, n)
            else askRange(uri, n)
        }
    }

    private fun askRange(uri: Uri, n: Int) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val e1 = EditText(this)
        e1.hint = "De la page"
        e1.inputType = InputType.TYPE_CLASS_NUMBER
        e1.setText("1")
        val e2 = EditText(this)
        e2.hint = "À la page"
        e2.inputType = InputType.TYPE_CLASS_NUMBER
        e2.setText(minOf(n, 25).toString())
        box.addView(e1)
        box.addView(e2)
        AlertDialog.Builder(this).setTitle("Ce PDF a " + n + " pages")
            .setMessage("Choisis les pages à lire (30 pages maximum à la fois). Tu pourras importer la suite ensuite.").setView(box)
            .setPositiveButton("Lire") { _, _ ->
                val from = (e1.text.toString().toIntOrNull() ?: 1).coerceIn(1, n)
                val to = (e2.text.toString().toIntOrNull() ?: minOf(n, 25)).coerceIn(from, minOf(n, from + 29))
                readPdf(uri, from, to)
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun readPdf(uri: Uri, from: Int, to: Int) {
        lessonOut.text = "Lecture du PDF…"
        bg({ PdfText.read(this, uri, from, to) { m -> runOnUiThread { lessonOut.text = m } } }) { gotText(it, "PDF (pages " + from + " à " + to + ")") }
    }

    /** Image : IA en ligne si possible (une seule demande), sinon lecture hors ligne sur le téléphone. */
    private fun readImage(bm: Bitmap, on: Boolean): String {
        if (on) {
            try {
                return Groq.askImages("Tu transcris une page de cahier ou de livre.", "Recopie fidèlement tout le texte de cette image (formules comprises). S'il n'y a pas de texte, décris-la pour un élève.", listOf(bm))
            } catch (e: Exception) {
            }
        }
        return Ocr.read(bm).trim()
    }

    private fun importImage(uri: Uri) {
        val on = useOnline()
        lessonOut.text = if (on) "Lecture de l'image…" else "Lecture de l'image hors ligne…"
        bg({
            val opt = BitmapFactory.Options()
            opt.inSampleSize = 2
            val bm = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opt) } ?: throw Exception("Image illisible")
            readImage(bm, on)
        }) { gotText(it, "Image") }
    }

    private fun importVideo(uri: Uri) {
        videoUri = uri
        videoView.visibility = View.VISIBLE
        videoView.setVideoURI(uri)
        videoView.setMediaController(MediaController(this))
        videoView.seekTo(100)
        lessonOut.text = "Vidéo chargée. Touche-la pour lancer ou mettre en pause, arrête-toi sur l'instant voulu, puis touche « Expliquer cet instant »."
    }

    private fun explainFrame() {
        val u = videoUri
        if (u == null) { lessonOut.text = "Importe d'abord une vidéo."; return }
        val on = useOnline()
        val pos = videoView.currentPosition * 1000L
        lessonOut.text = "J'observe la vidéo…"
        bg({
            val md = MediaMetadataRetriever()
            md.setDataSource(this, u)
            val bm = md.getFrameAtTime(pos, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            md.release()
            if (bm == null) throw Exception("Image de la vidéo introuvable")
            var res = ""
            if (on) {
                try { res = Groq.askImages(SYS, "Voici une image d'une vidéo de cours. Explique précisément ce qu'elle montre, comme un professeur, avec des exemples.", listOf(bm)) }
                catch (e: Exception) { res = "" }
            }
            if (res.isBlank()) {
                val t = Ocr.read(bm).trim()
                res = if (t.isEmpty()) "Je ne vois pas de texte sur cette image de la vidéo." else "## Texte lu sur l'image\n" + t
            }
            res
        }) { lessonOut.text = it }
    }

    // ---------- Onglet 2 : ma compréhension ----------
    private fun understandTab(): View {
        val l = page()
        l.addView(label("Ce que j'ai compris"))
        val tip = out()
        tip.text = "Écris ou dis ce que tu as compris de la leçon, avec tes mots. Plus tu expliques, mieux je peux t'aider : je compare avec ta leçon, je corrige, je complète et je te propose de quoi te tester."
        l.addView(tip)
        understandBox = edit("Ex. : La photosynthèse permet aux plantes de fabriquer leur nourriture avec la lumière…", 7)
        l.addView(understandBox)
        val r = row()
        r.addView(btn("🎤 Parler") { dictate(understandBox) }, w1())
        r.addView(btn("✅ Vérifier") { understandAction("check") }, w1())
        l.addView(r)
        val r2 = row()
        r2.addView(btn("✍️ Corriger mon texte") { understandAction("fix") }, w1())
        r2.addView(btn("🧒 Réexpliquer simplement") { understandAction("simple") }, w1())
        l.addView(r2)
        val r3 = row()
        r3.addView(btn("🔊 Lire", CARD) { speak(understandOut.text) }, w1())
        r3.addView(btn("🗑 Effacer", CARD) { understandBox.setText(""); understandOut.text = "" }, w1())
        l.addView(r3)
        understandOut = RichOut(this)
        l.addView(understandOut.view)
        return wrap(l)
    }

    private fun localUnderstand(kind: String, raw: String, mine: String): String = when (kind) {
        "fix" -> Local.complete(raw, mine)
        "simple" -> Local.explain(raw)
        else -> Local.check(raw, mine)
    }

    private fun understandAction(kind: String) {
        val mine = understandBox.text.toString().trim()
        val raw = lessonBox.text.toString().trim()
        if (kind != "simple" && mine.isEmpty()) { understandOut.text = "Écris ou dis d'abord ce que tu as compris."; return }
        if (kind == "simple" && raw.isEmpty()) { understandOut.text = "Ajoute d'abord une leçon dans l'onglet Leçon."; return }
        val on = useOnline()
        understandOut.text = if (on) "Je réfléchis…" else "Je travaille hors ligne…"
        val lesson = Local.condense(raw.ifEmpty { "(aucune leçon fournie : juge avec tes connaissances)" }, 5000)
        val head = "LEÇON :\n" + lesson + "\n\nCOMPRÉHENSION DE L'ÉLÈVE :\n" + mine + "\n\n"
        val prompt = when (kind) {
            "fix" -> head + "Réécris proprement la compréhension de l'élève : garde ses idées, corrige ses erreurs, complète ce qui manque. " +
                "Écris 6 à 10 phrases claires avec un exemple concret. Puis liste en dessous ce que tu as changé et pourquoi."
            "simple" -> "LEÇON :\n" + lesson + (if (mine.isNotEmpty()) "\n\nCE QUE L'ÉLÈVE A COMPRIS :\n" + mine else "") +
                "\n\nRéexplique cette leçon très simplement, comme à un enfant de 10 ans : une explication courte, deux exemples de la vie de tous les jours, puis une astuce pour retenir facilement."
            else -> head + "Analyse cette compréhension comme un vrai professeur. Réponds en Markdown, dans cet ordre : " +
                "1) ## Note sur 10, avec une phrase d'explication. " +
                "2) Un tableau Markdown avec les colonnes Idée importante | Ce que dit l'élève | Verdict (✅ juste, ⚠️ partiel, ❌ faux ou absent). " +
                "3) ## Ce qui est bien. " +
                "4) ## Erreurs et confusions (pour chaque erreur : ce que l'élève a dit, puis la correction). " +
                "5) ## Ce qui manque. " +
                "6) ## Explication corrigée et complète (un paragraphe clair avec un exemple concret). " +
                "7) ## Vérifie-toi : trois questions pour tester l'élève, sans donner les réponses. " +
                "8) ## Conseil pour progresser. Sois précis et encourageant."
        }
        bg({
            if (on) {
                try { Groq.ask(SYS, prompt) } catch (e: Exception) { localUnderstand(kind, raw, mine) }
            } else localUnderstand(kind, raw, mine)
        }) { understandOut.text = it; Store.gain(if (kind == "check") 5 else 3) }
    }

    // ---------- Onglet 3 : évaluation ----------
    private fun quizTab(): View {
        val l = page()
        l.addView(label("Évaluation"))
        speakCheck = CheckBox(this)
        speakCheck.text = "🔊 Lire les questions à voix haute"
        speakCheck.setTextColor(Color.WHITE)
        l.addView(speakCheck)
        l.addView(btn("Commencer l'évaluation") { startQuiz() })
        quizLog = RichOut(this)
        l.addView(quizLog.view)
        quizAnswer = edit("Ta réponse (écris ou parle)…", 3)
        l.addView(quizAnswer)
        val r = row()
        r.addView(btn("🎤 Parler") { dictate(quizAnswer) }, w1())
        r.addView(btn("Envoyer") { sendAnswer() }, w1())
        l.addView(r)
        return wrap(l)
    }

    private fun m(role: String, content: String): JSONObject = JSONObject().put("role", role).put("content", content)

    private fun startQuiz() {
        val src = lessonBox.text.toString().trim()
        if (src.isEmpty()) { quizLog.text = "Ajoute d'abord une leçon dans l'onglet Leçon."; return }
        logSb.setLength(0)
        quiz = JSONArray()
        if (!useOnline()) { startLocalQuiz(src); return }
        lqMode = false
        quiz.put(m("system", SYS + " Tu interroges l'élève sur la leçon fournie. Pose UNE seule question à la fois et attends sa réponse. " +
            "Après chaque réponse, dis si c'est juste, corrige en une ou deux phrases, puis pose la question suivante. " +
            "Après 5 questions, donne une note sur 20 et des conseils. LEÇON :\n" + Local.condense(src, 5000)))
        quiz.put(m("user", "Je suis prêt, pose-moi la première question."))
        quizLog.text = "Je prépare la première question…"
        turn()
    }

    private fun startLocalQuiz(src: String) {
        lq = Local.cloze(src, 6).shuffled()
        if (lq.isEmpty()) { quizLog.text = "Ta leçon est trop courte pour créer des questions. Ajoute plus de texte."; return }
        lqMode = true
        lqI = 0
        lqScore = 0
        lqGood = 0
        logSb.append(Md.bubble(false, "Moteur BH", "Évaluation hors ligne : " + lq.size + " questions. Réponds sans regarder ta leçon !"))
        askLocal()
    }

    private fun askLocal() {
        logSb.append(Md.bubble(false, "Moteur BH", "**Question " + (lqI + 1) + " sur " + lq.size + "**\n\n" + lq[lqI].q))
        quizLog.chat(logSb.toString())
        if (speakCheck.isChecked) speak(lq[lqI].q)
    }

    private fun localAnswer(ans: String) {
        val qa = lq[lqI]
        val g = Local.grade(ans, qa.a)
        logSb.append(Md.bubble(true, "", ans))
        val fb: String
        if (g == 2) { lqScore += 2; lqGood++; fb = "✅ Bravo, c'est juste !" }
        else if (g == 1) { lqScore += 1; fb = "🟡 Presque. Réponse attendue : **" + qa.a + "**" }
        else fb = "❌ Pas tout à fait. Réponse : **" + qa.a + "**"
        Store.gain(if (g == 2) 3 else 1)
        lqI++
        if (lqI >= lq.size) {
            val note = Math.round(lqScore * 20.0 / (lq.size * 2)).toInt()
            Store.addStat("qtot", lq.size.toLong())
            Store.addStat("qok", lqGood.toLong())
            val conseil = if (note >= 16) "Excellent travail !" else if (note >= 10) "C'est bien, relis les points ratés puis refais l'évaluation." else "Relis ta leçon, crée des cartes dans l'onglet Cartes et réessaie demain."
            logSb.append(Md.bubble(false, "Moteur BH", fb + "\n\n## Résultat : " + note + "/20\n" + conseil))
            lqMode = false
            quizLog.chat(logSb.toString())
        } else {
            logSb.append(Md.bubble(false, "Moteur BH", fb))
            askLocal()
        }
    }

    private fun sendAnswer() {
        val ans = quizAnswer.text.toString().trim()
        if (ans.isEmpty()) return
        if (lqMode) { quizAnswer.setText(""); localAnswer(ans); return }
        if (quiz.length() == 0) return
        quiz.put(m("user", ans))
        logSb.append(Md.bubble(true, "", ans))
        quizLog.chat(logSb.toString() + Md.bubble(false, "", "…"))
        quizAnswer.setText("")
        Store.gain(2)
        turn()
    }

    private fun turn() {
        bg({ Groq.chat(quiz) }) { r ->
            if (r.startsWith("Erreur")) {
                quiz.remove(quiz.length() - 1)
                quizLog.chat(logSb.toString() + Md.bubble(false, "", r + "\n\nTu peux passer en mode hors ligne dans ☰ Menu > Réglages."))
            } else {
                quiz.put(m("assistant", r))
                logSb.append(Md.bubble(false, "Professeur", r))
                quizLog.chat(logSb.toString())
                if (speakCheck.isChecked) speak(r)
            }
        }
    }

    // ---------- Voix ----------
    fun dictate(t: EditText) {
        pendingTarget = t
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        startListening()
    }

    /** Autorisations pour les salons de proximité (Bluetooth, Wi-Fi direct, localisation). */
    fun askNearby(cb: (Boolean) -> Unit) {
        val essential = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            essential.add(Manifest.permission.BLUETOOTH_ADVERTISE)
            essential.add(Manifest.permission.BLUETOOTH_CONNECT)
            essential.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= 33) essential.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        if (Build.VERSION.SDK_INT <= 30) essential.add(Manifest.permission.ACCESS_FINE_LOCATION)
        val all = ArrayList<String>(essential)
        if (!all.contains(Manifest.permission.ACCESS_FINE_LOCATION)) all.add(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = all.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        nearbyEssential = essential
        if (missing.isEmpty()) { cb(true); return }
        nearbyCb = cb
        requestPermissions(missing.toTypedArray(), 2)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startListening()
        if (requestCode == 2) {
            val cb = nearbyCb
            nearbyCb = null
            cb?.invoke(nearbyEssential.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED })
        }
    }

    private fun startListening() {
        val t = pendingTarget ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("La reconnaissance vocale n'est pas disponible sur ce téléphone.")
            return
        }
        recognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { Toast.makeText(this@MainActivity, "Je t'écoute…", Toast.LENGTH_SHORT).show() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) { Toast.makeText(this@MainActivity, "Je n'ai pas entendu, réessaie.", Toast.LENGTH_SHORT).show() }
            override fun onResults(r: Bundle?) {
                val s = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                val old = t.text.toString()
                t.setText(if (old.isEmpty()) s else old + " " + s)
                t.setSelection(t.text.length)
                onDictated?.invoke(t)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(a: Int, b: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
        if (!netOk) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        sr.startListening(i)
    }

    override fun onPause() {
        prefs.edit().putString("lesson", lessonBox.text.toString()).apply()
        super.onPause()
    }

    override fun onDestroy() {
        msgTab.stop()
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
