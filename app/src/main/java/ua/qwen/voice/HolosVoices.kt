package ua.qwen.voice

/** Пресетні голоси Holos і файли його моделі. Чистий Kotlin, тестується в пісочниці. */
object HolosVoices {
    /** Імена пресетів у тому порядку, як у voices.npz моделі. */
    val PRESETS = listOf(
        "Speaker_84", "Speaker_0", "Speaker_43", "Speaker_67", "Speaker_26",
        "Speaker_36", "Speaker_78", "Speaker_42", "Speaker_18", "Speaker_34",
        "Speaker_3", "Speaker_29", "Speaker_24", "Speaker_69", "Speaker_11",
        "Speaker_56", "Speaker_1", "Speaker_37", "Speaker_21", "Speaker_53",
        "Speaker_30", "Speaker_35", "Speaker_59", "Speaker_12", "Speaker_17",
        "Гаська Шиян", "Speaker_16")

    /** Людський підпис: стать/характер голосів нам достовірно не відомі, не вигадуємо. */
    fun label(preset: String): String =
        if (preset == "Гаська Шиян") "Гаська Шиян"
        else "Голос " + preset.removePrefix("Speaker_") + " (Holos)"

    /** Аліаси для тегів у тексті: [голос 84], [Speaker_84], [Гаська] -> id "holos:Speaker_84". */
    fun aliases(): Map<String, String> {
        val m = mutableMapOf<String, String>()
        for (p in PRESETS) {
            val id = "holos:$p"
            m[p.lowercase()] = id
            if (p.startsWith("Speaker_")) {
                val num = p.removePrefix("Speaker_")
                m["голос $num"] = id
                m["голос$num"] = id
                m["speaker $num"] = id
                m["holos $num"] = id
            }
        }
        m["гаська"] = "holos:Гаська Шиян"
        m["гаська шиян"] = "holos:Гаська Шиян"
        return m
    }

    /** Файли моделі Holos (нестрімінговий набір onnx-int8) і приблизні розміри. */
    val MODEL_FILES = listOf(
        "holos_onnx.json" to 2_725L,
        "voices.npz" to 26_289L,
        "encoder.onnx" to 217_064_975L,
        "prosody.onnx" to 23_338_460L,
        "decoder.onnx" to 82_692_164L)

    const val DOWNLOAD_BASE =
        "https://huggingface.co/patriotyk/HolosTTS/resolve/main/onnx-int8/"

    /** Файл моделі вважаємо наявним, якщо розмір близький до очікуваного. */
    fun fileOk(name: String, size: Long): Boolean {
        val expected = MODEL_FILES.firstOrNull { it.first == name }?.second ?: return false
        return size > expected * 9 / 10 && size < expected * 11 / 10 + 1024
    }
}
