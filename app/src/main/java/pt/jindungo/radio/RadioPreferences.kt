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
    fun artistHandle(value: String): String? {
        val handle = value.trim().removePrefix("@")
        return if (handle.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) "@$handle" else null
    }
}
