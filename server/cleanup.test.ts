import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,mkdir,writeFile,utimes,access,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {cleanupScratch} from './cleanup.ts';

test('cleanup is dry-run first and preserves committed, trashed and recent files',async()=>{
  const root=await mkdtemp(join(tmpdir(),'zt-cleanup-'));
  try{
    const dir=join(root,'a'.repeat(32));
    await mkdir(join(dir,'.trash'),{recursive:true});
    const scratch=join(dir,'.tmp-12345678-1234-1234-1234-123456789abc');
    const recent=join(dir,'.tmp-12345678-1234-1234-1234-123456789abd');
    const object=join(dir,'b'.repeat(32));
    const trashed=join(dir,'.trash','c'.repeat(32));
    for(const f of [scratch,recent,object,trashed])await writeFile(f,Buffer.alloc(12));
    const past=new Date(Date.now()-48*60*60*1000);
    for(const f of [scratch,object,trashed])await utimes(f,past,past);
    assert.deepEqual(await cleanupScratch(root,false),{candidates:1,bytes:12,removed:0});
    await access(scratch);
    assert.deepEqual(await cleanupScratch(root,true),{candidates:1,bytes:12,removed:1});
    await assert.rejects(access(scratch));
    for(const f of [recent,object,trashed])await access(f);
  }finally{await rm(root,{recursive:true,force:true});}
});
