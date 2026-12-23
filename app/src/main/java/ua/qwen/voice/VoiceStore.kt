package ua.qwen.voice

import java.io.File

/** Чиста логіка власних голосів та історії (без Android, тестується в пісочниці).
 *  Власні голоси: filesDir/voices/<id>.wav + voices.tsv (id, назва, транскрипт). */
object VoiceStore {
    data class CustomVoice(val id: String, val name: String, val transcript: String)

    fun slug(name: String, existing: Set<String>): String {
        val base = name.trim().lowercase()
            .replace(Regex("[^a-z0-9а-яіїєґ]+"), "-").trim('-')
            .ifEmpty { "voice" }
        var id = "user-$base"; var n = 2
        while (id in existing) { id = "user-$base-${n++}" }
        return id
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unesc(s: String): String {
        val out = StringBuilder(); var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                out.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> s[i + 1] }); i += 2
            } else { out.append(s[i]); i++ }
        }
        return out.toString()
    }

    fun encode(voices: List<CustomVoice>): String =
        voices.joinToString("\n") { listOf(it.id, esc(it.name), esc(it.transcript)).joinToString("\t") }

    fun decode(text: String): List<CustomVoice> =
        text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 3) null else CustomVoice(p[0], unesc(p[1]), unesc(p[2]))
        }

    fun load(dir: File): List<CustomVoice> {
        val f = File(dir, "voices.tsv")
        if (!f.exists()) return emptyList()
        return decode(f.readText()).filter { File(dir, it.id + ".wav").exists() }
    }

    fun save(dir: File, voices: List<CustomVoice>) {
        dir.mkdirs()
        File(dir, "voices.tsv").writeText(encode(voices))
    }

    /** Аліаси для тегів: назва голосу (нижній регістр) -> id. */
    fun aliases(voices: List<CustomVoice>): Map<String, String> =
        voices.associate { it.name.trim().lowercase() to it.id }
}

/** Метадані історії: sidecar .txt поруч із wav, перший рядок — epoch millis. */
object HistoryMeta {
    data class Entry(val fileName: String, val timeMs: Long, val text: String)

    fun parse(fileName: String, sidecar: String?): Entry {
        if (sidecar.isNullOrBlank()) {
            val ts = fileName.removePrefix("qwen-").removeSuffix(".wav").toLongOrNull()
            return Entry(fileName, if (ts != null) ts * 1000 else 0L, "")
        }
        val lines = sidecar.lines()
        val t = lines.firstOrNull()?.toLongOrNull() ?: 0L
        return Entry(fileName, t, lines.drop(1).joinToString("\n").trim())
    }

    fun sortNewest(entries: List<Entry>): List<Entry> = entries.sortedByDescending { it.timeMs }
}
