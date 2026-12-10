package de.dancepilot.domain

import kotlin.math.ln

/**
 * The tempo each dance is usually played in, in beats per minute. Wider than tournament rules, but each range spans
 * less than a factor of two, so half and double tempo cannot be confused.
 */
fun tempoRange(dance: DanceType?): ClosedFloatingPointRange<Double> = when (dance) {
    DanceType.SWZ -> 75.0..100.0
    DanceType.TGO -> 108.0..145.0
    DanceType.VWZ -> 150.0..195.0
    DanceType.SLF -> 100.0..132.0
    DanceType.QST -> 180.0..220.0
    DanceType.PAD -> 105.0..135.0
    DanceType.SBA -> 88.0..115.0
    DanceType.CHA -> 105.0..140.0
    DanceType.RBA -> 85.0..120.0
    DanceType.JVE -> 145.0..190.0
    DanceType.MBO -> 160.0..215.0
    DanceType.BCT -> 105.0..150.0
    null -> 70.0..180.0
}

/**
 * Estimates the tempo of a track from its decoded samples. Every hundredth of a second the loudness of the bass and
 * of the high part is noted; sudden rises mark note onsets; the beat length is the distance at which those onsets
 * repeat best.
 */
class TempoDetector(sampleRate: Int) {
    private val frameSize = (sampleRate / 100).coerceAtLeast(1)
    private val frameRate = sampleRate.toDouble() / frameSize

    // One-pole low pass at roughly 150 Hz.
    private val smoothing = (2.0 * Math.PI * 150.0 / sampleRate).coerceAtMost(1.0)
    private var low = 0.0
    private var previous = 0
    private var lowEnergy = 0.0
    private var highEnergy = 0.0
    private var inFrame = 0
    private val lows = ArrayList<Float>(40_000)
    private val highs = ArrayList<Float>(40_000)

    /** @param sample mono 16 bit value */
    fun add(sample: Int) {
        low += smoothing * (sample - low)
        val high = (sample - previous).toDouble()
        previous = sample
        lowEnergy += low * low
        highEnergy += high * high
        if (++inFrame == frameSize) {
            lows.add(ln(1.0 + lowEnergy / frameSize).toFloat())
            highs.add(ln(1.0 + highEnergy / frameSize).toFloat())
            lowEnergy = 0.0
            highEnergy = 0.0
            inFrame = 0
        }
    }

    /** Beats per minute within [range], or null if the track is too short or has no rhythm to go by. */
    fun estimate(range: ClosedFloatingPointRange<Double>): Double? {
        val count = lows.size
        if (count < frameRate * 8) return null
        val rises = FloatArray(count)
        for (i in 1 until count) {
            rises[i] = maxOf(0f, lows[i] - lows[i - 1]) + maxOf(0f, highs[i] - highs[i - 1])
        }
        // Slightly widened, so beats that fall between two frames still line up.
        val wide = FloatArray(count)
        for (i in 2 until count - 2) {
            wide[i] = (rises[i - 2] + 2 * rises[i - 1] + 3 * rises[i] + 2 * rises[i + 1] + rises[i + 2]) / 9f
        }
        val mean = wide.average().toFloat()
        if (mean <= 0f) return null
        for (i in wide.indices) wide[i] -= mean

        val longest = (HARMONICS * 60.0 * frameRate / range.start).toInt() + 2
        if (longest >= count / 2) return null
        val repeat = DoubleArray(longest + 1)
        for (lag in 1..longest) {
            var sum = 0.0
            for (i in lag until count) sum += (wide[i] * wide[i - lag]).toDouble()
            repeat[lag] = sum / (count - lag)
        }

        var best = 0.0
        var bestScore = 0.0
        var bpm = range.start
        while (bpm <= range.endInclusive) {
            val beat = 60.0 * frameRate / bpm
            var score = 0.0
            for (k in 1..HARMONICS) {
                val at = k * beat
                val index = at.toInt()
                score += repeat[index] + (at - index) * (repeat[index + 1] - repeat[index])
            }
            if (score > bestScore) {
                bestScore = score
                best = bpm
            }
            bpm += 0.1
        }
        return if (bestScore > 0.0) best else null
    }

    private companion object {
        const val HARMONICS = 4
    }
}
