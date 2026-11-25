import {readdir, readFile, stat, statfs} from 'node:fs/promises';
import {join, resolve} from 'node:path';
import {pathToFileURL} from 'node:url';

const ID=/^[a-f0-9]{32}$/;
async function entries(path:string) {
  try {return await readdir(path,{withFileTypes:true});}
  catch(e) {if((e as NodeJS.ErrnoException).code==='ENOENT') return []; throw e;}
}
async function count(path:string) {
  let objects=0, bytes=0;
  for(const entry of await entries(path)) {
    if(!entry.isFile() || !ID.test(entry.name)) continue;
    try {const s=await stat(join(path,entry.name)); if(s.isFile()){objects++;bytes+=s.size;}}
    catch(e) {if((e as NodeJS.ErrnoException).code!=='ENOENT') throw e;}
  }
  return {objects,bytes};
}
export async function storageReport(root:string, quotaMiB:number) {
  if(!Number.isSafeInteger(quotaMiB)||quotaMiB<16||quotaMiB>102400) throw new Error('Invalid quota');
  let configured:unknown={};
  try {configured=JSON.parse(await readFile(join(root,'devices.json'),'utf8'));}
  catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT') throw e;}
  if(!configured||typeof configured!=='object'||Array.isArray(configured)) throw new Error('Invalid device registry');
  const active=new Set(Object.keys(configured).filter(id=>ID.test(id)));
  const objectsRoot=join(root,'objects');
  const retained=(await entries(objectsRoot)).filter(e=>e.isDirectory()&&ID.test(e.name)).map(e=>e.name);
  const ids=[...new Set([...active,...retained])].sort();
  const devices=[];
  for(const id of ids) {
    const directory=join(objectsRoot,id);
    const current=await count(directory);
    const trash=await count(join(directory,'.trash'));
    devices.push({id,active:active.has(id),objects:current.objects,bytes:current.bytes,
      trashObjects:trash.objects,trashBytes:trash.bytes,totalBytes:current.bytes+trash.bytes});
  }
  let freeBytes:number|null=null;
  try {const s=await statfs(root);freeBytes=s.bavail*s.bsize;} catch {}
  return {generatedAt:new Date().toISOString(),quotaBytes:quotaMiB*1024*1024,freeBytes,
    totalBytes:devices.reduce((n,d)=>n+d.totalBytes,0),devices};
}
if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href) {
  try {
    const report=await storageReport(resolve(process.env.ZT_DATA_DIR||'./storage'),Number(process.env.ZT_DEVICE_QUOTA_MIB||'1024'));
    console.log(JSON.stringify(report));
  } catch {console.error('Could not read local storage report. Check storage path and permissions.');process.exitCode=1;}
}
