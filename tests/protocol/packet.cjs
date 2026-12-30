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
   const states=read().slice(base).split('\n').filter(l=>l.includes('PACKET_CHECK STATE AuditOne '));
   check(states.length===1,'Missing or ambiguous caster state');
   const fields=/STATE AuditOne slot=(\d+) bind=(\S*) stamina=\S+ board=(true|false) plant=(true|false) elements=(.*?) active=\[([^\]]*)\] health=\S+ pos=\S+ aim=(\S+) rows=(.*)/.exec(states[0]);
   check(fields,'Malformed caster state: '+states[0]);
   const [,slot,bind,board,plant,elements,active,aim,rows]=fields;
   const names=value=>value ? value.split(/,\s*/) : [];
   return {slot:Number(slot),bind,board:board==='true',plant:plant==='true',elements:names(elements),active:names(active),aim,rows};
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
 check(first.slot===1 && first.bind==='AirBlast' && first.elements.includes('Air') && first.elements.includes('Spirit'),'client element and bind commands: '+JSON.stringify(first));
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
 check(first.board,'ordinary sidebar absent: '+JSON.stringify(first));
 const rows=first.rows;
 check(['AirBlast','Agility2','Float2','SpiritStruck'].every(s=>rows.includes(s))&&!/stamina/i.test(rows),
   'incorrect board rows: '+rows);
 await playerCommand('b board');check((await sample()).board===false,'hide sidebar');
 await playerCommand('b board');check((await sample()).board===true,'restore sidebar');
 mark('commands, ability help, combo recipes, saved binds and sidebar toggle passed');
 // Same client frame. A stale head would send the gust south.
 const core=await start('AirBlast',()=>{a.look(-90,0);a.punch()});
 await until(/PACKET_CHECK TURN AirBlast east/,4,core.base);
 mark('AirBlast launched east on an immediate turn');
 check(core.charge>0,'unpaid AirBlast');
 await until(/PACKET_CHECK COOLDOWN AuditOne AirBlast ADDED/,8,core.base);
 await wait(450);
 check(messages.some(s=>s.includes('AirBlast')&&s.includes('started')),'missing AirBlast cast notice');
 const hud=[...bars,...a.state().bars];
 check(hud.some(bar=>/stamina/i.test(JSON.stringify(bar))),'missing stamina boss packet');
 // Only the AirStream recipe may punch through a maintained AirShield.
 a.slot(4);a.look(0,0);await wait(400);
 check((await sample()).bind==='AirShield','AirShield shortcut bind');
 const shield=await start('AirShield',()=>a.sneak(true));
 check(shield.after.includes('active=true'),'AirShield did not hold');
 a.slot(5);await wait(200);
 check((await sample()).bind==='AirSuction','AirSuction shortcut bind');
 const sequence=read().length;
 a.punch();await wait(220);
 a.slot(0);await wait(220);
 const stream=await start('AirStream',()=>a.punch());
 const during=read().slice(sequence);
 check(!/PACKET_CHECK START AuditOne (AirBlast|AirSuction) /.test(during),'ordinary cast leaked into AirStream');
 check(stream.after.includes('active=true') && stream.charge>0,'unpaid or missing AirStream');
 const owners=(await sample()).active;
 check(owners.includes('AirStream')&&!owners.includes('AirShield'),'AirStream did not take over from shield');
 a.sneak(false);await wait(450);
 check(!(await sample()).active.includes('AirStream'),'AirStream did not release');
 mark('AirStream reserved input, payment, takeover and release passed');

 // Exercise both stock finishers with real slots and punches. Let the previous
 // cooldown expire normally. Aim at a platform cell beyond vanilla click reach.
 for (const alternate of [false,true]) {
   await wait(alternate ? 4300 : 1600);
   a.slot(4);a.look(0,10);await wait(250);
   await start('AirShield',()=>a.sneak(true));
   a.sneak(false);await wait(180);
   a.slot(6);await wait(200);
   check((await sample()).bind==='Tornado','missing Tornado shortcut');
   const tornado=await start('Tornado',()=>a.sneak(true));
   check(tornado.after.includes('active=true'),'Tornado did not hold');
   if(alternate){a.slot(0);await wait(200)}
   const twister=await start('Twister',()=>a.punch());
   check(twister.charge>0 && twister.after.includes('active=true'),'Twister missing or unpaid');
   check(!read().slice(twister.base).includes('PACKET_CHECK START AuditOne AirBlast '),'AirBlast leaked into Twister');
   const running=(await sample()).active;
   check(running.includes('Twister') && !running.includes('Tornado'),'Twister did not take over');
   a.sneak(false);await wait(230);
   mark('Twister via '+(alternate?'AirBlast':'Tornado')+' passed');
 }

 a.slot(1);a.look(0,-5);
 await wait(1800);
 check((await sample()).bind==='Agility2','Spirit slot unavailable');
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
 const timers=(await sample()).rows;
 check(timers.includes('Dash') && timers.includes('Soar'), 'independent cooldowns not shown on sidebar: '+timers);
 mark('separate spirit dash and soar controls and blocked cast passed');
 a.slot(2);await wait(750);
 check((await sample()).bind==='Float2','Float2 bind unavailable');
 const float=await start('Float2',()=>a.punch());
 check(float.after.includes('active=true'),'Float2 not active');
 a.sneak(true);await wait(300);a.sneak(false);
 await until(/PACKET_CHECK COOLDOWN AuditOne Float2 ADDED/,12,float.base);
 check(!(await sample()).active.includes('Float2'),'Float2 did not cancel');
 cmd('minecraft:tp AuditOne 1.5 120 1.5 0 0');
 cmd('minecraft:tp AuditTwo 1.5 120 3.5 180 0');
 await wait(800);
 a.slot(3);a.move(0,0,0,true);b.move(0,0,0,true);a.lookAt(b.position.x,b.position.y+1,b.position.z);
 await wait(750);
 check((await sample()).bind==='SpiritStruck','SpiritStruck bind unavailable');
 const struck=await start('SpiritStruck',()=>{a.attack(b.entityId);a.punch()});
 check(read().slice(struck.base).includes('DAMAGE AuditOne AuditTwo ENTITY_ATTACK'),'missing actual melee contact');
 check(struck.after.includes('active=true'),'SpiritStruck failed to hold');
 mark('Float2, release and melee contact passed');
 // A fresh platform at the same elevation. Aim past mining reach so a client punch is a native air swing.
 cmd('minecraft:fill 8 119 -4 26 119 12 minecraft:stone');
 cmd('minecraft:fill 17 112 7 17 118 7 minecraft:dirt');
 cmd('minecraft:setblock 17 119 7 minecraft:grass_block');
 cmd('minecraft:setblock 17 120 7 minecraft:short_grass');
 cmd('minecraft:fill 23 119 0 26 119 3 minecraft:grass_block');
 cmd('minecraft:fill 8 119 0 11 119 3 minecraft:grass_block');
 cmd('minecraft:setblock 11 119 1 minecraft:dirt');
 cmd('minecraft:setblock 11 120 1 minecraft:short_grass');
 cmd('minecraft:tp AuditOne 17.5 120 1.5 0 0');
 cmd('minecraft:tp AuditTwo 24.5 120 9.5 180 0');
 await wait(750);
 a.move(0,0,0,true); b.move(0,0,0,true);
 for(const line of ['b add earth','b add water','b add chi','b bind RaiseEarth 8','b bind Torrent 9']) await playerCommand(line);
 for(const move of ['Torrent','OctopusForm']) {
   const from=messages.length;
   await playerCommand('b help '+move);
   check(messages.slice(from).some(line=>line.includes('Use water, one natural ice block, or 16 blocks of bent ice, placed ice or plants.')),
     'Missing natural ice and finite-source costs in /b help '+move);
 }
 await playerCommand('b help RapidPunch');
 check((await sample()).plant,'Stock Water grant did not include plant access');
 check(messages.some(line=>line.includes('hit counter')),'Missing RapidPunch feedback help');
 a.slot(7); a.lookAt(17.5,120.32,7.5); await wait(300);
 const column=await start('RaiseEarth',()=>a.punch());
 await until(/PACKET_CHECK FORMED RaiseEarth/,6,column.base);
 mark('RaiseEarth lifted grass-covered soil eight blocks');
 for (const [move,x,y,source,cost,path] of [
   ['Torrent',23.5,120,'GRASS_BLOCK@23,119,1',36,[22,21]],
   ['OctopusForm',11.5,120.3,'SHORT_GRASS@11,120,1',24,[12,13]]
 ]) {
   if (move==='OctopusForm') await playerCommand('b bind OctopusForm 9');
   a.slot(8); a.lookAt(x,y,1.5); await wait(300);
   check((await sample()).bind===move,move+' unavailable in slot 9');
   const pull=await start(move,()=>a.punch());
   check(pull.after.includes('active=true'),move+' lost its plant selection');
   check(read().slice(pull.base).includes('PACKET_CHECK SELECTED '+move+' '+source),move+' missed '+source);
   // Only watch air between the plant and the rim, excluding the ring and its eventual throw.
   const cells=new Set();
   const observe=block=>{
     if (path.includes(block.x) && block.z===1 && block.y>=120 && block.y<=121 && block.state!==0) cells.add(block.x);
   };
   a.on('block',observe);
   const gathering=read().length;
   a.sneak(true);
   await until(new RegExp('PACKET_CHECK ARRIVED '+move+' '),5,gathering);
   await until(new RegExp('PACKET_CHECK FORMED '+move),8,gathering);
   a.off('block',observe);
   const trace=read().slice(pull.base);
   const arrival=trace.split('\n').find(line=>line.includes('PACKET_CHECK ARRIVED '+move+' '));
   check(!trace.includes('PACKET_CHECK EARLY '+move),move+' started or paid before arrival');
   check(trace.includes('PACKET_CHECK MOVING '+move+' water=') && [...cells].join()===path.join(),
     move+' missing travelling water updates, received '+[...cells]);
   check(Number(/ticks=(\d+)/.exec(arrival)?.[1])>=5 && arrival.includes('plants=16 extracted=true')
      && Math.abs(Number(/debit=(\S+)/.exec(arrival)?.[1])-cost)<1e-6,move+' incorrect draw '+arrival);
   if (move==='Torrent') { a.punch(); await wait(220); }
   a.sneak(false); await wait(480);
   mark(move+' formed from '+source+' via punch and sneak, travelled through '+[...cells]+' and paid '+cost+' on arrival');
 }
 // The second sneak looks away from water. A ready punch can also draw without sneaking.
 await playerCommand('b bind WaterManipulation 9');
 await playerCommand('b help WaterManipulation');
 check(messages.some(line=>line.includes('steers all your flying streams')), 'Missing steering help');
 cmd('minecraft:setblock 20 119 6 minecraft:water');
 // Intersect the exposed surface. A ray toward the middle clips the nearer stone lip at z=5.
 a.slot(8); a.lookAt(20.5,119.94,6.5); await wait(350);
 const waterState=await sample();
 check(waterState.bind==='WaterManipulation', 'WaterManipulation missing');
 check(waterState.aim==='WATER@20,119,6','Water aim did not reach the surface '+waterState.aim);
 const wm=read().length;
 a.sneak(true);
 await until(/PACKET_CHECK WATER initial/,5,wm);
 a.sneak(false); a.look(180,-3); await wait(130);
 a.punch(); await wait(120);
 a.sneak(true);
 await until(/PACKET_CHECK WATER recalled/,4,wm);
 a.sneak(false); await wait(475);
 const second=read().length;
 a.punch();
 // Keep the IDs of both northbound shots. A newly drawn head must not stand in
 // for one of them when the observer later sees two eastbound streams.
 await until(/PACKET_CHECK WATER pair(?:[\s\S]*?PACKET_CHECK WATER trace .* setup=false){2}/,4,second);
 const waterStarts=/PACKET_CHECK START AuditOne WaterManipulation /g;
 const waterCharges=/PACKET_CHECK COOLDOWN AuditOne WaterManipulation ADDED /g;
 const paidShots=(log,n)=>(log.match(waterStarts)||[]).length===n && (log.match(waterCharges)||[]).length===n;
 const heads=(log,heading)=>new Set([...log.matchAll(/PACKET_CHECK WATER trace .*?head=(\d+) .*?dir=([^,]+),[^,]+,(\S+) setup=false/g)]
   .filter(([,,x,z])=>heading(Number(x),Number(z))).map(match=>match[1]));
 const pairLog=read().slice(wm);
 const north=heads(pairLog,(x,z)=>z<-.7);
 check(paidShots(pairLog,2) && north.size===2,'WaterManipulation expected exactly two paid northbound shots before the turn');
 const turn=read().length;
 a.look(-90,-3); a.punch();
 await until(/PACKET_CHECK WATER redirect/,4,turn);
 const east=heads(read().slice(turn),x=>x>.6);
 check([...north].every(id=>east.has(id)),'WaterManipulation failed to redirect both original streams');
 mark('WaterManipulation reused one source during cooldown and redirected both original streams on an immediate turn');
 // Recovery is measured in wall time. It can expire between the pair marker
 // and the turn packet, in which case that punch must fire the next shot too.
 const recovered=/PACKET_CHECK COOLDOWN AuditOne WaterManipulation REMOVED /;
 const onTurn=read().slice(turn).includes('PACKET_CHECK START AuditOne WaterManipulation ');
 if(!onTurn){
   const secondCharge=wm+pairLog.lastIndexOf('PACKET_CHECK COOLDOWN AuditOne WaterManipulation ADDED ');
   const input=read().indexOf('PACKET_CHECK WATER input ',turn);
   check(input>=turn && !recovered.test(read().slice(secondCharge,input)),
     'WaterManipulation ready turn did not draw a third shot');
   await until(recovered,4,secondCharge);
   a.punch();
 }
 await until(/PACKET_CHECK AFTER AuditOne WaterManipulation at [\d.]+ active=true/,4,turn);
 const third=read().slice(turn);
 const before=Number(/PACKET_CHECK START AuditOne WaterManipulation \S+ at ([\d.]+)/.exec(third)?.[1]);
 const after=Number(/PACKET_CHECK AFTER AuditOne WaterManipulation at ([\d.]+)/.exec(third)?.[1]);
 check(paidShots(read().slice(wm),3) && before-after===16,'WaterManipulation expected one fresh 16-point shot after recovery');
 mark('WaterManipulation paid for exactly one new shot '+(onTurn?'on the ready turn':'after a steering-only turn'));
 await playerCommand('b bind RapidPunch 8');
 cmd('minecraft:tp AuditTwo 17.5 120 3.5 180 0');
 await wait(700);
 a.slot(7); a.move(0,0,0,true); b.move(0,0,0,true);
 a.lookAt(b.position.x,b.position.y+1,b.position.z);
 await wait(450);
 check((await sample()).bind==='RapidPunch','RapidPunch unavailable in slot 8');
 const health=[b.health], rapidStart=messages.length;
 check(health[0]===20,'RapidPunch target must start at full health');
 const record=value=>{if(health.at(-1)!==value)health.push(value)};
 b.on('health',record);
 const rapid=await start('RapidPunch',()=>{a.attack(b.entityId);a.punch()});
 const limit=Date.now()+3500;
 while(Date.now()<limit && (!messages.slice(rapidStart).includes('RapidPunch · 4/4 hits') || health.length<5)) await wait(25);
 // Observe at least another half-second. Regeneration is harmless, another debit is not.
 await wait(550);
 check(!(await sample()).active.includes('RapidPunch'),'RapidPunch remained active after its last hit');
 b.off('health',record);
 const counters=messages.slice(rapidStart).filter(line=>/^RapidPunch · \d+\/4 hits$/.test(line));
 mark('RapidPunch health='+health.join(',')+' counters='+counters.length);
 check(rapid.charge===80 && counters.length===4 && counters.every((s,i)=>s==='RapidPunch · '+(i+1)+'/4 hits'),'RapidPunch charge or hit order '+counters.join(', '));
 check(health.length>=5 && health.slice(1,5).every((value,i)=>value===health[0]-2*(i+1))
  && health.slice(5).every((value,i)=>value>=health[4+i]),
  'Expected four separate 2-point PvP hits '+health.join(','));
 console.log('PSH_PACKET_PASS');
}
