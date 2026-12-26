package pt.jindungo.radio

/** Truthful projection of the observed public player, not a second audio engine. */
data class EmbedMediaState(
    val id: String, val title: String, val artist: String, val artwork: String?,
    val observed: String, val pending: Boolean, val previous: Boolean, val next: Boolean
) {
    fun sameTrack(other: EmbedMediaState): Boolean = id == other.id && title == other.title && artist == other.artist
    enum class Phase { PLAYING, BUFFERING, PAUSED, ENDED }
    val phase: Phase get() = when {
        observed == "playing" -> Phase.PLAYING
        pending && observed != "blocked" && observed != "ended" -> Phase.BUFFERING
        observed == "ended" -> Phase.ENDED
        else -> Phase.PAUSED
    }
    val canPause: Boolean get() = phase == Phase.PLAYING || phase == Phase.BUFFERING
}
