'use strict';
const fs=require('node:fs'),path=require('node:path');
module.exports=async({home,cmd,until,read,wait,check})=>{
 const config=path.join(home,'plugins','ProjectSevenHavens','config.yml');
 const original=fs.readFileSync(config);
 const invalid=Buffer.from('Stamina: [unclosed\n','utf8');
 const start=read().length;
 fs.writeFileSync(config,invalid);
 try{
  cmd('b reload');
  await until(/Cannot load config.yml/,18,start);
  await wait(500);
  check(fs.readFileSync(config).equals(invalid),'malformed YAML was changed');
  check(!/Reload complete|Disabling ProjectSevenHavens/.test(read().slice(start)),'malformed reload reported success or disabled PSH');
 }finally{
  fs.writeFileSync(config,original);
 }
 let base=read().length;
 cmd('b reload');
 await until(/Reload complete/,35,base);
 await wait(500);
 check(!/Could not pass|Error occurred|Disabling ProjectSevenHavens|Exception:/.test(read().slice(base)),'valid recovery failed');
 console.log('PSH_CONFIG_PASS');
}
