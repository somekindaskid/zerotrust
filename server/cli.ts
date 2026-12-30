import {mkdir, readFile, writeFile, rename, unlink, readdir, stat,rm} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {randomBytes, createHash, randomUUID} from 'node:crypto';
import {createBackupServer} from './server.ts';
import {storageStats} from './admin.ts';
import type {Server} from 'node:http';
import {createInterface} from 'node:readline';
import {loadHttpsConfig} from './https-config.ts';
import {normalizePairingEndpoint,pairingPayload,pairingMatrix} from './pairing.ts';
import {readQuota,MAX_QUOTA} from './quota.ts';
import {createLiveControl} from './live-control.ts';
import {acquireOperatorLock,inspectOperatorLock,recoverOperatorLock} from './operator-lock.ts';
import {readDeviceSettings,saveDeviceSettings} from './device-settings.ts';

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
  if(process.argv[2]==='lock-status'){console.log(JSON.stringify({event:'lock',...await inspectOperatorLock(lock)}));return;}
  if(process.argv[2]==='recover-lock'){await recoverOperatorLock(lock);console.log('Verified exited-process lock removed (if present). No server data changed.');return;}
  await acquireOperatorLock(lock);
  try {
    const cmd = process.argv[2];
    const devices = await load();
    const quota=await readQuota(root);
    const settings=await readDeviceSettings(root);
    if(cmd==='quota') {
      const mib=Number(process.argv[3]);
      if(!Number.isSafeInteger(mib)||mib<9||mib*1048576>MAX_QUOTA) throw new Error('Quota must be 9–16777216 MiB per device');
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
    } else if(cmd==='device-settings'){
      const id=process.argv[3]||'',mib=Number(process.argv[4]);
      const label=process.env.ZT_DEVICE_LABEL||'';
      if(!idPattern.test(id)||!Object.hasOwn(devices,id)||!Number.isSafeInteger(mib)||mib<9||mib*1048576>MAX_QUOTA||label.length>80||/[\x00-\x1f\x7f]/.test(label))throw new Error('Invalid device settings');
      settings[id]={label,quota:mib*1048576};await saveDeviceSettings(root,settings);console.log('Device label and quota saved. Restart backup listener to apply.');
    } else if(cmd==='delete-device'){
      const id=process.argv[3]||'';
      if(!idPattern.test(id)||process.env.ZT_DELETE_CONFIRM!==id)throw new Error('Type exact device ID to confirm permanent deletion');
      const path=join(data,id);
      if(!Object.hasOwn(devices,id)&&!Object.hasOwn(settings,id)&&!(await stat(path).catch(e=>{if(e.code==='ENOENT')return null;throw e;})))throw new Error('Unknown device');
      delete devices[id];await save(devices);await rm(path,{recursive:true,force:true});delete settings[id];await saveDeviceSettings(root,settings);
      console.log(JSON.stringify({event:'updated',device:id,deleted:true,message:'Device files and settings permanently removed.'}));
    } else if (cmd === 'stats') {
      if(process.argv.includes('--gui')) {
        const namespaces={...devices};
        for(const id of Object.keys(settings))namespaces[id]??='';
        for(const id of await readdir(data).catch(e=>{if(e.code==='ENOENT')return [];throw e;}))if(idPattern.test(id))namespaces[id]??='';
        const rows=(await storageStats(data,namespaces)).map(row=>({...row,label:settings[row.device]?.label||'',quota:settings[row.device]?.quota??quota,enrolled:Object.hasOwn(devices,row.device)}));
        console.log(JSON.stringify({event:'devices',quota,devices:rows}));return;
      }
      for (const id of Object.keys(devices)) {
        const rows=await storageStats(data,{[id]:devices[id]});
        console.log(JSON.stringify(rows[0]));
      }
    } else if (cmd === 'start') {
      // Validate before opening any listener. Never fall back to HTTP on TLS failure.
      const https = process.env.ZT_HTTPS_CONFIG ? await loadHttpsConfig(resolve(process.env.ZT_HTTPS_CONFIG)) : undefined;
      const deviceQuotas=Object.fromEntries(Object.keys(devices).map(id=>[id,settings[id]?.quota??quota]));
      const server = await createBackupServer(data, devices,quota,https?.tls,deviceQuotas);
      if (https?.tls.key instanceof Buffer) https.tls.key.fill(0);
      const endpoint=https ? 'https://'+https.identity+(https.port===443?'':':'+https.port) : 'http://127.0.0.1:8787';
      const control=createLiveControl(root,devices,deviceQuotas,server,quota,endpoint);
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
        console.log(https ? 'zerotrust experimental HTTPS API: https://'+https.identity+':'+https.port+' (bind '+https.host+')' : 'zerotrust development API listening only on 127.0.0.1:8787');
        console.log('Native GUI administration uses private stdin/stdout only. No web administration listener.');
        if (process.argv.includes('--gui')) console.log(JSON.stringify({event:'ready',endpoint:https ? 'https://'+https.identity+(https.port===443?'':':'+https.port) : 'http://127.0.0.1:8787'}));
        await new Promise<void>((ok,fail)=>{
          stop=ok;
          process.once('SIGINT',ok);process.once('SIGTERM',ok);
          if (process.argv.includes('--gui')) {
            input = createInterface({input:process.stdin,terminal:false});
            input.on('line',line=>{
              if(line.trim()==='stop'){ok();return;}
              if(line.length>4096){console.log(JSON.stringify({event:'control-error',message:'Control request too large'}));return;}
              let request:Record<string,unknown>;
              try{request=JSON.parse(line);if(!request||typeof request!=='object'||Array.isArray(request))throw new Error('shape');}
              catch{console.log(JSON.stringify({event:'control-error',message:'Invalid control request'}));return;}
              void control.send(request).then(result=>console.log(JSON.stringify(result))).catch(()=>console.log(JSON.stringify({event:'control-error',message:'Operation failed. Check device selection, limits and storage permissions; refresh device list before retry.'})));
            });
            input.once('close',ok);
          }
          server.once('error',fail);
        });
      } finally {
        input?.close();
        if(stop){process.removeListener('SIGINT',stop);process.removeListener('SIGTERM',stop);}
        await control.drain();await close(server);
      }
    } else {throw new Error('Use native GUI, or add, revoke DEVICE_ID, stats, quota MIB, or start');}
  } finally {await unlink(lock);}
}
main().catch(e=>{console.error(e.code==='EEXIST'?'Another operator holds this storage root. Close the other GUI/web/terminal server. Use Inspect lock; Recover only removes a verified dead-process lock.':e.code==='EADDRINUSE'?'Listener port already in use. Stop the other server/process normally; HTTPS did not start.':'Operator command failed: '+e.message);process.exitCode=1;});
