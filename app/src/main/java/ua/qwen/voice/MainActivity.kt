package ua.qwen.voice

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {
    companion object {
        const val TALKER = QwenModels.TALKER
        const val MMPROJ = QwenModels.MMPROJ
        const val REF_HINT = "Сьогодні ми перевіряємо, як модель читає український текст, тримає наголоси та змінює емоцію від спокійної до дуже виразної."
    }
    data class Voice(val id: String, val label: String, val file: File, val transcript: String, val custom: Boolean)

    private val presetDefs = listOf(
        Triple("rent", "Рент — головний герой (чоловічий)", REF_HINT),
        Triple("misa", "Міса — маг вогню (жіночий)", REF_HINT),
        Triple("empee", "Емпі — фея-помічниця (жіночий)", REF_HINT),
        Triple("linka", "Лінка — героїня серії (жіночий)", REF_HINT),
        Triple("roger", "Роджер — лідер загону (чоловічий)", REF_HINT),
        Triple("uk-male", "Український чоловічий (тестовий)", "Цікаво лише тоді, коли випробуєш удачу. Смак азарту у невідомому."),
        Triple("uk-female", "Український жіночий (тестовий)", "Чому це, кінчико? Або ти помиляєшся."),
        Triple("ru-female", "Російський жіночий (тестовий)", "Деточка, ты мне ужасно нравишься. Подойди ко мне ближе. Знаете, я поцелую тебя."))
    private val styles = listOf(
        "" to "Нейтрально", "happy" to "Радісно (happy)", "sad" to "Сумно (sad)",
        "angry" to "Зло (angry)", "afraid" to "Налякано (afraid)", "excited" to "У захваті (excited)",
        "surprised" to "Здивовано (surprised)", "curious" to "Цікаво (curious)",
        "frustrated" to "Роздратовано (frustrated)", "annoyed" to "Трохи роздратовано (annoyed)",
        "amused" to "Весело, з усмішкою (amused)", "playful" to "Грайливо (playful)",
        "sarcastic" to "Саркастично (sarcastic)", "dramatic" to "Драматично (dramatic)",
        "assertive" to "Впевнено (assertive)", "encouraging" to "Підбадьорливо (encouraging)",
        "apologetic" to "Вибачаючись (apologetic)", "proud" to "Гордо (proud)",
        "affectionate" to "Ніжно (affectionate)", "soothing" to "Заспокійливо (soothing)",
        "nostalgic" to "Ностальгійно (nostalgic)", "disappointed" to "Розчаровано (disappointed)",
        "hesitant" to "Невпевнено (hesitant)", "thoughtful" to "Замислено (thoughtful)",
        "crying" to "Плачучи (crying)", "laughing" to "Сміючись (laughing)",
        "whispering" to "Пошепки (whispering)", "shouting" to "Кричучи (shouting)",
        "screaming" to "Верещачи (screaming)", "mumbling" to "Бурмочучи (mumbling)",
        "singing" to "Співаючи (singing)")

    // кольори
    private val night get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private val cBg get() = if (night) Color.parseColor("#121418") else Color.parseColor("#F4F6F8")
    private val cCard get() = if (night) Color.parseColor("#1E222A") else Color.WHITE
    private val cText get() = if (night) Color.parseColor("#ECEFF4") else Color.parseColor("#17202A")
    private val cMuted get() = if (night) Color.parseColor("#9AA4B2") else Color.parseColor("#5D6D7E")
    private val cAccent get() = Color.parseColor("#2E7CD6")
    private val cAccentText = Color.WHITE

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun tv(s: String, size: Float = 15f, bold: Boolean = false, muted: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(if (muted) cMuted else cText)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.15f)
        }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat(); setColor(cCard)
            setStroke(dp(1), if (night) Color.parseColor("#2C323C") else Color.parseColor("#E1E7ED"))
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        elevation = dp(1).toFloat()
    }
    private fun btn(s: String, primary: Boolean = false, click: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 16f
        setTextColor(if (primary) cAccentText else cText)
        background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(if (primary) cAccent else if (night) Color.parseColor("#2A303A") else Color.parseColor("#E8EEF4"))
        }
        setPadding(dp(12), dp(12), dp(12), dp(12))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        setOnClickListener { click() }
    }
    private fun smallBtn(s: String, click: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 14f; setTextColor(cText)
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (night) Color.parseColor("#2A303A") else Color.parseColor("#E8EEF4"))
        }
        setPadding(dp(10), dp(6), dp(10), dp(6))
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8); topMargin = dp(8) }
        setOnClickListener { click() }
    }
    private fun rowOf(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it) }
    }
    private fun screen(): Pair<ScrollView, LinearLayout> {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(20))
            setBackgroundColor(cBg)
        }
        return ScrollView(this).apply { setBackgroundColor(cBg); addView(root) } to root
    }

    // стан
    private var customVoices: List<VoiceStore.CustomVoice> = emptyList()
    private var voices: List<Voice> = emptyList()
    private lateinit var screens: List<View>
    private lateinit var tabBtns: List<Button>
    private lateinit var status: TextView
    private lateinit var welcomeCard: LinearLayout
    private lateinit var modelChip: TextView
    private lateinit var modelStatus: TextView
    private lateinit var voiceSpin: Spinner
    private lateinit var engineQwenBtn: Button
    private lateinit var engineHolosBtn: Button
    private lateinit var engineHint: TextView
    private lateinit var voiceCardRef: LinearLayout
    private lateinit var holosVoiceBox: LinearLayout
    private lateinit var holosVoiceSpin: Spinner
    private lateinit var holosSpeedSpin: Spinner
    private lateinit var styleCardRef: LinearLayout
    private lateinit var holosModelStatus: TextView
    private var engine: String
        get() = prefs.getString("engine", "qwen") ?: "qwen"
        set(v) = prefs.edit().putString("engine", v).apply()
    private lateinit var styleSpin: Spinner
    private lateinit var slightly: CheckBox
    private lateinit var textEdit: EditText
    private lateinit var refTextEdit: EditText
    private lateinit var refHint: TextView
    private lateinit var genBtn: Button
    private lateinit var playBtn: Button
    private lateinit var shareBtn: Button
    private lateinit var saveBtn: Button
    private lateinit var voicesBox: LinearLayout
    private lateinit var historyBox: LinearLayout
    private lateinit var recordStatus: TextView
    private lateinit var recordLevel: ProgressBar
    private lateinit var recordBtn: Button
    private lateinit var recordPlayBtn: Button
    private lateinit var recordSaveBtn: Button
    private var lastWav: String? = null
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var downloadingQwen = false

    // запис
    @Volatile private var recording = false
    private var recThread: Thread? = null
    private var recPcm: ByteArrayOutputStream? = null
    private var recStartMs = 0L
    @Volatile private var recLevel = 0
    private var recFile: File? = null

    private val prefs get() = getSharedPreferences("qwen", MODE_PRIVATE)
    private fun voicesDir() = File(filesDir, "voices").apply { mkdirs() }
    private fun modelFile(name: String) = File(File(filesDir, "models"), name)
    private fun modelsReady() = listOf(TALKER, MMPROJ).all {
        val f = modelFile(it); f.exists() && f.length() > 50_000_000
    }
    private fun holosDir() = File(filesDir, "holos")
    private fun holosReady() = HolosVoices.MODEL_FILES.all { (name, _) ->
        val f = File(holosDir(), name); f.exists() && HolosVoices.fileOk(name, f.length())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        copyPresets()
        reloadVoices()
        val main = buildMainScreen()
        val voicesScr = buildVoicesScreen()
        val historyScr = buildHistoryScreen()
        val modelsScr = buildModelsScreen()
        val helpScr = buildHelpScreen()
        screens = listOf(main, voicesScr, historyScr, modelsScr, helpScr)
        val frame = FrameLayout(this).apply {
            setBackgroundColor(cBg)
            screens.forEach { addView(it) }
        }
        val tabs = listOf("Озвучити", "Голоси", "Історія", "Моделі", "Довідка")
        tabBtns = tabs.mapIndexed { i, name ->
            Button(this).apply {
                text = name; isAllCaps = false; textSize = 13f
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                setPadding(dp(2), dp(10), dp(2), dp(10))
                setOnClickListener { showScreen(i) }
            }
        }
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(cCard)
            tabBtns.forEach { addView(it) }
        }
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(cBg)
            addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(tabBar, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(outer)
        showScreen(0)
        refreshEngineUI()
        refreshModels()
        refreshVoiceSpinner(prefs.getString("voiceId", "rent"))
        refreshVoicesList()
        refreshHistory()
        GenService.listener = { msg, done, path ->
            runOnUiThread {
                status.text = msg
                if (done) {
                    genBtn.isEnabled = true
                    if (path != null) {
                        lastWav = path
                        listOf(playBtn, shareBtn, saveBtn).forEach { it.isEnabled = true }
                    }
                    refreshHistory()
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
    }

    private fun showScreen(i: Int) {
        screens.forEachIndexed { idx, v -> v.visibility = if (idx == i) View.VISIBLE else View.GONE }
        tabBtns.forEachIndexed { idx, b ->
            b.setTextColor(if (idx == i) cAccent else cMuted)
            b.setTypeface(b.typeface, if (idx == i) Typeface.BOLD else Typeface.NORMAL)
            b.background = GradientDrawable().apply {
                setColor(if (idx == i) (if (night) Color.parseColor("#22344A") else Color.parseColor("#E3EFFA")) else cCard)
            }
        }
        if (i == 2) refreshHistory()
        if (i == 1) refreshVoicesList()
        if (i == 3) refreshModels()
    }

    // ---------- Екран «Озвучити» ----------
    private fun buildMainScreen(): View {
        val (scroll, root) = screen()
        root.addView(tv("Qwen Голос", 27f, bold = true))
        root.addView(tv("Українська озвучка з емоціями прямо на телефоні, без інтернету.", 14f, muted = true))

        welcomeCard = card()
        welcomeCard.addView(tv("Ласкаво просимо!", 18f, bold = true))
        welcomeCard.addView(tv(
            "Цей застосунок озвучує український текст голосом, який ви оберете, і вміє емоції: " +
            "радісно, сумно, зло, пошепки тощо. Все рахується на самому телефоні, інтернет не потрібен.\n\n" +
            "Є два движки: Qwen — з емоціями, але повільний (коротка репліка близько хвилини на слабкому " +
            "телефоні), і Holos — швидкий (репліка за кілька секунд), але без емоцій, рівним голосом.\n\n" +
            "Для роботи потрібні файли моделі обраного движка. Якщо їх ще немає — відкрийте вкладку " +
            "«Моделі», там усе пояснено.",
            15f))
        welcomeCard.addView(btn("Зрозуміло, сховати") {
            prefs.edit().putBoolean("welcomed", true).apply()
            welcomeCard.visibility = View.GONE
        })
        if (prefs.getBoolean("welcomed", false) && modelsReady()) welcomeCard.visibility = View.GONE
        root.addView(welcomeCard)

        val stateCard = card()
        modelChip = tv("", 15f, bold = true)
        stateCard.addView(modelChip)
        stateCard.addView(btn("Моделі: перевірити / імпортувати") { showScreen(3) })
        root.addView(stateCard)

        val engineCard = card()
        engineCard.addView(tv("Движок озвучення", 16f, bold = true))
        engineQwenBtn = btn("Qwen — емоції, повільно") { engine = "qwen"; refreshEngineUI(); refreshModels() }
        engineHolosBtn = btn("Holos — швидко, без емоцій") { engine = "holos"; refreshEngineUI(); refreshModels() }
        engineCard.addView(engineQwenBtn)
        engineCard.addView(engineHolosBtn)
        engineHint = tv("", 13f, muted = true)
        engineCard.addView(engineHint)
        root.addView(engineCard)

        val voiceCard = card()
        voiceCardRef = voiceCard
        voiceCard.addView(tv("Голос", 16f, bold = true))
        voiceSpin = Spinner(this)
        voiceCard.addView(voiceSpin)
        refHint = tv("", 13f, muted = true)
        voiceCard.addView(refHint)
        refTextEdit = EditText(this).apply { textSize = 14f }
        voiceCard.addView(refTextEdit)
        voiceCard.addView(btn("Керувати голосами / записати свій") { showScreen(1) })
        root.addView(voiceCard)

        holosVoiceBox = card()
        holosVoiceBox.addView(tv("Голос Holos", 16f, bold = true))
        holosVoiceSpin = Spinner(this)
        holosVoiceSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            HolosVoices.PRESETS.map { HolosVoices.label(it) })
        val savedHolos = prefs.getString("holosVoice", "Speaker_84")
        holosVoiceSpin.setSelection(HolosVoices.PRESETS.indexOf(savedHolos).coerceAtLeast(0))
        holosVoiceSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                prefs.edit().putString("holosVoice", HolosVoices.PRESETS[pos]).apply()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        holosVoiceBox.addView(holosVoiceSpin)
        holosVoiceBox.addView(tv("Швидкість читання", 14f, bold = true))
        holosSpeedSpin = Spinner(this)
        holosSpeedSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("Трохи повільніше", "Звичайна", "Трохи швидше"))
        holosSpeedSpin.setSelection(1)
        holosVoiceBox.addView(holosSpeedSpin)
        holosVoiceBox.addView(tv("У тексті голоси Holos викликаються тегами: [голос 84], [Гаська]. " +
            "Теги емоцій Holos не вміє і пропустить із попередженням.", 13f, muted = true))
        root.addView(holosVoiceBox)

        val textCard = card()
        textCard.addView(tv("Текст", 16f, bold = true))
        textCard.addView(tv("Наголос ставиться знаком ́ після голосної, наприклад: зда́мся. " +
            "Без наголосів теж працює, але з ними вимова чистіша.", 13f, muted = true))
        textEdit = EditText(this).apply {
            setText(prefs.getString("lastText", "Я не зда́мся, на́віть якщо́ весь світ бу́де про́ти ме́не!"))
            minLines = 4; textSize = 16f
        }
        textCard.addView(textEdit)
        textCard.addView(tv("Емоції й голоси можна міняти прямо в тексті тегами: [angry], [Міса:happy]. " +
            "Деталі — у вкладці «Довідка».", 13f, muted = true))
        textCard.addView(btn("Вставити приклад із тегами") {
            textEdit.setText("[sad] Я не зда́мся, на́віть якщо́ весь світ\nБу́де про́ти ме́не, бу́де наче лід.\n" +
                "[angry] Я не зда́мся, на́віть якщо́ темрява́\nО́точить доро́гу, згу́бить всі слова́.\n\n" +
                "[Міса:happy] Бо в мені́ живе́ наді́я, на́че сві́тло,\n[Рент:proud] І поки́ б'є́ться се́рце — я не зда́мся!")
        })
        root.addView(textCard)

        val styleCard = card()
        styleCardRef = styleCard
        styleCard.addView(tv("Емоція (якщо в тексті немає тегів)", 16f, bold = true))
        styleSpin = Spinner(this)
        styleSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, styles.map { it.second })
        styleCard.addView(styleSpin)
        slightly = CheckBox(this).apply { text = "Слабка форма емоції (slightly)"; setTextColor(cText) }
        styleCard.addView(slightly)
        root.addView(styleCard)

        genBtn = btn("Озвучити", primary = true) { generate() }
        genBtn.textSize = 19f
        root.addView(genBtn)
        status = tv("", 15f)
        status.setPadding(0, dp(10), 0, dp(4))
        root.addView(status)
        playBtn = btn("▶ Прослухати результат") { lastWav?.let { playFile(File(it)) } }
        shareBtn = btn("Поділитися аудіо") { lastWav?.let { shareFile(File(it)) } }
        saveBtn = btn("Зберегти у Завантаження") { lastWav?.let { saveDownloads(File(it)) } }
        listOf(playBtn, shareBtn, saveBtn).forEach { it.isEnabled = false; root.addView(it) }
        return scroll
    }

    private fun refreshEngineUI() {
        if (!::engineQwenBtn.isInitialized) return
        val holos = engine == "holos"
        fun paint(b: Button, active: Boolean) {
            b.setTextColor(if (active) cAccentText else cText)
            b.background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (active) cAccent else if (night) Color.parseColor("#2A303A") else Color.parseColor("#E8EEF4"))
            }
        }
        paint(engineQwenBtn, !holos)
        paint(engineHolosBtn, holos)
        engineHint.text = if (holos)
            "Holos: репліка за кілька секунд, 27 готових голосів, рівний тон без емоцій. " +
            "Добре для довгих текстів."
        else
            "Qwen: емоції, клонування свого голосу, але близько хвилини на коротку репліку " +
            "на слабкому телефоні."
        voiceCardRef.visibility = if (holos) View.GONE else View.VISIBLE
        holosVoiceBox.visibility = if (holos) View.VISIBLE else View.GONE
        styleCardRef.visibility = if (holos) View.GONE else View.VISIBLE
    }

    // ---------- Екран «Голоси» ----------
    private fun buildVoicesScreen(): View {
        val (scroll, root) = screen()
        root.addView(tv("Голоси", 24f, bold = true))
        root.addView(tv("Готові голоси вже в застосунку. Свій голос можна записати з мікрофона " +
            "або додати з файлу — тоді текст озвучуватиметься ним.", 14f, muted = true))

        val recCard = card()
        recCard.addView(tv("Записати свій голос", 17f, bold = true))
        recCard.addView(tv("Натисніть «Записати» і прочитайте вголос це речення, спокійно і чітко, " +
            "у тихому місці. Тримайте телефон за 20–30 см від рота:", 14f))
        recCard.addView(tv("«$REF_HINT»", 16f, bold = true).apply { setPadding(0, dp(8), 0, dp(8)) })
        recordStatus = tv("Готово до запису. Займе приблизно 8 секунд.", 14f, muted = true)
        recCard.addView(recordStatus)
        recordLevel = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = 0
            layoutParams = LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(8); bottomMargin = dp(4) }
        }
        recCard.addView(recordLevel)
        recordBtn = btn("● Записати", primary = true) { toggleRecord() }
        recCard.addView(recordBtn)
        recordPlayBtn = btn("▶ Прослухати запис") { recFile?.let { playFile(it) } }
        recordSaveBtn = btn("Зберегти як голос") { saveRecordedVoice() }
        recordPlayBtn.isEnabled = false; recordSaveBtn.isEnabled = false
        recCard.addView(recordPlayBtn); recCard.addView(recordSaveBtn)
        root.addView(recCard)

        val impCard = card()
        impCard.addView(tv("Додати голос із файлу", 17f, bold = true))
        impCard.addView(tv("Підійде запис голосу 5–10 секунд у форматі wav або mp3, без музики й шуму. " +
            "Після вибору файлу треба буде написати точний текст того, що там сказано.", 14f))
        impCard.addView(btn("Обрати файл голосу (wav / mp3)") { pick(4) })
        root.addView(impCard)

        val holosCard = card()
        holosCard.addView(tv("Голоси Holos (швидкий движок)", 17f, bold = true))
        holosCard.addView(tv("27 готових голосів для движка Holos. Натисніть «Послухати», щоб почути зразок " +
            "(потрібна модель Holos з вкладки «Моделі»), або «Обрати» — і движок перемкнеться на Holos.", 14f))
        for (preset in HolosVoices.PRESETS) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            row.addView(tv(HolosVoices.label(preset), 15f).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            row.addView(smallBtn("▶ Послухати") { playHolosSample(preset) })
            row.addView(smallBtn("Обрати") {
                prefs.edit().putString("holosVoice", preset).apply()
                holosVoiceSpin.setSelection(HolosVoices.PRESETS.indexOf(preset))
                engine = "holos"; refreshEngineUI(); refreshModels(); showScreen(0)
                status.text = "Обрано движок Holos, голос: ${HolosVoices.label(preset)}"
            })
            holosCard.addView(row)
        }
        root.addView(holosCard)

        root.addView(tv("Голоси Qwen", 18f, bold = true).apply { setPadding(0, dp(4), 0, dp(8)) })
        voicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(voicesBox)
        return scroll
    }

    private fun refreshVoicesList() {
        if (!::voicesBox.isInitialized) return
        voicesBox.removeAllViews()
        for (v in voices) {
            val c = card()
            c.addView(tv(v.label, 16f, bold = true))
            c.addView(tv(if (v.custom) "Власний голос. У тексті: [${v.label.substringBefore(" (")}:angry]"
                         else "Готовий голос із застосунку.", 13f, muted = true))
            val buttons = mutableListOf<View>()
            buttons.add(smallBtn("▶ Послухати") { playFile(v.file) })
            buttons.add(smallBtn("Обрати") {
                refreshVoiceSpinner(v.id); showScreen(0)
                status.text = "Обрано голос: ${v.label}"
            })
            if (v.custom) {
                buttons.add(smallBtn("Перейменувати") { renameVoice(v) })
                buttons.add(smallBtn("Видалити") { deleteVoice(v) })
            }
            c.addView(rowOf(*buttons.toTypedArray()))
            voicesBox.addView(c)
        }
    }

    // ---------- Екран «Історія» ----------
    private fun buildHistoryScreen(): View {
        val (scroll, root) = screen()
        root.addView(tv("Історія", 24f, bold = true))
        root.addView(tv("Готові озвучення зберігаються тут. Їх можна слухати, надсилати друзям " +
            "або зробити з короткого запису новий голос.", 14f, muted = true))
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(historyBox)
        return scroll
    }

    private fun refreshHistory() {
        if (!::historyBox.isInitialized) return
        historyBox.removeAllViews()
        val outDir = File(filesDir, "out").apply { mkdirs() }
        val wavs = outDir.listFiles { f -> f.name.endsWith(".wav") && !f.name.startsWith("chunk-") }
            ?: emptyArray()
        if (wavs.isEmpty()) {
            historyBox.addView(tv("Поки порожньо. Озвучте перший текст на вкладці «Озвучити».", 15f, muted = true))
            return
        }
        val entries = HistoryMeta.sortNewest(wavs.map { f ->
            val side = File(outDir, f.name.removeSuffix(".wav") + ".txt")
            HistoryMeta.parse(f.name, if (side.exists()) side.readText() else null)
        })
        val fmt = SimpleDateFormat("d MMMM, HH:mm", Locale("uk", "UA"))
        for (e in entries) {
            val f = File(outDir, e.fileName)
            val c = card()
            c.addView(tv(if (e.timeMs > 0) fmt.format(Date(e.timeMs)) else e.fileName, 14f, bold = true))
            if (e.text.isNotEmpty())
                c.addView(tv(e.text.take(160) + if (e.text.length > 160) "…" else "", 14f, muted = true))
            val engineName = if (e.fileName.startsWith("holos-")) "Holos (швидкий)" else "Qwen (емоції)"
            c.addView(tv("$engineName · ${f.length() / 1024} КБ", 12f, muted = true))
            c.addView(rowOf(
                smallBtn("▶ Слухати") { playFile(f) },
                smallBtn("Поділитися") { shareFile(f) },
                smallBtn("У Завантаження") { saveDownloads(f) }))
            c.addView(rowOf(
                smallBtn("Зробити голосом") { voiceFromHistory(f, e.text) },
                smallBtn("Видалити") {
                    AlertDialog.Builder(this).setTitle("Видалити запис?")
                        .setMessage("Файл ${e.fileName} буде видалено з історії.")
                        .setPositiveButton("Видалити") { _, _ ->
                            f.delete(); File(outDir, e.fileName.removeSuffix(".wav") + ".txt").delete()
                            refreshHistory()
                        }
                        .setNegativeButton("Скасувати", null).show()
                }))
            historyBox.addView(c)
        }
    }

    // ---------- Екран «Моделі» ----------
    private fun buildModelsScreen(): View {
        val (scroll, root) = screen()
        root.addView(tv("Моделі", 24f, bold = true))
        val c = card()
        c.addView(tv("Що це і навіщо", 17f, bold = true))
        c.addView(tv(
            "Голос рахує нейромережа, яка живе у двох файлах. Вони завеликі, щоб класти їх у сам " +
            "застосунок, тому їх треба додати один раз. Далі все працює без інтернету.\n\n" +
            "Потрібні саме ці два файли:\n" +
            "1) $TALKER (близько 345 МБ)\n" +
            "2) $MMPROJ (близько 388 МБ)\n\n" +
            "Найпростіше — скачати обидва однією кнопкою нижче з GitHub " +
            "(потрібен інтернет, разом близько 731 МБ; краще через Wi-Fi). " +
            "Якщо файли вже є на телефоні, їх можна додати вручну кнопками під нею — " +
            "скачані файли зазвичай лежать у папці «Завантаження».", 15f).apply {
            movementMethod = LinkMovementMethod.getInstance(); setTextIsSelectable(true)
        })
        modelStatus = tv("", 15f, bold = true)
        modelStatus.setPadding(0, dp(12), 0, 0)
        c.addView(modelStatus)
        c.addView(btn("Скачати модель Qwen з GitHub (~731 МБ)", primary = true) { downloadQwen() })
        c.addView(btn("Додати файл 1 (talker) вручну") { pick(1) })
        c.addView(btn("Додати файл 2 (mmproj) вручну") { pick(2) })
        root.addView(c)
        val hc = card()
        hc.addView(tv("Модель Holos (швидкий движок)", 17f, bold = true))
        hc.addView(tv(
            "Для движка Holos потрібні 5 файлів разом приблизно на 323 МБ: " +
            HolosVoices.MODEL_FILES.joinToString(", ") { it.first } + ".\n\n" +
            "Їх можна скачати однією кнопкою з Hugging Face (потрібен інтернет, ~323 МБ) " +
            "або імпортувати файли вручну — наприклад, ті, що вам надіслали у Telegram. " +
            "При імпорті можна обрати всі 5 файлів одразу.", 15f))
        holosModelStatus = tv("", 15f, bold = true)
        holosModelStatus.setPadding(0, dp(12), 0, 0)
        hc.addView(holosModelStatus)
        hc.addView(btn("Скачати модель Holos (323 МБ)", primary = true) { downloadHolos() })
        hc.addView(btn("Імпортувати файли Holos вручну") { pick(5) })
        root.addView(hc)
        val c2 = card()
        c2.addView(tv("Якщо щось не так", 17f, bold = true))
        c2.addView(tv("• Застосунок каже «немає моделі» — перевірте, що додали обидва файли і саме з тими назвами, що вище.\n" +
            "• Генерація йде довго — це нормально для слабкого телефона, близько хвилини на коротку репліку. " +
            "Не закривайте застосунок повністю; згорнути його можна.\n" +
            "• Телефон гріється — теж нормально при довгих текстах, дайте йому охолонути між великими завданнями.", 15f))
        root.addView(c2)
        return scroll
    }

    // ---------- Екран «Довідка» ----------
    private fun buildHelpScreen(): View {
        val (scroll, root) = screen()
        root.addView(tv("Довідка", 24f, bold = true))
        fun helpCard(title: String, body: String) {
            val c = card(); c.addView(tv(title, 17f, bold = true)); c.addView(tv(body, 15f)); root.addView(c)
        }
        helpCard("Як озвучити текст",
            "1. Перевірте на вкладці «Моделі», що обидва файли додано.\n" +
            "2. На вкладці «Озвучити» оберіть голос та емоцію.\n" +
            "3. Впишіть текст і натисніть «Озвучити». Коротка репліка — близько хвилини очікування.\n" +
            "4. Готове аудіо можна послухати, надіслати або зберегти; усі записи лишаються в «Історії».")
        helpCard("Два движки: Qwen і Holos",
            "Qwen — емоції (радісно, зло, пошепки), клонування свого голосу, але повільно: " +
            "близько хвилини на коротку репліку на слабкому телефоні.\n" +
            "Holos — швидко (репліка за кілька секунд), 27 готових голосів, чиста українська вимова " +
            "з наголосами зі словника, але тон рівний, без емоцій. Добре для довгих текстів.\n\n" +
            "Моделі обох движків додаються на вкладці «Моделі» один раз, далі все працює без інтернету.\n\n" +
            "Чесна примітка автора Holos: його готові голоси взяті без згоди власників, тож для " +
            "комерційного використання він радить клонувати власні голоси. Для особистого користування " +
            "і друзів це не проблема.")
        helpCard("Теги: емоції й голоси прямо в тексті",
            "[angry] — далі текст злою емоцією.\n" +
            "[slightly sad] — слабка емоція, трохи сумно.\n" +
            "[neutral] — повернутися до нейтрального тону.\n" +
            "[Міса] — далі говорить Міса.\n" +
            "[Рент:angry] — голос Рента, емоція зла.\n" +
            "[МійГолос:happy] — власний голос за його назвою.\n" +
            "[голос 84], [Гаська] — голоси Holos (працюють у движку Holos).\n\n" +
            "Тег діє, доки не з'явиться наступний. Емоції пишуться англійською: happy, sad, angry, " +
            "afraid, excited, surprised, whispering, laughing, crying, proud, dramatic та інші зі списку емоцій.")
        helpCard("Наголоси й вимова",
            "Знак наголосу ́ ставиться після голосної: зда́мся, сві́тло, се́рце. " +
            "З наголосами вимова чистіша, особливо у рідкісних словах та іменах. " +
            "Довгий текст застосунок сам ріже на шматки по реченнях і склеює з паузами.")
        helpCard("Свій голос",
            "На вкладці «Голоси» запишіть себе з мікрофона, прочитавши готове речення, — " +
            "або додайте файл запису і напишіть точний текст того, що в ньому сказано. " +
            "Точність цього тексту дуже важлива: якщо він не збігається із записом, голос звучатиме погано.\n\n" +
            "Найкращий запис: 5–10 секунд, тиха кімната, без музики, один голос, чітка мова. " +
            "Клонуйте тільки власний голос або голос людини, яка дала на це згоду.")
        helpCard("Чесні обмеження",
            "• Швидкість: близько хвилини на коротку репліку на слабкому телефоні; вірш на 12 рядків — " +
            "приблизно 8 хвилин. Довгі тексти краще ставити, коли телефон на зарядці.\n" +
            "• Емоції іноді сильніші або слабші, ніж очікувалося; спробуйте слабку форму (slightly).\n" +
            "• Holos не вміє емоцій і клонування голосу — тільки 27 готових голосів рівним тоном. " +
            "Теги емоцій у ньому пропускаються з попередженням.\n" +
            "• Автоматичного розпізнавання мови для транскрипту поки немає: для файлу голосу текст треба написати вручну.")
        return scroll
    }

    // ---------- Голоси: дані ----------
    private fun copyPresets() {
        val dir = File(filesDir, "presets").apply { mkdirs() }
        try {
            assets.list("presets")?.forEach { name ->
                val f = File(dir, name)
                if (!f.exists()) assets.open("presets/$name").use { i -> f.outputStream().use { i.copyTo(it) } }
            }
        } catch (_: Exception) {}
    }
    private fun reloadVoices() {
        customVoices = VoiceStore.load(voicesDir())
        val list = mutableListOf<Voice>()
        for ((id, label, tr) in presetDefs)
            list.add(Voice(id, label, File(File(filesDir, "presets"), "$id.wav"), tr, false))
        val legacy = File(File(filesDir, "presets"), "custom.wav")
        if (legacy.exists())
            list.add(Voice("custom", "Свій референс (із v0.2)", legacy,
                prefs.getString("legacyTranscript", "") ?: "", true))
        for (cv in customVoices)
            list.add(Voice(cv.id, cv.name, File(voicesDir(), cv.id + ".wav"), cv.transcript, true))
        voices = list
    }
    private fun refreshVoiceSpinner(selectId: String?) {
        if (!::voiceSpin.isInitialized) return
        voiceSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, voices.map { it.label })
        val idx = voices.indexOfFirst { it.id == selectId }.coerceAtLeast(0)
        voiceSpin.setSelection(idx)
        voiceSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val voice = voices[pos]
                prefs.edit().putString("voiceId", voice.id).apply()
                refTextEdit.setText(voice.transcript)
                refTextEdit.isEnabled = voice.custom
                refHint.text = if (voice.custom)
                    "Текст, який точно сказано у записі цього голосу (можна виправити):"
                else "Текст запису цього голосу:"
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        // одразу оновити підказку для поточного вибору
        val voice = voices[idx]
        refTextEdit.setText(voice.transcript)
        refTextEdit.isEnabled = voice.custom
        refHint.text = if (voice.custom)
            "Текст, який точно сказано у записі цього голосу (можна виправити):"
        else "Текст запису цього голосу:"
    }
    private fun persistCustom() {
        VoiceStore.save(voicesDir(), customVoices)
        reloadVoices()
        refreshVoiceSpinner(prefs.getString("voiceId", "rent"))
        refreshVoicesList()
    }
    private fun renameVoice(v: Voice) {
        val input = EditText(this).apply { setText(v.label) }
        AlertDialog.Builder(this).setTitle("Нова назва голосу")
            .setMessage("За цією назвою голос можна буде викликати тегом у тексті, наприклад [Назва:angry].")
            .setView(input)
            .setPositiveButton("Зберегти") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                customVoices = customVoices.map { if (it.id == v.id) it.copy(name = name) else it }
                persistCustom()
            }
            .setNegativeButton("Скасувати", null).show()
    }
    private fun deleteVoice(v: Voice) {
        AlertDialog.Builder(this).setTitle("Видалити голос «${v.label}»?")
            .setMessage("Запис голосу буде видалено з телефона. Готові озвучення в історії лишаться.")
            .setPositiveButton("Видалити") { _, _ ->
                v.file.delete()
                customVoices = customVoices.filter { it.id != v.id }
                if (prefs.getString("voiceId", "") == v.id) prefs.edit().putString("voiceId", "rent").apply()
                persistCustom()
            }
            .setNegativeButton("Скасувати", null).show()
    }
    private fun askVoiceDetails(title: String, defaultName: String, defaultTranscript: String,
                                transcriptHint: String, onSave: (String, String) -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
        }
        val nameEdit = EditText(this).apply { hint = "Назва голосу, наприклад: Мій голос"; setText(defaultName) }
        val trEdit = EditText(this).apply {
            hint = transcriptHint; setText(defaultTranscript); minLines = 2
        }
        box.addView(tv("Назва голосу", 14f, bold = true)); box.addView(nameEdit)
        box.addView(tv("Точний текст запису", 14f, bold = true)); box.addView(trEdit)
        box.addView(tv("Напишіть точно те, що сказано в записі, слово в слово. " +
            "Якщо текст не збігатиметься із записом, голос звучатиме погано.", 13f, muted = true))
        AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("Зберегти голос") { _, _ ->
                val name = nameEdit.text.toString().trim()
                val tr = trEdit.text.toString().trim()
                if (name.isEmpty() || tr.isEmpty()) {
                    toast("Потрібні і назва, і точний текст запису.")
                } else onSave(name, tr)
            }
            .setNegativeButton("Скасувати", null).show()
    }
    private fun addCustomVoice(name: String, transcript: String, wavFile: File) {
        val id = VoiceStore.slug(name, customVoices.map { it.id }.toSet())
        val dest = File(voicesDir(), "$id.wav")
        wavFile.copyTo(dest, overwrite = true)
        customVoices = customVoices + VoiceStore.CustomVoice(id, name, transcript)
        prefs.edit().putString("voiceId", id).apply()
        persistCustom()
        toast("Голос «$name» додано. Він уже обраний на вкладці «Озвучити».")
    }
    private fun voiceFromHistory(f: File, text: String) {
        askVoiceDetails("Зробити голос із запису", "", text,
            "Точний текст, який звучить у записі (перші ~10 секунд)") { name, tr ->
            thread {
                try {
                    val wav = WavConcat.toMono24k(WavConcat.read(f))
                    val tmp = File(voicesDir(), "tmp-history.wav")
                    tmp.writeBytes(WavConcat.concat(listOf(wav to 0)))
                    runOnUiThread { addCustomVoice(name, tr, tmp); tmp.delete() }
                } catch (e: Exception) {
                    runOnUiThread { toast("Не вдалося: ${e.message}") }
                }
            }
        }
    }

    // ---------- Запис із мікрофона ----------
    private fun toggleRecord() {
        if (recording) { stopRecord(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            recordStatus.text = "Застосунку потрібен доступ до мікрофона, щоб записати ваш голос. " +
                "Натисніть «Дозволити» у вікні системи."
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 10)
            return
        }
        startRecord()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 10) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startRecord()
            else recordStatus.text = "Без доступу до мікрофона записати голос не вийде. " +
                "Дозвіл можна увімкнути в налаштуваннях телефона: Застосунки → Qwen Голос → Дозволи. " +
                "Або додайте голос із файлу нижче."
        }
    }
    private fun startRecord() {
        val rate = 24000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate))
        } catch (e: Exception) {
            recordStatus.text = "Мікрофон недоступний: ${e.message}"; return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recordStatus.text = "Мікрофон не запустився. Спробуйте ще раз або додайте голос із файлу."
            recorder.release(); return
        }
        recPcm = ByteArrayOutputStream()
        recording = true
        recStartMs = System.currentTimeMillis()
        recordBtn.text = "■ Стоп"
        recordPlayBtn.isEnabled = false; recordSaveBtn.isEnabled = false
        recordStatus.text = "Записую… читайте речення вголос."
        recThread = thread {
            val buf = ShortArray(1200)
            try {
                recorder.startRecording()
                while (recording) {
                    val n = recorder.read(buf, 0, buf.size)
                    if (n > 0) {
                        var peak = 0
                        val bytes = ByteArray(n * 2)
                        for (i in 0 until n) {
                            val v = buf[i].toInt()
                            if (kotlin.math.abs(v) > peak) peak = kotlin.math.abs(v)
                            bytes[i * 2] = (v and 0xff).toByte()
                            bytes[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
                        }
                        recPcm?.write(bytes)
                        recLevel = (peak * 100 / 32768).coerceIn(0, 100)
                    }
                    if (System.currentTimeMillis() - recStartMs > 12_000) recording = false
                }
            } catch (_: Exception) {
            } finally {
                try { recorder.stop() } catch (_: Exception) {}
                recorder.release()
                runOnUiThread { finishRecord() }
            }
        }
        handler.post(object : Runnable {
            override fun run() {
                if (recording) {
                    val sec = (System.currentTimeMillis() - recStartMs) / 1000
                    recordStatus.text = "Записую… $sec с. Читайте речення вголос."
                    recordLevel.progress = recLevel
                    handler.postDelayed(this, 200)
                }
            }
        })
    }
    private fun stopRecord() { recording = false }
    private fun finishRecord() {
        recordBtn.text = "● Записати"
        recordLevel.progress = 0
        val pcm = recPcm?.toByteArray() ?: ByteArray(0)
        val sec = pcm.size / 2.0 / 24000
        if (sec < 3.0) {
            recordStatus.text = "Запис закороткий (${"%.1f".format(sec)} с). Треба хоча б 5 секунд — " +
                "прочитайте все речення повністю."
            recFile = null
            return
        }
        val f = File(voicesDir(), "tmp-record.wav")
        f.writeBytes(WavConcat.concat(listOf(WavConcat.Wav(24000, 1, 16, pcm) to 0)))
        recFile = f
        recordStatus.text = "Записано ${"%.1f".format(sec)} с. Прослухайте: якщо тихо або багато шуму — перезапишіть."
        recordPlayBtn.isEnabled = true; recordSaveBtn.isEnabled = true
    }
    private fun saveRecordedVoice() {
        val f = recFile ?: return
        askVoiceDetails("Зберегти свій голос", "Мій голос", REF_HINT,
            "Текст, який ви прочитали") { name, tr ->
            addCustomVoice(name, tr, f)
            showScreen(0)
        }
    }

    private fun playHolosSample(preset: String) {
        val dir = File(filesDir, "holos-samples").apply { mkdirs() }
        val cached = File(dir, preset.replace(' ', '_') + ".wav")
        if (cached.exists()) { playFile(cached); return }
        if (!holosReady()) {
            toast("Спочатку додайте модель Holos на вкладці «Моделі».")
            showScreen(3); return
        }
        if (GenService.running) { toast("Зачекайте, йде генерація."); return }
        toast("Синтезую зразок голосу…")
        thread {
            try {
                val dict = try {
                    assets.open("holos/stress.bin.gz").use { HolosFrontend.StressDict.load(it) }
                } catch (e: Exception) { null }
                val phonemes = HolosFrontend.phonemes(
                    "Привіт! Я голос швидкого движка Holos. Так я читаю український текст.", dict)
                val options = ai.onnxruntime.OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(4)
                    addConfigEntry("session.intra_op.allow_spinning", "0")
                }
                com.holos.tts.HolosOnnx(holosDir(), streaming = false, options = options).use { tts ->
                    val audio = tts.generate(phonemes, preset, 1.0f)
                    val pcm = ByteArray(audio.size * 2)
                    for (i in audio.indices) {
                        val v = (audio[i].coerceIn(-1f, 1f) * 32767f).toInt()
                        pcm[i * 2] = (v and 0xff).toByte()
                        pcm[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
                    }
                    cached.writeBytes(WavConcat.concat(
                        listOf(WavConcat.Wav(tts.sampleRate, 1, 16, pcm) to 0)))
                }
                runOnUiThread { playFile(cached) }
            } catch (e: Exception) {
                runOnUiThread { toast("Не вдалося: ${e.message}") }
            }
        }
    }

    // ---------- Моделі / імпорт файлів ----------
    private fun refreshModels() {
        val ready = modelsReady()
        val hReady = holosReady()
        if (::modelChip.isInitialized)
            modelChip.text = when {
                engine == "holos" && hReady -> "✓ Holos готовий до озвучення"
                engine == "holos" -> "Потрібна модель Holos (вкладка «Моделі»)"
                ready -> "✓ Qwen готовий до озвучення"
                else -> "Потрібно додати файли моделі (вкладка «Моделі»)"
            }
        if (::holosModelStatus.isInitialized) {
            holosModelStatus.text = HolosVoices.MODEL_FILES.joinToString("\n") { (name, _) ->
                val f = File(holosDir(), name)
                if (f.exists() && HolosVoices.fileOk(name, f.length()))
                    "✓ $name (${f.length() / 1048576} МБ)"
                else "✗ $name ще немає"
            } + if (hReady) "\n\nHolos готовий, можна озвучувати." else ""
        }
        if (::modelStatus.isInitialized) {
            fun st(name: String, human: String): String {
                val f = modelFile(name)
                return if (f.exists() && f.length() > 50_000_000) "✓ $human додано (${f.length() / 1048576} МБ)"
                else "✗ $human ще не додано"
            }
            modelStatus.text = st(TALKER, "Файл 1 (talker)") + "\n" + st(MMPROJ, "Файл 2 (mmproj)") +
                if (ready) "\n\nВсе готово, можна озвучувати." else ""
        }
        if (::welcomeCard.isInitialized && ready && prefs.getBoolean("welcomed", false))
            welcomeCard.visibility = View.GONE
    }
    private fun pick(code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = if (code == 4) "audio/*" else "*/*"
            if (code == 5) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(i, code)
    }

    /**
     * Відкриває https-посилання, вручну йдучи за редиректами (GitHub Release
     * віддає файл через 302 на CDN). HttpURLConnection сам редиректить лише
     * в межах одного протоколу, тож тут ідемо явно, до 5 переходів.
     */
    private fun openFollowingRedirects(url: String): HttpURLConnection {
        var current = url
        repeat(5) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.connectTimeout = 30_000; conn.readTimeout = 60_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "QwenVoice-Android")
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                    ?: throw Exception("Сервер перенаправив запит, але не сказав куди.")
                conn.disconnect()
                current = URL(URL(current), location).toString()
            } else if (code in 200..299) {
                return conn
            } else {
                conn.disconnect()
                throw Exception("Сервер відповів помилкою $code. Спробуйте пізніше або імпортуйте файли вручну.")
            }
        }
        throw Exception("Забагато перенаправлень від сервера. Спробуйте пізніше.")
    }

    private fun downloadQwen() {
        if (downloadingQwen) { toast("Модель Qwen уже скачується. Зачекайте."); return }
        if (QwenModels.MODEL_FILES.all { (name, _) ->
                val f = modelFile(name); f.exists() && QwenModels.fileOk(name, f.length()) }) {
            toast("Модель Qwen уже додана."); return
        }
        downloadingQwen = true
        toast("Скачую модель Qwen з GitHub (~731 МБ). Не закривайте застосунок.")
        thread {
            try {
                val dir = File(filesDir, "models").apply { mkdirs() }
                var doneBytes = QwenModels.MODEL_FILES.sumOf { (name, expected) ->
                    val f = modelFile(name)
                    if (f.exists() && QwenModels.fileOk(name, f.length())) expected else 0L
                }
                for ((name, expected) in QwenModels.MODEL_FILES) {
                    val dest = modelFile(name)
                    if (dest.exists() && QwenModels.fileOk(name, dest.length())) continue
                    val tmp = File(dir, "$name.tmp")
                    if (tmp.exists()) tmp.delete()
                    val conn = openFollowingRedirects(QwenModels.url(name))
                    try {
                        conn.inputStream.use { input ->
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(1 shl 20); var total = 0L; var n: Int
                                while (input.read(buf).also { n = it } > 0) {
                                    out.write(buf, 0, n); total += n
                                    if (total % (16L shl 20) < buf.size) runOnUiThread {
                                        val all = doneBytes + total
                                        modelStatus.text =
                                            "Скачую модель Qwen з GitHub: ${all / 1048576} з " +
                                            "${QwenModels.TOTAL_BYTES / 1048576} МБ " +
                                            "(${all * 100 / QwenModels.TOTAL_BYTES}%)\n$name: " +
                                            "${total / 1048576} з ${expected / 1048576} МБ…"
                                    }
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    if (!QwenModels.fileOk(name, tmp.length())) {
                        val got = tmp.length(); tmp.delete()
                        throw Exception("Файл $name скачався неповністю " +
                            "(${got / 1048576} МБ замість ${expected / 1048576} МБ). " +
                            "Перевірте інтернет і спробуйте ще раз.")
                    }
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        tmp.delete()
                        throw Exception("Не вдалося зберегти файл $name у пам'ять застосунку.")
                    }
                    doneBytes += expected
                }
                runOnUiThread {
                    refreshModels()
                    toast("Модель Qwen готова! Можна озвучувати з емоціями.")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Не вдалося скачати Qwen")
                        .setMessage("${e.message}\n\nПеревірте інтернет (731 МБ краще качати через Wi-Fi) " +
                            "і спробуйте ще раз, або імпортуйте файли вручну кнопками нижче.")
                        .setPositiveButton("Зрозуміло", null).show()
                    refreshModels()
                }
            } finally {
                downloadingQwen = false
            }
        }
    }

    private fun downloadHolos() {
        if (holosReady()) { toast("Модель Holos уже додана."); return }
        toast("Скачую модель Holos (~323 МБ). Не закривайте застосунок.")
        thread {
            try {
                holosDir().mkdirs()
                for ((name, expected) in HolosVoices.MODEL_FILES) {
                    val dest = File(holosDir(), name)
                    if (dest.exists() && HolosVoices.fileOk(name, dest.length())) continue
                    val tmp = File(holosDir(), "$name.tmp")
                    val conn = URL(HolosVoices.DOWNLOAD_BASE + name).openConnection() as HttpURLConnection
                    conn.connectTimeout = 30_000; conn.readTimeout = 60_000
                    conn.instanceFollowRedirects = true
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(1 shl 20); var total = 0L; var n: Int
                            while (input.read(buf).also { n = it } > 0) {
                                out.write(buf, 0, n); total += n
                                if (total % (16L shl 20) < buf.size) runOnUiThread {
                                    holosModelStatus.text =
                                        "Скачую $name: ${total / 1048576} з ${expected / 1048576} МБ…"
                                }
                            }
                        }
                    }
                    if (!HolosVoices.fileOk(name, tmp.length())) {
                        tmp.delete()
                        throw Exception("Файл $name скачався неповністю. Перевірте інтернет і спробуйте ще раз.")
                    }
                    if (dest.exists()) dest.delete()
                    tmp.renameTo(dest)
                }
                runOnUiThread {
                    refreshModels()
                    toast("Модель Holos готова! Можна озвучувати швидко.")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Не вдалося скачати Holos")
                        .setMessage("${e.message}\n\nМожна імпортувати файли вручну кнопкою нижче.")
                        .setPositiveButton("Зрозуміло", null).show()
                    refreshModels()
                }
            }
        }
    }

    private fun importHolosFiles(uris: List<Uri>) {
        val wanted = HolosVoices.MODEL_FILES.map { it.first }.toSet()
        val matched = uris.mapNotNull { uri -> queryName(uri)?.let { it to uri } }
            .filter { it.first in wanted }
        if (matched.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Це не файли Holos")
                .setMessage("Потрібні файли: ${wanted.joinToString(", ")}. " +
                    "Оберіть саме їх, можна всі одразу.")
                .setPositiveButton("Зрозуміло", null).show()
            return
        }
        toast("Копіюю файли Holos…")
        thread {
            try {
                holosDir().mkdirs()
                for ((name, uri) in matched) {
                    val dest = File(holosDir(), name)
                    val tmp = File(holosDir(), "$name.tmp")
                    contentResolver.openInputStream(uri)!!.use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(1 shl 20); var total = 0L; var n: Int
                            while (input.read(buf).also { n = it } > 0) {
                                out.write(buf, 0, n); total += n
                                if (total % (16L shl 20) < buf.size) runOnUiThread {
                                    holosModelStatus.text = "Копіюю $name: ${total / 1048576} МБ…"
                                }
                            }
                        }
                    }
                    if (!HolosVoices.fileOk(name, tmp.length())) {
                        tmp.delete()
                        throw Exception("Файл $name має не той розмір — схоже, він неповний або не той.")
                    }
                    if (dest.exists()) dest.delete()
                    tmp.renameTo(dest)
                }
                runOnUiThread {
                    refreshModels()
                    if (holosReady()) toast("Модель Holos готова! Можна озвучувати швидко.")
                    else toast("Частину файлів додано. Перевірте на вкладці «Моделі», чого ще бракує.")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Не вдалося імпортувати Holos")
                        .setMessage(e.message ?: "Невідома помилка")
                        .setPositiveButton("Зрозуміло", null).show()
                    refreshModels()
                }
            }
        }
    }
    @Deprecated("deprecated")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == 5) {
            val uris = mutableListOf<Uri>()
            data?.clipData?.let { cd -> for (i in 0 until cd.itemCount) uris.add(cd.getItemAt(i).uri) }
            if (uris.isEmpty()) data?.data?.let { uris.add(it) }
            if (uris.isNotEmpty()) importHolosFiles(uris)
            return
        }
        val uri = data?.data ?: return
        val name = queryName(uri)
        if (requestCode == 4) {
            toast("Обробляю файл голосу…")
            thread {
                try {
                    val tmp = File(voicesDir(), "tmp-import.wav")
                    val sec = AudioImport.importToWav(this, uri, tmp)
                    runOnUiThread {
                        askVoiceDetails("Голос із файлу (${"%.0f".format(sec)} с)", "", "",
                            "Точний текст, який сказано в записі") { vname, tr ->
                            addCustomVoice(vname, tr, tmp); tmp.delete(); showScreen(0)
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        AlertDialog.Builder(this).setTitle("Не вдалося додати голос")
                            .setMessage("${e.message}\n\nПідійде запис одного голосу 5–10 секунд у wav або mp3, без музики.")
                            .setPositiveButton("Зрозуміло", null).show()
                    }
                }
            }
            return
        }
        val dest = if (requestCode == 1) modelFile(TALKER) else modelFile(MMPROJ)
        status.text = "Копіюю ${name ?: "файл"}… не закривайте застосунок."
        toast("Копіюю файл моделі, це може зайняти хвилину…")
        thread {
            try {
                dest.parentFile?.mkdirs()
                val tmp = File(dest.parentFile, dest.name + ".tmp")
                contentResolver.openInputStream(uri)!!.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(1 shl 20); var total = 0L; var n: Int
                        while (input.read(buf).also { n = it } > 0) {
                            out.write(buf, 0, n); total += n
                            if (total % (32L shl 20) < buf.size)
                                runOnUiThread { status.text = "Копіюю модель… ${total / 1048576} МБ" }
                        }
                    }
                }
                val magic = ByteArray(4); tmp.inputStream().use { it.read(magic) }
                if (String(magic) != "GGUF") {
                    tmp.delete()
                    throw Exception("Це не файл моделі. Оберіть файл із назвою, як на вкладці «Моделі».")
                }
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
                runOnUiThread {
                    status.text = "Модель додано: ${dest.name} (${dest.length() / 1048576} МБ)"
                    refreshModels()
                    if (modelsReady()) toast("Все готово! Можна озвучувати текст.")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("Не вдалося додати модель")
                        .setMessage(e.message ?: "Невідома помилка")
                        .setPositiveButton("Зрозуміло", null).show()
                }
            }
        }
    }
    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) return c.getString(i)
        }
        return null
    }

    // ---------- Генерація ----------
    private fun generate() {
        if (GenService.running) { status.text = "Генерація вже йде, зачекайте."; return }
        if (engine == "holos") { generateHolos(); return }
        if (!modelsReady()) {
            status.text = "Спочатку додайте обидва файли моделі на вкладці «Моделі»."
            showScreen(3); return
        }
        val voice = voices[voiceSpin.selectedItemPosition]
        val text = textEdit.text.toString().trim()
        if (text.isEmpty()) { status.text = "Впишіть текст для озвучення."; return }
        if (text.length > 3000) { status.text = "Текст задовгий (максимум 3000 символів)."; return }
        prefs.edit().putString("lastText", text).apply()
        // зберегти виправлений транскрипт власного голосу
        if (voice.custom && voice.id != "custom") {
            val tr = refTextEdit.text.toString().trim()
            if (tr.isNotEmpty() && tr != voice.transcript) {
                customVoices = customVoices.map { if (it.id == voice.id) it.copy(transcript = tr) else it }
                VoiceStore.save(voicesDir(), customVoices); reloadVoices()
            }
        }
        if (voice.id == "custom")
            prefs.edit().putString("legacyTranscript", refTextEdit.text.toString().trim()).apply()
        var style = styles[styleSpin.selectedItemPosition].first
        if (style.isNotEmpty() && slightly.isChecked) style = "slightly $style"
        val parsed = Markup.parse(text, voice.id, style, extraAliases = VoiceStore.aliases(customVoices))
        if (parsed.chunks.isEmpty()) { status.text = "Після тегів не лишилося тексту."; return }
        val byId = voices.associateBy { it.id }
        val refs = ArrayList<String>(); val refTexts = ArrayList<String>()
        for (c in parsed.chunks) {
            val v = byId[c.voiceId]
            if (v == null) { status.text = "Невідомий голос у тегу. Перевірте назву у вкладці «Голоси»."; return }
            if (!v.file.exists()) { status.text = "Немає запису голосу «${v.label}»."; return }
            refs.add(v.file.absolutePath)
            refTexts.add(when {
                v.id == voice.id && voice.custom -> refTextEdit.text.toString().trim()
                v.id == "custom" -> prefs.getString("legacyTranscript", "") ?: ""
                else -> v.transcript
            })
        }
        if (refTexts.any { it.isEmpty() }) {
            status.text = "Для власного голосу потрібен точний текст його запису (поле під вибором голосу)."
            return
        }
        val est = Markup.estimateSeconds(parsed.chunks)
        val warn = if (parsed.warnings.isEmpty()) "" else "\n" + parsed.warnings.joinToString("\n")
        genBtn.isEnabled = false
        status.text = "Стартую: шматків ${parsed.chunks.size}, орієнтовно ${est / 60} хв ${est % 60} с. " +
            "Телефон можна згорнути, генерація не зупиниться.$warn"
        val i = Intent(this, GenService::class.java)
            .putExtra("engine", "qwen")
            .putStringArrayListExtra("texts", ArrayList(parsed.chunks.map { it.text }))
            .putStringArrayListExtra("styles", ArrayList(parsed.chunks.map { it.style }))
            .putStringArrayListExtra("refs", refs)
            .putStringArrayListExtra("refTexts", refTexts)
            .putIntegerArrayListExtra("pauses", ArrayList(parsed.chunks.map { it.pauseAfterMs }))
            .putExtra("historyText", text)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun generateHolos() {
        if (!holosReady()) {
            status.text = "Спочатку додайте модель Holos на вкладці «Моделі» — скачати або імпортувати файли."
            showScreen(3); return
        }
        val preset = HolosVoices.PRESETS[holosVoiceSpin.selectedItemPosition]
        val text = textEdit.text.toString().trim()
        if (text.isEmpty()) { status.text = "Впишіть текст для озвучення."; return }
        if (text.length > 3000) { status.text = "Текст задовгий (максимум 3000 символів)."; return }
        prefs.edit().putString("lastText", text).apply()
        val parsed = Markup.parse(text, "holos:$preset", "",
            extraAliases = HolosVoices.aliases())
        if (parsed.chunks.isEmpty()) { status.text = "Після тегів не лишилося тексту."; return }
        val warnings = parsed.warnings.toMutableList()
        if (parsed.chunks.any { it.style.isNotEmpty() })
            warnings.add("Увага: Holos не вміє емоцій — теги емоцій у тексті пропущено, " +
                "тон буде рівний. Емоції вміє движок Qwen.")
        val chars = parsed.chunks.sumOf { it.text.length }
        val est = 5 + chars / 25
        genBtn.isEnabled = false
        status.text = "Holos: шматків ${parsed.chunks.size}, орієнтовно $est с." +
            if (warnings.isEmpty()) "" else "\n" + warnings.joinToString("\n")
        val speed = when (holosSpeedSpin.selectedItemPosition) {
            0 -> 0.9f; 2 -> 1.1f; else -> 1.0f
        }
        val i = Intent(this, GenService::class.java)
            .putExtra("engine", "holos")
            .putStringArrayListExtra("texts", ArrayList(parsed.chunks.map { it.text }))
            .putStringArrayListExtra("holosVoices",
                ArrayList(parsed.chunks.map { it.voiceId.removePrefix("holos:") }))
            .putExtra("holosSpeed", speed)
            .putIntegerArrayListExtra("pauses", ArrayList(parsed.chunks.map { it.pauseAfterMs }))
            .putExtra("historyText", text)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    // ---------- Відтворення / поділитися / зберегти ----------
    private fun playFile(f: File) {
        if (!f.exists()) { toast("Файл не знайдено."); return }
        try {
            player?.release()
            player = MediaPlayer().apply { setDataSource(f.absolutePath); prepare(); start() }
        } catch (e: Exception) { toast("Не вдалося програти: ${e.message}") }
    }
    private fun shareFile(f: File) {
        val uri = Uri.parse("content://ua.qwen.voice.share/${f.name}")
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Поділитися аудіо"))
    }
    private fun saveDownloads(f: File) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(MediaStore.Downloads.MIME_TYPE, "audio/wav")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/QwenVoice")
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("сховище відмовило")
            contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            toast("Збережено у Завантаження/QwenVoice/${f.name}")
        } catch (e: Exception) { toast("Помилка збереження: ${e.message}") }
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    override fun onDestroy() {
        recording = false
        player?.release()
        super.onDestroy()
    }
}
