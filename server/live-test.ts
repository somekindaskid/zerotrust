import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,rm,readFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createHash,randomBytes} from 'node:crypto';
import {createBackupServer} from './server.ts';
import {createLiveControl} from './live-control.ts';

test('live native controls: enrolment, stats, quotas, revocation and deletion without stopping other devices',async()=>{
 const root=await mkdtemp(join(tmpdir(),'zt-live-'));const devices:Record<string,string>={};const quotas:Record<string,number>={};
 const server=await createBackupServer(join(root,'objects'),devices,128*1048576,undefined,quotas);
 const control=createLiveControl(root,devices,quotas,server,128*1048576,'http://127.0.0.1:8787');
 await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));
 try{
  const enrolled=await control.send({action:'add',endpoint:'http://127.0.0.1:8787'});assert.equal(enrolled.event,'enrolled');assert.equal(Object.keys(devices).length,1);
  const a=Object.keys(devices)[0],b=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');devices[b]=createHash('sha256').update(token).digest('hex');
  const address=server.address();assert.ok(address&&typeof address!=='string');const base='http://127.0.0.1:'+address.port+'/v1/devices/';
  const headers={Authorization:'Bearer '+token,'Content-Type':'application/octet-stream'};
  const blob=Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]);const id=randomBytes(16).toString('hex');
  assert.equal((await fetch(base+b+'/objects/'+id,{method:'PUT',headers,body:blob})).status,201);
  await control.send({action:'device-settings',device:b,label:'Test phone',mib:9});assert.equal(quotas[b],9*1048576);
  const stats=await control.send({action:'stats'});assert.equal(stats.event,'devices');
  assert.ok(JSON.stringify(stats).includes('lastSeen'));assert.ok(!JSON.stringify(stats).includes(token));
  await assert.rejects(control.send({action:'delete-device',device:b,confirm:'wrong'}));assert.ok(devices[b]);
  await control.send({action:'revoke',device:b});assert.equal((await fetch(base+b+'/objects',{headers})).status,401);
  assert.deepEqual(await readFile(join(root,'objects',b,id)),blob);
  await control.send({action:'delete-device',device:b,confirm:b});await assert.rejects(readFile(join(root,'objects',b,id)),{code:'ENOENT'});assert.ok(devices[a]);
  assert.ok(!Object.hasOwn(server.deviceActivity(),b));
  assert.ok(!Object.hasOwn(quotas,b));
  assert.ok(!JSON.stringify(await control.send({action:'stats'})).includes(b));
  assert.ok(!Object.hasOwn(JSON.parse(await readFile(join(root,'device-settings.json'),'utf8')),b));
  // Metadata-only revoked enrolment must also be deletable (it may never have uploaded).
  await control.send({action:'revoke',device:a});
  await control.send({action:'delete-device',device:a,confirm:a});
  assert.ok(!JSON.stringify(await control.send({action:'stats'})).includes(a));
  assert.ok(server.listening);
 }finally{await control.drain();await new Promise<void>(ok=>server.close(()=>ok()));await rm(root,{recursive:true,force:true});}
});

test('device maintenance drains admitted work and blocks new admission',async()=>{
 const root=await mkdtemp(join(tmpdir(),'zt-drain-'));const device=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
 const server=await createBackupServer(root,{[device]:createHash('sha256').update(token).digest('hex')});
 await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));
 try{
  const address=server.address();assert.ok(address&&typeof address!=='string');const url='http://127.0.0.1:'+address.port+'/v1/devices/'+device+'/objects';
  let release!:()=>void;let entered!:()=>void;const started=new Promise<void>(ok=>entered=ok);
  const maintenance=server.withDevicePaused(device,async()=>{entered();await new Promise<void>(ok=>release=ok);});await started;
  assert.equal((await fetch(url,{headers:{Authorization:'Bearer '+token}})).status,423);
  release();await maintenance;assert.equal((await fetch(url,{headers:{Authorization:'Bearer '+token}})).status,200);
 }finally{await new Promise<void>(ok=>server.close(()=>ok()));await rm(root,{recursive:true,force:true});}
});
