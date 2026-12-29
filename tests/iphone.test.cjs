'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const f=require('../iphone/core.js');
const at=Date.parse('2026-09-14T12:00:00+08:00');
const tree=(start,seconds=3600,species=10)=>({start,seconds,species,ok:true,tag:'读书',note:'笔记',name:'树🌳'});
test('GROVE-1 Android import and export including old records',()=>{
  const a=[tree(at-7200000),{...tree(at-86400000),name:''}];
  assert.deepEqual(f.decode(f.encode(a).replace(/\n/g,'\r\n'),at),a);
  assert.deepEqual(f.merge(a,a),a);
  assert.equal(f.clean('  🌳'.repeat(20)).length>0,true);
  assert.equal([...f.clean('🌳'.repeat(19))].length,16);
  for(const bad of ['abc','GROVE-1\n[]','GROVE-1\n[1,60,20,true,"t",""]','GROVE-1\n[1,-1,1,true,"t",""]'])
    assert.throws(()=>f.decode(bad));
});
test('timers restore from deadlines, pause only while resting, and respect caps',()=>{
  const down=f.create('down',25,9,'学习',at);
  assert.equal(f.left(down,at+61000),1439);
  assert.equal(f.finish(down,true,at+61000).ok,false);
  assert.equal(f.finish(down,false,at+86400000).seconds,1500);
  const up=f.create('up',1,9,'学习',at);
  assert.equal(f.finish(up,false,at+59999).ok,false);
  assert.equal(f.finish(up,false,at+60000).ok,true);
  assert.equal(f.finish(up,false,at+90000000).seconds,86400);
  const rest=f.create('rest',5,9,'学习',at);
  rest.paused=at+45000;
  assert.equal(f.left(rest,at+700000),255);
  assert.equal(f.finish(rest,false,at+700000),null);
});
test('Shanghai midnight, duplicate and invalid scores',()=>{
  const cross=tree(Date.parse('2026-09-13T23:00:00+08:00'),7200);
  const s=f.score([cross,cross,{...tree(at-30000),ok:false},tree(at+1),tree(200,59)],at);
  assert.deepEqual([s.days,s.last,s.seconds,s.today,s.trees],[2,'2026-09-14',7200,3600,1]);
  assert.equal(f.score([cross],at+86400000).days,2);
  assert.equal(f.score([cross],at+2*86400000).days,0);
  assert.ok(!f.report(s).includes('笔记'));
});
test('GitHub board accepts compatible results and selects newest valid post per account',async()=>{
  const s=f.score([tree(at-7200000)],at);
  const issue={body:f.report(s),updated_at:new Date(at).toISOString(),title:f.title,state:'open',number:42,user:{login:'grove',type:'User',id:123}};
  assert.equal(f.parse(issue,at).days,1);
  assert.equal(f.parse(issue,at+172800000).days,0);
  assert.equal(f.parse({...issue,pull_request:{}},at),undefined);
  assert.equal(f.parse({...issue,body:issue.body.replace('SGL1|1|','SGL1|2|')},at),undefined);
  const board=await f.board(async()=>[issue,{...issue,number:48},{...issue,state:'closed',number:60}]);
  assert.equal(board.length,1);assert.equal(board[0].number,48);
  await assert.rejects(f.board(async p=>{if(p>1)throw Error();return Array(100).fill(issue);}));
});
