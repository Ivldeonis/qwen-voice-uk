package ua.qwen.voice

/** Файли моделі Qwen і їхнє джерело для скачування. Чистий Kotlin, тестується в пісочниці. */
object QwenModels {
    const val TALKER = "qwen3-tts-uk-0.6b-Q4_K_M.gguf"
    const val MMPROJ = "mmproj-qwen3-tts-uk-0.6b-mixed2-q4.gguf"

    /** Ваги лежать у Release v0.5 репозиторію проєкту на GitHub. */
    const val DOWNLOAD_BASE =
        "https://github.com/Ivldeonis/qwen-voice-uk/releases/download/v0.5/"

    /** Точні розміри файлів у Release, байт. */
    val MODEL_FILES = listOf(
        TALKER to 361_028_768L,
        MMPROJ to 406_080_736L)

    val TOTAL_BYTES: Long get() = MODEL_FILES.sumOf { it.second }

    fun url(name: String) = DOWNLOAD_BASE + name

    /** Для скачаних ваг розмір має збігатися точно, інакше файл неповний або не той. */
    fun fileOk(name: String, size: Long): Boolean =
        MODEL_FILES.firstOrNull { it.first == name }?.second == size
}
