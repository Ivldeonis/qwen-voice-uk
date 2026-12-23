package ua.qwen.voice

import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Український текстовий фронтенд для Holos: текст -> IPA-фонеми з наголосами.
 *
 * - Наголоси: словник ukrainian-word-stress (2,85 млн однозначних словоформ,
 *   asset holos/stress.bin.gz, див. tools/make_stress_dict.py). Неоднозначні
 *   слова пропускаються, як OnAmbiguity.Skip в оригіналі. Ручні наголоси
 *   користувача (комбінуючий акут U+0301) поважаються і словником не чіпаються.
 * - Фонеми: порт ipa-uk (алгоритм Wiktionary uk-pronunciation) з Python у Kotlin,
 *   правила й порядок замін збережено; звірено тестами з оригіналом.
 * - Числа читаються словами (оригінал їх просто губив у токенізаторі).
 *
 * Чистий Kotlin без Android, тестується в пісочниці.
 */
object HolosFrontend {
    private const val ACUTE = "\u0301" // U+0301
    private const val GRAVE = "\u0300" // U+0300

    // ---------- Словник наголосів ----------
    class StressDict private constructor(
        private val blob: ByteArray,      // усі слова UTF-8 підряд, відсортовані
        private val offsets: IntArray,    // початок кожного слова в blob, +1 sentinel
        private val accents: ByteArray,   // позиції наголосів підряд
        private val accentOffsets: IntArray
    ) {
        val size get() = offsets.size - 1

        /** Позиції наголосів для слова або null. Позиція = вставити акут після
         *  стількох символів слова (семантика ukrainian-word-stress). */
        fun lookup(word: String): IntArray? {
            val wb = word.toByteArray(Charsets.UTF_8)
            var lo = 0; var hi = size - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val cmp = compareWord(mid, wb)
                when {
                    cmp < 0 -> lo = mid + 1
                    cmp > 0 -> hi = mid - 1
                    else -> {
                        val from = accentOffsets[mid]; val to = accentOffsets[mid + 1]
                        return IntArray(to - from) { accents[from + it].toInt() and 0xff }
                    }
                }
            }
            return null
        }

        private fun compareWord(idx: Int, wb: ByteArray): Int {
            val start = offsets[idx]; val len = offsets[idx + 1] - start
            val n = minOf(len, wb.size)
            for (i in 0 until n) {
                val a = blob[start + i].toInt() and 0xff
                val b = wb[i].toInt() and 0xff
                if (a != b) return a - b
            }
            return len - wb.size
        }

