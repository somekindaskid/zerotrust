import {createServer} from 'node:http';
import {createHash, timingSafeEqual} from 'node:crypto';
import {readdir, lstat} from 'node:fs/promises';
import {join} from 'node:path';
import {deviceBytes} from './chunks.ts';

const idPattern = /^[a-f0-9]{32}$/;
const sha = (value: string) => createHash('sha256').update(value).digest();
export async function storageStats(root: string, devices: Record<string,string>) {
  const rows: {device:string, objects:number, bytes:number}[] = [];
  for (const id of Object.keys(devices).filter(id=>idPattern.test(id)).sort()) {
    const dir = join(root,id);
    const names = await readdir(dir).catch(e=>{if(e.code==='ENOENT')return [];throw e;});
    let bytes=0, objects=0;
    for (const name of names.filter(n=>idPattern.test(n))) {
      const info = await lstat(join(dir,name)).catch(e=>{if(e.code==='ENOENT')return null;throw e;});
      if(info?.isFile()) {bytes+=info.size;objects++;}
    }
    const files=await readdir(join(dir,'files')).catch(e=>{if(e.code==='ENOENT')return [];throw e;});
    objects+=files.filter(x=>idPattern.test(x)).length;
    bytes=await deviceBytes(dir).catch(e=>{if(e.code==='ENOENT')return 0;throw e;});
    rows.push({device:id,objects,bytes});
  }
  return rows;
}
export function createAdminServer(root: string, devices: Record<string,string>, password: string, isBackupListening: ()=>boolean, quota=128*1024*1024) {
  if(!/^[A-Za-z0-9_-]{43}$/.test(password)) throw new Error('Invalid dashboard credential');
  const expected = sha('Basic '+Buffer.from('operator:'+password).toString('base64'));
  return createServer({requestTimeout:10000,headersTimeout:5000,maxHeaderSize:8192}, async(req,res)=>{
    res.setHeader('Cache-Control','no-store');
    res.setHeader('X-Content-Type-Options','nosniff');
    res.setHeader('X-Frame-Options','DENY');
    res.setHeader('Referrer-Policy','no-referrer');
    res.setHeader('Content-Security-Policy',"default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
    if(req.headers.host!=='127.0.0.1:'+req.socket.localPort || req.headers.origin || req.headers['sec-fetch-site']==='cross-site') {
      res.writeHead(403);res.end('Forbidden');return;
    }
    if(req.method!=='GET'||req.url!=='/') {res.writeHead(404);res.end('Not found');return;}
    if(!timingSafeEqual(expected,sha(req.headers.authorization||''))) {
      res.setHeader('WWW-Authenticate','Basic realm="zerotrust local operator", charset="UTF-8"');
      res.writeHead(401);res.end('Local operator authentication required');return;
    }
    try {
      const rows=await storageStats(root,devices);
      const objects=rows.reduce((n,r)=>n+r.objects,0);
      const bytes=rows.reduce((n,r)=>n+r.bytes,0);
      const mib=(n:number)=>(n/1048576).toFixed(2)+' MiB';
      const devicesHtml=rows.map(r=>'<tr><td><code>'+r.device+'</code></td><td>'+r.objects+'</td><td>'+mib(r.bytes)+'</td><td>'+Math.round(r.bytes/quota*100)+'%</td></tr>').join('');
      const html='<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>zerotrust | local dashboard</title><style>body{margin:0;background:#111214;color:#e8eaed;font:16px system-ui,sans-serif}main{max-width:1000px;margin:auto;padding:32px 20px}h1{font-size:36px;margin:0}p{color:#b0b6be;line-height:1.5}.cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:12px}.card,section{background:#1b1d20;border:1px solid #35383e;border-radius:16px;padding:18px}strong{display:block;font-size:27px;margin-top:8px}section{margin-top:16px;overflow:auto}table{width:100%;border-collapse:collapse;text-align:left}td,th{padding:12px 8px;border-bottom:1px solid #35383e}code{overflow-wrap:anywhere}a{color:#e8eaed}</style><main><h1>zerotrust</h1><p>LOCAL OPERATOR / DEVELOPMENT ONLY</p><div class="cards"><div class="card">Backup listener<strong>'+(isBackupListening()?'Online':'Offline')+'</strong></div><div class="card">Enrolled devices<strong>'+rows.length+'</strong></div><div class="card">Encrypted objects<strong>'+objects+'</strong></div><div class="card">Ciphertext stored<strong>'+mib(bytes)+'</strong></div></div><section><h2>Device storage</h2><p>Enrollment does not indicate a live connection. Revoked namespaces are excluded from totals.</p><table><thead><tr><th>Device ID</th><th>Objects</th><th>Storage</th><th>Quota used</th></tr></thead><tbody>'+devicesHtml+'</tbody></table></section><section><h2>Operator actions</h2><p>Read-only dashboard. Stop the backup service before using the existing local CLI to enroll or revoke devices. No decryption, download, deletion or remote access from this panel.</p><p><a href="/">Refresh status</a></p></section><p>Synthetic test files only. Loopback access. Not production ready.</p></main></html>';
      res.writeHead(200,{'Content-Type':'text/html; charset=utf-8'});res.end(html);
    } catch {res.writeHead(500);res.end('Status unavailable');}
  });
}
