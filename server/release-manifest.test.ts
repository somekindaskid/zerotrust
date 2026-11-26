import {test} from 'node:test';
import assert from 'node:assert/strict';
import {generateKeyPairSync} from 'node:crypto';
import {mkdtemp,writeFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {artifactDigest,signRelease,verifyRelease,type Release} from './release-manifest.ts';
test('signed artifact metadata rejects tampering and wrong trust anchor',async()=>{
  const root=await mkdtemp(join(tmpdir(),'zt-release-'));
  try {
    const path=join(root,'fixture.bin');
    await writeFile(path,'synthetic fixture');
    const keys=generateKeyPairSync('ed25519');
    const privateKey=keys.privateKey.export({type:'pkcs8',format:'pem'}).toString();
    const publicKey=keys.publicKey.export({type:'spki',format:'pem'}).toString();
    const other=generateKeyPairSync('ed25519').publicKey.export({type:'spki',format:'pem'}).toString();
    const release:Release={schema:1,version:'0.1.0-dev',platform:'android',...await artifactDigest(path),commit:'a'.repeat(40)};
    const envelope=signRelease(release,privateKey);
    assert.deepEqual(await verifyRelease(envelope,publicKey,path,'android'),release);
    await assert.rejects(verifyRelease(envelope,other,path,'android'));
    await assert.rejects(verifyRelease(envelope,publicKey,path,'windows'));
    await assert.rejects(verifyRelease({...envelope,release:{...release,version:'0.2.0'}},publicKey,path,'android'));
    await writeFile(path,'modified fixture');
    await assert.rejects(verifyRelease(envelope,publicKey,path,'android'));
  }finally{await rm(root,{recursive:true,force:true});}
});
