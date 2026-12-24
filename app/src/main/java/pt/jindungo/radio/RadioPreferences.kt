package pt.jindungo.radio

object RadioPreferences {
    private val supported = setOf("pt", "en", "es", "fr", "de", "it")
    fun localeTag(choice: String, systemLanguage: String): String {
        val language = if (choice == "auto") systemLanguage else choice
        return when {
            language == "pt" -> "pt-PT"
            language in supported -> language
            else -> "pt-PT"
        }
    }
    const val DEFAULT_ARTIST = "@dj_jindungo"
    const val DEFAULT_PROFILE_URL = "https://suno.com/@dj_jindungo"
    fun profileHandle(value: String): String? = runCatching {
        val u = java.net.URI(value.trim())
        if(u.scheme != "https" || !(u.host.equals("suno.com",true) || u.host.equals("www.suno.com",true)) || u.userInfo != null || u.rawQuery != null || u.rawFragment != null || (u.port != -1 && u.port != 443)) null
        else u.rawPath?.removeSuffix("/")?.takeIf { it.matches(Regex("/@[A-Za-z0-9_.-]{1,64}")) }?.removePrefix("/")
    }.getOrNull()
    fun profileUrl(value: String): String? = artistHandle(value)?.let { "https://suno.com/" + it }
    fun artistHandle(value: String): String? {
        profileHandle(value)?.let { return it }
        val handle = value.trim().removePrefix("@")
        return if (handle.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) "@$handle" else null
    }
}
