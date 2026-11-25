import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp, rm, readFile} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomBytes, createHash} from 'node:crypto';
import {createBackupServer} from './server.ts';
test('authenticated ciphertext storage, isolation, retry, delete', async () => {
  const root = await mkdtemp(join(tmpdir(),'zt-'));
  const a = randomBytes(16).toString('hex'), b = randomBytes(16).toString('hex');
  const token = randomBytes(32).toString('base64url');
  const hash = createHash('sha256').update(token).digest('hex');
  const server = await createBackupServer(root,{[a]:hash});
  await new Promise<void>(resolve => server.listen(0,'127.0.0.1',resolve));
  try {
    const address = server.address(); assert.ok(address && typeof address !== 'string');
    const base = 'http://127.0.0.1:'+address.port+'/v1/devices/';
    const id = randomBytes(16).toString('hex'); const url = base+a+'/objects/'+id;
    const headers = {Authorization:'Bearer '+token, 'Content-Type':'application/octet-stream'};
    const data = Buffer.concat([Buffer.from('ZT01'),randomBytes(64)]);
    assert.equal((await fetch(url)).status,401);
    assert.equal((await fetch(base+b+'/objects/'+id,{headers})).status,401);
    assert.equal((await fetch(url,{method:'PUT',headers,body:Buffer.alloc(36)})).status,400);
    assert.equal((await fetch(url,{method:'PUT',headers,body:data})).status,201);
    assert.equal((await fetch(url,{method:'PUT',headers,body:data})).status,200);
    assert.equal((await fetch(url,{method:'PUT',headers,body:Buffer.concat([Buffer.from('ZT01'),randomBytes(64)])})).status,409);
    assert.deepEqual(await readFile(join(root,a,id)),data);
    assert.deepEqual(Buffer.from(await (await fetch(url,{headers})).arrayBuffer()),data);
    assert.deepEqual(await (await fetch(base+a+'/objects',{headers})).json(),{objects:[id]});
    assert.equal((await fetch(url,{method:'DELETE',headers})).status,200);
    assert.equal((await fetch(url,{headers})).status,404);
  } finally {await new Promise<void>(resolve=>server.close(()=>resolve())); await rm(root,{recursive:true,force:true});}
});
