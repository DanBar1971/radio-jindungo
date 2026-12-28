package pt.jindungo.radio

import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper

/** Foreground-only output-mix FFT. No microphone recording, files or network. */
class SpectrumCapture(private val unavailable: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var effect: Visualizer? = null
    private var target: SpectrumView? = null
    private var buffer = ByteArray(0)
    private var failed = false
    private val sample = object : Runnable {
        override fun run() {
            val v = effect ?: return
            val view = target
            if(view == null || !view.isShown || !view.isAttachedToWindow) { stop(); return }
            try {
                check(v.getFft(buffer) == Visualizer.SUCCESS)
                view.display(SpectrumBands.levels(buffer))
                handler.postDelayed(this,125L)
            } catch(_: RuntimeException) { fail() }
        }
    }
    fun resetFailure() { failed = false }
    fun update(view: SpectrumView?) {
        if(view == null) { stop(); return }
        if(failed || (view === target && effect != null)) return
        stop()
        target = view
        try {
            val v = Visualizer(0)
            effect = v
            val range = Visualizer.getCaptureSizeRange()
            val size = 1024.coerceIn(range[0],range[1])
            check(v.setCaptureSize(size) == Visualizer.SUCCESS)
            buffer = ByteArray(size)
            check(v.setEnabled(true) == Visualizer.SUCCESS)
            handler.post(sample)
        } catch(_: RuntimeException) { fail() }
    }
    private fun fail() { stop(); failed = true; unavailable() }
    fun stop() {
        handler.removeCallbacks(sample)
        val v = effect
        effect = null
        if(v != null) {
            runCatching { v.setEnabled(false) }
            runCatching { v.release() }
        }
        target?.clear()
        target = null
        buffer = ByteArray(0)
    }
}
