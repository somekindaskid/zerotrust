export function normalizePairingEndpoint(input: string): string {
  if (typeof input !== 'string' || input.length > 512 || /[^\x21-\x7e]/.test(input)) throw new Error('Invalid pairing endpoint');
  const url = new URL(input);
  if (url.username || url.password || url.search || url.hash || (url.pathname !== '/' && url.pathname !== '')) throw new Error('Invalid pairing endpoint');
  if (url.protocol === 'http:' && input === 'http://127.0.0.1:8787') return input;
  if (url.protocol !== 'https:' || !url.hostname) throw new Error('Pairing requires HTTPS or the local USB tunnel');
  return url.origin;
}

/** Local credential transfer, not a recovery key or one-time enrolment protocol. */
export function pairingPayload(endpoint: string, device: string, token: string): string {
  if (!/^[a-f0-9]{32}$/.test(device) || !/^[A-Za-z0-9_-]{43}$/.test(token)) throw new Error('Invalid pairing credentials');
  return ['zerotrust-pair-v1',normalizePairingEndpoint(endpoint),device,token].join('\n');
}

export async function pairingMatrix(payload: string): Promise<{size:number; data:number[]}> {
  const {default: QRCode} = await import('qrcode');
  const qr = QRCode.create(payload,{errorCorrectionLevel:'M'});
  return {size:qr.modules.size,data:Array.from(qr.modules.data)};
}
