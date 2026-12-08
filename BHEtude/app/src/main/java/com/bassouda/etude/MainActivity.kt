package com.bassouda.etude

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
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
import android.widget.HorizontalScrollView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    val BG: Int get() = Theme.bg
    val TXT: Int get() = Theme.text
    val CARD: Int get() = Theme.card
    val CARD2: Int get() = Theme.card2
    val ACC: Int get() = Theme.accent
    val CYAN: Int get() = Theme.accent2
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
    val kbUi: KbUi by lazy { KbUi(this) }
    val examUi: ExamUi by lazy { ExamUi(this) }
    private var notifCb: (() -> Unit)? = null
    private val tabs = ArrayList<View>()
    private val tabBtns = ArrayList<View>()
    private val navLabels = ArrayList<TextView>()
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
        Store.init(this)
        Theme.load(Store.p)
        setTheme(if (Theme.light) R.style.Theme_BH_Light else R.style.Theme_BH)
        super.onCreate(b)
        KB.init(this)
        prefs = Store.p
        window.setBackgroundDrawable(ColorDrawable(Theme.bg))
        Reminder.schedule(this)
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
        head.setPadding(dp(14), dp(10), dp(14), dp(8))
        val logo = TextView(this)
        logo.text = "BH"
        logo.textSize = 17f
        logo.typeface = Typeface.DEFAULT_BOLD
        logo.setTextColor(Color.WHITE)
        logo.gravity = Gravity.CENTER
        val lg = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(CYAN, ACC))
        lg.cornerRadius = dp(12).toFloat()
        logo.background = lg
        head.addView(logo, LinearLayout.LayoutParams(dp(44), dp(44)))
        val tcol = LinearLayout(this)
        tcol.orientation = LinearLayout.VERTICAL
        tcol.setPadding(dp(12), 0, dp(8), 0)
        val title = TextView(this)
        title.text = "BH Étude"
        title.textSize = 20f
        title.setTextColor(Theme.text)
        title.typeface = Typeface.DEFAULT_BOLD
        badge = TextView(this)
        badge.textSize = 11f
        daily = TextView(this)
        daily.textSize = 11f
        daily.setTextColor(Theme.hint)
        tcol.addView(title)
        tcol.addView(badge)
        tcol.addView(daily)
        head.addView(tcol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val menuB = TextView(this)
        menuB.text = "☰"
        menuB.textSize = 22f
        menuB.setTextColor(Theme.text)
        menuB.gravity = Gravity.CENTER
        val mg = GradientDrawable()
        mg.setColor(CARD)
        mg.shape = GradientDrawable.OVAL
        menuB.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), mg, null)
        menuB.isClickable = true
        menuB.setOnClickListener { tools.menu() }
        head.addView(menuB, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(head)

        val frame = FrameLayout(this)
        tabs.add(lessonTab())
        tabs.add(understandTab())
        tabs.add(quizTab())
        tabs.add(cardsTab.build())
        tabs.add(msgTab.build())
        for (t in tabs) frame.addView(t, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        lessonBox.setText(prefs.getString("lesson", "") ?: "")
        restoreResults()
        Coach(this).attach(frame)
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val bar = LinearLayout(this)
        bar.setBackgroundColor(Theme.nav)
        bar.setPadding(dp(6), dp(4), dp(6), dp(4))
        val icons = listOf("📖", "✍️", "🎯", "🗂", "💬")
        val labels = listOf("Leçon", "Compris", "Évaluer", "Cartes", "Salon")
        for (i in icons.indices) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER
            item.setPadding(0, dp(6), 0, dp(6))
            val ic = TextView(this)
            ic.text = icons[i]
            ic.textSize = 20f
            ic.gravity = Gravity.CENTER
            val lb = TextView(this)
            lb.text = labels[i]
            lb.textSize = 11f
            lb.setTextColor(Theme.text)
            lb.gravity = Gravity.CENTER
            item.addView(ic)
            item.addView(lb)
            navLabels.add(lb)
            item.isClickable = true
            item.setOnClickListener { show(i) }
            tabBtns.add(item)
            bar.addView(item, w1())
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
        b.setTextColor(Theme.onColor(color))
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
    // ---------- composants de design ----------
    fun cardLp(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        p.setMargins(0, 0, 0, dp(12))
        return p
    }

    fun full(): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        p.setMargins(dp(3), dp(4), dp(3), dp(4))
        return p
    }

    fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        val g = GradientDrawable()
        g.setColor(CARD2)
        g.cornerRadius = dp(18).toFloat()
        g.setStroke(dp(1), Theme.stroke)
        c.background = g
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        return c
    }

    fun sectionTitle(t: String, hint: String?): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, 0, 0, dp(8))
        val a = TextView(this)
        a.text = t
        a.textSize = 17f
        a.setTextColor(Theme.text)
        a.typeface = Typeface.DEFAULT_BOLD
        box.addView(a)
        if (hint != null) {
            val h = TextView(this)
            h.text = hint
            h.textSize = 12f
            h.setTextColor(Theme.hint)
            box.addView(h)
        }
        return box
    }

    fun chip(text: String, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 12.5f
        t.setTextColor(Theme.text)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(8), dp(10), dp(8), dp(10))
        val g = GradientDrawable()
        g.setColor(CARD)
        g.cornerRadius = dp(22).toFloat()
        g.setStroke(dp(1), Theme.stroke)
        t.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), g, null)
        t.isClickable = true
        t.setOnClickListener { onClick() }
        return t
    }

    fun tile(emoji: String, title: String, sub: String, color: Int, onClick: () -> Unit): LinearLayout {
        val t = LinearLayout(this)
        t.orientation = LinearLayout.VERTICAL
        t.gravity = Gravity.CENTER
        t.setPadding(dp(8), dp(14), dp(8), dp(14))
        val dark = Color.rgb((Color.red(color) * 0.7f).toInt(), (Color.green(color) * 0.7f).toInt(), (Color.blue(color) * 0.7f).toInt())
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, dark))
        g.cornerRadius = dp(18).toFloat()
        t.background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), g, null)
        val e = TextView(this)
        e.text = emoji
        e.textSize = 26f
        e.gravity = Gravity.CENTER
        val a = TextView(this)
        a.text = title
        a.textSize = 15f
        a.setTextColor(Theme.onColor(color))
        a.typeface = Typeface.DEFAULT_BOLD
        a.gravity = Gravity.CENTER
        val s = TextView(this)
        s.text = sub
        s.textSize = 11f
        s.setTextColor(0xCCFFFFFF.toInt())
        s.gravity = Gravity.CENTER
        t.addView(e)
        t.addView(a)
        t.addView(s)
        t.isClickable = true
        t.setOnClickListener { onClick() }
        return t
    }

    fun copyText(s: String) {
        if (s.isBlank()) { toast("Rien à copier."); return }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("BH Étude", s))
        toast("Copié ✅")
    }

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
        e.setHintTextColor(Theme.hintEdit)
        e.setTextColor(Theme.text)
        e.minLines = lines
        e.gravity = Gravity.TOP
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        e.background = shape(CARD)
        e.setPadding(dp(12), dp(12), dp(12), dp(12))
        return e
    }
    fun out(): TextView {
        val t = TextView(this)
        t.setTextColor(Theme.text)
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
        for (k in tabBtns.indices) tabBtns[k].background = if (k == i) shape(ACC) else null
        for (k in navLabels.indices) navLabels[k].setTextColor(if (k == i) Color.WHITE else Theme.text)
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
        val thL = TextView(this)
        thL.text = "Thème"
        val rg = RadioGroup(this)
        rg.orientation = RadioGroup.HORIZONTAL
        val tn = listOf("🌙 Nuit", "☀️ Clair", "⬛ Noir")
        for (i in tn.indices) {
            val rb = RadioButton(this)
            rb.text = tn[i]
            rb.id = 300 + i
            rg.addView(rb)
        }
        rg.check(300 + Theme.mode)
        val acL = TextView(this)
        acL.text = "Couleur principale"
        var accSel = Theme.accentIdx
        val accRow = LinearLayout(this)
        val dots = ArrayList<TextView>()
        for (i in 0 until Theme.NAMES.size) {
            val dt = TextView(this)
            dt.gravity = Gravity.CENTER
            dt.setTextColor(Color.WHITE)
            dt.textSize = 18f
            dt.text = if (i == accSel) "✔" else ""
            val og = GradientDrawable()
            og.shape = GradientDrawable.OVAL
            og.setColor(Theme.accentOf(i))
            dt.background = og
            dt.setOnClickListener {
                accSel = i
                for (j in dots.indices) dots[j].text = if (j == accSel) "✔" else ""
            }
            dots.add(dt)
            val lp = LinearLayout.LayoutParams(dp(40), dp(40))
            lp.setMargins(0, dp(6), dp(10), dp(6))
            accRow.addView(dt, lp)
        }
        box.addView(thL)
        box.addView(rg)
        box.addView(acL)
        box.addView(accRow)
        AlertDialog.Builder(this).setTitle("Réglages").setView(ScrollView(this).also { it.addView(box) })
            .setPositiveButton("Enregistrer") { _, _ ->
                Groq.key = k.text.toString().trim()
                forceOffline = off.isChecked
                Md.fontPx = fs.progress + 12
                ttsRate = (sr.progress + 60) / 100f
                tts?.setSpeechRate(ttsRate)
                prefs.edit().putString("key", Groq.key).putBoolean("offline", forceOffline)
                    .putInt("fs", Md.fontPx).putInt("sr", (ttsRate * 100).toInt()).apply()
                updateBadge()
                val newMode = (rg.checkedRadioButtonId - 300).coerceIn(0, 2)
                if (newMode != Theme.mode || accSel != Theme.accentIdx) {
                    Theme.mode = newMode
                    Theme.accentIdx = accSel
                    Theme.save(prefs)
                    window.decorView.post { recreate() }
                }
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
    private val PARTS_RULE = "Découpe la leçon en parties (selon les titres ou les changements de sujet ; le texte peut contenir des repères [Partie n]). " +
        "Traite TOUTES les parties avec la même attention, y compris la fin de la leçon : aucune partie ne doit être plus courte que les autres. " +
        "Pour chaque partie, écris un titre « ### Partie n : … » puis son contenu. "

    private fun lessonTab(): View {
        val l = page()
        // 1. Ma leçon
        val src = card()
        src.addView(sectionTitle("📥 Ma leçon", "Écris, dicte, colle ou importe ton cours"))
        lessonBox = edit("Écris ou colle ton cours ici…", 5)
        src.addView(lessonBox)
        val imp = row()
        imp.addView(chip("📄 PDF") { pick("application/pdf", 10) }, w1())
        imp.addView(chip("🖼 Image") { pick("image/*", 11) }, w1())
        imp.addView(chip("🎬 Vidéo") { pick("video/*", 12) }, w1())
        imp.addView(chip("📎 Fichier") { pick("*/*", 13) }, w1())
        src.addView(imp)
        videoView = VideoView(this)
        videoView.visibility = View.GONE
        src.addView(videoView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        src.addView(chip("📸 Expliquer l'image de la vidéo où je me suis arrêté") { explainFrame() }, full())
        l.addView(src, cardLp())

        // 2. Que veux-tu faire ?
        val act = card()
        act.addView(sectionTitle("✨ Que veux-tu faire ?", "Chaque réponse traite toutes les parties de la leçon, avec une synthèse générale en bas"))
        val g1 = row()
        g1.addView(tile("📝", "Résumé", "partie par partie", ACC) { summaryMenu() }, w1())
        g1.addView(tile("📖", "Explication", "partie par partie", 0xFF7C4DFF.toInt()) {
            ai("explique", PARTS_RULE + "Pour chaque partie, explique-la simplement comme un bon professeur (4 à 6 phrases) avec une analogie ou un exemple concret. " +
                "Termine par « ## Explication générale » qui relie les parties entre elles.")
        }, w1())
        act.addView(g1)
        val g2 = row()
        g2.addView(tile("💡", "Exemples", "pour chaque partie", 0xFFEF8F00.toInt()) {
            ai("exemples", PARTS_RULE + "Pour chaque partie, donne 2 exemples concrets et simples (avec les calculs si ce sont des maths). " +
                "Termine par « ## Exemples à retenir » avec les 3 meilleurs exemples de toute la leçon.")
        }, w1())
        g2.addView(tile("📋", "Fiche", "de révision", 0xFF1B8A5A.toInt()) {
            ai("fiche", "Fais une fiche de révision de TOUTE la leçon : un tableau des notions à retenir (une ligne par partie), les formules importantes, et un mini-exemple pour chaque notion.")
        }, w1())
        act.addView(g2)
        l.addView(act, cardLp())

        // 3. Outils
        val tl = card()
        tl.addView(sectionTitle("🧰 Outils", null))
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val tr = row()
        val items = listOf<Pair<String, () -> Unit>>(
            Pair("🎤 Dicter", { dictate(lessonBox) }),
            Pair("🔊 Lire ma leçon", { speak(lessonBox.text.toString()) }),
            Pair("💾 Enregistrer", { tools.saveCurrent() }),
            Pair("🗂 Créer des cartes", { cardsTab.createFromLesson() }),
            Pair("🧠 Ajouter à ma base", { addLessonToKb() }),
            Pair("🔎 Ma base", { kbUi.open() })
        )
        for (it2 in items) {
            val c = chip(it2.first, it2.second)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(3), dp(2), dp(3), dp(2))
            c.setPadding(dp(14), dp(10), dp(14), dp(10))
            tr.addView(c, lp)
        }
        hs.addView(tr)
        tl.addView(hs)
        l.addView(tl, cardLp())

        // 4. Résultat
        val res = card()
        res.addView(sectionTitle("📄 Résultat", "Résumé, explication, exemples et fiche sont préparés ensemble : change d'un clic"))
        val kh = HorizontalScrollView(this)
        kh.isHorizontalScrollBarEnabled = false
        val kr = row()
        for (k in listOf("resume", "explique", "exemples", "fiche")) {
            val c = chip(resLabels[k] ?: k) { onResultChip(k) }
            c.setPadding(dp(14), dp(10), dp(14), dp(10))
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(3), dp(2), dp(3), dp(6))
            resChips[k] = c
            kr.addView(c, lp)
        }
        kh.addView(kr)
        res.addView(kh)
        lessonOut = RichOut(this)
        res.addView(lessonOut.view)
        val rr = row()
        rr.addView(chip("🔊 Lire") { speak(lessonOut.text) }, w1())
        rr.addView(chip("📋 Copier") { copyText(lessonOut.text) }, w1())
        rr.addView(chip("📤 Partager") { shareLesson() }, w1())
        res.addView(rr)
        l.addView(res, cardLp())
        return wrap(l)
    }

    private fun summaryMenu() {
        val items = arrayOf("⚡ Court : 1 idée par partie", "📝 Moyen : l'essentiel de chaque partie", "📚 Détaillé : tout par partie")
        val prompts = arrayOf(
            PARTS_RULE + "Pour chaque partie, écris 1 à 2 phrases de résumé. Termine par « ## Résumé général » : 3 à 4 phrases pour toute la leçon.",
            PARTS_RULE + "Pour chaque partie, écris 3 à 4 points clés et ses mots clés. Termine par « ## Résumé général » : l'idée principale, 6 points clés pour toute la leçon et les mots clés.",
            PARTS_RULE + "Pour chaque partie, écris un résumé détaillé (5 à 7 points) avec les définitions, dates et chiffres importants. Termine par « ## Résumé général » : l'idée principale, 8 points clés, les définitions à retenir et les dates ou chiffres importants.")
        AlertDialog.Builder(this).setTitle("Quel résumé ?").setItems(items) { _, w -> ai("resume" + (w + 1), prompts[w]) }.show()
    }

    private fun addLessonToKb() {
        val t = lessonBox.text.toString().trim()
        if (t.length < 30) { toast("Écris ou importe d'abord une leçon."); return }
        val e = EditText(this)
        e.hint = "Titre du document"
        e.setText(t.lineSequence().first().take(40))
        AlertDialog.Builder(this).setTitle("Ajouter à ma base de connaissances").setView(e)
            .setPositiveButton("Ajouter") { _, _ ->
                KB.add(e.text.toString().trim().ifEmpty { "Sans titre" }, t, "leçon")
                Store.gain(3)
                toast("Ajouté à ma base 🧠 Le moteur hors ligne peut maintenant s'en servir.")
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun importDoc(uri: Uri) {
        if (DocReader.name(this, uri).lowercase().endsWith(".pdf")) { importPdf(uri); return }
        lessonOut.text = "Lecture du fichier…"
        bg({ DocReader.read(this, uri) { m -> runOnUiThread { lessonOut.text = m } } }) { gotText(it, "Fichier") }
    }

    fun pickMany(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, code)
    }

    private fun shareLesson() {
        val t = (if (lessonOut.text.length > 20) lessonOut.text else lessonBox.text.toString()).trim()
        if (t.isEmpty()) { toast("Rien à partager."); return }
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_TEXT, t)
        startActivity(Intent.createChooser(i, "Partager"))
    }

    // ---------- résultats captés (résumé, explication, exemples, fiche en même temps) ----------
    private val results = LinkedHashMap<String, String>()
    private var resHash = 0
    private var resKind = "resume"
    private val resLabels = mapOf("resume" to "📝 Résumé", "explique" to "📖 Explication", "exemples" to "💡 Exemples", "fiche" to "📋 Fiche")
    private val resChips = HashMap<String, TextView>()

    private fun refreshResChips() {
        for (e in resChips) {
            val has = results.containsKey(e.key)
            e.value.text = (if (has) "✓ " else "") + (resLabels[e.key] ?: e.key)
            e.value.alpha = if (has) 1f else 0.65f
        }
    }

    private fun saveResults() {
        prefs.edit().putInt("res_hash", resHash).putString("res_json", JSONObject(results as Map<*, *>).toString()).putString("res_kind", resKind).apply()
    }

    private fun restoreResults() {
        try {
            val h = prefs.getInt("res_hash", 0)
            if (h != 0 && h == lessonBox.text.toString().trim().hashCode()) {
                val o = JSONObject(prefs.getString("res_json", "{}") ?: "{}")
                val ks = o.keys()
                while (ks.hasNext()) { val k = ks.next(); results[k] = o.getString(k) }
                resHash = h
                resKind = prefs.getString("res_kind", "resume") ?: "resume"
                val v = results[resKind]
                if (v != null) lessonOut.text = v
            }
        } catch (e: Exception) {
        }
        refreshResChips()
    }

    private fun onResultChip(k: String) {
        val src = lessonBox.text.toString().trim()
        if (src.isNotEmpty() && src.hashCode() != resHash) { results.clear(); resHash = src.hashCode(); refreshResChips() }
        val v = results[k]
        if (v != null) { resKind = k; lessonOut.text = v; saveResults() }
        else generate(if (k == "resume") "resume2" else k, "", true)
    }

    private fun ai(kind0: String, instr: String) = generate(kind0, instr, false)

    private fun offlineKind(k: String): String = if (k == "resume") "resume2" else k

    /** En ligne : l'IA fait la demande ; hors ligne : le moteur BH prépare TOUT en même temps et le garde. */
    private fun generate(kind0: String, instr: String, forceOff: Boolean) {
        val src = lessonBox.text.toString().trim()
        if (src.isEmpty()) { lessonOut.text = "Ajoute d'abord une leçon (texte, PDF, image ou vidéo)."; return }
        val key = if (kind0.startsWith("resume")) "resume" else kind0
        val h = src.hashCode()
        if (h != resHash) { results.clear(); resHash = h }
        val on = !forceOff && useOnline()
        lessonOut.text = if (on) "Je réfléchis… (je traite chaque partie de la leçon). Tu peux aller dans un autre onglet, je garde le résultat."
        else "Je travaille hors ligne : je prépare le résumé, l'explication, les exemples et la fiche en même temps…"
        val have = HashSet<String>(results.keys)
        bg({
            val all = JSONObject()
            val main: String = if (on) {
                try { Groq.ask(SYS, instr + "\n\nLEÇON :\n" + Local.condenseBalanced(src, 7000)) }
                catch (e: Exception) { Local.byKind(kind0, src) + "\n\n(L'IA en ligne n'a pas répondu : " + (e.message ?: "erreur") + ". Voici la réponse du moteur BH hors ligne.)" }
            } else Local.byKind(kind0, src)
            all.put(key, main)
            for (k in listOf("resume", "explique", "exemples", "fiche")) {
                if (k == key) continue
                if (!on || !have.contains(k)) all.put(k, Local.byKind(offlineKind(k), src) + (if (on) "\n\n(Version hors ligne du moteur BH. Touche la tuile pour la version de l'IA.)" else ""))
            }
            all.toString()
        }) { r ->
            if (r.startsWith("Erreur")) lessonOut.text = r
            else {
                try {
                    val o = JSONObject(r)
                    val ks = o.keys()
                    while (ks.hasNext()) { val k = ks.next(); results[k] = o.getString(k) }
                } catch (e: Exception) {
                }
                resKind = key
                lessonOut.text = results[key] ?: ""
                refreshResChips()
                saveResults()
                Store.gain(3)
                toast("✅ Résultat capté : résumé, explication, exemples et fiche sont prêts. Change d'un clic dans « Résultat ».")
            }
        }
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
        if (res != RESULT_OK) return
        val uri = data?.data
        if (req == 30) {
            val uris = ArrayList<Uri>()
            val cd = data?.clipData
            if (cd != null) { for (i in 0 until cd.itemCount) uris.add(cd.getItemAt(i).uri) }
            else if (uri != null) uris.add(uri)
            kbUi.importFiles(uris)
            return
        }
        if (uri == null) return
        when (req) { 10 -> importPdf(uri); 11 -> importImage(uri); 12 -> importVideo(uri); 13 -> importDoc(uri); 20 -> writeBackup(uri); 21 -> readBackup(uri) }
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
        val c1 = card()
        c1.addView(sectionTitle("✍️ Ce que j'ai compris", "Explique la leçon avec tes mots : je compare avec ton cours, je corrige et je complète"))
        understandBox = edit("Ex. : La photosynthèse permet aux plantes de fabriquer leur nourriture avec la lumière…", 7)
        c1.addView(understandBox)
        val r = row()
        r.addView(chip("🎤 Parler") { dictate(understandBox) }, w1())
        r.addView(chip("🗑 Effacer") { understandBox.setText(""); understandOut.text = "" }, w1())
        c1.addView(r)
        l.addView(c1, cardLp())
        val c2 = card()
        c2.addView(sectionTitle("🔍 Que veux-tu faire ?", null))
        val g1 = row()
        g1.addView(tile("✅", "Vérifier", "note et corrections", ACC) { understandAction("check") }, w1())
        g1.addView(tile("✍️", "Corriger", "mon texte", 0xFF7C4DFF.toInt()) { understandAction("fix") }, w1())
        c2.addView(g1)
        val g2 = row()
        g2.addView(tile("🧒", "Réexpliquer", "très simplement", 0xFFEF8F00.toInt()) { understandAction("simple") }, w1())
        g2.addView(tile("🔊", "Écouter", "la réponse", 0xFF1B8A5A.toInt()) { speak(understandOut.text) }, w1())
        c2.addView(g2)
        l.addView(c2, cardLp())
        val c3 = card()
        c3.addView(sectionTitle("📄 Résultat", null))
        understandOut = RichOut(this)
        c3.addView(understandOut.view)
        l.addView(c3, cardLp())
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
        val c1 = card()
        c1.addView(sectionTitle("🎯 Évaluation", "Je te pose des questions sur ta leçon, une par une, et je te corrige"))
        speakCheck = CheckBox(this)
        speakCheck.text = "🔊 Lire les questions à voix haute"
        speakCheck.setTextColor(Theme.text)
        c1.addView(speakCheck)
        c1.addView(tile("▶️", "Commencer l'évaluation", "questions sur ma leçon", ACC) { startQuiz() }, full())
        l.addView(c1, cardLp())
        val c2 = card()
        c2.addView(sectionTitle("💬 Discussion", null))
        quizLog = RichOut(this)
        c2.addView(quizLog.view)
        quizAnswer = edit("Ta réponse (écris ou parle)…", 3)
        c2.addView(quizAnswer)
        val r = row()
        r.addView(chip("🎤 Parler") { dictate(quizAnswer) }, w1())
        r.addView(chip("📨 Envoyer") { sendAnswer() }, w1())
        c2.addView(r)
        l.addView(c2, cardLp())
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

    fun askNotif(cb: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifCb = cb
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 3)
        } else cb()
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
        if (requestCode == 3) {
            val ncb = notifCb
            notifCb = null
            if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) toast("Notifications refusées : autorise-les dans Paramètres > Applications > BH Étude pour recevoir les rappels.")
            ncb?.invoke()
        }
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
