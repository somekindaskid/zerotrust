import {mkdir,readdir,readFile,writeFile,rename,rm,stat} from 'node:fs/promises';
import {join} from 'node:path';
import type {IncomingMessage,ServerResponse} from 'node:http';

const ID=/^[a-f0-9]{32}$/;
export const MAX_CHUNK=4*1024*1024+8192;
export const MAX_MANIFEST=1024*1024;
export async function deviceBytes(dir:string):Promise<number> {
  let total=0;
  for(const entry of await readdir(dir,{withFileTypes:true})) {
    const path=join(dir,entry.name);
    if(entry.isDirectory() && (entry.name==='files'||entry.name==='uploads'||ID.test(entry.name))) total+=await deviceBytes(path);
    else if(entry.isFile()) total+=(await stat(path)).size;
  }
  return total;
}
export async function chunkRequest(req:IncomingMessage,res:ServerResponse,dir:string,id:string,part:string|undefined,quota:number,serialize:<T>(fn:()=>Promise<T>)=>Promise<T>) {
  const staged=join(dir,'uploads',id), completed=join(dir,'files',id);
  const reply=(code:number)=>{res.writeHead(code,{'Content-Type':'application/json','Cache-Control':'no-store'});res.end(JSON.stringify({ok:code<300}));};
  if(req.method==='DELETE' && !part) {
    const found=await serialize(async()=>{
      let exists=false;
      for(const path of [staged,completed]) {
        try {await stat(path);exists=true;await rm(path,{recursive:true});}
        catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;}
      }
      return exists;
    });reply(found?200:404);return;
  }
  if(!part) {reply(405);return;}
  if(req.method==='GET') {
    // Authenticated read-back of staged chunks is allowed; no staged manifest is published.
    const data=await readFile(join(completed,part)).catch(e=>{
      if(e.code!=='ENOENT'||part==='manifest')throw e;
      return readFile(join(staged,part));
    });
    if(data.length>(part==='manifest'?MAX_MANIFEST:MAX_CHUNK))throw new Error('Stored part exceeds limit');
    res.writeHead(200,{'Content-Type':'application/octet-stream','Content-Length':data.length,'Cache-Control':'no-store'});res.end(data);return;
  }
  if(req.method!=='PUT') {reply(405);return;}
  const max=part==='manifest'?MAX_MANIFEST:MAX_CHUNK;
  const length=Number(req.headers['content-length']);
  if(req.headers['content-type']!=='application/octet-stream') {reply(415);return;}
  if(!Number.isSafeInteger(length)||length<37||length>max) {reply(400);return;}
  const pieces:Buffer[]=[];let total=0;
  try {
    for await(const piece of req) {total+=piece.length;if(total>length)throw new Error('size');pieces.push(piece);}
    if(total!==length)throw new Error('size');
  } catch {reply(400);return;}
  const data=Buffer.concat(pieces,total);
  if(data.subarray(0,4).toString()!==(part==='manifest'?'ZTF1':'ZT01')) {reply(400);return;}
  const code=await serialize(async()=>{
    try {const existing=await readFile(join(completed,part));return existing.equals(data)?200:409;}
    catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;}
    // Never append to an already committed file, even if a part name is absent.
    try {await stat(completed);return 409;}catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;}
    try {await stat(staged);}catch(e){
      if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;
      const count=async(name:string)=>(await readdir(join(dir,name)).catch(err=>{if(err.code==='ENOENT')return [];throw err;})).length;
      if(await count('uploads')+await count('files')>=10000)return 507;
    }
    await mkdir(staged,{recursive:true});
    const path=join(staged,part);
    try {
      const existing=await readFile(path);
      if(!existing.equals(data))return 409;
      if(part==='manifest') {await mkdir(join(dir,'files'),{recursive:true});await rename(staged,completed);}
      return 200;
    }
    catch(e){if((e as NodeJS.ErrnoException).code!=='ENOENT')throw e;}
    const names=await readdir(staged);
    if(names.length>=10000 || await deviceBytes(dir)+data.length>quota)return 507;
    // Same serialized queue protects quota, retries and publication across legacy/new APIs.
    const tmp=join(staged,'.part');
    try {await writeFile(tmp,data,{flag:'w',mode:0o600,flush:true});await rename(tmp,path);}
    finally {await rm(tmp,{force:true});}
    if(part==='manifest') {await mkdir(join(dir,'files'),{recursive:true});await rename(staged,completed);}
    return 201;
  });reply(code);
}
