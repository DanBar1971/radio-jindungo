import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
const source=fs.readFileSync('app/src/main/java/pt/jindungo/radio/EmbedControl.kt','utf8');
const parts={};
for(const m of source.matchAll(/private const val (\w+) = """([\s\S]*?)"""/g))parts[m[1]]=m[2];
function script(name) {
  const expr=source.split('\n').find(l=>l.trim().startsWith('val '+name+' = ')).split(' = ')[1];
  return Array.from(expr.matchAll(/"""([\s\S]*?)"""|\b(AUDIO|FIND|PLAY_NAMES|PAUSE_NAMES)\b/g),m=>m[1]??parts[m[2]]).join('');
}
function button({label='',size=48,radius='999px',svg=true,hidden=false,link=false}={}) {
  return {clicks:0,disabled:false,textContent:'',getAttribute:k=>k==='aria-label'?label:null,
    getBoundingClientRect:()=>({width:size,height:size,top:10,left:10,bottom:10+size,right:10+size}),
    getClientRects:()=>hidden?[]:[{}],closest:()=>link?{}:null,
    querySelectorAll:q=>q==='svg'&&svg?[{}]:[],querySelector:()=>null,
    style:{borderTopLeftRadius:radius,visibility:'visible',display:'block',opacity:'1'},click(){this.clicks++}};
}
function audio(readyState=0,paused=true) {return {isConnected:true,readyState,paused,ended:false,currentTime:0,duration:180,loop:false,seeking:false,plays:0,events:{},addEventListener(n,f){(this.events[n]??=[]).push(f)},fire(n){for(const f of this.events[n]??[])f()},play(){this.plays++;return Promise.resolve()},pause(){this.paused=true}}}
function run(name,buttons,audios) {
  return vm.runInNewContext(script(name),{window:{},document:{querySelectorAll:s=>s==='audio'?audios:buttons,addEventListener(){}},getComputedStyle:b=>b.style,innerWidth:600,innerHeight:300});
}
const a=audio(),b=button(),share=button({size:20});
assert.equal(run('PLAY',[b,share],[a]),'icon-requested');assert.equal(b.clicks,1);assert.equal(share.clicks,0);
assert.match(run('STATE',[b,share],[a]),/paused\|audio=1\|ready=0\|play=0\|pause=0\|buttons=2\|round=1/);
const b2=button();assert.equal(run('PLAY',[b,b2],[a]),'waiting');assert.equal(b2.clicks,0);
const playing=audio(4,false);playing.currentTime=2;assert.equal(run('PLAY',[b],[playing]),'loading');assert.match(run('STATE',[b],[playing]),/^playing/);
assert.equal(run('PLAY',[button({label:'Share'})],[a]),'waiting');
assert.equal(run('PLAY',[button({link:true})],[a]),'waiting');
assert.equal(run('PLAY',[button()],[a,audio()]),'waiting');
const labelled=button({label:'Play'});assert.equal(run('PLAY',[labelled],[a]),'button-requested');assert.equal(labelled.clicks,1);
assert.equal(run('PLAY',[button({hidden:true})],[a]),'waiting');
console.log('Embed visible-control fixture tests passed');

function session(a) {
  const handlers={};
  const context=vm.createContext({window:{},document:{querySelectorAll:s=>s==='audio'?[a]:[],addEventListener(n,f){handlers[n]=f}},getComputedStyle:b=>b.style,innerWidth:600,innerHeight:300});
  return {state:()=>vm.runInContext(script('STATE'),context),touch:()=>handlers.pointerdown()};
}
const repeated=audio(4,false),s=session(repeated);
repeated.currentTime=20;assert.match(s.state(),/^playing/);
repeated.currentTime=179.5;repeated.fire('timeupdate');repeated.fire('ended');
repeated.currentTime=0;repeated.fire('play');
assert.match(s.state(),/^ended/,'ended must survive immediate replay');
const looping=audio(4,false),l=session(looping);
looping.loop=true;looping.currentTime=170;l.state();
looping.currentTime=179.5;looping.fire('timeupdate');
looping.currentTime=0.1;looping.seeking=true;looping.fire('seeking');
assert.match(l.state(),/^ended/,'natural loop wrap must be visible');
const seek=audio(4,false),u=session(seek);
seek.loop=true;seek.currentTime=179.5;u.state();u.touch();
seek.currentTime=0.2;seek.seeking=true;seek.fire('seeking');
assert.doesNotMatch(u.state(),/^ended/,'manual seek must not advance');
const pause=audio(4,false),p=session(pause);
pause.currentTime=40;p.state();pause.paused=true;
assert.match(p.state(),/^paused/,'pause is not completion');
console.log('Sticky end and loop regression fixtures passed');

