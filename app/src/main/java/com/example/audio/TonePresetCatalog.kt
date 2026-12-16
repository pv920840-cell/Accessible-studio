package com.example.audio

/** One named tone curve: a name, the ten band gains in decibels, and whether the low cut is on. */
data class ToneCurve(
    val name: String,
    val gains: List<Float>,
    val lowCut: Boolean
)

/**
 * The ten named tone curves, with the band gains exactly as published: 31, 62, 125, 250 and 500
 * hertz, then 1, 2, 4, 8 and 16 kilohertz.
 *
 * Flat is all zeros, which is what the equalizer's own Default already is, so the card offers it as
 * the default rather than listing it twice. Nothing here is invented: these are the published
 * numbers, band for band, on the ten band equalizer's own centres.
 */
object TonePresetCatalog {

    val flat: ToneCurve = ToneCurve(
        "Default / Reset (Flat)",
        listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        false
    )

    val tenBandPresets: List<ToneCurve> = listOf(
        ToneCurve("Natural", listOf(0f, 0f, 0f, -1.5f, -0.5f, 0f, 0f, 0f, 0f, 0f), true),
        ToneCurve("Warm", listOf(0f, 2f, 4f, 1f, -2f, 0f, 0f, -1f, -2f, -3f), true),
        ToneCurve("Clear", listOf(0f, 0f, -1f, -3f, -1.5f, 0f, 2f, 4f, 3f, 3f), true),
        ToneCurve("Radio", listOf(-6f, -2f, 3f, 0f, -3f, 0f, 4f, 6f, 2f, 0f), true),
        ToneCurve("Podcast", listOf(0f, 1f, 3f, 1f, -3f, -1f, 1f, 3f, 2f, 1f), true),
        ToneCurve("Deep Voice", listOf(0f, 3f, 5f, 2f, -2f, -1f, 0f, 0f, 0f, -1f), false),
        ToneCurve("Bright / YouTube", listOf(0f, 0f, -1f, -3f, -1f, 0f, 2f, 4f, 6f, 6f), true),
        ToneCurve("Phone Call", listOf(-15f, -15f, -15f, -9f, 2f, 8f, 10f, 4f, -12f, -15f), true),
        ToneCurve("Remove Boom", listOf(0f, -4f, -6f, -4f, 0f, 0f, 0f, 0f, 0f, 0f), true)
    )

    /** The ten band centres, in hertz, in the order the gains are held. */
    val bandLabels: List<String> = listOf(
        "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz",
        "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz"
    )
}
