import {readdir,lstat} from 'node:fs/promises';
import {join} from 'node:path';
import {deviceBytes} from './chunks.ts';

/** Local metadata calculation for the native GUI; no HTTP administration server. */
const idPattern=/^[a-f0-9]{32}$/;
export async function storageStats(root:string,devices:Record<string,string>){
 const rows:{device:string;objects:number;bytes:number}[]=[];
 for(const id of Object.keys(devices).filter(id=>idPattern.test(id)).sort()){
  const dir=join(root,id);
  const names=await readdir(dir).catch(e=>{if(e.code==='ENOENT')return [];throw e;});
  let objects=0;
  for(const name of names.filter(n=>idPattern.test(n))){const info=await lstat(join(dir,name)).catch(e=>{if(e.code==='ENOENT')return null;throw e;});if(info?.isFile())objects++;}
  const files=await readdir(join(dir,'files')).catch(e=>{if(e.code==='ENOENT')return [];throw e;});
  objects+=files.filter(x=>idPattern.test(x)).length;
  const bytes=await deviceBytes(dir).catch(e=>{if(e.code==='ENOENT')return 0;throw e;});
  rows.push({device:id,objects,bytes});
 }
 return rows;
}
