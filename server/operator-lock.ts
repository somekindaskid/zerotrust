import {open,readFile,unlink} from 'node:fs/promises';
import {hostname} from 'node:os';

export async function inspectOperatorLock(path:string){
 let raw:string;
 try{raw=await readFile(path,'utf8');}catch(e){if((e as NodeJS.ErrnoException).code==='ENOENT')return {state:'absent' as const};throw e;}
 let pid:number;
 try{const parsed=JSON.parse(raw);pid=typeof parsed==='number'?parsed:parsed.pid;if(typeof parsed==='object'&&parsed.host!==hostname())return {state:'unknown' as const};}
 catch{return {state:'unknown' as const};}
 if(!Number.isSafeInteger(pid)||pid<1)return {state:'unknown' as const};
 try{process.kill(pid,0);return {state:'active' as const,pid};}
 catch(e){return (e as NodeJS.ErrnoException).code==='ESRCH'?{state:'stale' as const,pid}:{state:'unknown' as const,pid};}
}
export async function recoverOperatorLock(path:string){
 const before=await readFile(path,'utf8').catch(e=>{if(e.code==='ENOENT')return null;throw e;});
 if(before===null)return;
 const status=await inspectOperatorLock(path);
 if(status.state!=='stale')throw new Error('Lock owner is active or cannot be verified; close the other operator normally. No lock removed.');
 if(await readFile(path,'utf8')!==before)throw new Error('Lock changed; retry inspection');
 await unlink(path);
}
export async function acquireOperatorLock(path:string){
 const handle=await open(path,'wx',0o600);
 try{await handle.writeFile(JSON.stringify({pid:process.pid,host:hostname()}));}finally{await handle.close();}
}
