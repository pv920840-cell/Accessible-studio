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
