package pt.jindungo.radio

/** Bounded requests; only observed playback confirms success. */
class EmbedAutoplay {
    var attempts = 0
        private set
    private var active = false
    private var dispatched = false
    private var recovered = false
    private var started = 0L
    private var lastAttempt = 0L
    fun start(now: Long) { attempts = 0; started = now; lastAttempt = now; active = true; dispatched = false; recovered = false }
    fun cancel() { active = false }
    fun markDispatched() { dispatched = true }
    fun shouldAttempt(now: Long): Boolean =
        active && !dispatched && now - started < 35000L && attempts < 5 && (attempts == 0 || now - lastAttempt >= 2200L)
    // A single, non-toggle recovery is allowed only after observing ready/paused.
    fun canRecover(now: Long, pausedReady: Boolean): Boolean =
        active && dispatched && !recovered && pausedReady && now - lastAttempt >= 4000L && now - started < 35000L
    fun markRecovery() { recovered = true }
    fun recordAttempt(now: Long) { attempts++; lastAttempt = now }
    fun expired(now: Long): Boolean =
        !active || now - started >= 35000L || (!dispatched && attempts >= 5 && now - lastAttempt >= 2200L)
}
