package ua.qwen.voice

import java.io.ByteArrayOutputStream
import java.io.File

/** Склейка PCM16 WAV на рівні байтів, без ffmpeg. Чистий Kotlin, тестується в пісочниці. */
object WavConcat {
    class Wav(val sampleRate: Int, val channels: Int, val bits: Int, val pcm: ByteArray)

    fun read(file: File): Wav = parse(file.readBytes())

    fun parse(b: ByteArray): Wav {
        require(b.size > 44 && String(b, 0, 4) == "RIFF" && String(b, 8, 4) == "WAVE") { "Не WAV-файл" }
        var rate = 0; var ch = 0; var bits = 0; var data: ByteArray? = null
        var i = 12
        fun u32(o: Int) = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8) or
            ((b[o + 2].toInt() and 0xff) shl 16) or ((b[o + 3].toInt() and 0xff) shl 24)
        fun u16(o: Int) = (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8)
        while (i + 8 <= b.size) {
            val id = String(b, i, 4); val size = u32(i + 4)
            val body = i + 8
            when (id) {
                "fmt " -> { ch = u16(body + 2); rate = u32(body + 4); bits = u16(body + 14) }
                "data" -> data = b.copyOfRange(body, minOf(body + size, b.size))
            }
            i = body + size + (size and 1)
        }
        val d = data ?: throw IllegalArgumentException("У WAV немає data-чанка")
        require(rate > 0 && ch > 0 && bits == 16) { "Очікувався PCM16 WAV, отримано rate=$rate ch=$ch bits=$bits" }
        return Wav(rate, ch, bits, d)
    }

    /** Моно 24 кГц PCM16 з будь-якого PCM16 WAV; лінійний ресемпл, обрізка до maxSec. */
    fun toMono24k(wav: Wav, maxSec: Int = 10): Wav {
        val frames = wav.pcm.size / (2 * wav.channels)
        val outFrames = minOf((frames.toLong() * 24000 / wav.sampleRate).toInt(), maxSec * 24000)
        val out = ByteArray(outFrames * 2)
        fun sample(frame: Int): Int {
            var sum = 0
            for (c in 0 until wav.channels) {
                val o = (frame * wav.channels + c) * 2
                sum += (wav.pcm[o].toInt() and 0xff) or (wav.pcm[o + 1].toInt() shl 8)
            }
            return sum / wav.channels
        }
        for (i in 0 until outFrames) {
            val src = i.toDouble() * wav.sampleRate / 24000.0
            val f0 = src.toInt().coerceAtMost(frames - 1)
            val f1 = minOf(f0 + 1, frames - 1)
            val frac = src - f0
            val v = (sample(f0) * (1 - frac) + sample(f1) * frac).toInt().coerceIn(-32768, 32767)
            out[i * 2] = (v and 0xff).toByte(); out[i * 2 + 1] = ((v shr 8) and 0xff).toByte()
        }
        return Wav(24000, 1, 16, out)
    }

    fun durationSec(wav: Wav): Double = wav.pcm.size / 2.0 / wav.channels / wav.sampleRate

    /** Склеює частини з паузами тиші (мс) після кожної, крім останньої паузи як задано. */
    fun concat(parts: List<Pair<Wav, Int>>): ByteArray {
        require(parts.isNotEmpty()) { "Немає частин для склейки" }
        val rate = parts[0].first.sampleRate; val ch = parts[0].first.channels
        val bytesPerMs = rate * ch * 2 / 1000
        val pcm = ByteArrayOutputStream()
        for ((wav, pauseMs) in parts) {
            require(wav.sampleRate == rate && wav.channels == ch) { "Різні формати WAV у шматках" }
            pcm.write(wav.pcm)
            if (pauseMs > 0) pcm.write(ByteArray(pauseMs * bytesPerMs))
        }
        val data = pcm.toByteArray()
        val out = ByteArrayOutputStream()
        fun str(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun u32(v: Int) { for (k in 0..3) out.write((v shr (8 * k)) and 0xff) }
        fun u16(v: Int) { out.write(v and 0xff); out.write((v shr 8) and 0xff) }
        str("RIFF"); u32(36 + data.size); str("WAVE")
        str("fmt "); u32(16); u16(1); u16(ch); u32(rate); u32(rate * ch * 2); u16(ch * 2); u16(16)
        str("data"); u32(data.size); out.write(data)
        return out.toByteArray()
    }
}
