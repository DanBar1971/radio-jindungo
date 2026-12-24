package pt.jindungo.radio

/**
 * Controls the visible public player only. No media URLs, network inspection,
 * credentials, hidden player internals or attempts to defeat provider refusal.
 * A page-local observer retains only media state and an ended flag.
 */
object EmbedControl {
    private const val FIND = """const audio=Array.from(document.querySelectorAll('audio')).filter(a=>a.isConnected);const a=audio.length===1?audio[0]:null;
const visible=b=>!!(b.getClientRects().length&&!b.disabled&&b.getAttribute('aria-disabled')!=='true');
const control=(names,icon)=>{const all=Array.from(document.querySelectorAll('button,[role=button]')).filter(visible);const labelled=all.filter(b=>names.includes((b.getAttribute('aria-label')||b.getAttribute('title')||b.textContent||'').trim().toLowerCase()));if(labelled.length===1)return labelled[0];if(labelled.length>1)return null;const matches=all.filter(b=>b.querySelector('svg.lucide-'+icon+',svg[data-icon="'+icon+'"]')||b.getAttribute('data-testid')===icon+'-button');return matches.length===1?matches[0]:null;};
const observe=()=>{if(!a)return null;let state=window.__rjPlaybackObserver;if(!state||state.element!==a){state={element:a,ended:false,blocked:false};window.__rjPlaybackObserver=state;a.addEventListener('ended',()=>{state.ended=true});a.addEventListener('play',()=>{state.ended=false;state.blocked=false});}return state;};const obs=observe();"""
    private const val PLAY_NAMES = """['play','play song','play audio','play track','reproduzir','tocar','lecture','reproducir','wiedergabe','riproduci']"""
    private const val PAUSE_NAMES = """['pause','pause song','pause audio','pause track','pausar','pausa','mettre en pause','pausieren']"""
    val PLAY = """(()=>{try{""" + FIND + """if(obs&&obs.blocked)return 'blocked';if(a&&!a.paused&&!a.ended)return 'loading';if(control(""" + PAUSE_NAMES + """,'pause'))return 'loading';const b=control(""" + PLAY_NAMES + """,'play');if(b){b.click();return 'button-requested';}if(a&&a.readyState>=1){const p=a.play();if(p&&p.catch)p.catch(e=>{if(obs&&e&&e.name==='NotAllowedError')obs.blocked=true;});return 'media-requested';}return 'waiting';}catch(e){return 'unavailable';}})()"""
    val PAUSE = """(()=>{try{""" + FIND + """const b=control(""" + PAUSE_NAMES + """,'pause');if(b){b.click();return 'requested';}if(a&&!a.paused){a.pause();return 'requested';}return 'unknown';}catch(e){return 'unknown';}})()"""
    val STATE = """(()=>{try{""" + FIND + """const info='|audio='+audio.length+'|ready='+(a?a.readyState:-1)+'|play='+(control(""" + PLAY_NAMES + """,'play')?1:0)+'|pause='+(control(""" + PAUSE_NAMES + """,'pause')?1:0);if(obs&&obs.blocked)return 'blocked'+info;if(a){if(a.ended||(obs&&obs.ended))return 'ended'+info;if(!a.paused)return (a.readyState>=2&&a.currentTime>0?'playing':'loading')+info;return 'paused'+info;}if(control(""" + PAUSE_NAMES + """,'pause'))return 'playing'+info;if(control(""" + PLAY_NAMES + """,'play'))return 'paused'+info;return 'unknown'+info;}catch(e){return 'unknown|error';}})()"""
}
