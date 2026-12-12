package de.dancepilot.media

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Native calls into the Rubber Band Library (see src/main/cpp/tempo_jni.cpp). */
internal object RubberBand {
    init {
        System.loadLibrary("dancepilot_tempo")
    }

    external fun create(rate: Int, channels: Int): Long
    external fun destroy(handle: Long)
    external fun reset(handle: Long)
    external fun setTempo(handle: Long, tempo: Double)
    external fun process(handle: Long, samples: ShortArray, frames: Int, last: Boolean)
    external fun retrieve(handle: Long, out: ShortArray, maxFrames: Int): Int
}

/**
 * Changes the tempo of 16-bit PCM with the pitch unchanged, using Rubber Band's R3 engine. Media3's built-in Sonic is
 * made for speech and gives music audible noises; in a listening test (Perfect, 190 to 180 BPM) R3 sounded cleanest
 * of Sonic, WSOLA, ffmpeg atempo and Rubber Band's older engine.
 *
 * At tempo 1 the audio passes unchanged and the stretcher does no work.
 */
@UnstableApi
class RubberBandAudioProcessor : BaseAudioProcessor() {
    /** Playing speed; below 1 slower, above 1 faster. */
    @Volatile
    var tempo: Float = 1f

    private var handle = 0L
    private var handleFormat: AudioProcessor.AudioFormat? = null
    private var appliedTempo = 1f
    private var stretching = false

    private var inBuf = ShortArray(0)
    private var outBuf = ShortArray(8192)
    private var pending = ShortArray(0)
    private var pendingLen = 0

    private var queuedFrames = 0L
    private var outputFrames = 0L
    private var finished = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val samples = inputBuffer.remaining() / 2
        if (samples == 0) return
        val frames = samples / channels
        queuedFrames += frames
        val buf = inputBuffer.order(ByteOrder.nativeOrder())
        val t = tempo
        if (abs(t - 1f) < 0.0005f) {
            // Unchanged tempo: what the stretcher still holds is dropped (a few milliseconds), the rest passes through.
            stretching = false
            ensurePending(samples)
            repeat(samples) { pending[pendingLen++] = buf.getShort() }
            outputFrames += frames
        } else {
            val h = stretcher()
            if (!stretching || t != appliedTempo) {
                if (!stretching) RubberBand.reset(h)
                RubberBand.setTempo(h, t.toDouble())
                appliedTempo = t
                stretching = true
            }
            if (inBuf.size < samples) inBuf = ShortArray(samples)
            repeat(samples) { inBuf[it] = buf.getShort() }
            RubberBand.process(h, inBuf, frames, false)
            collect(h)
        }
        if (!hasPendingOutput()) emit()
    }

    override fun onQueueEndOfStream() {
        if (stretching && handle != 0L) {
            RubberBand.process(handle, inBuf, 0, true)
            collect(handle)
        }
        finished = true
    }

    override fun getOutput(): ByteBuffer {
        if (!hasPendingOutput()) emit()
        return super.getOutput()
    }

    override fun isEnded(): Boolean = super.isEnded() && pendingLen == 0

    override fun onFlush() {
        pendingLen = 0
        queuedFrames = 0
        outputFrames = 0
        finished = false
        if (handle != 0L && handleFormat == inputAudioFormat) {
            RubberBand.reset(handle)
            stretching = false
        } else {
            release()
        }
    }

    override fun onReset() {
        release()
        pendingLen = 0
    }

    /** Time in the recording that corresponds to [playoutDurationUs] of played output since the last flush. */
    fun mediaDuration(playoutDurationUs: Long): Long =
        if (outputFrames >= 1024) {
            (playoutDurationUs.toDouble() * queuedFrames / outputFrames).toLong()
        } else {
            (playoutDurationUs * tempo.toDouble()).toLong()
        }

    private fun stretcher(): Long {
        if (handle == 0L) {
            handle = RubberBand.create(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
            handleFormat = inputAudioFormat
            stretching = false
        }
        return handle
    }

    private fun release() {
        if (handle != 0L) RubberBand.destroy(handle)
        handle = 0L
        handleFormat = null
        stretching = false
    }

    private fun collect(h: Long) {
        val channels = inputAudioFormat.channelCount
        val maxFrames = outBuf.size / channels
        while (true) {
            val n = RubberBand.retrieve(h, outBuf, maxFrames)
            if (n <= 0) break
            ensurePending(n * channels)
            System.arraycopy(outBuf, 0, pending, pendingLen, n * channels)
            pendingLen += n * channels
            outputFrames += n
        }
    }

    private fun ensurePending(extra: Int) {
        if (pendingLen + extra > pending.size) pending = pending.copyOf(maxOf(pending.size * 2, pendingLen + extra, 8192))
    }

    private fun emit() {
        if (pendingLen == 0) return
        val out = replaceOutputBuffer(pendingLen * 2)
        for (i in 0 until pendingLen) out.putShort(pending[i])
        out.flip()
        pendingLen = 0
    }
}

/** Processor chain of the audio sink: only the tempo stage, the pitch always stays as recorded. */
@UnstableApi
class TempoProcessorChain : AudioProcessorChain {
    private val tempo = RubberBandAudioProcessor()

    override fun getAudioProcessors(): Array<AudioProcessor> = arrayOf(tempo)

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        tempo.tempo = playbackParameters.speed
        return PlaybackParameters(playbackParameters.speed, 1f)
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean = false

    override fun getMediaDuration(playoutDuration: Long): Long = tempo.mediaDuration(playoutDuration)

    override fun getSkippedOutputFrameCount(): Long = 0
}

/** Renderers whose audio sink changes the tempo with Rubber Band instead of Sonic. */
@UnstableApi
class TempoRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setAudioProcessorChain(TempoProcessorChain())
        .build()
}
