package ua.qwen.voice

import java.io.File

var passed = 0
fun check(name: String, cond: Boolean) {
    if (!cond) throw AssertionError("FAIL: $name")
    passed++; println("ok: $name")
}

fun main() {
    // --- Markup v0.2 не зламано ---
    var r = Markup.parse("[Рент:angry] Привіт! [Міса:happy] І тобі привіт.", "rent", "")
    check("voice+style tags", r.chunks.size == 2 && r.chunks[0].voiceId == "rent" &&
        r.chunks[0].style == "angry" && r.chunks[1].voiceId == "misa" && r.chunks[1].style == "happy")
    r = Markup.parse("[slightly sad] Сумно. [neutral] Звичайно.", "rent", "happy")
    check("slightly+neutral", r.chunks[0].style == "slightly sad" && r.chunks[1].style == "")
    r = Markup.parse("Просто текст без тегів.", "misa", "proud")
    check("no tags default", r.chunks.size == 1 && r.chunks[0].voiceId == "misa" && r.chunks[0].style == "proud")
    r = Markup.parse("[невідомий] Текст.", "rent", "")
    check("unknown tag warning", r.warnings.size == 1 && r.chunks[0].text.contains("[невідомий]"))
    r = Markup.parse("[РЕНТ] Регістр.", "misa", "")
    check("case insensitive", r.chunks[0].voiceId == "rent")
    val long = (1..30).joinToString(" ") { "Речення номер $it тут." }
    r = Markup.parse(long, "rent", "")
    check("long split <=200", r.chunks.all { it.text.length <= 200 } && r.chunks.size > 1)
    r = Markup.parse("Абзац один.\n\nАбзац два.", "rent", "")
    check("paragraph pause", r.chunks.size == 2 && r.chunks[0].pauseAfterMs == 600 && r.chunks[1].pauseAfterMs == 0)
    // --- власні голоси в тегах (v0.3) ---
    val aliases = VoiceStore.aliases(listOf(VoiceStore.CustomVoice("user-miy", "Мій голос", "текст")))
    r = Markup.parse("[Мій голос:angry] Це я! [Мій Голос] І знову я.", "rent", "", extraAliases = aliases)
    check("custom voice tag", r.chunks.size == 2 && r.chunks.all { it.voiceId == "user-miy" } &&
        r.chunks[0].style == "angry" && r.chunks[1].style == "angry")

    // --- WavConcat ---
    fun synth(rate: Int, ch: Int, sec: Double): WavConcat.Wav {
        val frames = (rate * sec).toInt()
        val pcm = ByteArray(frames * ch * 2)
        for (i in 0 until frames) for (c in 0 until ch) {
            val v = (kotlin.math.sin(i * 0.05) * 10000).toInt()
            val o = (i * ch + c) * 2
            pcm[o] = (v and 0xff).toByte(); pcm[o + 1] = ((v shr 8) and 0xff).toByte()
        }
        return WavConcat.Wav(rate, ch, 16, pcm)
    }
    val joined = WavConcat.parse(WavConcat.concat(listOf(synth(24000, 1, 1.0) to 250, synth(24000, 1, 0.5) to 0)))
    check("concat pause samples", joined.pcm.size == (24000 + 6000 + 12000) * 2)
    val mono = WavConcat.toMono24k(synth(48000, 2, 2.0))
    check("toMono24k rate/ch/dur", mono.sampleRate == 24000 && mono.channels == 1 &&
        kotlin.math.abs(WavConcat.durationSec(mono) - 2.0) < 0.01)
    val trimmed = WavConcat.toMono24k(synth(16000, 1, 30.0))
    check("toMono24k trim 10s", kotlin.math.abs(WavConcat.durationSec(trimmed) - 10.0) < 0.01)
    val preset = WavConcat.read(File("app/src/main/assets/presets/rent.wav"))
    check("preset wav 24k mono", preset.sampleRate == 24000 && preset.channels == 1)

    // --- VoiceStore ---
    val voices = listOf(
        VoiceStore.CustomVoice("user-a", "Мій голос", "Текст\tіз табами\nі рядками \\ слеш"),
        VoiceStore.CustomVoice("user-b", "Мама", "Привіт!"))
    val round = VoiceStore.decode(VoiceStore.encode(voices))
    check("voice encode/decode", round == voices)
    check("slug unique", VoiceStore.slug("Мій голос", setOf("user-мій-голос")) == "user-мій-голос-2")
    check("slug empty", VoiceStore.slug("!!!", emptySet()) == "user-voice")
    val dir = File("/tmp/qwen-test-voices").apply { deleteRecursively(); mkdirs() }
    File(dir, "user-a.wav").writeBytes(byteArrayOf(1, 2, 3))
    VoiceStore.save(dir, voices)
    check("load filters missing wav", VoiceStore.load(dir).map { it.id } == listOf("user-a"))

    // --- HistoryMeta ---
    val e1 = HistoryMeta.parse("qwen-100.wav", "1700000000000\n[angry] Привіт\nдругий рядок")
    check("history parse", e1.timeMs == 1700000000000L && e1.text.contains("Привіт"))
    val e2 = HistoryMeta.parse("qwen-1700000000.wav", null)
    check("history fallback ts", e2.timeMs == 1700000000000L && e2.text.isEmpty())
    check("history sort", HistoryMeta.sortNewest(listOf(e1, e2.copy(timeMs = 5)))[0] == e1)


    // --- Holos: теги голосів ---
    r = Markup.parse("[голос 84] Привіт! [Гаська] І тобі привіт. [angry] Зло.", "holos:Speaker_84", "",
        extraAliases = HolosVoices.aliases())
    check("holos voice tags", r.chunks.size == 3 && r.chunks[0].voiceId == "holos:Speaker_84" &&
        r.chunks[1].voiceId == "holos:Гаська Шиян" && r.chunks[2].style == "angry")
    check("holos presets 27", HolosVoices.PRESETS.size == 27 &&
        HolosVoices.label("Speaker_84") == "Голос 84 (Holos)")
    check("holos fileOk", HolosVoices.fileOk("encoder.onnx", 217064975) &&
        !HolosVoices.fileOk("encoder.onnx", 1000) && !HolosVoices.fileOk("nope.onnx", 217064975))

    // --- Holos фронтенд: паритет із Python (ukrainian-word-stress + ipa-uk) ---
    val dict = HolosFrontend.StressDict.load(
        File("app/src/main/assets/holos/stress.bin.gz").inputStream())
    check("stress dict size", dict.size == 2892732)
    fun phon(t: String) = HolosFrontend.phonemes(t, dict)
    check("phonemes poem line", phon("Я не здамся, навіть якщо весь світ буде проти мене, буде наче лід.") ==
        "jɐ ne ˈzdamsʲɐ, ˈnaʋʲitʲ jɐkʃˈt͡ʃɔ ʋesʲ sʲʋʲit ˈbude ˈprɔtɪ meˈnɛ, ˈbude ˈnat͡ʃe lʲid.")
    check("phonemes manual stress respected",
        phon("Я не зда́мся, на́віть якщо́ весь світ бу́де про́ти ме́не!") ==
        "jɐ ne ˈzdamsʲɐ, ˈnaʋʲitʲ jɐkʃˈt͡ʃɔ ʋesʲ sʲʋʲit ˈbude ˈprɔtɪ ˈmɛne!")
    check("phonemes hope line",
        phon("Бо в мені живе надія, наче світло, бо в мені звучить любов, немов пісня.") ==
        "bɔ ʋ meˈnʲi ʒɪˈʋɛ nɐˈdʲijɐ, ˈnat͡ʃe ˈsʲʋʲitɫɔ, bɔ ʋ meˈnʲi zwʊˈt͡ʃɪtʲ lʲʊˈbɔʋ, neˈmɔu̯ ˈpʲisʲnʲɐ.")
    check("phonemes reference sentence",
        phon("Сьогодні ми перевіряємо, як модель читає український текст, тримає наголоси та змінює емоцію від спокійної до дуже виразної.") ==
        "sʲɔˈɦɔdʲnʲi mɪ pereʋʲiˈrʲajemɔ, jɐk mɔˈdɛlʲ t͡ʃɪˈtaje ʊkrɐˈjinʲsʲkɪi̯ tekst, trɪˈmaje nɐɦɔɫɔsɪ tɐ ˈzʲmʲinʲʊje eˈmɔt͡sʲijʊ ʋʲid spoˈkʲii̯nɔji dɔ ˈduʒe ʋɪˈraznɔji.")
    check("phonemes greetings", phon("Привіт, як справи? Дякую, все добре.") ==
        "prɪˈʋʲit, jɐk ˈspraʋɪ? dʲɐkʊjʊ, ʍse ˈdɔbre.")
    check("phonemes ukraine", phon("Україна — велика країна. Київ — її столиця.") ==
        "ʊkrɐˈjinɐ — ʋeɫɪkɐ krɐˈjinɐ. ˈkɪjiu̯ — jiji stɔˈɫɪt͡sʲɐ.")
    check("phonemes slava", phon("Слава Україні! Героям слава!") ==
        "ˈsɫaʋɐ ʊkrɐˈjinʲi! ɦeˈrɔjɐm ˈsɫaʋɐ!")
    check("phonemes quote", phon("Він сказав: «Я прийду завтра о дев'ятій».") ==
        "ʋʲin skɐˈzaʋ: «jɐ prɪi̯ˈdu ˈzau̯trɐ ɔ deˈʋjatʲij».")
    check("phonemes dzh", phon("Дзвінок пролунав, джміль полетів над підземним переходом.") ==
        "d͡zʲʋʲinɔk prɔɫʊˈnaʋ, d͡ʒmʲilʲ pɔɫeˈtʲiu̯ nɐd pʲiˈd͡zɛmnɪm pereˈxɔdɔm.")
    check("phonemes ambiguous skipped",
        phon("Замок стояв на горі, а замок на дверях був старий.") ==
        "ˈzamɔk stɔˈjau̯ nɐ ɦɔrʲi, ɐ zɐmɔk nɐ ˈdʋɛrʲɐx bʊu̯ stɐˈrɪj.")
    check("phonemes apostrophe", phon("М'який знак, п'ять, сім'я, комп'ютер.") ==
        "mjɐˈkɪi̯ znɐk, pjɐtʲ, sʲimjɐ, kɔmˈpjuter.")
    check("numbers to words", HolosFrontend.expandNumbers("У 2026 році 50% і 3,14 та 1000") ==
        "У дві тисячі двадцять шість році п'ятдесят відсотків і три кома один чотири та одна тисяча")
    check("number 0/21/111000", HolosFrontend.numberToWords(0) == "нуль" &&
        HolosFrontend.numberToWords(21) == "двадцять один" &&
        HolosFrontend.numberToWords(111000) == "сто одинадцять тисяч")

    // --- Qwen: скачування ваг із GitHub Release ---
    check("qwen model files", QwenModels.MODEL_FILES.map { it.first } ==
        listOf("qwen3-tts-uk-0.6b-Q4_K_M.gguf", "mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf"))
    check("qwen total bytes", QwenModels.TOTAL_BYTES == 767_109_504L)
    check("qwen urls", QwenModels.url(QwenModels.TALKER) ==
        "https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/qwen3-tts-uk-0.6b-Q4_K_M.gguf" &&
        QwenModels.url(QwenModels.MMPROJ) ==
        "https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf")
    check("qwen fileOk exact", QwenModels.fileOk(QwenModels.TALKER, 361_028_768L) &&
        QwenModels.fileOk(QwenModels.MMPROJ, 406_080_736L) &&
        !QwenModels.fileOk(QwenModels.TALKER, 361_028_767L) &&
        !QwenModels.fileOk("nope.gguf", 361_028_768L))

    println("ALL $passed TESTS PASSED")
}
