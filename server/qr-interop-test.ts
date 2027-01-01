import {spawn} from 'node:child_process';
import {randomBytes} from 'node:crypto';
import {pairingPayload,pairingMatrix} from './pairing.ts';

const [jar,core] = process.argv.slice(2);
if(!jar || !core) throw new Error('Provide interop test JAR and ZXing core JAR');
const device=randomBytes(16).toString('hex');
const qr=await pairingMatrix(pairingPayload('https://backup.example.com',device,randomBytes(32).toString('base64url')));
const child=spawn('java',['-cp',jar+':'+core,'life.zerotrust.dev.QrInteropTestKt'],{stdio:['pipe','pipe','pipe']});
child.stdin.end(qr.size+'\n'+qr.data.join('')+'\n'+device+'\n');
let success=false;
child.stdout.setEncoding('utf8');child.stdout.on('data',x=>{if(x.includes('PASS:'))success=true;});
child.stderr.resume();
const timer=setTimeout(()=>child.kill(),10000);
try {
  const code=await new Promise<number|null>((ok,fail)=>{child.once('close',ok);child.once('error',fail);});
  if(code!==0 || !success) throw new Error('QR interoperability failed (synthetic diagnostics withheld)');
  console.log('PASS: Node QR to Android ZXing/Kotlin pairing parser');
} finally {clearTimeout(timer);}
