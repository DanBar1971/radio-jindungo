package pt.jindungo.radio

/**
 * Narrow UI adapter for the already visible public player. Browser media APIs
 * are used only for playback; no URLs, DOM data, tokens or download requests.
 * The provider may reject the command; manual Play remains available.
 */
object EmbedControl {
    private const val FIND = """const audio = Array.from(document.querySelectorAll('audio')).filter(a => a.isConnected); const a = audio.length === 1 ? audio[0] : null;
const visible = b => !!(b.getClientRects().length && !b.disabled && b.getAttribute('aria-disabled') !== 'true');
const control = names => Array.from(document.querySelectorAll('button,[role=button]')).find(b => visible(b) && names.includes((b.getAttribute('aria-label') || b.getAttribute('title') || b.textContent || '').trim().toLowerCase()));"""
    private const val PLAY_NAMES = """['play','play song','play audio','reproduzir','tocar','lecture','reproducir','wiedergabe','riproduci']"""
    private const val PAUSE_NAMES = """['pause','pause song','pause audio','pausar','pausa','mettre en pause','pausieren']"""
    val PLAY = """(()=>{try{""" + FIND + """if(a && !a.paused && !a.ended)return 'playing'; if(control(""" + PAUSE_NAMES + """))return 'playing'; const b=control(""" + PLAY_NAMES + """); if(b){b.click();return 'requested';} if(a){const p=a.play();if(p&&p.catch)p.catch(()=>{});return 'requested';}return 'waiting';}catch(e){return 'unavailable';}})()"""
    val PAUSE = """(()=>{try{""" + FIND + """const b=control(""" + PAUSE_NAMES + """);if(b){b.click();return 'requested';}if(a && !a.paused){a.pause();return 'requested';}return 'unknown';}catch(e){return 'unknown';}})()"""
    val STATE = """(()=>{try{""" + FIND + """if(a){if(a.ended)return 'ended';if(!a.paused)return 'playing';return 'paused';}if(control(""" + PAUSE_NAMES + """))return 'playing';if(control(""" + PLAY_NAMES + """))return 'paused';return 'unknown';}catch(e){return 'unknown';}})()"""
}
