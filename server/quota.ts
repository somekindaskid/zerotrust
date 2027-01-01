import {readFile} from 'node:fs/promises';
import {join} from 'node:path';
export const DEFAULT_WEB_QUOTA=50*1073741824;
export const MAX_QUOTA=16384*1073741824;
export async function readQuota(root:string){
 let quota=DEFAULT_WEB_QUOTA;
 try{quota=JSON.parse(await readFile(join(root,'quota.json'),'utf8')).bytes;}
 catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;}
 if(!Number.isSafeInteger(quota)||quota<9*1048576||quota>MAX_QUOTA)throw new Error('Invalid quota configuration');
 return quota;
}
