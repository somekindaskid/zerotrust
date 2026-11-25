import {createHash,createPrivateKey,createPublicKey,sign,verify} from 'node:crypto';
import {createReadStream} from 'node:fs';
import {readFile,writeFile,stat} from 'node:fs/promises';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';

type Platform='android'|'windows';
export type Release={schema:1;version:string;platform:Platform;sha256:string;size:number;commit:string};
function canonical(r:Release):Buffer {
  if(!r||r.schema!==1||typeof r.version!=='string'||!/^[0-9]+\.[0-9]+\.[0-9]+(?:-[a-z0-9.]+)?$/.test(r.version)||r.version.length>64||
     !['android','windows'].includes(r.platform)||typeof r.sha256!=='string'||!/^[a-f0-9]{64}$/.test(r.sha256)||
     !Number.isSafeInteger(r.size)||r.size<=0||typeof r.commit!=='string'||!/^[a-f0-9]{40}$/.test(r.commit)) throw new Error('Invalid manifest');
  if(Object.keys(r).sort().join(',')!=='commit,platform,schema,sha256,size,version') throw new Error('Unknown fields');
  return Buffer.from(JSON.stringify({schema:1,version:r.version,platform:r.platform,sha256:r.sha256,size:r.size,commit:r.commit}),'utf8');
}
export async function artifactDigest(path:string) {
  const s=await stat(path);
  if(!s.isFile()||s.size<=0) throw new Error('Invalid artifact');
  const hash=createHash('sha256');let size=0;
  for await(const chunk of createReadStream(path)){hash.update(chunk);size+=chunk.length;}
  if(size!==s.size) throw new Error('Artifact changed while reading');
  return {sha256:hash.digest('hex'),size};
}
export function signRelease(r:Release,pem:string) {
  const key=createPrivateKey(pem);
  if(key.asymmetricKeyType!=='ed25519') throw new Error('Expected Ed25519 key');
  return {release:r,signature:sign(null,canonical(r),key).toString('base64')};
}
export async function verifyRelease(input:unknown,pem:string,artifact:string,expected:Platform) {
  if(!input||typeof input!=='object'||Array.isArray(input)) throw new Error('Invalid signed envelope');
  if(Object.keys(input).sort().join(',')!=='release,signature') throw new Error('Invalid envelope fields');
  const {release,signature}=input as {release:Release;signature:string};
  if(typeof signature!=='string'||!/^[A-Za-z0-9+/]{86}==$/.test(signature)) throw new Error('Invalid signature encoding');
  const key=createPublicKey(pem);
  if(key.asymmetricKeyType!=='ed25519') throw new Error('Expected Ed25519 public key');
  if(release.platform!==expected||!verify(null,canonical(release),key,Buffer.from(signature,'base64'))) throw new Error('Signature or platform mismatch');
  const digest=await artifactDigest(artifact);
  if(digest.sha256!==release.sha256||digest.size!==release.size) throw new Error('Artifact digest mismatch');
  return release;
}
if(process.argv[1]&&import.meta.url===pathToFileURL(resolve(process.argv[1])).href) {
  try {
    const [cmd,platform,artifact,manifest,key,version,commit]=process.argv.slice(2);
    if(platform!=='android'&&platform!=='windows')throw new Error('Invalid platform');
    if(cmd==='sign'){
      const release:Release={schema:1,version,platform,...await artifactDigest(artifact),commit};
      await writeFile(manifest,JSON.stringify(signRelease(release,await readFile(key,'utf8')),null,2)+'\n',{flag:'wx'});
      console.log('Signed manifest written.');
    }else if(cmd==='verify'){
      if((await stat(manifest)).size>16384)throw new Error('Oversized manifest');
      const release=await verifyRelease(JSON.parse(await readFile(manifest,'utf8')),await readFile(key,'utf8'),artifact,platform);
      console.log('Verified '+release.platform+' '+release.version+' ('+release.commit+')');
    }else throw new Error('Use sign|verify PLATFORM ARTIFACT MANIFEST KEY [VERSION COMMIT]');
  }catch(e){console.error('Release verification/signing failed: '+(e instanceof Error?e.message:'unknown error'));process.exitCode=1;}
}
