import {test} from 'node:test';
import {spawn} from 'node:child_process';
import {fileURLToPath} from 'node:url';
import assert from 'node:assert/strict';
import {mkdtemp, rm, readFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomBytes, createHash} from 'node:crypto';
import {createBackupServer} from './server.ts';
import {storageStats} from './admin.ts';
import {mkdir,writeFile} from 'node:fs/promises';
import {pairingPayload,pairingMatrix,normalizePairingEndpoint} from './pairing.ts';
import {acquireOperatorLock,inspectOperatorLock,recoverOperatorLock} from './operator-lock.ts';
test('opaque catalogue: conditional writes, read-back, isolation and persistence',async()=>{
 const root=await mkdtemp(join(tmpdir(),'zt-catalogue-'));const id=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
 const server=await createBackupServer(root,{[id]:createHash('sha256').update(token).digest('hex')});
 await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));
 try{
  const address=server.address();assert.ok(address&&typeof address!=='string');const url='http://127.0.0.1:'+address.port+'/v1/devices/'+id+'/catalogue';
  const headers={Authorization:'Bearer '+token,'Content-Type':'application/octet-stream'};
  const blob=Buffer.concat([Buffer.from('ZTC1'+randomBytes(16).toString('hex')),Buffer.from('ZT01'),randomBytes(64)]);
  assert.equal((await fetch(url)).status,401);assert.equal((await fetch(url,{headers})).status,404);
  assert.equal((await fetch(url,{method:'PUT',headers,body:blob})).status,409);
  assert.equal((await fetch(url,{method:'PUT',headers:{...headers,'If-None-Match':'*'},body:blob})).status,200);
  const response=await fetch(url,{headers});assert.deepEqual(Buffer.from(await response.arrayBuffer()),blob);
  const version=response.headers.get('etag')!;const next=Buffer.concat([blob.subarray(0,40),randomBytes(64)]);
  assert.equal((await fetch(url,{method:'PUT',headers:{...headers,'If-None-Match':'*'},body:next})).status,409);
  assert.equal((await fetch(url,{method:'PUT',headers:{...headers,'If-Match':version},body:next})).status,200);
  assert.deepEqual(await readFile(join(root,id,'catalogue')),next);
 }finally{await new Promise<void>(ok=>server.close(()=>ok()));await rm(root,{recursive:true,force:true});}
});
test('authenticated ciphertext storage, isolation, retry, delete', async () => {
  const root = await mkdtemp(join(tmpdir(),'zt-'));
  const a = randomBytes(16).toString('hex'), b = randomBytes(16).toString('hex');
  const token = randomBytes(32).toString('base64url');
  const hash = createHash('sha256').update(token).digest('hex');
  const server = await createBackupServer(root,{[a]:hash});
  await new Promise<void>(resolve => server.listen(0,'127.0.0.1',resolve));
  try {
    const address = server.address(); assert.ok(address && typeof address !== 'string');
    const base = 'http://127.0.0.1:'+address.port+'/v1/devices/';
    const id = randomBytes(16).toString('hex'); const url = base+a+'/objects/'+id;
    const headers = {Authorization:'Bearer '+token, 'Content-Type':'application/octet-stream'};
    const data = Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]);
    assert.equal((await fetch(url)).status,401);
    assert.equal((await fetch(base+b+'/objects/'+id,{headers})).status,401);
    assert.equal((await fetch(url,{method:'PUT',headers,body:Buffer.alloc(36)})).status,400);
    assert.equal((await fetch(url,{method:'PUT',headers,body:data})).status,201);
    assert.equal((await fetch(url,{method:'PUT',headers,body:data})).status,200);
    assert.equal((await fetch(url,{method:'PUT',headers,body:Buffer.concat([Buffer.from('ZT01'),randomBytes(64)])})).status,409);
    assert.deepEqual(await readFile(join(root,a,id)),data);
    assert.deepEqual(Buffer.from(await (await fetch(url,{headers})).arrayBuffer()),data);
    assert.deepEqual(await (await fetch(base+a+'/objects',{headers})).json(),{objects:[id],files:[]});
    assert.equal((await fetch(url,{method:'DELETE',headers})).status,200);
    assert.equal((await fetch(url,{headers})).status,404);
  } finally {await new Promise<void>(resolve=>server.close(()=>resolve())); await rm(root,{recursive:true,force:true});}
});

