package com.example.audio

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Process

/**
 * Decides whether this phone can plausibly run the caption model, before any model work starts.
 *
 * The numbers are measured, not guessed. Loading the two quantised models and running one thirty
 * second chunk through the encoder and thirty decoder steps peaked at about 400 megabytes of native
 * memory here, on the same ONNX Runtime version the app ships. Add the app's own heap and that is
 * roughly 550 megabytes of free memory needed before the run begins. Below that the phone is being
 * asked to do something it cannot do, and on a phone that cannot do it the process is killed inside
 * native code, which is why the whole app used to disappear.
 *
 * The check never blocks anything except captions. Every other feature is untouched.
 */
object CaptionCapability {

    /** Below this much free memory the run is not started at all. */
    const val MIN_FREE_MB = 550L

    /** Above the minimum but below this, the run is allowed and the warning is spoken first. */
    const val COMFORT_MB = 900L

    data class Verdict(
        val canRun: Boolean,
        val tight: Boolean,
        val spoken: String,
        val detail: String
    )

    fun check(context: Context): Verdict {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        var read = false
        if (manager != null) {
            try {
                manager.getMemoryInfo(info)
                read = true
            } catch (_: Throwable) {
                read = false
            }
        }
        val totalMb = if (read) info.totalMem / (1024L * 1024L) else 0L
        val freeMb = if (read) info.availMem / (1024L * 1024L) else 0L
        val lowMemoryFlag = read && info.lowMemory
        val lowRamDevice = try {
            manager?.isLowRamDevice == true
        } catch (_: Throwable) {
            false
        }
        val sixtyFourBit = try {
            Process.is64Bit()
        } catch (_: Throwable) {
            Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        }
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        val sdk = Build.VERSION.SDK_INT
        val device = "${Build.MANUFACTURER} ${Build.MODEL}"

        val detail = StringBuilder()
        detail.append("Device: ").append(device).append('\n')
        detail.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(sdk).append(")\n")
        detail.append("64 bit process: ").append(sixtyFourBit).append('\n')
        detail.append("ABIs: ").append(abis).append('\n')
        if (read) {
            detail.append("Total memory: ").append(totalMb).append(" MB\n")
            detail.append("Free memory when the check ran: ").append(freeMb).append(" MB\n")
            detail.append("Android low memory flag: ").append(lowMemoryFlag).append('\n')
        } else {
            detail.append("Memory could not be read on this phone.\n")
        }
        detail.append("Low RAM device: ").append(lowRamDevice).append('\n')
        detail.append("Caption run needs about ").append(MIN_FREE_MB).append(" MB free, measured peak was about 400 MB native.\n")
        detail.append("Decision: ")

        if (!sixtyFourBit) {
            detail.append("not started, the app is running as a 32 bit process")
            return Verdict(
                canRun = false,
                tight = false,
                spoken = "Captions need the 64 bit version of this app, and this phone is running the 32 bit one. " +
                    "Everything else still works.",
                detail = detail.toString()
            )
        }
        if (!read) {
            detail.append("started, memory could not be read so the check cannot refuse")
            return Verdict(
                canRun = true,
                tight = true,
                spoken = "Starting captions. This phone could not report its free memory, so captions may stop if it runs short.",
                detail = detail.toString()
            )
        }
        if (freeMb < MIN_FREE_MB || lowMemoryFlag) {
            detail.append("not started, free memory below ").append(MIN_FREE_MB).append(" MB")
            return Verdict(
                canRun = false,
                tight = false,
                spoken = "Captions are not started: this phone has " + freeMb + " megabytes free and the caption model needs about " +
                    MIN_FREE_MB + ". Close some apps and try again. Everything else still works.",
                detail = detail.toString()
            )
        }
        if (freeMb < COMFORT_MB || lowRamDevice) {
            detail.append("started with a warning, free memory is tight")
            return Verdict(
                canRun = true,
                tight = true,
                spoken = "Starting captions with " + freeMb + " megabytes free. That is tight for the caption model, " +
                    "so it may stop partway. If it does, the app will say so and everything else keeps working.",
                detail = detail.toString()
            )
        }
        detail.append("started, free memory is enough")
        return Verdict(
            canRun = true,
            tight = false,
            spoken = "Starting captions with " + freeMb + " megabytes free.",
            detail = detail.toString()
        )
    }
}
