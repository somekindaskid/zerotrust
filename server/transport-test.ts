import {spawn} from 'node:child_process';
import {randomBytes, createHash} from 'node:crypto';
import {mkdtemp, readdir, readFile, rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import assert from 'node:assert/strict';
import {createBackupServer} from './server.ts';

// Run with a freshly compiled TransportTest.jar; all credentials and data are synthetic.
const jar = process.argv[2];
if (!jar) throw new Error('Provide the transport test JAR path');
const root = await mkdtemp(join(tmpdir(),'zt-jvm-'));
const device = randomBytes(16).toString('hex'), token = randomBytes(32).toString('base64url');
const devices = {[device]:createHash('sha256').update(token).digest('hex')};
const server = await createBackupServer(root,devices);
let child: ReturnType<typeof spawn> | undefined;
try {
  await new Promise<void>((ok,fail)=>{server.once('error',fail);server.listen(8787,'127.0.0.1',ok);});
  child = spawn('java',['-jar',jar,'integration'],{
    env:{...process.env,ZT_TEST_DEVICE:device,ZT_TEST_TOKEN:token},stdio:['pipe','pipe','pipe']
  });
  const done = new Promise<number|null>((ok,fail)=>{child!.once('close',ok);child!.once('error',fail);});
  let verified = false;
  let output = '';
  child.stdout!.setEncoding('utf8');
  child.stdout!.on('data',async chunk=>{
    output += chunk;
    if (!verified && output.includes('VERIFIED\n')) {
      verified = true;
      delete devices[device];
      child!.stdin!.write('revoked\n');
    }
  });
  // Keep subprocess diagnostics private; no credentials or content are reported on failure.
  child.stderr!.resume();
  const timeout = setTimeout(()=>child?.kill(),30000);
  try { assert.equal(await done,0,'JVM integration failed'); }
  finally { clearTimeout(timeout); }
  assert.ok(verified && output.includes('PASS:'));
  const objects = await readdir(join(root,device));
  assert.equal(objects.length,1);
  const stored = await readFile(join(root,device,objects[0]));
  assert.equal(stored.subarray(0,4).toString(),'ZT01');
  assert.ok(!stored.includes(Buffer.from('sample.txt')));
  assert.ok(!stored.includes(Buffer.from('synthetic backup contents')));
  console.log('PASS: Kotlin transport/Vault to real Node storage, ciphertext inspection, restore and revocation (Linux JVM)');
} finally {
  if(child && child.exitCode === null) child.kill();
  if(server.listening) await new Promise<void>(ok=>server.close(()=>ok()));
  await rm(root,{recursive:true,force:true});
}
