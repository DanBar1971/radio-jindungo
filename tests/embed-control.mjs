import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
const source=fs.readFileSync('app/src/main/java/pt/jindungo/radio/EmbedControl.kt','utf8');
const parts={};
for(const m of source.matchAll(/private const val (\w+) = """([\s\S]*?)"""/g))parts[m[1]]=m[2];
function script(name) {
  const expr=source.split('\n').find(l=>l.trim().startsWith('val '+name+' = ')).split(' = ')[1];
  return Array.from(expr.matchAll(/"""([\s\S]*?)"""|\b(FIND|PLAY_NAMES|PAUSE_NAMES)\b/g),m=>m[1]??parts[m[2]]).join('');
}
function button({label='',size=48,radius='999px',svg=true,hidden=false,link=false}={}) {
  return {clicks:0,disabled:false,textContent:'',getAttribute:k=>k==='aria-label'?label:null,
    getBoundingClientRect:()=>({width:size,height:size,top:10,left:10,bottom:10+size,right:10+size}),
    getClientRects:()=>hidden?[]:[{}],closest:()=>link?{}:null,
    querySelectorAll:q=>q==='svg'&&svg?[{}]:[],querySelector:()=>null,
    style:{borderTopLeftRadius:radius,visibility:'visible',display:'block',opacity:'1'},click(){this.clicks++}};
}
function audio(readyState=0,paused=true) {return {isConnected:true,readyState,paused,ended:false,currentTime:0,plays:0,addEventListener(){},play(){this.plays++;return Promise.resolve()},pause(){this.paused=true}}}
function run(name,buttons,audios) {
  return vm.runInNewContext(script(name),{window:{},document:{querySelectorAll:s=>s==='audio'?audios:buttons},getComputedStyle:b=>b.style,innerWidth:600,innerHeight:300});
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
