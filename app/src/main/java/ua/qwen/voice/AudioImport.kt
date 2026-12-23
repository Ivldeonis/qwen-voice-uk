package ua.qwen.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder

/** Імпорт референсу: WAV напряму, MP3/M4A тощо — декодування MediaCodec у PCM,
 *  далі моно 24 кГц, максимум 10 секунд. */
object AudioImport {
    fun importToWav(ctx: Context, uri: Uri, dest: File): Double {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw Exception("Не вдалося відкрити файл")
        val wav = try {
            WavConcat.toMono24k(WavConcat.parse(bytes))
        } catch (_: Exception) {
            decodeCompressed(ctx, uri)
        }
        if (WavConcat.durationSec(wav) < 2.0)
            throw Exception("Запис закороткий: треба хоча б 3–5 секунд голосу.")
        dest.parentFile?.mkdirs()
        dest.writeBytes(WavConcat.concat(listOf(wav to 0)))
        return WavConcat.durationSec(wav)
    }

    private fun decodeCompressed(ctx: Context, uri: Uri): WavConcat.Wav {
        val extractor = MediaExtractor()
        extractor.setDataSource(ctx, uri, null)
        var track = -1; var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { track = i; format = f; break }
        }
        if (track < 0 || format == null) throw Exception("У файлі немає аудіодоріжки. Потрібен wav або mp3 із голосом.")
        extractor.selectTrack(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()
        val pcm = ByteArrayOutputStream()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var inputDone = false; var outputDone = false
        val maxBytes = 24000 * 2 * 2 * 12 // запас ~12 с стерео 24к-еквівалента, далі все одно обріжемо
        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIdx >= 0 -> {
                        val buf = codec.getOutputBuffer(outIdx)!!
                        buf.order(ByteOrder.LITTLE_ENDIAN)
                        val chunk = ByteArray(info.size)
                        buf.position(info.offset); buf.get(chunk)
                        if (pcm.size() < maxBytes * (rate / 24000 + 1)) pcm.write(chunk)
                        codec.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }
        } finally {
            try { codec.stop() } catch (_: Exception) {}
            codec.release(); extractor.release()
        }
        if (pcm.size() < 1000) throw Exception("Не вдалося прочитати аудіо з файлу.")
        return WavConcat.toMono24k(WavConcat.Wav(rate, channels, 16, pcm.toByteArray()))
    }
}
