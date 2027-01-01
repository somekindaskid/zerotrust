import { createServer, type IncomingMessage, type ServerResponse } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';
import type { TlsOptions } from 'node:tls';
import { createHash, timingSafeEqual, randomUUID } from 'node:crypto';
import { mkdir, readdir, readFile, writeFile, rename, unlink, stat } from 'node:fs/promises';
import { join } from 'node:path';
import {chunkRequest,deviceBytes} from './chunks.ts';

export const MAX_OBJECT = 8 * 1024 * 1024 + 8192;
const ID = /^[a-f0-9]{32}$/;
const TOKEN = /^[A-Za-z0-9_-]{43}$/;
const digest = (value: string) => createHash('sha256').update(value).digest();
type Devices = Record<string, string>;
function reply(res: ServerResponse, code: number, body: unknown) {
  res.writeHead(code, {'Content-Type': 'application/json', 'Cache-Control': 'no-store'});
  res.end(JSON.stringify(body));
}
function authorized(req: IncomingMessage, devices: Devices, device: string) {
  const token = req.headers.authorization?.match(/^Bearer ([A-Za-z0-9_-]{43})$/)?.[1];
  const hash = Object.hasOwn(devices, device) ? devices[device] : '';
  return !!token && TOKEN.test(token) && /^[a-f0-9]{64}$/.test(hash) && timingSafeEqual(digest(token), Buffer.from(hash, 'hex'));
}
async function body(req: IncomingMessage): Promise<Buffer> {
  const len = Number(req.headers['content-length']);
  if (!Number.isSafeInteger(len) || len < 36 || len > MAX_OBJECT) throw new Error('size');
  const pieces: Buffer[] = []; let total = 0;
  for await (const piece of req) {
    total += piece.length; if (total > len) throw new Error('size'); pieces.push(piece);
  }
  if (total !== len) throw new Error('size');
  return Buffer.concat(pieces, total);
}
export async function createBackupServer(root: string, devices: Devices, quota = 128 * 1024 * 1024, tls?: TlsOptions, deviceQuotas:Record<string,number>={}) {
  if (!Number.isSafeInteger(quota) || quota < MAX_OBJECT) throw new Error('invalid quota');
  await mkdir(root, {recursive: true});
  let queue: Promise<unknown> = Promise.resolve();
  const blocked=new Set<string>();
  const active=new Map<string,number>();
  const waiting=new Map<string,(()=>void)[]>();
  const lastSeen=new Map<string,string>();
  let handlerQueue:Promise<unknown>=Promise.resolve();
  function admitted(device:string,res:ServerResponse) {
    if(blocked.has(device)){reply(res,423,{error:'device_paused_for_administration'});return false;}
    active.set(device,(active.get(device)||0)+1);lastSeen.set(device,new Date().toISOString());return true;
  }
  function finished(device:string){
    const count=(active.get(device)||1)-1;
    if(count)active.set(device,count);else{active.delete(device);waiting.get(device)?.forEach(done=>done());waiting.delete(device);}
  }
  function serialize<T>(fn: () => Promise<T>): Promise<T> {
    const result = queue.then(fn); queue = result.catch(() => {}); return result;
  }
  const handler = async (req: IncomingMessage, res: ServerResponse) => {
    let admittedDevice:string|undefined;
    try {
      const fileMatch=req.url?.match(/^\/v1\/devices\/([a-f0-9]{32})\/files\/([a-f0-9]{32})(?:\/(manifest|[a-f0-9]{32}))?$/);
      if(fileMatch) {
        const [,device,id,part]=fileMatch;
        if(!authorized(req,devices,device)){reply(res,401,{error:'unauthorized'});return;}
        if(!admitted(device,res))return;admittedDevice=device;
        const dir=join(root,device);await mkdir(dir,{recursive:true});
        await chunkRequest(req,res,dir,id,part,deviceQuotas[device]??quota,serialize);return;
      }
      const catalogue=req.url?.match(/^\/v1\/devices\/([a-f0-9]{32})\/catalogue$/);
      if(catalogue){
        const device=catalogue[1];
        if(!authorized(req,devices,device)){reply(res,401,{error:'unauthorized'});return;}
        if(!admitted(device,res))return;admittedDevice=device;
        const dir=join(root,device);await mkdir(dir,{recursive:true});const path=join(dir,'catalogue');
        const version=(blob:Buffer)=>'"'+createHash('sha256').update(blob).digest('hex')+'"';
        if(req.method==='GET'){
          const blob=await readFile(path);if(blob.length>1024*1024)throw new Error('Invalid catalogue');
          res.writeHead(200,{'Content-Type':'application/octet-stream','Content-Length':blob.length,'Cache-Control':'no-store','ETag':version(blob)});res.end(blob);return;
        }
        if(req.method!=='PUT'){reply(res,405,{error:'method'});return;}
        const size=Number(req.headers['content-length']);
        if(req.headers['content-type']!=='application/octet-stream'||!Number.isSafeInteger(size)||size<69||size>1024*1024){reply(res,400,{error:'invalid_catalogue'});return;}
        let total=0;const pieces:Buffer[]=[];
        for await(const piece of req){total+=piece.length;if(total>size){reply(res,400,{error:'invalid_size'});return;}pieces.push(piece);}
        if(total!==size){reply(res,400,{error:'invalid_size'});return;}
        const blob=Buffer.concat(pieces,total);
        if(blob.subarray(0,4).toString()!=='ZTC1'||!/^[a-f0-9]{32}$/.test(blob.subarray(4,36).toString())){reply(res,400,{error:'invalid_catalogue'});return;}
        const code=await serialize(async()=>{
          const existing=await readFile(path).catch(e=>{if(e.code==='ENOENT')return null;throw e;});
          if(existing?.equals(blob))return 200;
          if(existing?req.headers['if-match']!==version(existing):req.headers['if-none-match']!=='*')return 409;
          if(await deviceBytes(dir)-(existing?.length??0)+blob.length>(deviceQuotas[device]??quota))return 507;
          const tmp=join(dir,'.catalogue-'+randomUUID());
          try{await writeFile(tmp,blob,{flag:'wx',mode:0o600,flush:true});await rename(tmp,path);}finally{await unlink(tmp).catch(()=>{});}
          return 200;
        });reply(res,code,{ok:code===200});return;
      }
      const match = req.url?.match(/^\/v1\/devices\/([a-f0-9]{32})\/objects(?:\/([a-f0-9]{32}))?$/);
      if (!match) { reply(res, 404, {error:'not_found'}); return; }
      const [, device, id] = match;
      if (!authorized(req, devices, device)) { reply(res, 401, {error:'unauthorized'}); return; }
      if(!admitted(device,res))return;admittedDevice=device;
      const dir = join(root, device); await mkdir(dir, {recursive:true});
      if (req.method === 'GET' && !id) {
        const ids = (await readdir(dir)).filter(x => ID.test(x)).sort();
        const files=(await readdir(join(dir,'files')).catch(e=>{if(e.code==='ENOENT')return [];throw e;})).filter(x=>ID.test(x)).sort();
        reply(res, 200, {objects:ids,files}); return;
      }
      if (!id) { reply(res, 405, {error:'method'}); return; }
      const path = join(dir, id);
      if (req.method === 'GET') {
        const data = await readFile(path);
        if (data.length > MAX_OBJECT) throw new Error('invalid object');
        res.writeHead(200, {'Content-Type':'application/octet-stream','Content-Length':data.length,'Cache-Control':'no-store'}); res.end(data); return;
      }
      if (req.method === 'PUT') {
        if (req.headers['content-type'] !== 'application/octet-stream') { reply(res, 415, {error:'type'}); return; }
        let data: Buffer;
        try { data = await body(req); } catch { reply(res, 400, {error:'invalid_body'}); return; }
        if (data.subarray(0,4).toString('ascii') !== 'ZT01') { reply(res, 400, {error:'format'}); return; }
        const code = await serialize(async () => {
          try { const existing = await readFile(path); return existing.equals(data) ? 200 : 409; }
          catch (err) { if ((err as NodeJS.ErrnoException).code !== 'ENOENT') throw err; }
          const names = (await readdir(dir)).filter(x => ID.test(x));
          const size=await deviceBytes(dir);
          if (names.length >= 10000 || size + data.length > (deviceQuotas[device]??quota)) return 507;
          const tmp = join(dir, '.tmp-' + randomUUID());
          try { await writeFile(tmp, data, {flag:'wx', mode:0o600, flush:true}); await rename(tmp,path); }
          finally { await unlink(tmp).catch(() => {}); }
          return 201;
        });
        reply(res, code, {ok:code < 300}); return;
      }
      if (req.method === 'DELETE') { await serialize(() => unlink(path)); reply(res, 200, {ok:true}); return; }
      reply(res, 405, {error:'method'});
    } catch (err) {
      if (!res.headersSent) reply(res, (err as NodeJS.ErrnoException).code === 'ENOENT' ? 404 : 500, {error:'request_failed'});
      else res.destroy();
    } finally {if(admittedDevice)finished(admittedDevice);}
  };
  const limits = {requestTimeout:30000,headersTimeout:10000,maxHeaderSize:8192};
  const server = tls ? createHttpsServer({...tls,...limits,handshakeTimeout:10000},handler) : createServer(limits,handler);
  server.maxConnections = 16;
  return Object.assign(server,{
    deviceActivity:()=>Object.fromEntries([...lastSeen].map(([id,time])=>[id,{lastSeen:time,activeRequests:active.get(id)||0}])),
    forgetDeviceActivity:(device:string)=>{if(active.has(device))throw new Error('Device requests still active');lastSeen.delete(device);},
    withDevicePaused:<T>(device:string,job:()=>Promise<T>):Promise<T>=>{
      // Private process control only. Reject new requests and finish already admitted handlers first.
      const task=handlerQueue.then(async()=>{
        blocked.add(device);
        try{if(active.has(device))await new Promise<void>(ok=>{waiting.set(device,[...(waiting.get(device)||[]),ok]);});return await job();}
        finally{blocked.delete(device);}
      });handlerQueue=task.catch(()=>{});return task;
    }
  });
}
