package ua.qwen.voice

/** Чистий парсер розмітки без Android-залежностей (тестується в пісочниці).
 *
 * Синтаксис у тексті:
 *   [angry] текст            — емоція для наступного шматка
 *   [slightly sad] текст     — слабка форма
 *   [Рент] текст             — голос, емоція лишається поточна
 *   [Рент:angry] текст       — голос + емоція
 *   [Міса:slightly sad] текст
 * Голос/емоція діють, доки не зміняться наступним тегом.
 * Невідомий тег лишається звичайним текстом і потрапляє у warnings.
 */
object Markup {
    data class Chunk(val text: String, val voiceId: String, val style: String, val pauseAfterMs: Int)
    data class Result(val chunks: List<Chunk>, val warnings: List<String>)

    val STYLES = setOf(
        "happy", "sad", "angry", "afraid", "excited", "surprised", "curious",
        "frustrated", "annoyed", "amused", "playful", "sarcastic", "dramatic",
        "assertive", "encouraging", "apologetic", "proud", "affectionate",
        "soothing", "nostalgic", "disappointed", "hesitant", "thoughtful",
        "crying", "laughing", "whispering", "shouting", "screaming",
        "mumbling", "singing")

    /** Аліас (нижній регістр) -> id голосу = ім'я preset-файлу без .wav */
    val VOICE_ALIASES = mapOf(
        "рент" to "rent", "rent" to "rent",
        "міса" to "misa", "misa" to "misa",
        "емпі" to "empee", "empee" to "empee",
        "лінка" to "linka", "linka" to "linka",
        "роджер" to "roger", "roger" to "roger",
        "укр-чоловічий" to "uk-male", "uk-male" to "uk-male", "український чоловічий" to "uk-male",
        "укр-жіночий" to "uk-female", "uk-female" to "uk-female", "український жіночий" to "uk-female",
        "рос-жіночий" to "ru-female", "ru-female" to "ru-female", "російський жіночий" to "ru-female",
        "свій" to "custom", "custom" to "custom")

    private val TAG = Regex("""\[([^\[\]]{1,64})\]""")

    /** Повертає стиль ("angry"/"slightly sad"/"" для neutral) або null, якщо це не емоція. */
    fun parseStyle(raw: String): String? {
        var s = raw.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s == "neutral" || s == "нейтрально" || s == "none") return ""
        var prefix = ""
        if (s.startsWith("slightly ")) { prefix = "slightly "; s = s.removePrefix("slightly ") }
        return if (s in STYLES) prefix + s else null
    }

    fun parse(input: String, defaultVoiceId: String, defaultStyle: String, maxChunk: Int = 200,
              extraAliases: Map<String, String> = emptyMap()): Result {
        val aliases = VOICE_ALIASES + extraAliases.mapKeys { it.key.lowercase() }
        val warnings = mutableListOf<String>()
        var voice = defaultVoiceId
        var style = defaultStyle
        val segments = mutableListOf<Triple<String, String, String>>() // text, voice, style
        var pos = 0
        fun addText(t: String) { if (t.isNotBlank()) segments.add(Triple(t, voice, style)) }
        for (m in TAG.findAll(input)) {
            val inner = m.groupValues[1].trim()
            val parts = inner.split(":", limit = 2).map { it.trim() }
            var newVoice: String? = null
            var newStyle: String? = null
            var ok = true
            if (parts.size == 2) {
                newVoice = aliases[parts[0].lowercase()]
                newStyle = parseStyle(parts[1])
                if (newVoice == null || newStyle == null) ok = false
            } else {
                val v = aliases[inner.lowercase()]
                val s = parseStyle(inner)
                when {
                    v != null -> newVoice = v
                    s != null -> newStyle = s
                    else -> ok = false
                }
            }
            if (!ok) {
                warnings.add("Невідомий тег [$inner] — лишив його звичайним текстом.")
                continue // тег лишається у тексті (pos не рухаємо повз нього)
            }
            addText(input.substring(pos, m.range.first))
            if (newVoice != null) voice = newVoice
            if (newStyle != null) style = newStyle
            pos = m.range.last + 1
        }
        addText(input.substring(pos))

        val chunks = mutableListOf<Chunk>()
        for ((text, v, s) in segments) {
            for ((piece, para) in splitText(text, maxChunk)) {
                val pause = if (para) 600 else 250
                chunks.add(Chunk(piece, v, s, pause))
            }
        }
        if (chunks.isNotEmpty())
            chunks[chunks.lastIndex] = chunks.last().copy(pauseAfterMs = 0)
        return Result(chunks, warnings)
    }

    /** Ріже текст на шматки <= maxChunk по абзацах/реченнях/рядках, не посеред слова.
     *  Повертає пари (шматок, чи після нього кінець абзацу). */
    fun splitText(text: String, maxChunk: Int = 200): List<Pair<String, Boolean>> {
        val out = mutableListOf<Pair<String, Boolean>>()
        val paragraphs = text.split(Regex("\\n\\s*\\n"))
        paragraphs.forEachIndexed { pi, para ->
            val units = mutableListOf<String>()
            for (line in para.split("\n")) {
                val l = line.trim()
                if (l.isEmpty()) continue
                // речення всередині рядка
                val sentences = l.split(Regex("(?<=[.!?…])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
                units.addAll(sentences)
            }
            var cur = StringBuilder()
            fun flush(paraEnd: Boolean) {
                val t = cur.toString().trim()
                if (t.isNotEmpty()) out.add(t to paraEnd)
                cur = StringBuilder()
            }
            for (u in units) {
                if (u.length > maxChunk) {
                    flush(false)
                    var rest = u
                    while (rest.length > maxChunk) {
                        var cut = rest.lastIndexOf(' ', maxChunk)
                        if (cut < maxChunk / 2) cut = maxChunk
                        out.add(rest.substring(0, cut).trim() to false)
                        rest = rest.substring(cut).trim()
                    }
                    if (rest.isNotEmpty()) cur.append(rest)
                    continue
                }
                if (cur.isNotEmpty() && cur.length + 1 + u.length > maxChunk) flush(false)
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(u)
            }
            flush(pi < paragraphs.lastIndex)
        }
        return out
    }

    /** Груба оцінка часу генерації у секундах: ~1.1 с/символ + накладні на шматок. */
    fun estimateSeconds(chunks: List<Chunk>): Int =
        chunks.sumOf { (it.text.length * 1.1).toInt() + 8 }
}
