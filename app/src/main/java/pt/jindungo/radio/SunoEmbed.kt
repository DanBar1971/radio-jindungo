package pt.jindungo.radio

/** Only a visible, provider-owned public embed. No audio URL construction. */
object SunoEmbed {
    private val clipId = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    fun url(id: String): String? = if(clipId.matches(id)) "https://suno.com/embed/" + id else null
    fun isExactPlayer(target: String, id: String): Boolean = url(id)?.let { target == it || target == it + "/" } == true
}
