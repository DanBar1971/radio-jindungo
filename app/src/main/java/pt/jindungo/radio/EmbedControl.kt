package pt.jindungo.radio

/**
 * Narrow UI adapter for the visible public player. No network inspection,
 * media addresses, credentials, simulated touch or access-restriction bypass.
 * An unlabelled icon button is eligible only when its visible, circular shape
 * and unique candidate status identify the main playback control.
 */
object EmbedControl {
    private const val FIND = """const audio=Array.from(document.querySelectorAll('audio')).filter(a=>a.isConnected);const a=audio.length===1?audio[0]:null;
const label=b=>(b.getAttribute('aria-label')||b.getAttribute('title')||b.textContent||'').trim().toLowerCase();
const visible=b=>{const r=b.getBoundingClientRect(),s=getComputedStyle(b);return !!(b.getClientRects().length&&r.width>0&&r.height>0&&r.bottom>0&&r.right>0&&r.top<innerHeight&&r.left<innerWidth&&s.visibility!=='hidden'&&s.display!=='none'&&s.opacity!=='0'&&!b.disabled&&b.getAttribute('aria-disabled')!=='true');};
const all=Array.from(document.querySelectorAll('button,[role=button]')).filter(visible);
const control=(names,icon)=>{const labelled=all.filter(b=>names.includes(label(b)));if(labelled.length===1)return labelled[0];if(labelled.length>1)return null;const matches=all.filter(b=>b.querySelector('svg.lucide-'+icon+',svg[data-icon="'+icon+'"]')||b.getAttribute('data-testid')===icon+'-button');return matches.length===1?matches[0]:null;};
const circular=all.filter(b=>{if(label(b)||b.closest('a')||b.getAttribute('aria-haspopup')||b.getAttribute('aria-expanded')||b.querySelectorAll('svg').length!==1)return false;const r=b.getBoundingClientRect(),s=getComputedStyle(b);const radius=parseFloat(s.borderTopLeftRadius)||0;return r.width>=36&&r.width<=128&&r.height>=36&&r.height<=128&&Math.abs(r.width-r.height)<=Math.min(r.width,r.height)*0.15&&(s.borderTopLeftRadius.endsWith('%')?radius>=45:radius>=Math.min(r.width,r.height)*0.42);});
const iconButton=circular.length===1?circular[0]:null;
const observe=()=>{if(!a)return null;let state=window.__rjPlaybackObserver;if(!state||state.element!==a){state={element:a,ended:false,blocked:false,seen:false,last:0,userAt:0};window.__rjPlaybackObserver=state;const sample=()=>{const t=a.currentTime,d=a.duration;if(!Number.isFinite(t))return;const nearEnd=Number.isFinite(d)&&d>=8&&state.last>=d-1.5;const recentUser=state.userAt>0&&Date.now()-state.userAt<2500;if(state.seen&&nearEnd&&t<=1.5&&state.last-t>=5&&!recentUser&&(a.loop===true||!a.seeking))state.ended=true;if(!a.paused&&t>0)state.seen=true;state.last=t;};a.addEventListener('ended',()=>{state.ended=true});a.addEventListener('play',()=>{state.blocked=false;sample()});a.addEventListener('timeupdate',sample);a.addEventListener('seeking',sample);document.addEventListener('pointerdown',()=>{state.userAt=Date.now()},true);document.addEventListener('keydown',()=>{state.userAt=Date.now()},true);state.sample=sample;}state.sample();return state;};const obs=observe();"""
    private const val PLAY_NAMES = """['play','play song','play audio','play track','reproduzir','tocar','lecture','reproducir','wiedergabe','riproduci']"""
    private const val PAUSE_NAMES = """['pause','pause song','pause audio','pause track','pausar','pausa','mettre en pause','pausieren']"""
    val PLAY = """(()=>{try{""" + FIND + """if(obs&&obs.blocked)return 'blocked';if(a&&!a.paused&&!a.ended)return 'loading';if(control(""" + PAUSE_NAMES + """,'pause'))return 'loading';const b=control(""" + PLAY_NAMES + """,'play');if(b){b.click();return 'button-requested';}if(a&&a.paused&&!a.ended&&iconButton){iconButton.click();return 'icon-requested';}if(a&&a.readyState>=1){const p=a.play();if(p&&p.catch)p.catch(e=>{if(obs&&e&&(e.name==='NotAllowedError'||e.name==='NotSupportedError'))obs.blocked=true;});return 'media-requested';}return 'waiting';}catch(e){return 'unavailable';}})()"""
    // Never repeat an ambiguous toggle. Only the existing single ready/paused
    // media element may receive one idempotent play request; refusal is terminal.
    val RECOVER = """(()=>{try{""" + FIND + """if(obs&&obs.blocked)return 'blocked';if(!a||!a.paused||a.ended||a.readyState<1)return 'waiting';const p=a.play();if(p&&p.catch)p.catch(e=>{if(obs&&e&&(e.name==='NotAllowedError'||e.name==='NotSupportedError'))obs.blocked=true;});return 'media-requested';}catch(e){return 'unavailable';}})()"""
    val RESET_END = """(()=>{const s=window.__rjPlaybackObserver;if(s){s.ended=false;s.seen=false;s.last=0;}})()"""
    val PAUSE = """(()=>{try{""" + FIND + """const b=control(""" + PAUSE_NAMES + """,'pause');if(b){b.click();return 'requested';}if(a&&!a.paused){a.pause();return 'requested';}return 'unknown';}catch(e){return 'unknown';}})()"""
    val STATE = """(()=>{try{""" + FIND + """const info='|audio='+audio.length+'|ready='+(a?a.readyState:-1)+'|play='+(control(""" + PLAY_NAMES + """,'play')?1:0)+'|pause='+(control(""" + PAUSE_NAMES + """,'pause')?1:0)+'|buttons='+all.length+'|round='+circular.length;if(a&&(a.ended||(obs&&obs.ended)))return 'ended'+info;if(obs&&obs.blocked)return 'blocked'+info;if(a){if(!a.paused)return (a.readyState>=2&&a.currentTime>0?'playing':'loading')+info;return 'paused'+info;}if(control(""" + PAUSE_NAMES + """,'pause'))return 'loading'+info;if(control(""" + PLAY_NAMES + """,'play'))return 'paused'+info;return 'unknown'+info;}catch(e){return 'unknown|error';}})()"""
}
