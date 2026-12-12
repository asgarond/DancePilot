package de.dancepilot.domain

import kotlin.math.sqrt

/**
 * Average loudness (RMS) per time slice for both channels, over the whole length of a track. Values are 0..255, where
 * 255 is full scale.
 */
class Waveform(val left: ByteArray, val right: ByteArray)

/**
 * Collects decoded samples into a fixed number of time slices, so no audio has to be kept in memory. The average is
 * used and not the loudest sample: loudly mastered music reaches full scale almost everywhere, which would draw a
 * solid block.
 */
class LoudnessCollector(private val slices: Int, private val durationUs: Long) {
    private val left = DoubleArray(slices)
    private val right = DoubleArray(slices)
    private val count = IntArray(slices)

    /** @param l and [r] 16 bit sample values; a mono file passes the same value twice. */
    fun add(timeUs: Long, l: Int, r: Int) {
        val slice = (timeUs * slices / durationUs.coerceAtLeast(1)).toInt().coerceIn(0, slices - 1)
        left[slice] += l.toDouble() * l
        right[slice] += r.toDouble() * r
        count[slice]++
    }

    fun snapshot(): Waveform = Waveform(scale(left), scale(right))

    private fun scale(squares: DoubleArray) = ByteArray(slices) {
        val rms = if (count[it] == 0) 0.0 else sqrt(squares[it] / count[it])
        (rms * 255 / 32767).toInt().coerceIn(0, 255).toByte()
    }
}
