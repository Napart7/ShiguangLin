'use strict';
const F=Forest,$=s=>document.querySelector(s);
const view=$('#view'),nav=$('nav'),sheet=$('#sheet'),bridge=window.webkit?.messageHandlers?.grove;
const post=(action,value='',rest=false)=>bridge?.postMessage({action,value:String(value),rest:rest?'yes':'no'});
const key='sgl.iphone.1',tags=['学习','工作','阅读','运动','冥想','其他'],sounds=['安静','细雨','松涛','海浪'];
const seasons=['自动','春','夏','秋','冬'],tabs=['专注','林地','统计','设置'];
const issues='https://github.com/'+F.repo+'/issues';
const paths={
  leaf:'M12 22v-8C5 14 3 11 3 5c6 0 9 3 9 9m0-2c0-7 4-10 10-10 0 6-3 10-10 10',
  clock:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 7v5l4 2',
  tree:'M8 21v-6m9 6v-7M8 3l-5 8h2l-3 5h12l-3-5h2L8 3Zm6 4 3-5 5 9h-2l2 4h-6',
  stats:'M4 4v16h17M8 16v-5m5 5V4m5 12V8',
  gear:'M10 2h4l1 3 3-1 3 4-2 3v2l2 3-3 4-3-1-1 3h-4l-1-3-3 1-3-4 2-3v-2L3 8l3-4 3 1 1-3ZM16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0',
  sound:'M3 9h4l5-4v14l-5-4H3zM16 8q4 4 0 8m3-11q7 7 0 14',
  down:'M6 9l6 6 6-6',next:'M9 5l7 7-7 7',prev:'M15 5l-7 7 7 7',close:'M6 6l12 12M6 18 18 6',
  check:'M4 12l5 5L20 6'
};
const icon=k=>'<svg aria-hidden="true" viewBox="0 0 24 24"><path d="'+paths[k]+'"/></svg>';
const escapeText=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const img=i=>'art/tree'+(i===-1?8:i===-2?9:i<8?i:i+2)+'.webp';
const picture=i=>'<img alt="" src="'+img(i)+'">';
const button=(action,name,cls='primary',extra='')=>'<button type="button" class="'+cls+'" data-act="'+action+'" '+extra+'>'+name+'</button>';
const ico=(action,id,label)=>button(action,icon(id),'icon','aria-label="'+label+'"');
const row=(action,label,value='',detail='',image='')=>button(action,image+'<div>'+label+(detail?'<small>'+detail+'</small>':'')+'</div><span>'+value+'</span>'+icon('next'),'row');
const segment=(list,value,action)=>'<div class="segment">'+list.map((x,i)=>button(action+':'+i,x,'','aria-pressed="'+(value===i)+'"')).join('')+'</div>';
const heading=(t,tail='')=>'<div class="head"><h1>'+t+'</h1>'+tail+'</div>';
const note=t=>'<p class="info">'+t+'</p>';
const dur=s=>s>=3600?Math.floor(s/3600)+' 小时 '+Math.floor(s/60)%60+' 分钟':Math.floor(s/60)+' 分钟';
let state={records:[],session:null,minutes:25,up:0,species:19,tag:tags[0],more:[],goal:120,rest:5,season:0,sound:0,motion:true,notify:false,awake:false};
let page=0,tab=0,period=1,offset=0,boardTab=0,rows=[],reading=null,toastTimer,offline=bridge?'已内置':'准备中',storageOK=true;
let sound=new Audio(),wake=null;
let lastDay=new Date().toDateString();
sound.loop=true;
function toast(message){
  clearTimeout(toastTimer);
  const box=sheet.open?sheet:document.body;
  const el=$('#status');
  el.className=sheet.open?'notice':'';
  box.appendChild(el);el.textContent=message;
  toastTimer=setTimeout(()=>el.textContent='',3200);
}
window.saveFailed=()=>toast('保存失败，请检查剩余空间并及时导出记录');
function load(){
  try{
    let data;
    if(bridge&&window.groveSnapshot){
      const raw=Uint8Array.from(atob(window.groveSnapshot),c=>c.charCodeAt(0));
      data=new TextDecoder().decode(raw);delete window.groveSnapshot;
    }else data=localStorage.getItem(key);
    if(data)Object.assign(state,JSON.parse(data));
  }catch{storageOK=!!bridge;toast('无法读取本地存档，请检查存储权限');}
}
function save(change){
  const next={...state,...change};
  try{
    const data=JSON.stringify(next);
    if(bridge)post('save',data);
    else localStorage.setItem(key,data);
    state=next;storageOK=true;return true;
  }catch{storageOK=false;window.saveFailed();return false;}
}
function close(){
  const status=$('#status');
  if(status){status.textContent='';document.body.appendChild(status);}
  if(sheet.open)sheet.close();
}
function show(title,body){
  const status=$('#status');
  if(status){status.textContent='';document.body.appendChild(status);}
  sheet.innerHTML='<div class="head"><h2 id="heading">'+title+'</h2>'+ico('close','close','关闭')+'</div>'+body;
  if(!sheet.open)sheet.showModal();
  sheet.scrollTop=0;
}
sheet.addEventListener('cancel',e=>{e.preventDefault();close();});
sheet.addEventListener('click',e=>{if(e.target===sheet && e.clientY<sheet.getBoundingClientRect().top)close();});
function open(url){
  if(bridge)post('open',url);
  else window.open(url,'_blank','noopener,noreferrer');
}
function soundUpdate(){
  const n=state.session&&state.session.mode!=='rest'?state.sound:0;
  if(!n){sound.pause();sound.removeAttribute('src');return;}
  const file='art/'+['','drizzle','pines','ocean'][n]+'.m4a';
  if(sound.getAttribute('src')!==file)sound.src=file;
  if(sound.paused)sound.play().catch(()=>{if(sound.getAttribute('src')===file)toast('请轻点环境音，重新选择声音');});
}
async function awake(){
  const on=state.session&&state.awake&&!state.session.paused;
  if(bridge)post('awake',on?'on':'off');
  else if(!on){await wake?.release();wake=null;}
  else if(navigator.wakeLock&&document.visibilityState==='visible'&&(!wake||wake.released)){
    try{wake=await navigator.wakeLock.request('screen');}catch{toast('系统暂时无法保持屏幕常亮');}
  }
}
function alarm(){
  const s=state.session;
  post('alarm',s&&state.notify&&!s.paused?F.left(s):0,s?.mode==='rest');
  awake();soundUpdate();
}
window.authorized=ok=>{save({notify:ok});render();toast(ok?'已开启计时通知':'请在 iPhone 设置中允许时光林通知');};
function start(mode){
  if(state.session)return;
  const session=F.create(mode,mode==='rest'?state.rest:state.minutes,state.species,state.tag);
  if(!save({session}))return;
  close();tab=0;alarm();render();
}
function end(abandon=false){
  const s=state.session;
  if(!s)return;
  const e=F.finish(s,abandon);
  const records=e?F.merge(state.records,[e]):state.records;
  if(!save({session:null,records}))return;
  close();alarm();page=0;tab=0;render();
  if(!e){toast('休息结束');return;}
  if(!e.ok){toast('专注已结束，本次未计入时长');return;}
  show('种下了一棵'+F.names[e.species],'<img class="hero" alt="" src="'+img(e.species)+'">'+note(escapeText(e.tag)+' · 专注 '+dur(e.seconds))+
    button('edit:'+e.start,'给树取名，写笔记','sub')+button('rest','休息 '+state.rest+' 分钟')+button('tab:1','查看林地','plain'));
}
function tick(){
  const s=state.session;
  if(!s){
    const day=new Date().toDateString();
    if(day!==lastDay){lastDay=day;render();}
    return;
  }
  const left=F.left(s);
  if(!left&&storageOK){end();return;}
  const elapsed=s.limit-left,up=s.mode==='up';
  const progress=up?Math.min(1,elapsed/1500):elapsed/s.limit;
  const digits=$('.digits');
  if(!digits)return;
  const time=F.clock(up?elapsed:left);
  if(digits.textContent!==time)digits.textContent=time;
  digits.classList.toggle('long',time.length>5);
  setRing(progress);
  const tree=$('.scene img');
  tree.style.setProperty('--growth',.45+.55*progress);
  const path=img(s.mode!=='rest'&&progress<.12?-2:s.species);
  if(tree.getAttribute('src')!==path)tree.src=path;
}
function setRing(r){
  const ring=$('.ring');
  ring.style.setProperty('--progress',r*100+'%');ring.style.setProperty('--angle',r*360+'deg');
}
function focus(){
  const s=state.session,up=s?s.mode==='up':!!state.up,rest=s?.mode==='rest',i=s?.species??state.species;
  const now=new Date(),today=+new Date(now.getFullYear(),now.getMonth(),now.getDate());
  const seconds=state.records.reduce((total,e)=>total+(e.ok&&e.start>=today&&e.start<=now?e.seconds:0),0);
  const head='<div class="head"><div class="brand">'+icon('leaf')+(s?rest?'休息时间':'专注中':'时光林')+'</div><div class="line"><span class="pill">今日 '+Math.floor(seconds/60)+' 分钟</span>'+(!rest?ico('sound','sound','环境音'):'')+'</div></div>';
  const landscape=i===17?'night':i===18?'dusk':'';
  const scene='<div class="ring">'+(!up&&!s?'<div class="track"></div>':'')+button(s?'memo':'trees',picture(i),'scene '+landscape,'aria-label="'+(s?'查看计时信息':'选择树种')+'"')+'</div>';
  const digits=button(s?'memo':up?'mode:0':'minutes',F.clock(up?0:state.minutes*60),'digits','aria-label="'+(s?'当前计时':up?'切换到倒计时':'设置专注分钟数')+'"');
  let control=s?'<div class="digits"></div>':up?digits:'<div class="chips">'+button('less','−','icon','aria-label="减少五分钟"')+digits+button('more','+','icon','aria-label="增加五分钟"')+'</div>';
  if(!s){
    control+='<div class="chips">'+button('tags','# '+escapeText(state.tag)+icon('down'),'chip')+button('trees',F.names[i]+icon('down'),'chip')+'</div>'+
      button('start',icon('leaf')+'开始专注','primary start')+
      button('guide','严格专注 · 引导式访问','sub')+
      note('专注中不可暂停 · '+(up?'满 1 分钟即可种树':'倒计时结束后自动种树'));
  }else if(rest){
    control+=button('pause',s.paused?'继续休息':'暂停休息')+button('stop','结束休息','plain');
  }else{
    control+=note(escapeText(s.tag)+' · '+F.names[i]+' · '+(up?'正计时':'倒计时'))+button('memo',s.note?'编辑专注笔记':'记下此刻','sub')+button('stop','结束专注','plain');
  }
  view.innerHTML='<div class="focus">'+head+'<div>'+(!s?segment(['倒计时','正计时'],state.up,'mode'):'')+'<div class="ringbox">'+scene+'</div></div><div class="stack">'+control+'</div></div>';
  if(!s)setRing(up?0:state.minutes/180);
  if(!s&&!up){
    const ring=$('.ring');
    let minutes=state.minutes;
    function drag(e){
      if(!ring.hasPointerCapture(e.pointerId))return;
      const r=ring.getBoundingClientRect();
      const angle=Math.atan2(e.clientX-r.x-r.width/2,r.y+r.height/2-e.clientY);
      minutes=Math.max(1,Math.round(((angle/(2*Math.PI)+1)%1)*180));
      setRing(minutes/180);$('.digits').textContent=F.clock(minutes*60);
    }
    ring.onpointerdown=e=>{
      const r=ring.getBoundingClientRect();
      if(Math.hypot(e.clientX-r.x-r.width/2,e.clientY-r.y-r.height/2)<.39*r.width)return;
      ring.setPointerCapture(e.pointerId);drag(e);
    };
    ring.onpointermove=drag;
    ring.onpointerup=e=>{if(ring.hasPointerCapture(e.pointerId)){save({minutes});render();}};
    ring.onpointercancel=()=>render();
  }
}
function grove(){
  const list=state.records,count=list.filter(r=>r.ok).length;
  const pages=Math.max(1,Math.ceil(list.length/15));page=(page+pages)%pages;
  const visible=list.slice(page*15,page*15+15),n=visible.length;
  const season=state.season||Math.floor(((new Date().getMonth()+10)%12)/3)+1;
  const scene=['','spring','summer','autumn','winter'][season];
  const lines=Math.ceil(n/5),cols=n?Math.ceil(n/lines):0,pitch=[0,28,26,23.5,21,18.5][cols],dy=lines===3?23.4:30;
  let trees='';
  for(let j=0,index=0;j<lines;j++){
    const width=Math.floor(n/lines)+(j<n%lines?1:0);
    for(let k=0;k<width;k++){
      const e=visible[index++],x=50+(k-(width-1)/2)*pitch,y=70.5+(j-(lines-1)/2)*dy;
      const size=.90*Math.min(pitch,(lines===1?40:dy)/1.5);
      trees+=button('edit:'+e.start,picture(e.ok?e.species:-1),'sapling','aria-label="'+escapeText(e.name||F.names[e.species])+'" style="left:'+x+'%;top:'+y+'%;width:'+size+'%"');
    }
  }
  const weather=state.motion?Array.from({length:14},(_,i)=>'<i class="float" style="left:'+((i*31)%100)+'%;animation-duration:'+(8+i%6)+'s;animation-delay:-'+(i*3)+'s"></i>').join(''):'';
  view.innerHTML=heading('我的林地','<span class="pill">'+(state.season?'手动':'自动')+' · '+seasons[season]+'季</span>')+
    '<div class="field '+scene+'" style="background-image:url(art/grove_'+scene+'.webp)">'+weather+(trees||'<div class="empty">完成一次专注，种下第一棵树</div>')+'</div>'+
    segment(seasons,state.season,'season')+'<div class="line"><p>成活 '+count+' 棵　枯萎 '+(list.length-count)+' 棵</p>'+
    (pages>1?'<div class="line">'+ico('page:-1','prev','上一片')+(page+1)+' / '+pages+ico('page:1','next','下一片')+'</div>':'')+'</div>'+
    '<h3>种植记录</h3><div class="panel rows">'+(visible.map(e=>row('edit:'+e.start,escapeText(e.name||F.names[e.species]),e.ok?dur(e.seconds):'未完成',
    escapeText(e.tag+' · '+new Date(e.start).toLocaleString('zh-CN',{month:'numeric',day:'numeric',hour:'2-digit',minute:'2-digit'})+(e.note?'\n'+e.note.slice(0,48):'')),picture(e.ok?e.species:-1))).join('')||button('tab:0','去种一棵树','plain'))+'</div>';
}
function stats(){
  const now=new Date(),y=now.getFullYear(),m=now.getMonth(),d=now.getDate();
  const date=new Date(y,m,d);
  if(period===0)date.setDate(d+offset);
  if(period===1)date.setDate(d-(now.getDay()+6)%7+offset*7);
  if(period===2)date.setFullYear(y,m+offset,1);
  if(period===3)date.setFullYear(y+offset,0,1);
  const end=new Date(date);
  if(period<2)end.setDate(date.getDate()+(period?7:1));
  else end.setMonth(date.getMonth()+(period===2?1:12));
  const bins=Array([24,7,new Date(date.getFullYear(),date.getMonth()+1,0).getDate(),12][period]).fill(0);
  const agg=new Map();
  let total=0,count=0,today=0;
  for(const e of state.records){
    if(!e.ok)continue;
    const t=new Date(e.start);
    if(t.toDateString()===now.toDateString())today+=e.seconds;
    if(t<date||t>=end)continue;
    const b=[t.getHours(),(t.getDay()+6)%7,t.getDate()-1,t.getMonth()][period];
    bins[b]+=e.seconds;count++;total+=e.seconds;agg.set(e.tag,(agg.get(e.tag)||0)+e.seconds);
  }
  const max=Math.max(1,...bins);
  const bars=bins.map((val,i)=>{
    const label=period===1?'一二三四五六日'[i]:period===3?i+1:period===2?(i%5===0?i+1:''):(i%4===0?i:'');
    return '<div class="barcol" title="'+dur(val)+'"><i style="height:'+val/max*76+'%"></i><small>'+label+'</small></div>';
  }).join('');
  const label=date.getFullYear()+' 年'+(period===3?'':' '+(date.getMonth()+1)+' 月')+(period<2?' '+date.getDate()+' 日':'')+(period===1?' 起一周':'');
  const meter=p=>'<div class="meter"><i style="width:'+Math.min(100,p)+'%"></i></div>';
  view.innerHTML=heading('专注统计',button('board','云端排行榜 '+icon('next'),'pill'))+
    '<div class="panel"><div class="line"><b>今日目标</b><p>'+Math.floor(today/60)+' / '+state.goal+' 分钟</p></div>'+meter(today/60/state.goal*100)+'</div>'+
    segment(['日','周','月','年'],period,'period')+'<div class="line">'+ico('offset:-1','prev','上一期')+'<b>'+label+'</b>'+
    button('offset:1',icon('next'),'icon','aria-label="下一期" '+(!offset?'disabled':''))+'</div>'+
    '<div class="panel"><div class="stat"><div><strong>'+Math.floor(total/60)+'</strong><small>专注分钟</small></div><div><strong>'+count+'</strong><small>成活树木</small></div><div><strong>'+F.score(state.records).days+'</strong><small>当前连续达标天数</small></div></div><div class="chart">'+bars+'</div></div>'+
    '<h3>标签分布</h3><div class="panel">'+([...agg].sort((a,b)=>b[1]-a[1]).map(([name,s])=>'<div class="line"><b>'+escapeText(name)+'</b><p>'+dur(s)+'</p></div>'+meter(s/total*100)).join('')||note('这段时间还没有成活的树'))+'</div>'+note('连续天数按北京时间每天满 60 分钟计算，其余统计按本地开始时间计入。');
}
function settings(){
  const flag=k=>state[k]?'已开启':'已关闭';
  view.innerHTML=heading('设置')+'<div class="panel rows">'+row('goal','每日目标',state.goal+' 分钟')+row('resttime','休息时长',state.rest+' 分钟')+
    row('sound','环境音',sounds[state.sound])+row('motion','树木动效',flag('motion'))+(bridge||navigator.wakeLock?row('awake','专注时屏幕常亮',flag('awake')):'')+
    (bridge?row('notify','计时结束通知',flag('notify')):'')+row('guide','严格专注','引导式访问','使用系统功能将 iPhone 限制在当前应用')+'</div>'+
    '<h3>本地数据</h3><div class="panel rows">'+row('export','导出记录','','含树名和笔记，请妥善保管')+row('import','导入记录','','兼容安卓备份，按开始时间去重')+'</div>'+
    '<h3>时光林 · iPhone 1.7.0</h3><div class="panel rows">'+row('about',bridge?'安装与更新':'添加到主屏幕','离线资源 · '+offline)+
    row('privacy','隐私与录音来源')+'</div>'+note('数据保存在当前应用内。切换设备或安装方式前请导出备份。');
}
function render(){
  if(state.session)tab=0;
  document.body.classList.toggle('motion',state.motion);
  view.classList.toggle('running',!!state.session);
  nav.hidden=!!state.session;
  nav.innerHTML=tabs.map((x,i)=>button('tab:'+i,icon(['clock','tree','stats','gear'][i])+x,'',i===tab?'aria-current="page"':'')).join('');
  [focus,grove,stats,settings][tab]();
  tick();
}
function change(data){if(save(data)){close();render();}}
function ask(field,title,value,min,max){
  show(title,'<label>分钟数（'+min+' 至 '+max+'）<input id="val" inputmode="numeric" type="number" min="'+min+'" max="'+max+'" value="'+value+'"></label>'+button('apply','保存'));
  $('[data-act="apply"]').onclick=()=>{
    const n=Number($('#val').value);
    if(!Number.isInteger(n)||n<min||n>max)return toast('请输入范围内的整数');
    change({[field]:n});
  };
  $('#val').focus();$('#val').select();
}
function edit(id){
  const e=state.records.find(e=>e.start===id);
  if(!e)return;
  show(e.ok?'这棵树的故事':'专注记录','<img class="hero" alt="" src="'+img(e.ok?e.species:-1)+'">'+note(escapeText(e.tag)+' · '+F.names[e.species]+' · '+F.clock(e.seconds))+
    (e.ok?'<label>树名（最多 16 个字符）<input id="name" placeholder="'+F.names[e.species]+'" value="'+escapeText(e.name)+'"></label>':'')+
    '<label>专注笔记<textarea id="memo" maxlength="500" rows="3">'+escapeText(e.note)+'</textarea></label>'+button('save:'+id,'保存')+button('delete:'+id,'删除记录','plain danger'));
}
async function loadBoard(){
  reading?.abort();
  const task=reading=new AbortController();
  show('云端排行榜',note('正在读取 GitHub 公开成绩…')+button('share','查看我的成绩','sub'));
  const timer=setTimeout(()=>task.abort(),16000);
  try{
    const records=await F.board(async p=>{
      const r=await fetch('https://api.github.com/repos/'+F.repo+'/issues?state=open&sort=updated&direction=desc&per_page=100&page='+p,{signal:task.signal,credentials:'omit',cache:'no-store',redirect:'error'});
      if(!r.ok)throw Error('读取失败');
      return r.json();
    });
    if(task!==reading)return;
    rows=records;showBoard();
  }catch{
    if(task===reading)show('云端排行榜',note('暂时无法获取完整榜单，请检查网络或稍后重试。')+button('board','重新加载')+button('share','查看我的成绩','sub'));
  }finally{clearTimeout(timer);}
}
function showBoard(){
  const metric=['trees','seconds','days'][boardTab],users=rows.filter(r=>r[metric]>0).sort((a,b)=>b[metric]-a[metric]||a.id-b.id);
  let rank=0;
  const list=users.map((r,i)=>{
    if(!i||r[metric]!==users[i-1][metric])rank=i+1;
    return row('profile:'+r.id,escapeText(r.login),[r.trees+' 棵',F.clock(r.seconds),r.days+' 天'][boardTab],'','<b class="idx">'+rank+'</b>');
  }).join('');
  show('云端排行榜',segment(['树木数量','专注时长','持之以恒'],boardTab,'boardtab')+
    note('北京时间每日累计 60 分钟达标 · 同分并列')+'<div class="panel rows">'+(list||'<div class="emptytext">这个榜单还没有成绩</div>')+'</div>'+
    button('share','查看我的成绩与参榜')+button('board','刷新榜单','plain')+note('GitHub 公开榜 · 成绩由参与者自行提交'));
}
function share(){
  const s=F.score(state.records);
  show('我的成绩',note('成活 '+s.trees+' 棵 · '+dur(s.seconds)+' · 连续 '+s.days+' 天')+
    '<p>自愿参榜。打开预填页时汇总成绩会随网址发给 GitHub。确认发帖后，账号、树种数量、总秒数、连续天数及末次达标日期将公开。不会发送树名或笔记。</p>'+
    (s.trees?button('publish','前往 GitHub 确认发布'):'')+button('manage','管理或关闭成绩帖','sub')+
    note('再次发帖后取最新有效成绩。下榜需关闭自己所有成绩帖，历史内容可能仍可见。'));
}
document.addEventListener('click',ev=>{
  const b=ev.target.closest('button[data-act]');
  if(!b||b.disabled)return;
  const [a,v]=b.dataset.act.split(':'),n=Number(v),s=state.session;
  if(!['board','apply'].includes(a)) {reading?.abort();reading=null;}
  switch(a){
    case 'close':close();break;
    case 'tab':close();tab=n;window.scrollTo(0,0);render();break;
    case 'mode':change({up:n});break;
    case 'minutes':ask('minutes','专注时长',state.minutes,1,180);break;
    case 'goal':ask('goal','每日目标',state.goal,1,1440);break;
    case 'resttime':ask('rest','休息时长',state.rest,1,60);break;
    case 'less':case 'more':change({minutes:Math.min(180,Math.max(1,state.minutes+(a==='less'?-5:5)))});break;
    case 'trees':show('选择树种','<div class="pick">'+F.names.map((name,i)=>button('species:'+i,picture(i)+name,'','aria-pressed="'+(state.species===i)+'"')).join('')+'</div>');break;
    case 'species':change({species:n});break;
    case 'tags':show('专注标签','<div class="chips">'+tags.concat(state.more).map((t,i)=>button('tag:'+i,escapeText(t),'chip','aria-pressed="'+(state.tag===t)+'"')).join('')+'</div><label>新标签<input maxlength="16" id="newtag" placeholder="例如，练琴"></label>'+button('addtag','添加并使用'));break;
    case 'tag':change({tag:tags.concat(state.more)[n]});break;
    case 'addtag':{
      const t=$('#newtag').value.trim();
      if(!t)return toast('请输入标签名');
      change({tag:t,more:tags.concat(state.more).includes(t)?state.more:state.more.concat(t)});break;
    }
    case 'sound':show('专注环境音','<div class="panel rows">'+sounds.map((t,i)=>row('audio:'+i,t,state.sound===i?'已选':'')).join('')+'</div>'+note('开始专注后循环播放。锁屏或离开时系统可能暂停声音。'));break;
    case 'audio':change({sound:n});soundUpdate();break;
    case 'start':start(state.up?'up':'down');break;
    case 'rest':start('rest');break;
    case 'pause':{
      if(s?.mode!=='rest')break;
      const now=Date.now();
      change({session:{...s,paused:s.paused?0:now,end:s.paused?s.end+now-s.paused:s.end}});
      alarm();break;
    }
    case 'memo':if(s&&s.mode!=='rest')show('专注笔记','<textarea rows="5" id="memo" maxlength="500" placeholder="记下这次专注的内容">'+escapeText(s.note)+'</textarea>'+button('memoSave','保存'));break;
    case 'memoSave':if(s)change({session:{...s,note:$('#memo').value}});break;
    case 'stop':{
      if(!s)break;
      if(s.mode==='rest'){end();break;}
      const ready=s.mode==='up'&&s.limit-F.left(s)>=60;
      show('结束专注？',note(ready?'已满一分钟，可以种下这棵树。':'现在放弃会留下枯树，本次不计入专注时长。')+
        (ready?button('finish','种下'):'')+button('close','继续专注','sub')+button('quit','放弃本次专注','plain danger'));break;
    }
    case 'finish':end();break;
    case 'quit':end(true);break;
    case 'season':change({season:n});break;
    case 'page':page+=n;render();break;
    case 'edit':edit(n);break;
    case 'save':{
      const name=$('#name')?.value||'';
      if([...name].length>16)return toast('树名最多 16 个字符');
      const memo=$('#memo').value;
      change({records:state.records.map(e=>e.start===n?{...e,name:F.clean(name),note:memo}:e)});break;
    }
    case 'delete':show('删除这次记录？',note('相应的树和统计也会移除。')+button('remove:'+n,'确认删除','sub danger')+button('edit:'+n,'取消','plain'));break;
    case 'remove':change({records:state.records.filter(e=>e.start!==n)});break;
    case 'period':period=n;offset=0;render();break;
    case 'offset':offset=Math.min(0,offset+n);render();break;
    case 'board':loadBoard();break;
    case 'boardtab':boardTab=n;showBoard();break;
    case 'profile':{
      const r=rows.find(e=>e.id===n);
      if(r)show(escapeText(r.login),note(r.trees+' 棵 · '+dur(r.seconds)+' · 连续 '+r.days+' 天')+'<div class="pick">'+r.species.map((v,i)=>v?'<div class="info">'+picture(i)+F.names[i]+' × '+v+'</div>':'').join('')+'</div>'+button('boardtab:'+boardTab,'返回排行榜'));
      break;
    }
    case 'share':share();break;
    case 'publish':open(issues+'/new?title='+encodeURIComponent(F.title)+'&body='+encodeURIComponent(F.report(F.score(state.records))));break;
    case 'manage':open(issues);break;
    case 'awake':case 'motion':change({[a]:!state[a]});break;
    case 'notify':if(state.notify)change({notify:false});else post('permission');break;
    case 'guide':show('引导式访问','<p>在 iPhone 的「设置 → 辅助功能 → 引导式访问」中开启并设置密码。回到时光林，开始专注后连按三次侧边按钮（有主屏幕按钮的机型按主屏幕按钮），选择引导式访问并开始。</p><p>使用系统提示的按键和密码或面容识别结束。系统会限制切换应用，请记住密码。时光林无法自动结束引导式访问，也无法设置跨应用白名单。</p>'+button('close','知道了'));break;
    case 'export':exportFile();break;
    case 'import':$('#backup').click();break;
    case 'about':show(bridge?'安装与更新':'添加到主屏幕','<p>'+(bridge?'在电脑上使用原签名工具、相同 Apple 账号和应用标识覆盖安装新版。签名前请导出备份。':'用 Safari 打开此页，点分享，选择「添加到主屏幕」，如有选项请开启「作为网页 App 打开」。首次联网打开后在设置中确认离线资源已就绪。')+'</p><p>不同安装方式的存档相互独立。网页版计时在返回时结算，后台没有定时通知。</p>'+button('close','知道了'));break;
    case 'privacy':show('隐私与录音来源','<p>专注记录和笔记仅保存在本地。打开排行榜才读取公开 GitHub 成绩，参榜需主动确认。网页托管方能收到正常访问请求。请妥善保管明文备份。</p><p>自然录音来自 Freesound，均为 CC0。细雨 · jmbphilmes，松涛 · nicotep，海浪 · jackmichaelking。</p>'+button('close','完成'));break;
  }
});
async function exportFile(){
  const text=F.encode(state.records);
  if(bridge){post('export',text);return;}
  const file=new File([text],'ShiguangLin.txt',{type:'text/plain'});
  try{
    if(navigator.canShare?.({files:[file]})){await navigator.share({files:[file]});return;}
  }catch(e){if(e.name==='AbortError')return;}
  const url=URL.createObjectURL(file),a=document.createElement('a');
  a.href=url;a.download=file.name;document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),30000);
}
$('#backup').onchange=async ev=>{
  const f=ev.target.files[0];ev.target.value='';
  if(!f)return;
  try{
    if(f.size>8*1024*1024)throw Error('请选择 8 MB 以内的备份');
    const data=F.decode(await f.text());
    const records=F.merge(state.records,data),count=records.length-state.records.length;
    if(save({records})){render();toast('导入 '+count+' 条，已跳过重复记录');}
  }catch(e){toast(e.message);}
};
window.addEventListener('storage',e=>{
  if(!bridge&&e.key===key&&e.newValue){state=JSON.parse(e.newValue);close();render();}
});
document.addEventListener('visibilitychange',()=>{
  if(document.visibilityState==='visible'){tick();awake();if(state.session)soundUpdate();}
});
window.addEventListener('pageshow',tick);
load();render();awake();setInterval(tick,500);
if(!bridge&&'serviceWorker' in navigator&&location.protocol!=='file:'){
  const report=s=>{offline=s;if(tab===3&&!sheet.open)render();};
  navigator.serviceWorker.register('./sw.js').then(registration=>{
    const worker=registration.installing;
    worker?.addEventListener('statechange',()=>{if(worker.state==='redundant'&&!registration.active)report('需联网重试');});
    return navigator.serviceWorker.ready;
  }).then(()=>report('已就绪')).catch(()=>report('需联网重试'));
}else if(!bridge)offline='当前环境不支持';
