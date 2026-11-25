import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,mkdir,writeFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {storageReport} from './storage-report.ts';
test('report includes revoked ciphertext, trash and active empty devices but not hashes',async()=>{
  const root=await mkdtemp(join(tmpdir(),'zt-report-'));
  try {
    const active='a'.repeat(32),revoked='b'.repeat(32),empty='c'.repeat(32),object='d'.repeat(32);
    const hash='f'.repeat(64);
    await writeFile(join(root,'devices.json'),JSON.stringify({[active]:hash,[empty]:hash}));
    await mkdir(join(root,'objects',active,'.trash'),{recursive:true});
    await mkdir(join(root,'objects',revoked),{recursive:true});
    await writeFile(join(root,'objects',active,object),Buffer.alloc(10));
    await writeFile(join(root,'objects',active,'.trash',object),Buffer.alloc(20));
    await writeFile(join(root,'objects',revoked,object),Buffer.alloc(30));
    await writeFile(join(root,'objects',active,'not-an-object'),Buffer.alloc(50));
    const report=await storageReport(root,1024);
    assert.equal(report.totalBytes,60);
    assert.equal(report.devices.length,3);
    assert.equal(report.devices.find(d=>d.id===revoked)?.active,false);
    assert.equal(report.devices.find(d=>d.id===active)?.trashBytes,20);
    assert.equal(report.devices.find(d=>d.id===empty)?.totalBytes,0);
    assert.ok(!JSON.stringify(report).includes(hash));
    await assert.rejects(storageReport(root,1));
  } finally {await rm(root,{recursive:true,force:true});}
});
