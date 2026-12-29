'use strict';
const Forest=(()=>{
  const names='青栎 山樱 雪松 红枫 银杏 蓝花楹 苹果树 白桦 青丝垂柳 朱砂梅 紫藤花树 海风椰树 蜜橘 凤凰木 迎客松 金秋落叶松 初雪冷杉 星月桂 灯火树屋 云鲸树'.split(' ');
  const repo='Napart7/ShiguangLin',title='时光林 · 我的林地成绩';
  const pad=n=>String(n).padStart(2,'0');
  const clock=s=>(s>=3600?Math.floor(s/3600)+':':'')+pad(Math.floor(s/60)%60)+':'+pad(s%60);
  const day=86400000,shanghai=t=>Math.floor((t+8*3600000)/day);
  const iso=n=>new Date(n*day).toISOString().slice(0,10);
  const clean=s=>[...s.replace(/[\u0000-\u001f\u007f-\u009f\u2028\u2029]/g,'').trim()].slice(0,16).join('').trimEnd();
  const integer=(v,min,max)=>Number.isSafeInteger(v)&&v>=min&&v<=max;
  function decode(text,now=Date.now()){
    const lines=text.replace(/^\uFEFF/,'').split(/\r?\n/);
    if(lines.shift()!=='GROVE-1')throw Error('请选择时光林导出的备份');
    if(lines[lines.length-1]==='')lines.pop();
    return lines.map((line,i)=>{
      try{
        if(line.length>8192)throw Error();
        const r=JSON.parse(line);
        if(!Array.isArray(r)||r.length<6||r.length>7)throw Error();
        const [start,seconds,species,ok,tag,note,name='']=r;
        if(!integer(start,1,now+day)||!integer(seconds,0,86400)||!integer(species,0,19)||
          typeof ok!=='boolean'||typeof tag!=='string'||!tag.trim()||tag.length>16||
          typeof note!=='string'||note.length>500||typeof name!=='string'||[...name].length>16)throw Error();
        return {start,seconds,species,ok,tag,note,name:ok?clean(name):''};
      }catch{throw Error('备份第 '+(i+2)+' 行格式有误，未导入任何记录');}
    });
  }
  function encode(list){
    return 'GROVE-1\n'+list.map(e=>JSON.stringify([e.start,e.seconds,e.species,e.ok,e.tag,e.note,...(e.name?[e.name]:[])])+'\n').join('');
  }
  function merge(old,added){
    const map=new Map(old.map(e=>[e.start,e]));
    for(const e of added) if(!map.has(e.start))map.set(e.start,e);
    return [...map.values()].sort((a,b)=>b.start-a.start);
  }
  function create(mode,minutes,species,tag,now=Date.now()){
    const limit=mode==='up'?86400:minutes*60;
    return {mode,start:now,end:now+limit*1000,limit,tag,species,note:'',paused:0};
  }
  function left(s,now=Date.now()){
    return Math.min(s.limit,Math.max(0,Math.ceil((s.end-(s.paused||now))/1000)));
  }
  function finish(s,abandon,now=Date.now()){
    if(!s||s.mode==='rest')return null;
    const remaining=left(s,now);
    const seconds=s.limit-remaining;
    const ok=!remaining||(!abandon&&s.mode==='up'&&seconds>=60);
    return {start:s.start,seconds,species:s.species,ok,tag:s.tag,note:s.note,name:''};
  }
  function score(records,now=Date.now()){
    const today=shanghai(now),daily=new Map(),species=Array(20).fill(0),seen=new Set();
    let seconds=0;
    for(const e of records){
      const end=e.start+e.seconds*1000;
      if(!e.ok||e.seconds<60||end>now||seen.has(e.start))continue;
      seen.add(e.start);
      species[e.species]++;
      seconds+=e.seconds;
      for(let t=e.start;t<end;){
        const d=shanghai(t),stop=Math.min(end,(d+1)*day-8*3600000);
        daily.set(d,(daily.get(d)||0)+stop-t);
        t=stop;
      }
    }
    const last=daily.get(today)>=3600000?today:today-1;
    let days=0;
    while(daily.get(last-days)>=3600000)days++;
    return {trees:seen.size,seconds,days,last:days?iso(last):'-',species,today:Math.floor((daily.get(today)||0)/1000)};
  }
  function report(s){
    return '成活树木 '+s.trees+' 棵 · 专注 '+(s.seconds<3600?'0:':'')+clock(s.seconds)+' · 连续达标 '+s.days+' 天\n\n'+
      ['SGL1',s.trees,s.seconds,s.days,s.last,s.species.join(',')].join('|');
  }
  function parse(issue,now=Date.now()){
    const u=issue?.user;
    if(!u||u.type!=='User'||!integer(u.id,1,Number.MAX_SAFE_INTEGER)||!integer(issue.number,1,Number.MAX_SAFE_INTEGER)||
      typeof u.login!=='string'||!/^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$/.test(u.login)||u.login.includes('--')||
      issue.state!=='open'||issue.title!==title||'pull_request' in issue||typeof issue.body!=='string'||issue.body.length>520)return;
    const changed=Date.parse(issue.updated_at),body=issue.body.replace(/\r/g,'').trim();
    if(!Number.isFinite(changed)||body.length>512)return;
    const f=body.split('\n').pop().split('|');
    if(f.length!==6||f[0]!=='SGL1')return;
    const num=s=>/^(0|[1-9]\d{0,10})$/.test(s)?Number(s):NaN;
    const trees=num(f[1]),seconds=num(f[2]),days=num(f[3]),last=f[4],species=f[5].split(',').map(num);
    if(!integer(trees,1,10000000)||!integer(seconds,60*trees,Math.min(86400*trees,Math.floor(changed/1000)))||
      !integer(days,0,40000)||days*3600>seconds||species.length!==20||species.reduce((a,b)=>a+b,0)!==trees)return;
    if((days===0)!==(last==='-'))return;
    const d=Date.parse(last+'T00:00:00Z')/day;
    if(days&&(!Number.isInteger(d)||iso(d)!==last||d>shanghai(changed)||d<days-1))return;
    return {id:u.id,login:u.login,number:issue.number,changed,trees,seconds,species,days:[0,1].includes(shanghai(now)-d)?days:0};
  }
  async function board(read){
    const table=new Map();
    for(let page=1;page<=50;page++){
      const items=await read(page);
      if(!Array.isArray(items))throw Error('无法读取榜单');
      for(const issue of items){
        const r=parse(issue);
        if(!r)continue;
        const prev=table.get(r.id);
        if(!prev||r.changed>prev.changed||(r.changed===prev.changed&&r.number>prev.number))table.set(r.id,r);
      }
      if(items.length<100)return [...table.values()];
    }
    throw Error('榜单过长，读取未完成');
  }
  return {names,repo,title,clock,pad,clean,decode,encode,merge,create,left,finish,score,report,parse,board};
})();
if(typeof module!=='undefined')module.exports=Forest;