test('chunk staging, idempotency, publication, restart, isolation and cleanup', async()=>{
  const root=await mkdtemp(join(tmpdir(),'zt-chunks-'));
  const device=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
  const devices={[device]:createHash('sha256').update(token).digest('hex')};
  let server=await createBackupServer(root,devices);
  async function listen(){await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));const addr=server.address();assert.ok(addr&&typeof addr!=='string');return 'http://127.0.0.1:'+addr.port+'/v1/devices/'+device;}
  async function close(){await new Promise<void>(ok=>server.close(()=>ok()));}
  const headers={Authorization:'Bearer '+token,'Content-Type':'application/octet-stream'};
  const file=randomBytes(16).toString('hex'),part=randomBytes(16).toString('hex');
  const blob=Buffer.concat([Buffer.from('ZT01'),randomBytes(4*1024*1024)]);
  const manifest=Buffer.concat([Buffer.from('ZTF1'),randomBytes(64)]);
  try {
    let base=await listen();let path=base+'/files/'+file;
    assert.equal((await fetch(path+'/'+part,{method:'PUT',body:blob,headers:{'Content-Type':'application/octet-stream'}})).status,401);
    assert.equal((await fetch(path+'/'+part,{method:'PUT',body:blob,headers})).status,201);
    assert.equal((await fetch(path+'/'+part,{method:'PUT',body:blob,headers})).status,200);
    assert.equal((await fetch(path+'/'+part,{method:'PUT',body:Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]),headers})).status,409);
    assert.deepEqual(await(await fetch(base+'/objects',{headers})).json(),{objects:[],files:[]});
    assert.deepEqual(Buffer.from(await(await fetch(path+'/'+part,{headers})).arrayBuffer()),blob);
    await close();server=await createBackupServer(root,devices);base=await listen();path=base+'/files/'+file;
    assert.equal((await fetch(path+'/manifest',{method:'PUT',body:manifest,headers})).status,201);
    assert.deepEqual(await(await fetch(base+'/objects',{headers})).json(),{objects:[],files:[file]});
    assert.equal((await fetch(path+'/manifest',{method:'PUT',body:manifest,headers})).status,200);
    assert.equal((await fetch(path+'/'+randomBytes(16).toString('hex'),{method:'PUT',body:blob,headers})).status,409);
    assert.equal((await fetch(path,{method:'DELETE',headers})).status,200);
    assert.deepEqual(await(await fetch(base+'/objects',{headers})).json(),{objects:[],files:[]});
  }finally{if(server.listening)await close();await rm(root,{recursive:true,force:true});}
});

test('quota, persistence, concurrent retries and two enrolled device isolation', async () => {
  const root = await mkdtemp(join(tmpdir(),'zt-reliability-'));
  const a = randomBytes(16).toString('hex'), b = randomBytes(16).toString('hex');
  const ta = randomBytes(32).toString('base64url'), tb = randomBytes(32).toString('base64url');
  const hash = (token: string) => createHash('sha256').update(token).digest('hex');
  const devices = {[a]:hash(ta),[b]:hash(tb)};
  const headers = (token: string) => ({Authorization:'Bearer '+token,'Content-Type':'application/octet-stream'});
  const quota = 8 * 1024 * 1024 + 8192;
  const data = Buffer.concat([Buffer.from('ZT01'), Buffer.alloc(quota-4,17)]);
  const other = Buffer.concat([Buffer.from('ZT01'), Buffer.alloc(64,23)]);
  const id = randomBytes(16).toString('hex'), next = randomBytes(16).toString('hex');
  let server = await createBackupServer(root,devices,quota);
  async function listen() {
    await new Promise<void>(resolve => server.listen(0,'127.0.0.1',resolve));
    const addr = server.address(); assert.ok(addr && typeof addr !== 'string');
    return 'http://127.0.0.1:'+addr.port+'/v1/devices/';
  }
  async function close() {
    await new Promise<void>((resolve,reject) => server.close(err=>err?reject(err):resolve()));
  }
  try {
    let base = await listen();
    let url = base+a+'/objects/'+id;
    const upload = () => fetch(url,{method:'PUT',headers:headers(ta),body:data});
    const responses = await Promise.all([upload(),upload()]);
    assert.deepEqual(responses.map(r=>r.status).sort(),[200,201]);
    assert.equal((await fetch(base+a+'/objects/'+next,{method:'PUT',headers:headers(ta),body:other})).status,507);
    assert.equal((await fetch(url,{headers:headers(tb)})).status,401);
    assert.equal((await fetch(base+b+'/objects/'+id,{headers:headers(tb)})).status,404);
    assert.equal((await fetch(base+b+'/objects/'+id,{method:'PUT',headers:headers(tb),body:other})).status,201);
    await close();
    server = await createBackupServer(root,devices,quota);
    base = await listen(); url = base+a+'/objects/'+id;
    assert.deepEqual(Buffer.from(await (await fetch(url,{headers:headers(ta)})).arrayBuffer()),data);
    assert.deepEqual(Buffer.from(await (await fetch(base+b+'/objects/'+id,{headers:headers(tb)})).arrayBuffer()),other);
    assert.equal((await fetch(url,{method:'DELETE',headers:headers(ta)})).status,200);
    assert.equal((await fetch(base+a+'/objects/'+next,{method:'PUT',headers:headers(ta),body:other})).status,201);
  } finally {
    if(server.listening) await close();
    await rm(root,{recursive:true,force:true});
  }
});

