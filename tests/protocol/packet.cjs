'use strict';
module.exports=async({cmd,until,read,wait,check,a,b})=>{
 const messages=[],bars=[],mark=what=>console.log('PSH_PACKET',what);
 a.on('message',(text,channel)=>messages.push(String(text).replace(/§./g,'')));
 a.on('boss',value=>bars.push(value));
 const playerCommand=async line=>{a.command(line);await wait(425)};
 async function sample(){
   const base=read().length;
   cmd('packetprobe');
   await until(/PACKET_CHECK END STATE/,12,base);
   return read().slice(base).split('\n').find(l=>l.includes('PACKET_CHECK STATE AuditOne'))||'';
 }
 async function start(move,fire){
   const base=read().length;
   fire();
   const event='PACKET_CHECK START AuditOne '+move+' ';
   await until(new RegExp(event),12,base);
   await until(new RegExp('PACKET_CHECK AFTER AuditOne '+move+' at'),12,base);
   await wait(180);
   const records=read().slice(base).split('\n');
   const starts=records.filter(l=>l.includes(event));
   const after=records.find(l=>l.includes('PACKET_CHECK AFTER AuditOne '+move+' at'));
   const charge=Number(starts[0].split(' at ').at(-1))-parseFloat(after.split(' at ').at(-1));
   check(starts.length===1,move+' duplicate start');
   mark(move+' starts='+starts.length+' observed debit='+charge);
   return {base,charge,after};
 }
 // Fixed platform high above the disposable flat world. Only vanilla console commands set the scene.
 cmd('minecraft:fill -4 119 -4 12 119 12 minecraft:stone');
 await wait(350);
 cmd('minecraft:tp AuditOne 1.5 120 1.5 0 0');
 cmd('minecraft:tp AuditTwo 9.5 120 9.5 180 0');
 await wait(900);
 a.move(0,0,0,true); b.move(0,0,0,true);
 for(const line of ['b choose air','b bind AirBlast 1','b add spirit','b bind Agility2 2','b bind Float2 3','b bind SpiritStruck 4','b b AirShield 5','b b AirSuction 6','b b Tornado 7','b h AirBlast','b help Agility2','b help EarthDome','b help Twister','b status','b status feedback'])await playerCommand(line);
 a.slot(0);a.look(0,0);await wait(350);
 const first=await sample();
 check(first.includes('bind=AirBlast')&&first.includes('Air')&&first.includes('Spirit'),'client element and bind commands: '+first);
 check(messages.some(s=>s.includes('feedback on'))&&messages.some(s=>s.includes('Slot 1')),'missing status or feedback text');
 const help=messages.join(' ');
 check(/Left click while aiming at an entity/i.test(help) && /Tap sneak to select/i.test(help), 'AirBlast help text');
 check(/Left-click to dash/i.test(help) && /Hold sneak to soar/i.test(help), 'Agility2 alternate controls');
 check(/Bind to your selected slot/.test(help), 'missing quick bind');
 check(/Recipe: RaiseEarth \(right-click a block\).*Shockwave \(right-click a block\)/.test(help)
   && /Projected recipe: RaiseEarth \(right-click a block\).*Shockwave \(left-click\)/.test(help),
   'EarthDome self and projected recipes');
 check(/Recipe: AirShield .*Tornado \(left-click\)/.test(help)
   && /Alternate recipe: AirShield .*AirBlast \(left-click\)/.test(help), 'Twister recipes');
 check(first.includes('board=true'),'ordinary sidebar absent: '+first);
 const rows=first.split(' rows=')[1]||'';
 check(['AirBlast','Agility2','Float2','SpiritStruck'].every(s=>rows.includes(s))&&!/stamina/i.test(rows),
   'incorrect board rows: '+rows);
 await playerCommand('b board');check((await sample()).includes('board=false'),'hide sidebar');
 await playerCommand('b board');check((await sample()).includes('board=true'),'restore sidebar');
 mark('commands, ability help, combo recipes, saved binds and sidebar toggle passed');
 const core=await start('AirBlast',()=>a.punch());
 check(core.charge>0,'unpaid AirBlast');
 await until(/PACKET_CHECK COOLDOWN AuditOne AirBlast ADDED/,8,core.base);
 await wait(450);
 check(messages.some(s=>s.includes('AirBlast')&&s.includes('started')),'missing AirBlast cast notice');
 const hud=[...bars,...a.state().bars];
 check(hud.some(bar=>/stamina/i.test(JSON.stringify(bar))),'missing stamina boss packet');
 // Only the AirStream recipe may punch through a maintained AirShield.
 a.slot(4);a.look(0,0);await wait(400);
 check((await sample()).includes('bind=AirShield'),'AirShield shortcut bind');
 const shield=await start('AirShield',()=>a.sneak(true));
 check(shield.after.includes('active=true'),'AirShield did not hold');
 a.slot(5);await wait(200);
 check((await sample()).includes('bind=AirSuction'),'AirSuction shortcut bind');
 const sequence=read().length;
 a.punch();await wait(220);
 a.slot(0);await wait(220);
 const stream=await start('AirStream',()=>a.punch());
 const during=read().slice(sequence);
 check(!/PACKET_CHECK START AuditOne (AirBlast|AirSuction) /.test(during),'ordinary cast leaked into AirStream');
 check(stream.after.includes('active=true') && stream.charge>0,'unpaid or missing AirStream');
 const owners=(await sample()).split(' active=')[1]?.split(' health=')[0]||'';
 check(owners.includes('AirStream')&&!owners.includes('AirShield'),'AirStream did not take over from shield');
 a.sneak(false);await wait(450);
 check(!(await sample()).includes('active=[AirStream'),'AirStream did not release');
 mark('AirStream reserved input, payment, takeover and release passed');

 // Exercise both stock finishers with real slots and punches. Let the previous
 // cooldown expire normally. Aim at a platform cell beyond vanilla click reach.
 for (const alternate of [false,true]) {
   await wait(alternate ? 4300 : 1600);
   a.slot(4);a.look(0,10);await wait(250);
   await start('AirShield',()=>a.sneak(true));
   a.sneak(false);await wait(180);
   a.slot(6);await wait(200);
   check((await sample()).includes('bind=Tornado'),'missing Tornado shortcut');
   const tornado=await start('Tornado',()=>a.sneak(true));
   check(tornado.after.includes('active=true'),'Tornado did not hold');
   if(alternate){a.slot(0);await wait(200)}
   const twister=await start('Twister',()=>a.punch());
   check(twister.charge>0 && twister.after.includes('active=true'),'Twister missing or unpaid');
   check(!read().slice(twister.base).includes('PACKET_CHECK START AuditOne AirBlast '),'AirBlast leaked into Twister');
   const running=(await sample()).split(' active=')[1]?.split(' health=')[0]||'';
   check(running.includes('Twister') && !running.includes('Tornado'),'Twister did not take over');
   a.sneak(false);await wait(230);
   mark('Twister via '+(alternate?'AirBlast':'Tornado')+' passed');
 }

 a.slot(1);a.look(0,-5);
 await wait(1800);
 check((await sample()).includes('bind=Agility2'),'Spirit slot unavailable');
 const dash=await start('Agility2',()=>a.punch());
 await until(/PACKET_CHECK COOLDOWN AuditOne Agility2Dash ADDED/,8,dash.base);
 check(dash.charge>0,'unpaid Agility2 dash');
 await playerCommand('b cooldown set AuditOne Agility2Dash 9s');
 await wait(1550);
 const denied=read().length;
 a.punch();await wait(650);
 check(!read().slice(denied).includes('PACKET_CHECK START AuditOne Agility2 '),'blocked dash started');
 check(messages.some(s=>s.includes('Dash on cooldown')),'specific dash recovery hint missing');
 const soar=await start('Agility2',()=>a.sneak(true));
 check(soar.after.includes('active=true'),'Soar not holding on sneak');
 a.sneak(false);
 await until(/PACKET_CHECK COOLDOWN AuditOne Agility2Soar ADDED/,12,soar.base);
 const timers=(await sample()).split(' rows=')[1]||'';
 check(timers.includes('Dash') && timers.includes('Soar'), 'independent cooldowns not shown on sidebar: '+timers);
 mark('separate spirit dash and soar controls and blocked cast passed');
 a.slot(2);await wait(750);
 check((await sample()).includes('bind=Float2'),'Float2 bind unavailable');
 const float=await start('Float2',()=>a.punch());
 check(float.after.includes('active=true'),'Float2 not active');
 a.sneak(true);await wait(300);a.sneak(false);
 await until(/PACKET_CHECK COOLDOWN AuditOne Float2 ADDED/,12,float.base);
 check(!(await sample()).includes('active=[Float2'),'Float2 did not cancel');
 cmd('minecraft:tp AuditOne 1.5 120 1.5 0 0');
 cmd('minecraft:tp AuditTwo 1.5 120 3.5 180 0');
 await wait(800);
 a.slot(3);a.move(0,0,0,true);b.move(0,0,0,true);a.lookAt(b.position.x,b.position.y+1,b.position.z);
 await wait(750);
 check((await sample()).includes('bind=SpiritStruck'),'SpiritStruck bind unavailable');
 const struck=await start('SpiritStruck',()=>{a.attack(b.entityId);a.punch()});
 check(read().slice(struck.base).includes('DAMAGE AuditOne AuditTwo ENTITY_ATTACK'),'missing actual melee contact');
 check(struck.after.includes('active=true'),'SpiritStruck failed to hold');
 mark('Float2, release and melee contact passed');
 console.log('PSH_PACKET_PASS');
}
