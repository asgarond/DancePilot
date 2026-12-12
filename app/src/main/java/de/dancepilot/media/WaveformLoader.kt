package de.dancepilot.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.core.net.toUri
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.LoudnessCollector
import de.dancepilot.domain.TempoDetector
import de.dancepilot.domain.Waveform
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder

/**
 * Decodes a track once for its waveform and, if asked, its tempo. The waveform is kept in the app's cache; a changed
 * file (other size or date) gets a new cache entry.
 */
class WaveformLoader(private val context: Context) {
    /**
     * Blocking; call from a background dispatcher. [onUpdate] gets partial waveforms while decoding, then the full one.
     *
     * @param tempoRange set when the tempo is still unknown; the result is then the measured tempo, or null if none
     *   could be made out.
     */
    suspend fun load(
        track: TrackEntity,
        tempoRange: ClosedFloatingPointRange<Double>?,
        onUpdate: (Waveform) -> Unit,
    ): Double? {
        val folder = File(context.cacheDir, "waveforms").apply { mkdirs() }
        val cached = File(folder, "v2_${track.id}_${track.sizeBytes}_${track.modifiedMs}")
        if (cached.length() == SLICES * 2L) {
            val bytes = cached.readBytes()
            onUpdate(Waveform(bytes.copyOfRange(0, SLICES), bytes.copyOfRange(SLICES, SLICES * 2)))
            if (tempoRange == null) return null
        }
        var detector: TempoDetector? = null
        val result = decode(track, onUpdate) { sampleRate, sample ->
            if (tempoRange != null) (detector ?: TempoDetector(sampleRate).also { detector = it }).add(sample)
        } ?: return null
        onUpdate(result)
        val temp = File(folder, cached.name + ".tmp")
        temp.writeBytes(result.left + result.right)
        temp.renameTo(cached)
        return tempoRange?.let { detector?.estimate(it) }
    }

    private suspend fun decode(
        track: TrackEntity,
        onUpdate: (Waveform) -> Unit,
        onSample: (sampleRate: Int, mono: Int) -> Unit,
    ): Waveform? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, track.uri.toUri(), null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            val format = extractor.getTrackFormat(index)
            if (!format.containsKey(MediaFormat.KEY_DURATION)) return null
            val durationUs = format.getLong(MediaFormat.KEY_DURATION)
            extractor.selectTrack(index)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val loudness = LoudnessCollector(SLICES, durationUs)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var floatSamples = false
            var samples = ShortArray(0)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var nextUpdateUs = durationUs / UPDATES

            while (true) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val input = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (input >= 0) {
                        val size = extractor.readSampleData(decoder.getInputBuffer(input)!!, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = decoder.outputFormat
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    sampleRate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    floatSamples = actual.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        actual.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (output >= 0) {
                    val buffer = decoder.getOutputBuffer(output)!!.order(ByteOrder.nativeOrder())
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val count: Int
                    if (floatSamples) {
                        val floats = buffer.asFloatBuffer()
                        count = floats.remaining()
                        if (samples.size < count) samples = ShortArray(count)
                        for (i in 0 until count) samples[i] = (floats.get().coerceIn(-1f, 1f) * 32767).toInt().toShort()
                    } else {
                        val shorts = buffer.asShortBuffer()
                        count = shorts.remaining()
                        if (samples.size < count) samples = ShortArray(count)
                        shorts.get(samples, 0, count)
                    }
                    val rightOffset = if (channels > 1) 1 else 0
                    for (frame in 0 until count / channels) {
                        val at = frame * channels
                        onSample(sampleRate, (samples[at] + samples[at + rightOffset]) / 2)
                        loudness.add(
                            info.presentationTimeUs + frame * 1_000_000L / sampleRate,
                            samples[at].toInt(),
                            samples[at + rightOffset].toInt(),
                        )
                    }
                    decoder.releaseOutputBuffer(output, false)
                    if (info.presentationTimeUs >= nextUpdateUs) {
                        onUpdate(loudness.snapshot())
                        nextUpdateUs += durationUs / UPDATES
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            return loudness.snapshot()
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private companion object {
        const val SLICES = 400
        const val UPDATES = 10
        const val TIMEOUT_US = 5_000L
    }
}
