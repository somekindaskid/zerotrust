import {spawn} from 'node:child_process';
import {randomBytes,createHash} from 'node:crypto';
import {mkdtemp,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {createBackupServer} from './server.ts';
const jar=process.argv[2];if(!jar)throw new Error('Provide chunk test JAR');
const root=await mkdtemp(join(tmpdir(),'zt-chunk-e2e-'));
const device=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
const server=await createBackupServer(root,{[device]:createHash('sha256').update(token).digest('hex')});
try {
  await new Promise<void>((ok,fail)=>{server.once('error',fail);server.listen(8787,'127.0.0.1',ok);});
  const child=spawn('java',['-jar',jar,'integration'],{env:{...process.env,ZT_TEST_DEVICE:device,ZT_TEST_TOKEN:token},stdio:['ignore','pipe','pipe']});
  let success=false;child.stdout.setEncoding('utf8');child.stdout.on('data',x=>{if(x.includes('PASS:'))success=true;});child.stderr.resume();
  const timeout=setTimeout(()=>child.kill(),60000);
  try {const code=await new Promise<number|null>((ok,fail)=>{child.once('close',ok);child.once('error',fail);});if(code!==0||!success)throw new Error('Chunk integration failed; synthetic diagnostics withheld');}
  finally{clearTimeout(timeout);}
  console.log('PASS: 12MiB Kotlin/Node chunked file round trip and deletion');
}finally{if(server.listening)await new Promise<void>(ok=>server.close(()=>ok()));await rm(root,{recursive:true,force:true});}
