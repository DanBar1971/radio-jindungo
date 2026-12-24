package pt.jindungo.radio

/** Verified public profile metadata from Suno account_me, 2026-12-24.
 * Unknown profiles must not inherit Jindungo's identity. */
object ArtistProfile {
    fun avatarUrl(handle: String): String? =
        if(handle.trim().removePrefix("@").equals("dj_jindungo",true))
            "https://cdn2.suno.ai/48a74966-4922-4785-8c6a-25d8c82853bc.jpeg"
        else null
}
