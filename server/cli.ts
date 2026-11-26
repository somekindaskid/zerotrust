import {mkdir, readFile, writeFile, rename, unlink, readdir, stat} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {randomBytes, createHash, randomUUID} from 'node:crypto';
import {createBackupServer} from './server.ts';
import {cleanupScratch} from './cleanup.ts';

const root = resolve(process.env.ZT_DATA_DIR || './storage');
const config = join(root, 'devices.json');
const lock = join(root,'operator.lock');
const data = join(root, 'objects');
const idPattern = /^[a-f0-9]{32}$/;
await mkdir(root,{recursive:true});
async function load(): Promise<Record<string,string>> {
  let result: unknown;
  try {result = JSON.parse(await readFile(config,'utf8'));}
  catch (e) {if ((e as NodeJS.ErrnoException).code === 'ENOENT') return {}; throw e;}
  if (!result || typeof result !== 'object' || Array.isArray(result)) throw new Error('Invalid config');
  for (const [id, hash] of Object.entries(result)) {
    if (!idPattern.test(id) || typeof hash !== 'string' || !/^[a-f0-9]{64}$/.test(hash)) throw new Error('Invalid config');
  }
  return result as Record<string,string>;
}
async function save(devices: Record<string,string>) {
  const tmp = config + '.' + randomUUID();
  try {await writeFile(tmp, JSON.stringify(devices,null,2),{flag:'wx',mode:0o600,flush:true}); await rename(tmp,config);}
  finally {await unlink(tmp).catch(()=>{});}
}
async function main() {
  await writeFile(lock,String(process.pid),{flag:'wx',mode:0o600});
  try {
    const cmd = process.argv[2];
    const devices = await load();
    if (cmd === 'add') {
      const id = randomBytes(16).toString('hex'), token = randomBytes(32).toString('base64url');
      devices[id] = createHash('sha256').update(token).digest('hex'); await save(devices);
      console.log('Development device ID: '+id+'\nOne-time displayed access token: '+token+'\nKeep both private. This is not the encryption key.');
    } else if (cmd === 'rotate') {
      const id = process.argv[3] || '';
      if (!idPattern.test(id) || !Object.hasOwn(devices,id)) throw new Error('Unknown active device');
      const token = randomBytes(32).toString('base64url');
      devices[id] = createHash('sha256').update(token).digest('hex'); await save(devices);
      console.log('New access token: '+token+'\\nOld token invalidated. Content encryption key unchanged.');
    } else if (cmd === 'revoke') {
      const id = process.argv[3] || '';
      if (!idPattern.test(id) || !Object.hasOwn(devices,id)) throw new Error('Unknown device');
      delete devices[id]; await save(devices); console.log('Access revoked; ciphertext retained.');
    } else if (cmd === 'stats') {
      for (const id of Object.keys(devices)) {
        const dir = join(data,id);
        const names = (await readdir(dir).catch(e=>{if(e.code==='ENOENT')return [];throw e;})).filter(x=>idPattern.test(x));
        let bytes = 0; for (const name of names) bytes += (await stat(join(dir,name))).size;
        const trashDir=join(dir,'.trash');
        const deleted=(await readdir(trashDir).catch(e=>{if(e.code==='ENOENT')return [];throw e;})).filter(x=>idPattern.test(x));
        let trashBytes=0; for (const name of deleted) trashBytes += (await stat(join(trashDir,name))).size;
        console.log(JSON.stringify({device:id,objects:names.length,bytes,trashObjects:deleted.length,trashBytes}));
      }
    } else if(cmd==='cleanup-scratch'){
      const flag=process.argv[3];
      if(flag!==undefined&&flag!=='--apply')throw new Error('Use cleanup-scratch or cleanup-scratch --apply');
      console.log(JSON.stringify(await cleanupScratch(data,flag==='--apply')));
    } else if (cmd === 'start') {
      if (!Object.keys(devices).length) throw new Error('Create a development device first');
      const quotaMiB = Number(process.env.ZT_DEVICE_QUOTA_MIB || '1024');
      if (!Number.isSafeInteger(quotaMiB) || quotaMiB < 16 || quotaMiB > 102400) throw new Error('ZT_DEVICE_QUOTA_MIB must be an integer from 16 to 102400');
      const certPath=process.env.ZT_TLS_CERT_FILE, keyPath=process.env.ZT_TLS_KEY_FILE;
      if(Boolean(certPath)!==Boolean(keyPath)) throw new Error('Configure both ZT_TLS_CERT_FILE and ZT_TLS_KEY_FILE or neither');
      const tls=certPath&&keyPath?{cert:await readFile(certPath),key:await readFile(keyPath)}:undefined;
      const server = await createBackupServer(data, devices, quotaMiB * 1024 * 1024,tls);
      await new Promise<void>((ok,fail)=>{
        server.once('error',fail);
        server.listen(8787,'127.0.0.1',()=>{
          server.removeListener('error',fail);
          console.log('zerotrust development '+(tls?'HTTPS':'HTTP')+' API listening only on 127.0.0.1:8787');
          const close=()=>server.close(()=>ok());
          process.once('SIGINT',close); process.once('SIGTERM',close);
        });
      });
    } else {throw new Error('Use add, rotate DEVICE_ID, revoke DEVICE_ID, stats, cleanup-scratch, or start');}
  } finally {await unlink(lock);}
}
main().catch(e=>{console.error(e.code==='EEXIST'?'Another operator command is running; stop it first. If crashed, inspect the lock before removal.':'Operator command failed: '+e.message);process.exitCode=1;});
