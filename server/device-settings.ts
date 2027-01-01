import {readFile,writeFile,rename,unlink} from 'node:fs/promises';
import {join} from 'node:path';
import {randomUUID} from 'node:crypto';

export type DeviceSetting={label:string;quota:number};
export async function readDeviceSettings(root:string):Promise<Record<string,DeviceSetting>>{
 let value:unknown;
 try{value=JSON.parse(await readFile(join(root,'device-settings.json'),'utf8'));}catch(e){if((e as NodeJS.ErrnoException).code==='ENOENT')return {};throw e;}
 if(!value||typeof value!=='object'||Array.isArray(value))throw new Error('Invalid device settings');
 for(const [id,row] of Object.entries(value)){
  if(!/^[a-f0-9]{32}$/.test(id)||!row||typeof row.label!=='string'||row.label.length>80||/[\x00-\x1f\x7f]/.test(row.label)||!Number.isSafeInteger(row.quota)||row.quota<9*1048576||row.quota>16384*1073741824)throw new Error('Invalid device settings');
 }
 return value as Record<string,DeviceSetting>;
}
export async function saveDeviceSettings(root:string,value:Record<string,DeviceSetting>){
 const path=join(root,'device-settings.json'),tmp=path+'.'+randomUUID();
 try{await writeFile(tmp,JSON.stringify(value,null,2),{flag:'wx',mode:0o600,flush:true});await rename(tmp,path);}finally{await unlink(tmp).catch(e=>{if(e.code!=='ENOENT')throw e;});}
}
