import { createServer, type IncomingMessage, type ServerResponse } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';
import { createHash, timingSafeEqual, randomUUID } from 'node:crypto';
import { mkdir, readdir, readFile, writeFile, rename, unlink, stat, open } from 'node:fs/promises';
import { join } from 'node:path';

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
export async function createBackupServer(root: string, devices: Devices, quota = 128 * 1024 * 1024, tls?: {key:Buffer;cert:Buffer}) {
  if (!Number.isSafeInteger(quota) || quota < MAX_OBJECT) throw new Error('invalid quota');
  await mkdir(root, {recursive: true});
  let queue: Promise<unknown> = Promise.resolve();
  function serialize<T>(fn: () => Promise<T>): Promise<T> {
    const result = queue.then(fn); queue = result.catch(() => {}); return result;
  }
  const handler = async (req:IncomingMessage,res:ServerResponse) => {
    try {
      const match = req.url?.match(/^\/v1\/devices\/([a-f0-9]{32})\/(objects|trash|snapshots)(?:\/([a-f0-9]{32}))?$/);
      if (!match) { reply(res, 404, {error:'not_found'}); return; }
      const [, device, collection, id] = match;
      if (!authorized(req, devices, device)) { reply(res, 401, {error:'unauthorized'}); return; }
      const dir = join(root, device); await mkdir(dir, {recursive:true});
      const trash = join(dir, '.trash'); await mkdir(trash, {recursive:true});
      if (collection === 'snapshots' || (collection === 'objects' && req.method === 'GET' && !id)) {
        if (req.method !== 'GET' || id) { reply(res,405,{error:'method'}); return; }
        const ids = await serialize(async () => {
          const matches: string[] = [];
          for (const name of (await readdir(dir)).filter(x=>ID.test(x)).sort()) {
            const f = await open(join(dir,name),'r');
            try {
              const header = Buffer.alloc(4);
              const result = await f.read(header,0,4,0);
              const kind=header.toString('ascii');
              if (result.bytesRead===4 && (collection==='snapshots' ? ['ZT02','ZT04'].includes(kind) : kind!=='ZT03')) matches.push(name);
            } finally { await f.close(); }
          }
          return matches;
        });
        reply(res,200,{objects:ids}); return;
      }
      if (collection === 'trash') {
        if (req.method === 'GET' && !id) {
          reply(res, 200, {objects:(await readdir(trash)).filter(x=>ID.test(x)).sort()}); return;
        }
        if (req.method === 'POST' && id && req.headers['content-length'] !== undefined && req.headers['content-length'] !== '0') { reply(res, 400, {error:'unexpected_body'}); return; }
        if (req.method === 'POST' && id) {
          const code = await serialize(async () => {
            const target = join(dir,id);
            try { await stat(target); return 409; } catch(e) { if ((e as NodeJS.ErrnoException).code !== 'ENOENT') throw e; }
            await rename(join(trash,id),target); return 200;
          });
          reply(res, code, {ok:code===200}); return;
        }
        reply(res,405,{error:'method'}); return;
      }
      if (req.method === 'GET' && !id) {
        reply(res,405,{error:'method'}); return;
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
        if (!['ZT01','ZT02','ZT03','ZT04'].includes(data.subarray(0,4).toString('ascii'))) { reply(res, 400, {error:'format'}); return; }
        const code = await serialize(async () => {
          try { const existing = await readFile(path); return existing.equals(data) ? 200 : 409; }
          catch (err) { if ((err as NodeJS.ErrnoException).code !== 'ENOENT') throw err; }
          try { await stat(join(trash,id)); return 409; } catch(e) { if ((e as NodeJS.ErrnoException).code !== 'ENOENT') throw e; }
          const names = (await readdir(dir)).filter(x => ID.test(x));
          const deleted = (await readdir(trash)).filter(x => ID.test(x));
          let size = 0; for (const name of names) size += (await stat(join(dir,name))).size;
          for (const name of deleted) size += (await stat(join(trash,name))).size;
          if (names.length + deleted.length >= 10000 || size + data.length > quota) return 507;
          const tmp = join(dir, '.tmp-' + randomUUID());
          try { await writeFile(tmp, data, {flag:'wx', mode:0o600, flush:true}); await rename(tmp,path); }
          finally { await unlink(tmp).catch(() => {}); }
          return 201;
        });
        reply(res, code, {ok:code < 300}); return;
      }
      if (req.method === 'DELETE') {
        const code = await serialize(async () => {
          // Individual encrypted chunks may belong to one or more snapshots.
          // Until authenticated reference management is implemented, never delete them.
          const handle = await open(path,'r');
          try {
            const header = Buffer.alloc(4);
            await handle.read(header,0,4,0);
            if (header.toString('ascii')==='ZT03') return 409;
          } finally { await handle.close(); }
          const target = join(trash,id);
          try { await stat(target); return 409; } catch(e) { if ((e as NodeJS.ErrnoException).code !== 'ENOENT') throw e; }
          await rename(path,target); return 200;
        });
        reply(res, code, {ok:code===200}); return;
      }
      reply(res, 405, {error:'method'});
    } catch (err) {
      if (!res.headersSent) reply(res, (err as NodeJS.ErrnoException).code === 'ENOENT' ? 404 : 500, {error:'request_failed'});
      else res.destroy();
    }
  };
  const opts={requestTimeout:30000,headersTimeout:10000,maxHeaderSize:8192};
  const server=tls?createHttpsServer({...opts,...tls,minVersion:'TLSv1.2'},handler):createServer(opts,handler);
  server.maxConnections = 16;
  return server;
}
