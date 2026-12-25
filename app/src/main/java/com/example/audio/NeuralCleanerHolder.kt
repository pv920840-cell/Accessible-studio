package com.example.audio

import android.content.Context
import java.io.InputStream

/**
 * Holds the neural speech cleaner for the Guided De-Noise panel.
 *
 * Everything here can fail on a real phone: the model files can be missing, the runtime can
 * refuse to load, a long recording can run out of memory, or the sample rate cannot be
 * converted. None of that is allowed to crash or to leave silence, so every entry point
 * returns null and the panel falls back to the tuned spectral de-noise with a spoken line.
 */
object NeuralCleanerHolder {

    private var denoiser: NeuralDenoiser? = null
    private var failure: String? = null
    private var attempted = false

    /** True when the cleaner loaded and can run. */
    @Synchronized
    fun isReady(context: Context): Boolean = obtain(context) != null

    /** Plain words for why the cleaner could not start, or null when it is fine. */
    @Synchronized
    fun failureReason(context: Context): String? {
        obtain(context)
        return failure
    }

    @Synchronized
    private fun obtain(context: Context): NeuralDenoiser? {
        denoiser?.let { if (it.isAvailable) return it }
        if (attempted) return denoiser
        attempted = true
        return try {
            val assets = context.applicationContext.assets
            val made = NeuralDenoiser(object : NeuralDenoiser.ModelSource {
                override fun open(name: String): InputStream = assets.open("neural/$name")
            })
            if (made.isAvailable) {
                denoiser = made
                failure = null
                made
            } else {
                made.close()
                failure = "the model files could not be read"
                null
            }
        } catch (t: Throwable) {
            failure = t.localizedMessage ?: t.javaClass.simpleName
            null
        }
    }

    /**
     * Denoise at the recording's own rate. Returns null when the neural cleaner cannot run, so
     * the caller can use the spectral chain instead.
     */
    fun denoise(context: Context, samples: ShortArray, sampleRate: Int): ShortArray? {
        if (samples.isEmpty()) return samples
        val cleaner = obtain(context) ?: return null
        return try {
            val at48 = if (sampleRate == NeuralDenoiser.SAMPLE_RATE) {
                samples
            } else {
                StudioAudioProcessor.resamplePcmLinear(samples, sampleRate, NeuralDenoiser.SAMPLE_RATE)
            }
            val processed = toShorts(cleaner.process(at48))
            if (sampleRate == NeuralDenoiser.SAMPLE_RATE) {
                processed
            } else {
                StudioAudioProcessor.resamplePcmLinear(processed, NeuralDenoiser.SAMPLE_RATE, sampleRate)
            }
        } catch (t: Throwable) {
            failure = t.localizedMessage ?: t.javaClass.simpleName
            null
        }
    }

    /**
     * Denoise with a strength from 0 to 100, and protect quiet voices.
     *
     * At 100 the model's own output is used unchanged. Below 100 the model's result is mixed with
     * the regular de-noise of the same audio, so the slider trades noise removal against keeping
     * the recording closer to how it came in. After that, every stretch the model pushed well down
     * is filled back in from Podcast Clean, so a quiet second voice inside a pause is not
     * swallowed by the cleaner.
     */
    fun denoise(context: Context, samples: ShortArray, sampleRate: Int, strength: Int): ShortArray? {
        val model = denoise(context, samples, sampleRate) ?: return null
        val pct = strength.coerceIn(0, 100)
        val mixed = if (pct >= 100) {
            model
        } else {
            val floor = try {
                AdaptiveSpectralDenoiser.processOffline(samples, sampleRate, 1)
            } catch (t: Throwable) {
                samples
            }
            val w = pct / 100f
            val n = minOf(model.size, floor.size)
            ShortArray(model.size) { i ->
                if (i >= n) model[i] else {
                    val m = model[i].toFloat()
                    val f = floor[i].toFloat()
                    Math.round(m * w + f * (1f - w)).coerceIn(-32768, 32767).toShort()
                }
            }
        }
        val protection = try {
            PodcastCleaner.processOffline(samples, sampleRate, PodcastStrength.MEDIUM)
        } catch (t: Throwable) {
            null
        } ?: return mixed
        return protect(mixed, samples, protection, sampleRate)
    }

    /**
     * Where the model took a frame well down, the protective chain's version of that frame is
     * used instead, with half a frame of ramp on each side so the joins are not audible.
     */
    private fun protect(mixed: ShortArray, input: ShortArray, protection: ShortArray, sampleRate: Int): ShortArray {
        val n = minOf(mixed.size, input.size, protection.size)
        if (n <= 0) return mixed
        val frame = maxOf(1, sampleRate / 50)
        val frames = n / frame
        if (frames <= 0) return mixed
        val keep = FloatArray(frames)
        for (f in 0 until frames) {
            var ei = 0.0
            var eo = 0.0
            for (i in 0 until frame) {
                val a = input[f * frame + i].toDouble()
                val b = mixed[f * frame + i].toDouble()
                ei += a * a
                eo += b * b
            }
            keep[f] = if (ei > 0.0 && eo / ei < 0.25) 1f else 0f
        }
        val w = FloatArray(frames)
        for (f in 0 until frames) {
            var v = keep[f]
            if (f > 0 && keep[f - 1] > v) v = keep[f - 1] * 0.5f
            if (f < frames - 1 && keep[f + 1] > v) v = keep[f + 1] * 0.5f
            w[f] = v
        }
        val out = mixed.copyOf()
        for (f in 0 until frames) {
            if (w[f] <= 0f) continue
            for (i in 0 until frame) {
                val idx = f * frame + i
                if (idx >= n) break
                val a = mixed[idx].toFloat()
                val b = protection[idx].toFloat()
                out[idx] = Math.round(a + (b - a) * w[f]).coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    private fun toShorts(samples: FloatArray): ShortArray {
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val v = samples[i]
            out[i] = when {
                v > 32767f -> 32767
                v < -32768f -> -32768
                else -> Math.round(v)
            }.toShort()
        }
        return out
    }

}