const recovery=audio(4,true);assert.equal(run('RECOVER',[],[recovery]),'media-requested');assert.equal(recovery.plays,1);
const unready=audio(0,true);assert.equal(run('RECOVER',[],[unready]),'waiting');assert.equal(unready.plays,0);
const running=audio(4,false);assert.equal(run('RECOVER',[],[running]),'waiting');assert.equal(running.plays,0);
assert.equal(run('RECOVER',[],[audio(4,true),audio(4,true)]),'waiting');
console.log('Non-toggle recovery fixtures passed');

const stuckAtEnd=audio(4,false),endSession=session(stuckAtEnd);
stuckAtEnd.currentTime=20;endSession.state();
stuckAtEnd.currentTime=180;stuckAtEnd.paused=true;stuckAtEnd.fire('timeupdate');
assert.match(endSession.state(),/^ended/,'terminal paused at exact duration');
const waitingAudio=audio(2,false),waitSession=session(waitingAudio);
waitingAudio.currentTime=20;waitSession.state();waitingAudio.fire('waiting');waitingAudio.fire('stalled');
assert.match(waitSession.state(),/waits=1\|stalls=1/);
const fast=audio(4,false);fast.currentTime=25;
const fastCtx={window:{},document:{querySelectorAll:s=>{if(s==='audio')return [fast];throw Error('button scan on playback');},addEventListener(){}},getComputedStyle(){throw Error('layout read on playback')}};
assert.match(vm.runInNewContext(script('STATE'),fastCtx),/^playing/);
const stalePause=audio(4,true);
assert.equal(run('PLAY',[button({label:'Pause'})],[stalePause]),'media-requested');
assert.equal(stalePause.plays,1);
console.log('Car stability fixtures passed');

const zero=audio(0,true);zero.networkState=2;zero.duration=NaN;
assert.equal(run('RECOVER',[],[zero]),'media-requested','resume source loading at 0:00');
assert.equal(zero.plays,1);
const noSource=audio(0,true);noSource.networkState=3;
assert.equal(run('RECOVER',[],[noSource]),'waiting','no media source: do not call play');
const retry=button({label:'Play'});
assert.equal(run('RETRY_START',[retry],[noSource]),'button-requested');
assert.equal(retry.clicks,1);
const ambiguous=button();
assert.equal(run('RETRY_START',[ambiguous],[noSource]),'waiting');
assert.equal(ambiguous.clicks,0);
assert.equal(run('RETRY_START',[retry],[]),'button-requested','explicit Play may initialize audio');
assert.equal(run('RETRY_START',[retry,button({label:'Pause'})],[noSource]),'waiting');
assert.equal(run('RETRY_START',[retry],[audio(4,true)]),'waiting','use media recovery for ready audio');
const old=audio(4,false), oldSession=session(old);
old.currentTime=179.5;oldSession.state();
old.currentTime=0.1;old.fire('timeupdate');
assert.equal(old.paused,true,'stop loop replay within the document, before native polling');
old.paused=false;old.fire('play');
assert.equal(old.paused,true,'late provider play must not restart retired track');
assert.match(oldSession.state(),/^ended/);
const retiring=audio(4,false);
assert.equal(run('RETIRE',[],[retiring]),'retired');
assert.equal(retiring.muted,true);assert.equal(retiring.paused,true);
console.log('Zero-duration startup and retired-track replay fixtures passed');