        companion object {
            /** Формат asset (gzip): записи front-coded:
             *  u8 sharedPrefix, u8 suffixLen, suffix, u8 accentCount, accent bytes. */
            fun load(input: InputStream): StressDict {
                val raw = GZIPInputStream(input).readBytes()
                var count = 0
                var p = 0
                while (p < raw.size) {
                    p += 2 + (raw[p + 1].toInt() and 0xff)
                    p += 1 + (raw[p].toInt() and 0xff)
                    count++
                }
                val offsets = IntArray(count + 1)
                val accentOffsets = IntArray(count + 1)
                var blobSize = 0; var accentSize = 0
                p = 0; var prevLen = 0
                for (i in 0 until count) {
                    val shared = raw[p].toInt() and 0xff
                    val suffix = raw[p + 1].toInt() and 0xff
                    val wordLen = shared + suffix
                    offsets[i] = blobSize; blobSize += wordLen
                    p += 2 + suffix
                    val acc = raw[p].toInt() and 0xff
                    accentOffsets[i] = accentSize; accentSize += acc
                    p += 1 + acc
                    prevLen = wordLen
                }
                offsets[count] = blobSize; accentOffsets[count] = accentSize
                val blob = ByteArray(blobSize)
                val accents = ByteArray(accentSize)
                p = 0
                for (i in 0 until count) {
                    val shared = raw[p].toInt() and 0xff
                    val suffix = raw[p + 1].toInt() and 0xff
                    val start = offsets[i]
                    if (shared > 0) System.arraycopy(blob, offsets[i - 1], blob, start, shared)
                    System.arraycopy(raw, p + 2, blob, start + shared, suffix)
                    p += 2 + suffix
                    val acc = raw[p].toInt() and 0xff
                    System.arraycopy(raw, p + 1, accents, accentOffsets[i], acc)
                    p += 1 + acc
                }
                return StressDict(blob, offsets, accents, accentOffsets)
            }
        }
    }

    private val WORD_RE = Regex("""[\p{L}\u0300\u0301]+(?:['’ʼ`-][\p{L}\u0300\u0301]+)*""")

    /** Ставить словникові наголоси (комбінуючий акут) у текст.
     *  Слова з ручним наголосом не чіпає. */
    fun stressify(text: String, dict: StressDict?): String {
        if (dict == null) return text
        val out = StringBuilder()
        var last = 0
        for (m in WORD_RE.findAll(text)) {
            out.append(text, last, m.range.first)
            out.append(stressWord(m.value, dict))
            last = m.range.last + 1
        }
        out.append(text, last, text.length)
        return out.toString()
    }

    private fun stressWord(word: String, dict: StressDict): String {
        if (word.contains(ACUTE) || word.contains(GRAVE)) return word // ручний наголос
        lookupVariants(word, dict)?.let { return applyAccents(word, it) }
        if ('-' in word) {
            return word.split('-').joinToString("-") { part ->
                if (part.contains(ACUTE) || part.contains(GRAVE)) part
                else lookupVariants(part, dict)?.let { applyAccents(part, it) } ?: part
            }
        }
        return word
    }

    private fun lookupVariants(word: String, dict: StressDict): IntArray? {
        // порожній масив = слово є в словнику, але неоднозначне: наголос не ставимо
        // і не пробуємо варіанти регістру (як оригінал)
        dict.lookup(word)?.let { return if (it.isEmpty()) null else it }
        val lower = word.lowercase()
        if (lower != word) dict.lookup(lower)?.let { return it }
        val cap = lower.replaceFirstChar { it.uppercase() }
        if (cap != word && cap != lower) dict.lookup(cap)?.let { return it }
        val norm = word.replace('’', '\'').replace('ʼ', '\'').replace('`', '\'')
        if (norm != word) {
            dict.lookup(norm)?.let { return it }
            dict.lookup(norm.lowercase())?.let { return it }
        }
        return null
    }

    private fun applyAccents(word: String, positions: IntArray): String {
        var s = word
        for (pos in positions.sortedDescending()) {
            if (pos in 1..s.length) s = s.substring(0, pos) + ACUTE + s.substring(pos)
        }
        return s
    }

    // ---------- Числа словами ----------
    private val ONES = arrayOf("", "один", "два", "три", "чотири", "п'ять", "шість", "сім", "вісім", "дев'ять")
    private val ONES_F = arrayOf("", "одна", "дві", "три", "чотири", "п'ять", "шість", "сім", "вісім", "дев'ять")
    private val TEENS = arrayOf("десять", "одинадцять", "дванадцять", "тринадцять", "чотирнадцять",
        "п'ятнадцять", "шістнадцять", "сімнадцять", "вісімнадцять", "дев'ятнадцять")
    private val TENS = arrayOf("", "", "двадцять", "тридцять", "сорок", "п'ятдесят",
        "шістдесят", "сімдесят", "вісімдесят", "дев'яносто")
    private val HUNDREDS = arrayOf("", "сто", "двісті", "триста", "чотириста", "п'ятсот",
        "шістсот", "сімсот", "вісімсот", "дев'ятсот")

    private fun threeDigits(n: Int, feminine: Boolean): String {
        val parts = mutableListOf<String>()
        if (n / 100 > 0) parts.add(HUNDREDS[n / 100])
        val rest = n % 100
        when {
            rest in 10..19 -> parts.add(TEENS[rest - 10])
            else -> {
                if (rest / 10 > 0) parts.add(TENS[rest / 10])
                if (rest % 10 > 0) parts.add((if (feminine) ONES_F else ONES)[rest % 10])
            }
        }
        return parts.joinToString(" ")
    }

    private fun pluralForm(n: Int, one: String, few: String, many: String): String {
        val d = n % 10; val h = n % 100
        return when {
            d == 1 && h != 11 -> one
            d in 2..4 && h !in 12..14 -> few
            else -> many
        }
    }

    fun numberToWords(n: Long): String {
        if (n == 0L) return "нуль"
        if (n < 0) return "мінус " + numberToWords(-n)
        val parts = mutableListOf<String>()
        val millions = (n / 1_000_000).toInt()
        val thousands = ((n / 1_000) % 1_000).toInt()
        val rest = (n % 1_000).toInt()
        if (millions > 0) {
            parts.add(threeDigits(millions, false))
            parts.add(pluralForm(millions, "мільйон", "мільйони", "мільйонів"))
        }
        if (thousands > 0) {
            parts.add(threeDigits(thousands, true))
            parts.add(pluralForm(thousands, "тисяча", "тисячі", "тисяч"))
        }
        if (rest > 0) parts.add(threeDigits(rest, false))
        if (n >= 1_000_000_000L) return n.toString() // завелике — лишити цифрами
        return parts.filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** Замінює числа у тексті словами: 2026, 3,14, 50%. */
    fun expandNumbers(text: String): String {
        var s = Regex("""(\d+)[.,](\d+)""").replace(text) { m ->
            val whole = m.groupValues[1].toLongOrNull()
            val frac = m.groupValues[2]
            if (whole == null || whole >= 1_000_000_000L) m.value
            else numberToWords(whole) + " кома " +
                frac.map { numberToWords((it - '0').toLong()) }.joinToString(" ")
        }
        s = Regex("""\d+""").replace(s) { m ->
            val v = m.value.toLongOrNull()
            if (v == null || v >= 1_000_000_000L) m.value else numberToWords(v)
        }
        s = s.replace("%", " відсотків")
        return s
    }

    // ---------- IPA (порт ipa-uk) ----------
    private val graveDecomposer = mapOf(
        "ѐ" to "е" + GRAVE, "Ѐ" to "Е" + GRAVE,
        "ѝ" to "и" + GRAVE, "Ѝ" to "И" + GRAVE)

    fun ipa(textIn: String): String {
        val vowelNoI = "aɛɪuɔɐoʊe"
        val vowel = vowelNoI + "i"
        val vowelC = "[$vowel]"
        val consonantNoW = "bdzʒɡɦmnlrpftskxʃj"
        val consonantNoWC = "[$consonantNoW]"
        val consonant = consonantNoW + "ʋβ̞wʍ"
        val consonantC = "[$consonant]"
        val palatalizable = "tdsznlrbpʋfɡmkɦxʃʒ"
        val palatalizableC = "[$palatalizable]"
        val voicedObstruent = "[bdzʒɡɦ]"
        val voicing = linkedMapOf(
            "p" to "b", "f" to "v", "t" to "d", "tʲ" to "dʲ", "s" to "z",
            "sʲ" to "zʲ", "ʃ" to "ʒ", "k" to "ɡ", "x" to "ɦ",
            "t͡s" to "d͡z", "t͡sʲ" to "d͡zʲ", "t͡ʃ" to "d͡ʒ", "ʃt͡ʃ" to "ʒd͡ʒ")
        val permSylOnset = setOf(
            "spr", "str", "skr", "spl", "skl", "sp", "st", "sk", "sf", "sx",
            "pr", "br", "tr", "dr", "kr", "gr", "ɦr", "fr", "xr",
            "pl", "bl", "kl", "gl", "ɦl", "fl", "xl")

        var text = textIn
        for ((k, v) in graveDecomposer) text = text.replace(k, v)
        text = text.lowercase()
        text = text.replace(Regex("""\s+"""), " ")

        val phoneticCharsMap: List<Map<String, String>> = listOf(
            linkedMapOf("дзь" to "d͡zʲ", "тьс" to "t͡sʲː"),
            linkedMapOf(
                "дж" to "d͡ʒ", "дз" to "d͡z", "дс" to "d͡zs", "дш" to "d͡ʒʃ",
                "дч" to "d͡ʒt͡ʃ", "дц" to "d͡zt͡s", "тс" to "t͡s", "тш" to "t͡ʃʃ",
                "тч" to "t͡ʃː", "тц" to "t͡sː"),
            linkedMapOf(
                "а" to "a", "б" to "b", "в" to "ʋ", "г" to "ɦ", "ґ" to "ɡ",
                "д" to "d", "е" to "ɛ", "є" to "jɛ", "ж" to "ʒ", "з" to "z",
                "и" to "ɪ", "і" to "i", "ї" to "ji", "й" to "j", "к" to "k",
                "л" to "l", "м" to "m", "н" to "n", "о" to "ɔ", "п" to "p",
                "р" to "r", "с" to "s", "т" to "t", "у" to "u", "ф" to "f",
                "х" to "x", "ц" to "t͡s", "ч" to "t͡ʃ", "ш" to "ʃ", "щ" to "ʃt͡ʃ",
                "ь" to "ʲ", "ю" to "ju", "я" to "ja", "’" to "j",
                ACUTE to "ˈ", GRAVE to "ˌ"))

        val orthographicReplacements = linkedMapOf(
            "нтськ" to "ньськ", "стськ" to "ськ", "нтст" to "нст", "стч" to "шч",
            "стд" to "зд", "стс" to "сː", "#зш" to "#шː", "зш" to "жш",
            "#зч" to "#шч", "зч" to "жч",
            """([бвгґд])\1""" to "$1ː",
            """([^д]+)жж""" to "$1жː",
            """([^д]+)зз""" to "$1зː",
            """([йклмнпрстфхцчшщ])\1""" to "$1ː",
            "дждж" to "джː", "дздз" to "дзː")

        val pronuns = mutableListOf<String>()
        for (rawWord in text.split(Regex("""[\s\-]+"""))) {
            var phonetic = "#" + rawWord + "#"
            for ((regex, replacement) in orthographicReplacements)
                phonetic = phonetic.replace(Regex(regex), replacement)
            phonetic = phonetic.replace("'", "%")
            for (replacements in phoneticCharsMap)
                for ((key, replacement) in replacements)
                    phonetic = phonetic.replace(key, replacement)

            phonetic = phonetic.replace(Regex("""([aɛiɪuɔ])([ˈˌ])"""), "$2$1")
            phonetic = phonetic.replace(
                Regex("""($palatalizableC)([ː]?)([ˈˌ⁀]?)i"""), "$1ʲ$2$3i")
            phonetic = phonetic.replace(Regex("""($palatalizableC)([ː]?)j"""), "$1ʲ$2")
            phonetic = phonetic.replace("ʲːj", "ʲː")
            phonetic = phonetic.replace(Regex("""st͡sʲ([ː]?)"""), "sʲt͡sʲ")

            for ((voiceless, voiced) in voicing)
                phonetic = phonetic.replace(Regex(voiceless + "(" + voicedObstruent + "+)"), voiced + "$1")

            phonetic = phonetic.replace(Regex("""([tdszn])(.)ʲ"""), "$1ʲ$2ʲ")
            phonetic = phonetic.replace(Regex("""([tdsznl])t͡sʲ"""), "$1ʲt͡sʲ")
            phonetic = phonetic.replace(Regex("""([tdsznl])d͡zʲ"""), "$1ʲd͡zʲ")
            phonetic = phonetic.replace(Regex("""t͡s(.)ʲ"""), "t͡sʲ$1ʲ")
            phonetic = phonetic.replace(Regex("""d͡z(.)ʲ"""), "d͡zʲ$1ʲ")
            phonetic = phonetic.replace("d͡zt͡sʲ", "d͡zʲt͡sʲ")
            phonetic = phonetic.replace("t͡sd͡zʲ", "t͡sʲd͡zʲ")

            phonetic = phonetic.replace("ʒt͡sʲ", "zʲt͡sʲ")
            phonetic = phonetic.replace("t͡ʃt͡sʲ", "t͡sʲː")
            phonetic = phonetic.replace("ʃt͡sʲ", "sʲt͡sʲ")
            phonetic = phonetic.replace("ʃsʲ", "sʲː")

            phonetic = phonetic.replace("zʒ", "ʒː")
            phonetic = phonetic.replace("sʃ", "ʃː")
            phonetic = phonetic.replace("zt͡ʃ", "ʒt͡ʃ")
            phonetic = phonetic.replace("zd͡ʒ", "ʒd͡ʒ")
            phonetic = phonetic.replace("t͡ʒ", "d͡ʒ")
            phonetic = phonetic.replace("t͡z", "d͡z")

            phonetic = phonetic.replace(
                Regex("""([^aɛiɪuɔ]+)ʲ([^aɛiɪuɔ]+)ʲ([^aɛiɪuɔ]+)ʲ"""), "$1$2ʲ$3ʲ")

            phonetic = phonetic.replace(Regex("""([^ˈˌ⁀])a"""), "$1ɐ")
            phonetic = phonetic.replace(Regex("""([^ˈˌ⁀])u"""), "$1ʊ")
            phonetic = phonetic.replace(
                Regex("""ɔ([bdzʒɡɦmnlrpftskxʲʃ͡]+)([ˈˌ⁀][uiʊ])"""), "o$1$2")
            phonetic = phonetic.replace(Regex("""([^ˈˌ⁀])[ɛ]"""), "$1e")
            phonetic = phonetic.replace("⁀", "")

            phonetic = phonetic.replace(
                Regex("""($vowelC)ʋ([$consonantNoW#])"""), "$1u̯$2")
            phonetic = phonetic.replace(Regex("""ʋ([ˈˌ]?[ɔuoʊbdzʒɡɦmnlr])"""), "w$1")
            phonetic = phonetic.replace(Regex("""ʋ([pftskxʃ])"""), "ʍ$1")
            phonetic = phonetic.replace(
                Regex("""($vowelC)j([$consonantNoW#])"""), "$1i̯$2")
            phonetic = phonetic.replace(Regex("""#j($consonantNoWC)"""), "#i̯$1")
            phonetic = phonetic.replace("%", "")

            phonetic = phonetic.replace(Regex("""([^#$vowel]?[ʲː]*)([ˈˌ])"""), "$2$1")
            phonetic = phonetic.replace(Regex("""([^#$vowel]͡)([ˈˌ])"""), "$2$1")

            val onsetPattern = Regex("""(.)(ʲ?)($consonantC)(ʲ?)([ˈˌ])($consonantC)""")
            phonetic = onsetPattern.replace(phonetic) { m ->
                val (a, aj, b, bj, stress, c) = m.destructured
                val clusterKey = a + b + c
                when {
                    clusterKey in permSylOnset -> stress + a + aj + b + bj + c
                    (b + c in permSylOnset) || c == "j" -> a + aj + stress + b + bj + c
                    else -> a + aj + b + bj + stress + c
                }
            }

            phonetic = phonetic.replace(Regex("""([^#$vowel]͡)([ˈˌ])(.ʲ?j)"""), "$2$1$3")
            phonetic = phonetic.replace(Regex("""([^#$vowel]͡)([ˈˌ])(.ʲ?)"""), "$1$3$2")
            phonetic = phonetic.replace(Regex("""#([^#$vowel]+)([ˈˌ])"""), "#$2$1")
            phonetic = phonetic.replace(Regex("""#([ui]̯)([ˈˌ])"""), "#$2$1")
            phonetic = phonetic.replace(Regex("""ʲ?ːʲ"""), "ʲː")
            phonetic = phonetic.replace(Regex("""l([^ʲ])"""), "ɫ$1")

            pronuns.add(phonetic)
        }
        return pronuns.joinToString(" ").replace("#", "")
    }

    /** Повний фронтенд: числа -> наголоси -> фонеми. */
    fun phonemes(text: String, dict: StressDict?): String =
        ipa(stressify(expandNumbers(text), dict))
}
