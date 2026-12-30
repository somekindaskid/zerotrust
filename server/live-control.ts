import {readFile,writeFile,rename,unlink,readdir,lstat,rm} from 'node:fs/promises';
import {join} from 'node:path';
import {randomBytes,randomUUID,createHash} from 'node:crypto';
import {readDeviceSettings,saveDeviceSettings} from './device-settings.ts';
import {storageStats} from './admin.ts';
import {normalizePairingEndpoint,pairingPayload,pairingMatrix} from './pairing.ts';
import {MAX_QUOTA} from './quota.ts';
import {createBackupServer} from './server.ts';

type Runtime=Awaited<ReturnType<typeof createBackupServer>>;
const ID=/^[a-f0-9]{32}$/;
export function createLiveControl(root:string,devices:Record<string,string>,quotas:Record<string,number>,server:Runtime,defaultQuota:number,endpoint:string){
 let quota=defaultQuota;
 let queue:Promise<unknown>=Promise.resolve();
 async function saveDevices(next:Record<string,string>){
  const path=join(root,'devices.json'),tmp=path+'.'+randomUUID();
  try{await writeFile(tmp,JSON.stringify(next,null,2),{flag:'wx',mode:0o600,flush:true});await rename(tmp,path);}
  finally{await unlink(tmp).catch(e=>{if(e.code!=='ENOENT')throw e;});}
 }
 const send=(request:Record<string,unknown>)=>{
  const task=queue.then(async()=>{
   const action=request.action;
   if(action==='stats'){
    const namespaces={...devices};
    for(const id of await readdir(join(root,'objects')).catch(e=>{if(e.code==='ENOENT')return [];throw e;}))if(ID.test(id))namespaces[id]??='';
    const settings=await readDeviceSettings(root),activity=server.deviceActivity();
    for(const id of Object.keys(settings))namespaces[id]??='';
    const rows=(await storageStats(join(root,'objects'),namespaces)).map(row=>({...row,label:settings[row.device]?.label||'',quota:quotas[row.device]??quota,enrolled:Object.hasOwn(devices,row.device),lastSeen:activity[row.device]?.lastSeen??null,activeRequests:activity[row.device]?.activeRequests??0}));
    return {event:'devices',quota,devices:rows};
   }
   if(action==='add'){
    const url=normalizePairingEndpoint(String(request.endpoint||''));if(url!==endpoint)throw new Error('Pairing endpoint must match running listener');
    const id=randomBytes(16).toString('hex'),token=randomBytes(32).toString('base64url');
    const qr=await pairingMatrix(pairingPayload(url,id,token));
    const next={...devices,[id]:createHash('sha256').update(token).digest('hex')};
    const settings=await readDeviceSettings(root);settings[id]={label:'',quota};await saveDeviceSettings(root,settings);
    await saveDevices(next);devices[id]=next[id];quotas[id]=quota;
    return {event:'enrolled',device:id,endpoint:url,qr};
   }
   if(action==='quota'){
    const mib=Number(request.mib);if(!Number.isSafeInteger(mib)||mib<9||mib*1048576>MAX_QUOTA)throw new Error('Invalid default quota');
    const path=join(root,'quota.json'),tmp=path+'.'+randomUUID();
    try{await writeFile(tmp,JSON.stringify({bytes:mib*1048576}),{flag:'wx',mode:0o600,flush:true});await rename(tmp,path);}finally{await unlink(tmp).catch(e=>{if(e.code!=='ENOENT')throw e;});}
    // Existing overrides stay unchanged. Defaults can be updated by setting each device explicitly.
    quota=mib*1048576;return {event:'updated',message:'Default quota saved for future enrolments. Existing per-device limits retained.'};
   }
   const id=String(request.device||'');if(!ID.test(id))throw new Error('Invalid device ID');
   if(!['device-settings','revoke','delete-device'].includes(String(action)))throw new Error('Unknown command');
   return server.withDevicePaused(id,async()=>{
    const settings=await readDeviceSettings(root);
    if(action==='device-settings'){
     const mib=Number(request.mib),label=String(request.label||'');
     if(!Object.hasOwn(devices,id)||!Number.isSafeInteger(mib)||mib<9||mib*1048576>MAX_QUOTA||label.length>80||/[\x00-\x1f\x7f]/.test(label))throw new Error('Invalid device settings');
     settings[id]={label,quota:mib*1048576};await saveDeviceSettings(root,settings);quotas[id]=mib*1048576;
     return {event:'updated',message:'Device name and quota applied. Other devices remain available.'};
    }
    if(action==='delete-device'&&request.confirm!==id)throw new Error('Deletion confirmation mismatch');
    const path=join(root,'objects',id);const info=await lstat(path).catch(e=>{if(e.code==='ENOENT')return null;throw e;});
    if(!Object.hasOwn(devices,id)&&!info&&!Object.hasOwn(settings,id))throw new Error('Unknown device');
    const next={...devices};delete next[id];await saveDevices(next);delete devices[id];
    if(action==='delete-device'){await rm(path,{recursive:true,force:true});delete settings[id];await saveDeviceSettings(root,settings);delete quotas[id];server.forgetDeviceActivity(id);}
    return {event:'updated',device:id,deleted:action==='delete-device',message:action==='delete-device'?'Device files, settings and activity removed.':'Device access revoked; backups retained.'};
   });
  });queue=task.catch(()=>{});return task;
 };
 return {send,drain:()=>queue};
}
