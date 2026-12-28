import {mkdir, readFile, writeFile, rename, unlink, readdir, stat} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {randomBytes, createHash, randomUUID} from 'node:crypto';
import {createBackupServer} from './server.ts';
import {createAdminServer,storageStats} from './admin.ts';
import type {Server} from 'node:http';
import {createInterface} from 'node:readline';
import {loadHttpsConfig} from './https-config.ts';
import {normalizePairingEndpoint,pairingPayload,pairingMatrix} from './pairing.ts';

const root = resolve(process.env.ZT_DATA_DIR || './storage');
const config = join(root, 'devices.json');
const lock = join(root,'operator.lock');
const data = join(root, 'objects');
const quotaFile=join(root,'quota.json');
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
    let quota=128*1024*1024;
    try { quota=JSON.parse(await readFile(quotaFile,'utf8')).bytes; }
    catch(e) { if((e as NodeJS.ErrnoException).code!=='ENOENT') throw e; }
    if(!Number.isSafeInteger(quota) || quota<9*1024*1024 || quota>1048576*1024*1024) throw new Error('Invalid stored quota');
    if(cmd==='quota') {
      const mib=Number(process.argv[3]);
      if(!Number.isSafeInteger(mib)||mib<9||mib>1048576) throw new Error('Quota must be 9–1048576 MiB per device');
      const tmp=quotaFile+'.'+randomUUID();
      try { await writeFile(tmp,JSON.stringify({bytes:mib*1048576}),{flag:'wx',mode:0o600,flush:true}); await rename(tmp,quotaFile); }
      finally {await unlink(tmp).catch(()=>{});}
      console.log('Per-device quota saved. Existing objects retained. Restart server to apply.');
    } else if (cmd === 'add') {
      const gui = process.argv.includes('--gui');
      const endpoint = gui ? normalizePairingEndpoint(process.env.ZT_PAIR_ENDPOINT || '') : undefined;
      const id = randomBytes(16).toString('hex'), token = randomBytes(32).toString('base64url');
      // Prepare rendering before committing enrolment; QR generation failures create no device.
      const qr = gui ? await pairingMatrix(pairingPayload(endpoint!,id,token)) : undefined;
      devices[id] = createHash('sha256').update(token).digest('hex'); await save(devices);
      if (gui) console.log(JSON.stringify({event:'enrolled',device:id,endpoint,qr}));
      else console.log('Development device ID: '+id+'\nOne-time displayed access token: '+token+'\nKeep both private. This is not the encryption key.');
    } else if (cmd === 'revoke') {
      const id = process.argv[3] || '';
      if (!idPattern.test(id) || !Object.hasOwn(devices,id)) throw new Error('Unknown device');
      delete devices[id]; await save(devices); console.log('Access revoked; ciphertext retained.');
    } else if (cmd === 'stats') {
      if(process.argv.includes('--gui')) {
        console.log(JSON.stringify({event:'devices',quota,devices:await storageStats(data,devices)}));return;
      }
      for (const id of Object.keys(devices)) {
        const dir = join(data,id);
        const names = (await readdir(dir).catch(e=>{if(e.code==='ENOENT')return [];throw e;})).filter(x=>idPattern.test(x));
        let bytes = 0; for (const name of names) bytes += (await stat(join(dir,name))).size;
        console.log(JSON.stringify({device:id,objects:names.length,bytes}));
      }
    } else if (cmd === 'start') {
      if (!Object.keys(devices).length) throw new Error('Create a development device first');
      // Validate before opening any listener. Never fall back to HTTP on TLS failure.
      const https = process.env.ZT_HTTPS_CONFIG ? await loadHttpsConfig(resolve(process.env.ZT_HTTPS_CONFIG)) : undefined;
      const server = await createBackupServer(data, devices,quota,https?.tls);
      if (https?.tls.key instanceof Buffer) https.tls.key.fill(0);
      const password = randomBytes(32).toString('base64url');
      const admin = createAdminServer(data,devices,password,()=>server.listening,quota);
      const listen = (s:Server,port:number,host='127.0.0.1') => new Promise<void>((ok,fail)=>{
        s.once('error',fail);
        s.listen(port,host,()=>{s.removeListener('error',fail);ok();});
      });
      const close = (s:Server) => new Promise<void>(ok=>{
        if(!s.listening){ok();return;}
        s.close(()=>ok());
      });
      let stop: (()=>void) | undefined;
      let input: ReturnType<typeof createInterface> | undefined;
      try {
        await listen(server,https?.port ?? 8787,https?.host ?? '127.0.0.1');
        await listen(admin,8788);
        console.log(https ? 'zerotrust experimental HTTPS API: https://'+https.identity+':'+https.port+' (bind '+https.host+')' : 'zerotrust development API listening only on 127.0.0.1:8787');
        console.log('Local dashboard: http://127.0.0.1:8788/');
        console.log('Dashboard username: operator');
        console.log('Session dashboard password: '+password);
        console.log('Keep this password private. It changes on each start.');
        if (process.argv.includes('--gui')) console.log(JSON.stringify({event:'ready',endpoint:https ? 'https://'+https.identity+(https.port===443?'':':'+https.port) : 'http://127.0.0.1:8787'}));
        await new Promise<void>((ok,fail)=>{
          stop=ok;
          process.once('SIGINT',ok);process.once('SIGTERM',ok);
          if (process.argv.includes('--gui')) {
            input = createInterface({input:process.stdin,terminal:false});
            input.on('line',line=>{if(line.trim()==='stop')ok();});
            input.once('close',ok);
          }
          server.once('error',fail);admin.once('error',fail);
        });
      } finally {
        input?.close();
        if(stop){process.removeListener('SIGINT',stop);process.removeListener('SIGTERM',stop);}
        await Promise.all([close(admin),close(server)]);
      }
    } else {throw new Error('Use add, revoke DEVICE_ID, stats, or start');}
  } finally {await unlink(lock);}
}
main().catch(e=>{console.error(e.code==='EEXIST'?'Another operator command is running; stop it first. If crashed, inspect the lock before removal.':'Operator command failed: '+e.message);process.exitCode=1;});
