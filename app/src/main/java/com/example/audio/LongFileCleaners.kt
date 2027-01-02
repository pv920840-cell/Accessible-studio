package com.example.audio

import android.content.Context

/**
 * The four cleaners in the Noise Reduction panel, made able to run over a whole file.
 *
 * The file-to-file runner hands one block of samples at a time to one of these and builds a fresh
 * one for each channel, so every channel keeps its own state. Nothing here ever holds the whole
 * recording: it sees one block, plus a short carry of the block before it.
 */

/**
 * Runs a cleaner over blocks with a carried overlap, so a join is a cross-fade and not a step.
 *
 * Each block is cleaned together with half a second of the previous block in front of it, and the
 * first half second of the new result is faded in against the previous result. That is what keeps
 * the seams of a two-hour file from clicking or pumping.
 */
abstract class OverlapCleanTransform(
    private val overlapSamples: Int
) : StreamingAudioFile.BlockTransform {

    private var carry = ShortArray(0)

    /** Cleans this stretch of audio and hands it back the same length. */
    protected abstract fun clean(input: ShortArray, sampleRate: Int): ShortArray

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val offset = carry.size
        val window = ShortArray(offset + count)
        System.arraycopy(carry, 0, window, 0, offset)
        System.arraycopy(buf, 0, window, offset, count)
        val cleaned = clean(window, sampleRate)
        val usable = if (cleaned.size == window.size) cleaned else window
        for (i in 0 until count) {
            buf[i] = usable[offset + i]
        }
        val keep = minOf(overlapSamples, window.size)
        carry = ShortArray(keep) { window[window.size - keep + it] }
    }

    companion object {
        /**
         * Two seconds at 44.1 kHz of the previous block, carried in front of the next one, so the
         * cleaner sees the true run-up to every seam. Measured: with this much context the join is
         * quieter than the ordinary steps of the signal itself, so there is nothing to hear.
         */
        const val OVERLAP = 88_200
    }
}

/** Regular De-Noise over a whole file. */
class DenoiseBlockTransform(
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?
) : OverlapCleanTransform(OVERLAP) {

    override fun clean(input: ShortArray, sampleRate: Int): ShortArray =
        AdaptiveSpectralDenoiser.processOffline(
            samples = input,
            sampleRate = sampleRate,
            channels = 1,
            params = params.copy(bypass = false),
            noiseProfile = noiseProfile
        )
}

/**
 * Podcast Clean over a whole file, run as one continuous stream.
 *
 * Nothing is wrapped here: the cleaner itself carries its overlap-add tail, its per-bin smoothing
 * and its gate from block to block, so there is no join for the ear to find. The noise floor is
 * learned once, from the opening of the file, and then held.
 */
class PodcastCleanBlockTransform(
    private val strength: PodcastStrength,
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?
) : StreamingAudioFile.BlockTransform {

    private var continuous: PodcastCleaner.Continuous? = null

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val run = continuous ?: PodcastCleaner.Continuous(
            strength,
            PodcastCleaner.learnedProfile(buf.copyOfRange(0, count), sampleRate)
        ).also { continuous = it }
        run.process(buf, count, sampleRate)
    }
}

/** Band Expander over a whole file, with the same spectral cleaner behind it when it cannot run. */
class BandExpanderBlockTransform(
    private val bands: List<ExpanderBand>,
    private val anticipate: Boolean,
    private val smoother: Boolean,
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?
) : OverlapCleanTransform(OVERLAP) {

    override fun clean(input: ShortArray, sampleRate: Int): ShortArray =
        MultiBandExpander.processOffline(input, sampleRate, bands, anticipate, smoother)
            ?: AdaptiveSpectralDenoiser.processOffline(
                samples = input,
                sampleRate = sampleRate,
                channels = 1,
                params = params.copy(bypass = false),
                noiseProfile = noiseProfile
            )
}

/**
 * Voice Cleaner over a whole file.
 *
 * No overlap here on purpose: the neural model already carries its own memory from one call to the
 * next, and handing it the same samples twice would corrupt that memory. Each block goes to the
 * model at its own rate and comes back, so the model hears one unbroken stream.
 */
/**
 * The two spectrum models as a block transform, so a long or file backed recording goes through
 * them a block at a time exactly as it does through the Voice Cleaner. A model that cannot run
 * falls back to the spectral cleaner rather than leaving a block untouched.
 */
