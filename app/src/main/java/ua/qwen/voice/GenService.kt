package ua.qwen.voice

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.*
import ai.onnxruntime.OrtSession
import com.holos.tts.HolosOnnx
import java.io.File
import kotlin.concurrent.thread

class GenService : Service() {
    companion object {
        @Volatile var listener: ((String, Boolean, String?) -> Unit)? = null
        @Volatile var running = false
    }
    private var wake: PowerManager.WakeLock? = null
    override fun onBind(intent: Intent?) = null

    private fun report(msg: String, done: Boolean = false, path: String? = null) {
        listener?.invoke(msg, done, path)
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(1, notif(msg))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_NOT_STICKY
        running = true
        val texts = intent?.getStringArrayListExtra("texts") ?: arrayListOf(intent?.getStringExtra("text") ?: "")
        val styles = intent?.getStringArrayListExtra("styles") ?: arrayListOf(intent?.getStringExtra("style") ?: "")
        val refs = intent?.getStringArrayListExtra("refs") ?: arrayListOf(intent?.getStringExtra("ref") ?: "")
        val refTexts = intent?.getStringArrayListExtra("refTexts") ?: arrayListOf(intent?.getStringExtra("refText") ?: "")
        val pauses = intent?.getIntegerArrayListExtra("pauses") ?: arrayListOf(0)
        val historyText = intent?.getStringExtra("historyText") ?: texts.joinToString(" ")
        val engine = intent?.getStringExtra("engine") ?: "qwen"
        val holosVoices = intent?.getStringArrayListExtra("holosVoices") ?: arrayListOf<String>()
        val holosSpeed = intent?.getFloatExtra("holosSpeed", 1.0f) ?: 1.0f
        startForeground(1, notif("Генерую голос…"))
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qwen:gen")
            .apply { acquire((texts.size.coerceAtLeast(1) * 15L + 15) * 60 * 1000L) }
        thread {
            val t0 = System.currentTimeMillis()
            try {
                val models = File(filesDir, "models")
                val outDir = File(filesDir, "out").apply { mkdirs() }
                val bin = File(applicationInfo.nativeLibraryDir, "libllama_tts.so")
                if (!bin.exists()) throw Exception("Движок не знайдено: ${bin.absolutePath}")
                val parts = mutableListOf<Pair<WavConcat.Wav, Int>>()
                val failed = mutableListOf<Int>()
                var lastTail = ""
                if (engine == "holos") {
                    generateHolos(texts, holosVoices, holosSpeed, pauses, parts, failed)
                        .let { lastTail = it }
                } else for (idx in texts.indices) {
                    val n = idx + 1; val total = texts.size
                    val chunkOut = File(outDir, "chunk-$idx.wav")
                    if (chunkOut.exists()) chunkOut.delete()
                    report("Шматок $n з $total: стартую…")
                    val cmd = mutableListOf(bin.absolutePath,
                        "-m", File(models, MainActivity.TALKER).absolutePath,
                        "-mm", File(models, MainActivity.MMPROJ).absolutePath,
                        "-c", "1024", "--tts-lang", "ru",
                        "--tts-speaker-file", refs.getOrElse(idx) { refs.lastOrNull() ?: "" },
                        "--tts-speaker-text", refTexts.getOrElse(idx) { refTexts.lastOrNull() ?: "" },
                        "-t", "4", "-tb", "4",
                        "-p", texts[idx], "-o", chunkOut.absolutePath)
                    val style = styles.getOrElse(idx) { "" }
                    if (style.isNotEmpty()) { cmd.add("--tts-instruct"); cmd.add(style) }
                    val tail = StringBuilder()
                    var code = -1
                    try {
                        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
                        proc.inputStream.bufferedReader().forEachLine { line ->
                            tail.append(line).append('\n')
                            if (tail.length > 4000) tail.delete(0, tail.length - 4000)
                            val sec = (System.currentTimeMillis() - t0) / 1000
                            val frames = Regex("frames generated: (\\d+)").find(line)?.groupValues?.get(1)
                            if (frames != null)
                                report("Шматок $n з $total: кадрів $frames, минуло $sec с")
                        }
                        code = proc.waitFor()
                    } catch (e: Exception) {
                        tail.append("Виняток: ${e.message}\n")
                    }
                    lastTail = tail.toString()
                    if (code == 0 && chunkOut.exists() && chunkOut.length() > 1000) {
                        try {
                            parts.add(WavConcat.read(chunkOut) to (pauses.getOrElse(idx) { 250 }))
                        } catch (e: Exception) {
                            failed.add(n); lastTail += "\nСклейка: ${e.message}"
                        }
                    } else {
                        failed.add(n)
                        report("Шматок $n з $total не вдався (код $code), продовжую решту…")
                    }
                }
                val sec = (System.currentTimeMillis() - t0) / 1000
                if (parts.isEmpty()) {
                    report("Генерація не вдалася: жоден шматок не згенерувався.\n$lastTail", true, null)
                } else {
                    val keep = File(outDir,
                        (if (engine == "holos") "holos-" else "qwen-") +
                        "${System.currentTimeMillis() / 1000}.wav")
                    keep.writeBytes(WavConcat.concat(parts))
                    try { File(outDir, keep.name.removeSuffix(".wav") + ".txt")
                        .writeText(System.currentTimeMillis().toString() + "\n" + historyText) } catch (_: Exception) {}
                    val note = if (failed.isEmpty()) "" else
                        "\nУвага: не вдалися шматки ${failed.joinToString(", ")} з ${texts.size} — у файлі тільки решта."
                    report("Готово за $sec с: ${keep.name} (шматків: ${parts.size} з ${texts.size})$note",
                        true, keep.absolutePath)
                }
            } catch (e: Exception) {
                report("Помилка: ${e.message}", true, null)
            } finally {
                running = false
                try { wake?.release() } catch (_: Exception) {}
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** Holos: фонеми через HolosFrontend, синтез ONNX на CPU, PCM16 частини для склейки.
     *  Повертає хвіст помилки для звіту, якщо шматки падали. */
    private fun generateHolos(
        texts: List<String>, voices: List<String>, speed: Float, pauses: List<Int>,
        parts: MutableList<Pair<WavConcat.Wav, Int>>, failed: MutableList<Int>
    ): String {
        val t0 = System.currentTimeMillis()
        val bundle = File(filesDir, "holos")
        report("Holos: завантажую модель…")
        val dict = try {
            assets.open("holos/stress.bin.gz").use { HolosFrontend.StressDict.load(it) }
        } catch (e: Exception) { null }
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            addConfigEntry("session.intra_op.allow_spinning", "0")
        }
        var lastError = ""
        HolosOnnx(bundle, streaming = false, options = options).use { tts ->
            for (idx in texts.indices) {
                val n = idx + 1; val total = texts.size
                try {
                    val phonemes = HolosFrontend.phonemes(texts[idx], dict)
                    if (phonemes.isBlank()) throw Exception("порожні фонеми")
                    val voice = voices.getOrElse(idx) { voices.lastOrNull() ?: "Speaker_84" }
                    val audio = tts.generate(phonemes, voice, speed)
                    if (audio.isEmpty()) throw Exception("порожнє аудіо")
                    val pcm = ByteArray(audio.size * 2)
                    for (i in audio.indices) {
                        val v = (audio[i].coerceIn(-1f, 1f) * 32767f).toInt()
                        pcm[i * 2] = (v and 0xff).toByte()
                        pcm[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
                    }
                    parts.add(WavConcat.Wav(tts.sampleRate, 1, 16, pcm) to
                        (pauses.getOrElse(idx) { 250 }))
                    val sec = (System.currentTimeMillis() - t0) / 1000
                    report("Holos: шматок $n з $total готовий, минуло $sec с")
                } catch (e: Exception) {
                    failed.add(n)
                    lastError = "Шматок $n: ${e.message}"
                    report("Holos: шматок $n з $total не вдався, продовжую решту…")
                }
            }
        }
        return lastError
    }

    private fun notif(text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel("gen", "Генерація", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "gen") else Notification.Builder(this)
        return b.setContentTitle("Qwen Голос").setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).build()
    }
}