test('native storage metadata counts ciphertext without reading content or token hashes', async () => {
  const root=await mkdtemp(join(tmpdir(),'zt-admin-'));
  const id=randomBytes(16).toString('hex'), object=randomBytes(16).toString('hex');
  const password=randomBytes(32).toString('base64url'), hash=randomBytes(32).toString('hex');
  const synthetic=Buffer.from('ZT01-private-test-fixture');
  await mkdir(join(root,id));await writeFile(join(root,id,object),synthetic);
  try {
    const rows=await storageStats(root,{[id]:hash});
    assert.deepEqual(rows,[{device:id,objects:1,bytes:synthetic.length}]);
    for(const secret of [password,hash,object,synthetic.toString()])assert.ok(!JSON.stringify(rows).includes(secret));
  } finally {
    await rm(root,{recursive:true,force:true});
  }
});

test('GUI-managed local server stops gracefully and releases operator lock', {timeout:45000}, async () => {
  const root=await mkdtemp(join(tmpdir(),'zt-gui-'));
  const device=randomBytes(16).toString('hex');
  await writeFile(join(root,'devices.json'),JSON.stringify({[device]:randomBytes(32).toString('hex')}));
  const child=spawn(process.execPath,['--experimental-strip-types',fileURLToPath(new URL('./cli.ts',import.meta.url)),'start','--gui'],{
    env:{...process.env,ZT_DATA_DIR:root,ZT_HTTPS_CONFIG:''},stdio:['pipe','pipe','pipe'],windowsHide:true
  });
  const closed=new Promise<number|null>((resolve,reject)=>{child.once('close',resolve);child.once('error',reject);});
  let output='',errors='';
  child.stdout.setEncoding('utf8');child.stderr.setEncoding('utf8');
  child.stdout.on('data',chunk=>{output+=chunk;});
  child.stderr.on('data',chunk=>{errors+=chunk;});
  try {
    const deadline=Date.now()+20000;
    while(!output.split('\n').slice(0,-1).some(line=>line.startsWith('{') && JSON.parse(line).event==='ready')) {
      if(child.exitCode!==null || Date.now()>deadline) throw new Error('Local GUI server did not start');
      await new Promise(resolve=>setTimeout(resolve,50));
    }
    assert.equal((await fetch('http://127.0.0.1:8787/v1/devices/'+device+'/objects')).status,401);
    child.stdin.write('stop\n');
    assert.equal(await closed,0);
    await assert.rejects(readFile(join(root,'operator.lock')),{code:'ENOENT'});
  } finally {
    if(child.exitCode===null) {child.stdin.end();child.kill();await closed.catch(()=>{});}
    await rm(root,{recursive:true,force:true});
  }
});

test('pairing transfer is bounded, endpoint-validated and QR-encoded locally', async () => {
  const device=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
  const payload=pairingPayload('https://BACKUP.example.com:443/',device,token);
  assert.deepEqual(payload.split('\n'),['zerotrust-pair-v1','https://backup.example.com',device,token]);
  const qr=await pairingMatrix(payload);
  assert.ok(qr.size>=21 && qr.size<=177);
  assert.equal(qr.data.length,qr.size*qr.size);
  assert.ok(qr.data.every(x=>x===0 || x===1));
  for(const endpoint of ['http://192.168.1.1','https://user@example.com','https://example.com/path','https://example.com?token=x','https://example.com#fragment','https://example.com\n']) assert.throws(()=>normalizePairingEndpoint(endpoint));
  assert.throws(()=>pairingPayload('https://example.com','../bad',token));
});

