import {readFile} from 'node:fs/promises';
import {isIP} from 'node:net';
import {isAbsolute, dirname, resolve} from 'node:path';
import {X509Certificate, createPrivateKey, createPublicKey} from 'node:crypto';
import {createSecureContext, type TlsOptions} from 'node:tls';

export type HttpsConfig = {host:string; port:number; identity:string; tls:TlsOptions};

/** Local operator configuration only; never accepts credentials or content keys. */
export async function loadHttpsConfig(path: string): Promise<HttpsConfig> {
  const raw: unknown = JSON.parse(await readFile(path,'utf8'));
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) throw new Error('Invalid HTTPS configuration');
  const config = raw as Record<string,unknown>;
  const fields = ['host','port','identity','certFile','keyFile'];
  if (Object.keys(config).length !== fields.length || fields.some(key=>!Object.hasOwn(config,key))) throw new Error('Invalid HTTPS configuration fields');
  const {host,port,identity,certFile,keyFile} = config;
  if (typeof host !== 'string' || isIP(host) !== 4) throw new Error('HTTPS host must be an explicit IPv4 bind address');
  if (!Number.isSafeInteger(port) || (port as number) < 1 || (port as number) > 65535 || port === 8787 || port === 8788) throw new Error('Invalid HTTPS port; local ports are reserved');
  if (typeof identity !== 'string' || identity.length > 253 || !identity.length) throw new Error('Invalid HTTPS identity');
  if (isIP(identity) !== 4 && !/^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z](?:[a-z0-9-]{0,61}[a-z0-9])?$/i.test(identity)) throw new Error('HTTPS identity must be an IPv4 address or DNS hostname');
  if (typeof certFile !== 'string' || !certFile || typeof keyFile !== 'string' || !keyFile) throw new Error('HTTPS certificate and key file paths are required');
  const localPath = (file:string) => isAbsolute(file) ? file : resolve(dirname(path),file);
  const cert = await readFile(localPath(certFile));
  const key = await readFile(localPath(keyFile));
  try {
    const leaf = new X509Certificate(cert);
    const now = Date.now();
    if (!(Date.parse(leaf.validFrom) <= now && now < Date.parse(leaf.validTo))) throw new Error('HTTPS certificate is not currently valid');
    const matches = isIP(identity) === 4 ? leaf.checkIP(identity) : leaf.checkHost(identity,{subject:'never'});
    if (!matches) throw new Error('HTTPS certificate does not cover the configured identity');
    const privateKey = createPrivateKey(key);
    if (!leaf.publicKey.export({type:'spki',format:'der'}).equals(createPublicKey(privateKey).export({type:'spki',format:'der'}))) throw new Error('HTTPS certificate and private key do not match');
    const tls: TlsOptions = {cert,key,minVersion:'TLSv1.2'};
    createSecureContext(tls);
    return {host,port:port as number,identity,tls};
  } catch {
    key.fill(0);
    throw new Error('HTTPS certificate/key validation failed; check validity, identity, matching key and PEM format');
  }
}
