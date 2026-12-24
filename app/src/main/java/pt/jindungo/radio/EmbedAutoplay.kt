package pt.jindungo.radio

/** Bounded requests; only observed playback confirms success. */
class EmbedAutoplay {
    var attempts = 0
        private set
    private var active = false
    private var started = 0L
    private var lastAttempt = 0L
    fun start(now: Long) { attempts = 0; started = now; lastAttempt = now; active = true }
    fun cancel() { active = false }
    fun shouldAttempt(now: Long): Boolean =
        active && now - started < 15000L && attempts < 5 && (attempts == 0 || now - lastAttempt >= 2200L)
    fun recordAttempt(now: Long) { attempts++; lastAttempt = now }
    fun expired(now: Long): Boolean =
        !active || now - started >= 15000L || (attempts >= 5 && now - lastAttempt >= 2200L)
}
