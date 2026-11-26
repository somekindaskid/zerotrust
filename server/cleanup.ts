import {readdir, lstat, unlink} from 'node:fs/promises';
import {join} from 'node:path';

const DEVICE=/^[a-f0-9]{32}$/;
const TEMP=/^\.tmp-[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i;

/** Only uncommitted server scratch files; never touch an actual object or trash. Call with the server stopped and operator lock held. */
export async function cleanupScratch(root:string,apply:boolean,now=Date.now()) {
  const report={candidates:0,bytes:0,removed:0};
  let dirs;
  try {dirs=await readdir(root,{withFileTypes:true});}
  catch(e){if((e as NodeJS.ErrnoException).code==='ENOENT')return report;throw e;}
  for(const d of dirs) {
    if(!d.isDirectory()||!DEVICE.test(d.name))continue;
    const dir=join(root,d.name);
    for(const item of await readdir(dir,{withFileTypes:true})) {
      if(!item.isFile()||!TEMP.test(item.name))continue;
      const path=join(dir,item.name);
      const s=await lstat(path);
      if(!s.isFile()||s.isSymbolicLink()||now-s.mtimeMs<24*60*60*1000)continue;
      report.candidates++;report.bytes+=s.size;
      if(apply){await unlink(path);report.removed++;}
    }
  }
  return report;
}
