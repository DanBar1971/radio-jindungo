package pt.jindungo.radio

/** Bounded requests; only observed playback confirms success. */
class EmbedAutoplay {
    var attempts = 0
        private set
    private var active = false
    private var dispatched = false
    private var recovered = false
    private var startRetries = 0
    private var started = 0L
    private var lastAttempt = 0L
    private var firstPlayingAt: Long? = null
    private var firstPosition = -1L
    private var lastPosition = -1L
    fun start(now: Long) { attempts = 0; started = now; lastAttempt = now; active = true; dispatched = false; recovered = false; startRetries = 0; resetProgress() }
    fun cancel() { active = false; resetProgress() }
    private fun resetProgress() { firstPlayingAt = null; firstPosition = -1L; lastPosition = -1L }
    // A brief audio burst is not successful autoplay. Require real advancing
    // media time, not merely a play event or an unpaused element.
    fun observePlaying(now: Long, positionMs: Long): Boolean {
        if(!active) return true
        // The provider may start on its own: never click a toggle after that.
        if(!dispatched) { dispatched = true; lastAttempt = now }
        if(positionMs < 0) { resetProgress(); return false }
        if(firstPlayingAt == null || positionMs < lastPosition) {
            firstPlayingAt = now; firstPosition = positionMs
        }
        lastPosition = positionMs
        return now - requireNotNull(firstPlayingAt) >= 3000L && positionMs - firstPosition >= 2500L
    }
    fun observeInterrupted() { resetProgress() }
    fun markDispatched() { dispatched = true }
    fun shouldAttempt(now: Long): Boolean =
        active && !dispatched && now - started < 35000L && attempts < 20 && (attempts == 0 || now - lastAttempt >= 1500L)
    // A single, non-toggle recovery is allowed only after observing ready/paused.
    fun canRecover(now: Long, pausedReady: Boolean): Boolean =
        active && dispatched && !recovered && pausedReady && now - lastAttempt >= 1800L && now - started < 35000L
    fun markRecovery() { recovered = true }
    // A separate bounded retry for an explicit Play button when duration/source
    // have not loaded. Ambiguous circular toggles are never repeated.
    fun canRetryStart(now: Long, explicitPlayAtZero: Boolean): Boolean =
        active && dispatched && explicitPlayAtZero && startRetries < 2 &&
            now - lastAttempt >= 3500L && now - started < 35000L
    fun recordStartRetry(now: Long) { startRetries++; lastAttempt = now }
    fun recordAttempt(now: Long) { attempts++; lastAttempt = now }
    fun expired(now: Long): Boolean =
        !active || now - started >= 35000L
}
