import {test} from 'node:test';
import assert from 'node:assert/strict';
import {execFileSync} from 'node:child_process';
import {mkdtemp,writeFile,readFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {request} from 'node:https';
import {randomBytes,createHash} from 'node:crypto';
import {loadHttpsConfig} from './https-config.ts';
import {createBackupServer} from './server.ts';

test('TLS identity/configuration fail closed; verified HTTPS storage and authorization', async () => {
  const root=await mkdtemp(join(tmpdir(),'zt-tls-'));
  const file=join(root,'https.json');
  try {
    // Ephemeral synthetic material, never committed or printed. OpenSSL is test tooling only.
    execFileSync('openssl',['req','-x509','-newkey','rsa:2048','-nodes','-keyout',join(root,'test.key'),'-out',join(root,'test.pem'),'-days','1','-subj','/CN=synthetic-test','-addext','subjectAltName=IP:127.0.0.1'],{stdio:'ignore'});
    const config={host:'127.0.0.1',port:9443,identity:'127.0.0.1',certFile:'test.pem',keyFile:'test.key'};
    for (const change of [{identity:'192.0.2.1'},{host:'example.com'},{port:8788},{identity:'bad/path'},{extra:true},{certFile:'absent.pem'}]) {
      await writeFile(file,JSON.stringify({...config,...change}));
      await assert.rejects(loadHttpsConfig(file));
    }
    await writeFile(file,JSON.stringify(config));
    const options=await loadHttpsConfig(file);
    execFileSync('openssl',['genpkey','-algorithm','RSA','-pkeyopt','rsa_keygen_bits:2048','-out',join(root,'other.key')],{stdio:'ignore'});
    await writeFile(file,JSON.stringify({...config,keyFile:'other.key'}));
    await assert.rejects(loadHttpsConfig(file));
    await writeFile(file,JSON.stringify(config));
    const device=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url'),id=randomBytes(16).toString('hex');
    const server=await createBackupServer(join(root,'objects'),{[device]:createHash('sha256').update(token).digest('hex')},undefined,options.tls);
    await new Promise<void>(ok=>server.listen(0,'127.0.0.1',ok));
    try {
      const address=server.address(); assert.ok(address && typeof address!=='string');
      const port=address.port;
      const ca=await readFile(join(root,'test.pem'));
      function call(path:string,method='GET',body?:Buffer,authorized=true,trusted=true):Promise<{code:number;body:Buffer}> {
        return new Promise((ok,fail)=>{
          const req=request({hostname:'127.0.0.1',port,path,method,ca:trusted?ca:undefined,rejectUnauthorized:true,
            headers:{...(authorized?{Authorization:'Bearer '+token}:{}),...(body?{'Content-Type':'application/octet-stream','Content-Length':body.length}:{})}},res=>{
            const chunks:Buffer[]=[];res.on('data',x=>chunks.push(x));res.on('end',()=>ok({code:res.statusCode!,body:Buffer.concat(chunks)}));
          });req.on('error',fail);req.end(body);
        });
      }
      const path='/v1/devices/'+device+'/objects/'+id;
      await assert.rejects(call(path,'GET',undefined,true,false));
      assert.equal((await call(path,'GET',undefined,false)).code,401);
      const bytes=Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]);
      assert.equal((await call(path,'PUT',bytes)).code,201);
      assert.deepEqual((await call(path)).body,bytes);
      assert.equal((await call('/')).code,404);
      assert.equal((await call('/admin')).code,404);
    } finally {await new Promise<void>(ok=>server.close(()=>ok()));}
  } finally {await rm(root,{recursive:true,force:true});}
});
