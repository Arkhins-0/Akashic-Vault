// The app's feedback inbox. The app posts a message here; it is kept as a small text file in a
// private Blob store that only the developer can open (Vercel, Storage, akashic-feedback).
// Nothing is read back out through this site.
import { put, list } from '@vercel/blob';
import { createHmac, randomBytes } from 'node:crypto';

const KINDS = new Set(['Idea', 'Problem', 'Question']);
const MAX_TEXT = 1000;
const MAX_ABOUT = 80;
const MAX_BODY = 6000;
const PER_SENDER_A_DAY = 5;
const ALL_A_DAY = 300;
const KEEP_DAYS = 365;

const answer = (status, body) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });

/** The message in [raw], checked: { kind, text, about }, or { error }. */
export function check(raw) {
  let o;
  try { o = JSON.parse(raw); } catch { return { error: 'Not JSON' }; }
  if (!o || typeof o !== 'object' || Array.isArray(o)) return { error: 'Not a message' };
  const kind = typeof o.kind === 'string' ? o.kind : '';
  const text = typeof o.text === 'string' ? o.text.trim() : '';
  const about = typeof o.about === 'string' ? o.about.replace(/\s+/g, ' ').trim() : '';
  if (!KINDS.has(kind)) return { error: 'Unknown kind' };
  if (!text) return { error: 'Empty message' };
  if (text.length > MAX_TEXT) return { error: 'Message too long' };
  if (about.length > MAX_ABOUT) return { error: 'Version line too long' };
  return { kind, text, about };
}

export async function POST(request) {
  if (request.headers.get('x-akashic') !== 'feedback') return answer(400, { error: 'Not from the app' });
  const raw = await request.text();
  if (raw.length > MAX_BODY) return answer(413, { error: 'Too large' });
  const message = check(raw);
  if (message.error) return answer(400, { error: message.error });

  const now = new Date().toISOString();
  const day = now.slice(0, 10);
  // The sender's address is never kept. A scrambled mark of it, different every day and only
  // comparable inside this function, limits how many messages one sender can leave in a day.
  const address = (request.headers.get('x-forwarded-for') || '').split(',')[0].trim();
  const secret = process.env.BLOB_READ_WRITE_TOKEN || process.env.BLOB_STORE_ID || 'akashic';
  const mark = createHmac('sha256', secret).update(day + ' ' + address).digest('hex').slice(0, 10);

  try {
    const { blobs } = await list({ prefix: `feedback/${day}/`, limit: ALL_A_DAY });
    const mine = blobs.filter((b) => b.pathname.includes(`-${mark}-`)).length;
    if (blobs.length >= ALL_A_DAY || mine >= PER_SENDER_A_DAY) return answer(429, { error: 'Too many messages today' });

    const time = now.slice(11, 19).replace(/:/g, '');
    const name = `feedback/${day}/${time}-${message.kind.toLowerCase()}-${mark}-${randomBytes(3).toString('hex')}.txt`;
    const lines = [message.kind, now, message.about, '', message.text, ''];
    await put(name, lines.join('\n'), { access: 'private', contentType: 'text/plain; charset=utf-8', ttlDays: KEEP_DAYS });
  } catch {
    return answer(503, { error: 'The inbox is not available' });
  }
  return answer(200, { ok: true });
}