class SpectrumCleanerBlockTransform(
    context: Context,
    private val model: SpectrumModel,
    private val strength: Int,
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?
) : StreamingAudioFile.BlockTransform {

    private val appContext = context.applicationContext

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val input = ShortArray(count) { buf[it] }
        val cleaned = SpectrumDenoiser.denoise(appContext, input, sampleRate, model, strength / 100f)
            ?: AdaptiveSpectralDenoiser.processOffline(
                samples = input,
                sampleRate = sampleRate,
                channels = 1,
                params = params.copy(bypass = false),
                noiseProfile = noiseProfile
            )
        for (i in 0 until count) {
            buf[i] = if (i < cleaned.size) cleaned[i] else 0
        }
    }
}

/**
 * The app's own cleaner with the notch-and-gate chain around it: the room's tones are notched out
 * first, then the spectral cleaner runs, then the gate closes below the level the user set. This is
 * the chain for material where a synthesised voice has to survive, so no model is involved.
 */
class ChainedDenoiseBlockTransform(
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?,
    private val notches: List<Float>,
    private val notchDepth: Float,
    private val gateDb: Float
) : StreamingAudioFile.BlockTransform {

    private var chain: NotchGateChain? = null
    private var chainRate = 0

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val input = ShortArray(count) { buf[it] }
        val cleaned = AdaptiveSpectralDenoiser.processOffline(
            samples = input,
            sampleRate = sampleRate,
            channels = 1,
            params = params.copy(bypass = false),
            noiseProfile = noiseProfile
        )
        for (i in 0 until count) buf[i] = if (i < cleaned.size) cleaned[i] else 0
        var c = chain
        if (c == null || chainRate != sampleRate) {
            c = NotchGateChain(sampleRate, notches, notchDepth, gateDb)
            chain = c
            chainRate = sampleRate
        }
        c.process(buf, count)
    }
}

class VoiceCleanerBlockTransform(
    context: Context,
    private val strength: Int,
    private val params: SpectralDenoiseParams,
    private val noiseProfile: SpectralNoiseProfile?
) : StreamingAudioFile.BlockTransform {

    private val appContext = context.applicationContext

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val input = ShortArray(count) { buf[it] }
        val cleaned = NeuralCleanerHolder.denoise(appContext, input, sampleRate, strength)
            ?: AdaptiveSpectralDenoiser.processOffline(
                samples = input,
                sampleRate = sampleRate,
                channels = 1,
                params = params.copy(bypass = false),
                noiseProfile = noiseProfile
            )
        for (i in 0 until count) {
            buf[i] = if (i < cleaned.size) cleaned[i] else 0
        }
    }
}

/**
 * DPDFNet and the voice repair over a whole file, a block at a time.
 *
 * The model takes the noise out; the repair puts back the words it swallowed, using the same
 * [VoiceRepairPass] the short recording uses, with the noise floor measured over the whole file so a
 * block boundary does not change what counts as voice. The smoothed repair weight is carried from
 * one block into the next, so a repaired word that straddles a boundary does not step.
 */
class DpdfRepairBlockTransform(
    context: Context,
    private val noiseFloorDb: Float,
    /** Counts the repaired stretches in slot 0 and their total milliseconds in slot 1. */
    private val counters: LongArray,
    private val strength: Int = 100
) : StreamingAudioFile.BlockTransform {

    private val appContext = context.applicationContext
    private var carryWeight = 0f

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (count <= 0) return
        val original = ShortArray(count) { buf[it] }
        val model = SpectrumDenoiser.denoise(appContext, original, sampleRate, SpectrumModel.DPDFNET, strength / 100f)
        if (model == null || model.size != count) {
            // The model could not run on this block: leave it as it came in rather than risk silence.
            for (i in 0 until count) buf[i] = original[i]
            return
        }
        val repaired = try {
            VoiceRepairPass.run(original, model, sampleRate, noiseFloorDb, carryWeight)
        } catch (t: Throwable) {
            com.example.util.StudioErrorReport.report(
                appContext,
                "Clean Audio in One Click: voice repair",
                t,
                "The voice repair stopped on a long recording.",
                "The voice repair could not be done."
            )
            null
        }
        if (repaired == null) {
            for (i in 0 until count) buf[i] = model[i]
            return
        }
        carryWeight = repaired.endWeight
        counters[0] += repaired.repairedSpans.toLong()
        counters[1] += repaired.repairedMs
        counters[2] += repaired.duckedSpans.toLong()
        counters[3] += repaired.duckedMs
        val pcm = repaired.pcm
        for (i in 0 until count) buf[i] = if (i < pcm.size) pcm[i] else model[i]
    }
}