test('GUI enrolment returns QR only over private process output, persists hash and revokes', {timeout:30000}, async () => {
  const root=await mkdtemp(join(tmpdir(),'zt-qr-'));
  async function command(args:string[],endpoint='https://backup.example.com',extra:Record<string,string>={}) {
    const child=spawn(process.execPath,['--experimental-strip-types',fileURLToPath(new URL('./cli.ts',import.meta.url)),...args],{
      env:{...process.env,ZT_DATA_DIR:root,ZT_PAIR_ENDPOINT:endpoint,...extra},stdio:['ignore','pipe','pipe']
    });
    let output=''; child.stdout.setEncoding('utf8');child.stdout.on('data',x=>output+=x);child.stderr.resume();
    const code=await new Promise<number|null>((ok,fail)=>{child.once('close',ok);child.once('error',fail);});
    return {code,output};
  }
  try {
    assert.equal((await command(['add','--gui'],'http://untrusted.example.com')).code,1);
    await assert.rejects(readFile(join(root,'devices.json')),{code:'ENOENT'});
    const result=await command(['add','--gui']); assert.equal(result.code,0);
    const event=JSON.parse(result.output);
    assert.equal(event.event,'enrolled');assert.equal(event.endpoint,'https://backup.example.com');
    assert.ok(!('token' in event));assert.ok(event.qr.data.length===event.qr.size**2);
    const devices=JSON.parse(await readFile(join(root,'devices.json'),'utf8'));
    assert.match(devices[event.device],/^[a-f0-9]{64}$/);
    assert.equal((await command(['device-settings',event.device,'1024'],'https://backup.example.com',{ZT_DEVICE_LABEL:'Synthetic phone'})).code,0);
    const listed=JSON.parse((await command(['stats','--gui'])).output);
    assert.equal(listed.devices[0].label,'Synthetic phone');assert.equal(listed.devices[0].quota,1073741824);
    assert.equal((await command(['delete-device',event.device])).code,1);
    assert.equal((await command(['revoke',event.device])).code,0);
    assert.deepEqual(JSON.parse(await readFile(join(root,'devices.json'),'utf8')),{});
    assert.equal((await command(['quota','0'])).code,1);
    assert.equal((await command(['quota','64'])).code,0);
    const stats=await command(['stats','--gui']);
    assert.equal(stats.code,0);
    assert.equal(JSON.parse(stats.output).devices[0].enrolled,false);
    assert.equal(JSON.parse(stats.output).quota,64*1048576);
    assert.deepEqual(JSON.parse(await readFile(join(root,'quota.json'),'utf8')),{bytes:64*1048576});
    assert.equal((await command(['delete-device',event.device],'https://backup.example.com',{ZT_DELETE_CONFIRM:event.device})).code,0);
    assert.deepEqual(JSON.parse((await command(['stats','--gui'])).output).devices,[]);
    assert.deepEqual(JSON.parse(await readFile(join(root,'device-settings.json'),'utf8')),{});
  } finally {await rm(root,{recursive:true,force:true});}
});

test('operator lock: active and malformed owners refused, absent owner inspectable',async()=>{
 const root=await mkdtemp(join(tmpdir(),'zt-lock-'));const path=join(root,'operator.lock');
 try{
  assert.equal((await inspectOperatorLock(path)).state,'absent');
  await acquireOperatorLock(path);assert.equal((await inspectOperatorLock(path)).state,'active');
  await assert.rejects(recoverOperatorLock(path));
  await writeFile(path,'not-a-process');assert.equal((await inspectOperatorLock(path)).state,'unknown');await assert.rejects(recoverOperatorLock(path));
  const child=spawn(process.execPath,['-e','process.exit(0)'],{stdio:'ignore'});
  const deadPid=child.pid!;await new Promise<void>(ok=>child.once('close',()=>ok()));
  await writeFile(path,String(deadPid));assert.equal((await inspectOperatorLock(path)).state,'stale');await recoverOperatorLock(path);assert.equal((await inspectOperatorLock(path)).state,'absent');
 }finally{await rm(root,{recursive:true,force:true});}
});

test('per-device quota overrides isolate limits without changing default namespace quota',async()=>{
 const root=await mkdtemp(join(tmpdir(),'zt-per-device-'));
 const a=randomBytes(16).toString('hex'),b=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
 const hash=createHash('sha256').update(token).digest('hex');
 const server=await createBackupServer(root,{[a]:hash,[b]:hash},128*1048576,undefined,{[a]:40});
 await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));
 try{const address=server.address();assert.ok(address&&typeof address!=='string');const headers={Authorization:'Bearer '+token,'Content-Type':'application/octet-stream'};const blob=Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]);
  const upload=(id:string)=>fetch('http://127.0.0.1:'+address.port+'/v1/devices/'+id+'/objects/'+randomBytes(16).toString('hex'),{method:'PUT',headers,body:blob});
  assert.equal((await upload(a)).status,507);assert.equal((await upload(b)).status,201);
 }finally{await new Promise<void>(ok=>server.close(()=>ok()));await rm(root,{recursive:true,force:true});}
});
