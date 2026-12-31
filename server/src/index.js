// The server of Saqi-e-Kausar on Cloudflare. Four separate jobs:
//   Feedback: from the app and from the Telegram bot, sent to the developer at once.
//   Suggestions: quotes that users would like to see in the app, also sent to the developer at once.
//   Installs: an anonymous count with country and app version.
//   Announcements: written on the dashboard, read by the app.
// Names, messages and secrets are never written to a log.
import { DurableObject } from 'cloudflare:workers';
import { login, feedbackPage, suggestionsPage, MASOOMEEN, installsPage, newsPage, newsCheck, KINDS, DAYS } from './pages.js';

const DAY = 86400000;
const HELLO = 'Assalamu alaikum! Thank you for using Saqi-e-Kausar.\n\n' +
  'Write your feedback here: a mistake in a quote, a problem, or an idea. Screenshots are welcome too.';
const THANKS = 'Thank you! Your message is with the developer. A reply will come here.';
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

/** Everything is kept in one small database. */
export class Box extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.hits = new Map(); // only in memory, for the limits below
    this.sql = ctx.storage.sql;
    this.sql.exec(`CREATE TABLE IF NOT EXISTS feedback(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, via TEXT NOT NULL,
        who TEXT, contact TEXT, country TEXT, version TEXT, phone TEXT, text TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS installs(id TEXT PRIMARY KEY, first INTEGER NOT NULL, last INTEGER NOT NULL, country TEXT, version TEXT);
      CREATE TABLE IF NOT EXISTS suggestions(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, who TEXT, of INTEGER NOT NULL,
        source TEXT, country TEXT, version TEXT, text TEXT NOT NULL);
      CREATE TABLE IF NOT EXISTS updates(id INTEGER PRIMARY KEY);
      CREATE TABLE IF NOT EXISTS news(id INTEGER PRIMARY KEY AUTOINCREMENT, once TEXT UNIQUE, at INTEGER NOT NULL, end INTEGER NOT NULL,
        kind TEXT NOT NULL, country TEXT, title TEXT NOT NULL, text TEXT NOT NULL);`);
    ctx.blockConcurrencyWhile(async () => { if (await ctx.storage.getAlarm() === null) await ctx.storage.setAlarm(Date.now() + DAY); });
  }

  /** Every day: feedback and suggestions older than a year are deleted, as the privacy policy says. */
  async alarm() {
    this.sql.exec('DELETE FROM feedback WHERE at < ?', Date.now() - 364 * DAY);
    this.sql.exec('DELETE FROM suggestions WHERE at < ?', Date.now() - 364 * DAY);
    await this.ctx.storage.setAlarm(Date.now() + DAY);
  }

  /** True while `key` was used at most `max` times in the last `ms`. */
  allow(key, max, ms) {
    const now = Date.now();
    if (this.hits.size > 5000) this.hits.clear();
    const h = this.hits.get(key);
    if (!h || now - h.start > ms) { this.hits.set(key, { start: now, n: 1 }); return true; }
    return ++h.n <= max;
  }
  forget(key) { this.hits.delete(key); }

  install(id, country, version) {
    const now = Date.now();
    this.sql.exec(`INSERT INTO installs VALUES(?1, ?2, ?2, ?3, ?4)
      ON CONFLICT(id) DO UPDATE SET last = ?2, country = coalesce(?3, country), version = ?4`, id, now, country, version);
  }
  addFeedback(f) {
    this.sql.exec('INSERT INTO feedback(at, via, who, contact, country, version, phone, text) VALUES(?,?,?,?,?,?,?,?)',
      Date.now(), f.via, f.who ?? null, f.contact ?? null, f.country ?? null, f.version ?? null, f.phone ?? null, f.text);
  }
  removeFeedback(id) { this.sql.exec('DELETE FROM feedback WHERE id = ?', id); }

  addSuggestion(q) {
    this.sql.exec('INSERT INTO suggestions(at, who, of, source, country, version, text) VALUES(?,?,?,?,?,?,?)', Date.now(), q.who, q.of, q.source, q.country, q.version, q.text);
  }
  removeSuggestion(id) { this.sql.exec('DELETE FROM suggestions WHERE id = ?', id); }
  readSuggestions(page) {
    return {
      total: this.sql.exec('SELECT count(*) n FROM suggestions').one().n,
      rows: this.sql.exec('SELECT * FROM suggestions ORDER BY id DESC LIMIT 50 OFFSET ?', page * 50).toArray()
    };
  }

  /** `once` comes from the form, so pressing Send twice sends one announcement. */
  addNews(n) {
    const now = Date.now();
    this.sql.exec('INSERT OR IGNORE INTO news(once, at, end, kind, country, title, text) VALUES(?,?,?,?,?,?,?)',
      n.once, now, now + n.days * DAY, n.kind, n.country, n.title, n.text);
  }
  removeNews(id) { this.sql.exec('DELETE FROM news WHERE id = ?', id); }
  activeNews() { return this.sql.exec('SELECT id, at, end, kind, country, title, text FROM news WHERE end > ? ORDER BY id DESC LIMIT 10', Date.now()).toArray(); }
  readNews() {
    return {
      rows: this.sql.exec('SELECT * FROM news ORDER BY id DESC LIMIT 50').toArray(),
      countries: this.sql.exec("SELECT DISTINCT country FROM installs WHERE country IS NOT NULL AND country != 'XX'").toArray().map(r => r.country),
      phones: this.sql.exec('SELECT version, country, count(*) n FROM installs WHERE last > ? GROUP BY 1, 2', Date.now() - 7 * DAY).toArray()
    };
  }

  /** Telegram repeats an update until it is accepted, so each one is handled once. */
  seen(id) { return this.sql.exec('SELECT 1 FROM updates WHERE id = ?', id).toArray().length > 0; }
  markSeen(id) {
    this.sql.exec('INSERT OR IGNORE INTO updates VALUES(?)', id);
    this.sql.exec('DELETE FROM updates WHERE id < ?', id - 1000);
  }

  readFeedback(page) {
    return {
      total: this.sql.exec('SELECT count(*) n FROM feedback').one().n,
      rows: this.sql.exec('SELECT * FROM feedback ORDER BY id DESC LIMIT 50 OFFSET ?', page * 50).toArray()
    };
  }
  readInstalls() {
    const now = Date.now(), n = (q, ...a) => this.sql.exec(q, ...a).one().n;
    return {
      total: n('SELECT count(*) n FROM installs'),
      week: n('SELECT count(*) n FROM installs WHERE last > ?', now - 7 * DAY),
      month: n('SELECT count(*) n FROM installs WHERE last > ?', now - 30 * DAY),
      fresh: n('SELECT count(*) n FROM installs WHERE first > ?', now - 7 * DAY),
      countries: this.sql.exec(`SELECT coalesce(country, 'XX') country, count(*) n, sum(last > ?) active FROM installs
        GROUP BY 1 ORDER BY n DESC, 1`, now - 30 * DAY).toArray(),
      versions: this.sql.exec('SELECT version, count(*) n FROM installs GROUP BY 1 ORDER BY n DESC').toArray(),
      // Days are counted in Riyadh time.
      days: this.sql.exec(`SELECT (first + 10800000) / 86400000 day, count(*) n FROM installs WHERE first > ? GROUP BY 1`, now - 30 * DAY).toArray()
    };
  }
}

const box = env => env.BOX.get(env.BOX.idFromName('main'));
const json = (o, status = 200) => Response.json(o, { status, headers: { 'Cache-Control': 'no-store' } });
const cut = (v, n) => typeof v === 'string' ? v.trim().slice(0, n) : '';
const place = r => /^[A-Z][A-Z0-9]$/.test(r.cf?.country ?? '') ? r.cf.country : null;
const address = r => r.headers.get('CF-Connecting-IP') ?? 'local';
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
const digest = async t => hex(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(t)));
async function sign(secret, text) {
  const k = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return hex(await crypto.subtle.sign('HMAC', k, new TextEncoder().encode(text)));
}
/** Comparing digests takes the same time whatever was typed. */
async function same(a, b) {
  const [x, y] = await Promise.all([digest(a), digest(b)]);
  let d = 0;
  for (let i = 0; i < x.length; i++) d |= x.charCodeAt(i) ^ y.charCodeAt(i);
  return d === 0;
}
async function body(request, max) {
  if (Number(request.headers.get('Content-Length') ?? 0) > max) return null;
  const t = await request.text();
  if (t.length > max) return null;
  try { const o = JSON.parse(t); return o && typeof o === 'object' ? o : null; } catch { return null; }
}

/* ---- Telegram ---- */
class Refused extends Error {
  constructor(status) { super('Telegram ' + status); this.again = status === 0 || status === 429 || status >= 500; }
}
async function call(env, method, data) {
  let r;
  try {
    r = await fetch(`${env.TELEGRAM_API ?? 'https://api.telegram.org'}/bot${env.TELEGRAM_BOT_TOKEN}/${method}`,
      { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(data) });
  } catch { throw new Refused(0); }
  if (!r.ok) throw new Refused(r.status);
  return (await r.json()).result;
}
const tell = (env, chat, text) => call(env, 'sendMessage', { chat_id: chat, text: text.slice(0, 4096), link_preview_options: { is_disabled: true } });

async function fromOwner(env, m) {
  const to = m.reply_to_message, person = to?.from?.is_bot && /(?:^|\s)#u(\d+)(?:\s|$)/.exec((to.text ?? '').slice(0, 200))?.[1];
  if (!person) {
    if (!(m.text ?? '').startsWith('/start')) {
      await tell(env, env.TELEGRAM_CHAT_ID, 'To answer someone, swipe their message and reply to it. Feedback written inside the app cannot be answered here.');
    }
    return;
  }
  try {
    await call(env, 'copyMessage', { chat_id: Number(person), from_chat_id: Number(env.TELEGRAM_CHAT_ID), message_id: m.message_id });
  } catch (e) {
    if (e.again) throw e;
    await tell(env, env.TELEGRAM_CHAT_ID, 'Could not send this reply. The person may have blocked the bot.');
    return;
  }
  await tell(env, env.TELEGRAM_CHAT_ID, 'Reply sent.');
}
async function fromUser(env, m) {
  const b = box(env), id = m.from.id;
  if ((m.text ?? '').startsWith('/start')) { await tell(env, id, HELLO).catch(() => {}); return; }
  if (!await b.allow('t' + id, 20, 10 * 60000)) return;
  let who = [m.from.first_name, m.from.last_name].filter(Boolean).join(' ').slice(0, 80);
  if (m.from.username) who += ' (@' + m.from.username + ')';
  const head = `#u${id}\nFeedback from ${who}`;
  if (m.text) await tell(env, env.TELEGRAM_CHAT_ID, `${head}\n\n${m.text}`);
  else {
    const note = await tell(env, env.TELEGRAM_CHAT_ID, head);
    await call(env, 'copyMessage', { chat_id: env.TELEGRAM_CHAT_ID, from_chat_id: m.chat.id, message_id: m.message_id, reply_parameters: { message_id: note.message_id } })
      .catch(() => {});
  }
  await b.addFeedback({ via: 'Telegram', who, text: m.text ?? ((m.caption ? m.caption + '\n' : '') + '[Picture or file, see Telegram]') });
  if (await b.allow('thanks' + id, 1, 10 * 60000)) await tell(env, id, THANKS).catch(() => {});
}
async function telegram(request, env) {
  if (!env.TELEGRAM_BOT_TOKEN || !env.TELEGRAM_CHAT_ID) return new Response('', { status: 503 });
  if (!await same(request.headers.get('X-Telegram-Bot-Api-Secret-Token') ?? '', await digest(env.TELEGRAM_BOT_TOKEN + ':webhook'))) return new Response('', { status: 403 });
  const u = await body(request, 200000), m = u?.message, b = box(env);
  if (!m || !Number.isInteger(u.update_id) || m.chat?.type !== 'private' || !m.from || m.from.is_bot || await b.seen(u.update_id)) return new Response('');
  try {
    await (String(m.from.id) === String(env.TELEGRAM_CHAT_ID) ? fromOwner(env, m) : fromUser(env, m));
  } catch (e) {
    // A passing problem: Telegram sends the same message again in a moment.
    if (!(e instanceof Refused) || e.again) return new Response('', { status: 503 });
  }
  await b.markSeen(u.update_id);
  return new Response('');
}

/* ---- the app ---- */
async function hello(request, env) {
  const o = await body(request, 500), b = box(env);
  if (!o || !UUID.test(o.id ?? '')) return json({ ok: false }, 400);
  if (!await b.allow('i' + address(request), 60, 3600000)) return json({ ok: false }, 429);
  await b.install(o.id, place(request), cut(o.version, 12) || '?');
  return json({ ok: true });
}
async function appFeedback(request, env) {
  const o = await body(request, 12000), b = box(env), text = cut(o?.text, 2000);
  if (text.length < 3) return json({ ok: false }, 400);
  if (!await b.allow('f' + address(request), 6, 3600000)) return json({ ok: false }, 429);
  const f = { via: 'App', text, who: cut(o.name, 100) || null, contact: cut(o.contact, 100) || null, country: place(request), version: cut(o.version, 12), phone: cut(o.phone, 60) };
  await b.addFeedback(f);
  const about = [f.country && new Intl.DisplayNames('en', { type: 'region' }).of(f.country), f.version && 'app ' + f.version, f.phone].filter(Boolean).join(' · ');
  // It is already kept above, so a problem at Telegram loses nothing.
  await tell(env, env.TELEGRAM_CHAT_ID, `Feedback from the app\n${about}\nName: ${f.who ?? 'not given'}${f.contact ? '\nContact: ' + f.contact : ''}\n\n${text}`).catch(() => {});
  return json({ ok: true });
}

async function suggest(request, env) {
  const o = await body(request, 12000), b = box(env), text = cut(o?.text, 2000);
  if (text.length < 8) return json({ ok: false }, 400);
  if (!await b.allow('s' + address(request), 10, 3600000)) return json({ ok: false }, 429);
  const q = { text, of: Number.isInteger(o.of) && MASOOMEEN[o.of] ? o.of : 0, source: cut(o.source, 200) || null, who: cut(o.name, 100) || null, country: place(request), version: cut(o.version, 12) || null };
  await b.addSuggestion(q);
  const about = [q.country && new Intl.DisplayNames('en', { type: 'region' }).of(q.country), q.version && 'app ' + q.version].filter(Boolean).join(' · ');
  await tell(env, env.TELEGRAM_CHAT_ID, `Suggested quote\n${about}\nSaid by: ${MASOOMEEN[q.of]}\nSource: ${q.source ?? 'not given'}\nName: ${q.who ?? 'not given'}\n\n${text}`).catch(() => {});
  return json({ ok: true });
}

/* The active announcements are kept in memory for a minute, so many phones cost little. */
let kept = { at: 0, rows: [] };
/** How often the app asks, in minutes. The free plan allows 100,000 requests a day: about 2,000 phones at 30 minutes. Raise it when there are more. */
const EVERY = 30;
/** When the app is in the Play Store, write its address here: https://play.google.com/store/apps/details?id=com.wajahatali.saqiekausar
 *  From then on every phone shares that link with its pictures, without an update of the app. */
const STORE = '';
/** Roughly where this connection is, for the prayer times. It only goes back to the phone that asked and is not kept. */
function where(r) {
  const lat = Number(r.cf?.latitude), lon = Number(r.cf?.longitude);
  return r.cf?.latitude && r.cf?.longitude && Math.abs(lat) <= 90 && Math.abs(lon) <= 180 ? { lat, lon } : null;
}
async function news(request, env) {
  const now = Date.now();
  if (now - kept.at > 60000 || now < kept.at) kept = { at: now, rows: await box(env).activeNews() };
  const here = place(request);
  return json({ every: EVERY, link: STORE, here: where(request), news: kept.rows.filter(n => n.end > now && (!n.country || n.country === here)).map(({ country, ...n }) => n) });
}
/** What was typed in the form, or a sentence that says what is missing. */
function readNews(f, countries) {
  const n = { once: cut(f.get('once'), 40), kind: cut(f.get('kind'), 20), days: Number(f.get('days')), country: cut(f.get('country'), 2) || null,
    title: cut(f.get('title'), 200).replace(/\s+/g, ' '), text: cut(f.get('text'), 3000).replace(/\r\n/g, '\n') };
  const error = !n.title ? 'Please write a title.' : n.title.length > 120 ? 'The title is too long. Use 120 letters or less.' : n.text.length > 1500 ? 'The message is too long. Use 1500 letters or less.'
    : !KINDS[n.kind] || !DAYS.includes(n.days) || !UUID.test(n.once) || (n.country && !countries.includes(n.country)) ? 'Something was missing. Please check the form again.' : '';
  return { n, error };
}

/* ---- the private dashboard ---- */
const page = (html, status = 200, extra = {}) => new Response(html, { status, headers: {
  'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'X-Robots-Tag': 'noindex', 'Referrer-Policy': 'same-origin', 'X-Content-Type-Options': 'nosniff',
  'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'", ...extra } });
const go = (to, extra = {}) => new Response(null, { status: 303, headers: { Location: to, ...extra } });
async function inside(request, env) {
  const [end, mark] = (/(?:^|;\s*)s=(\d+)\.([0-9a-f]+)/.exec(request.headers.get('Cookie') ?? '') ?? []).slice(1);
  return !!end && Number(end) > Date.now() && same(mark, await sign(env.DASHBOARD_PASSWORD, 'session ' + end));
}
async function dashboard(request, env, url) {
  if (!env.DASHBOARD_PASSWORD) return new Response('', { status: 404 });
  const b = box(env), post = request.method === 'POST', path = url.pathname;
  if (post && request.headers.get('Origin') !== url.origin) return new Response('', { status: 403 });
  if (path === '/login' && post) {
    const key = 'l' + address(request);
    if (!await b.allow(key, 8, 15 * 60000) || !await b.allow('login', 100, 15 * 60000)) return page(login('Too many tries. Wait 15 minutes.'), 429);
    const typed = String((await request.formData()).get('password') ?? '').trim();
    if (!await same(typed, env.DASHBOARD_PASSWORD)) return page(login('Wrong password.'), 401);
    await b.forget(key);
    const end = Date.now() + 30 * DAY;
    return go('/feedback', { 'Set-Cookie': `s=${end}.${await sign(env.DASHBOARD_PASSWORD, 'session ' + end)}; Path=/; Max-Age=2592000; HttpOnly; Secure; SameSite=Lax` });
  }
  if (!await inside(request, env)) return path === '/dashboard' ? page(login('')) : go('/dashboard');
  if (path === '/logout' && post) return go('/dashboard', { 'Set-Cookie': 's=; Path=/; Max-Age=0; HttpOnly; Secure; SameSite=Lax' });
  if (path === '/feedback/delete' && post) {
    await b.removeFeedback(Number((await request.formData()).get('id')) || 0);
    return go('/feedback');
  }
  if (path === '/suggestions/delete' && post) {
    await b.removeSuggestion(Number((await request.formData()).get('id')) || 0);
    return go('/suggestions');
  }
  if (path === '/announcements/delete' && post) {
    await b.removeNews(Number((await request.formData()).get('id')) || 0);
    kept.at = 0;
    return go('/announcements');
  }
  /* Written first, then shown once more, and only then sent. */
  if (path === '/announcements' && post) {
    const f = await request.formData(), s = await b.readNews(), { n, error } = readNews(f, s.countries);
    if (error || f.get('step') === 'edit') return page(newsPage(s, n, error), error ? 400 : 200);
    if (f.get('step') !== 'send') return page(newsCheck(s, n));
    await b.addNews(n);
    kept.at = 0;
    return go('/announcements');
  }
  if (path === '/announcements') return page(newsPage(await b.readNews(), { once: crypto.randomUUID() }, ''));
  if (path === '/dashboard') return go('/feedback');
  const n = Math.min(1000, Math.max(0, parseInt(url.searchParams.get('page'), 10) || 0));
  if (path === '/feedback') return page(feedbackPage(await b.readFeedback(n), n));
  if (path === '/suggestions') return page(suggestionsPage(await b.readSuggestions(n), n));
  if (path === '/installs') return page(installsPage(await b.readInstalls()));
  return new Response('', { status: 404 });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url), post = request.method === 'POST';
    try {
      if (url.pathname === '/health') return json({ ok: !!(env.TELEGRAM_BOT_TOKEN && env.TELEGRAM_CHAT_ID && env.DASHBOARD_PASSWORD) });
      if (url.pathname === '/telegram' && post) return await telegram(request, env);
      if (url.pathname === '/api/install' && post) return await hello(request, env);
      if (url.pathname === '/api/feedback' && post) return await appFeedback(request, env);
      if (url.pathname === '/api/suggest' && post) return await suggest(request, env);
      if (url.pathname === '/api/news' && request.method === 'GET') return await news(request, env);
      if (['/announcements', '/announcements/delete', '/dashboard', '/login', '/logout', '/feedback', '/feedback/delete', '/suggestions', '/suggestions/delete', '/installs'].includes(url.pathname)) return await dashboard(request, env, url);
      return new Response('', { status: 404 });
    } catch (e) {
      console.error('failed', url.pathname, e?.name);
      return new Response('', { status: 500 });
    }
  }
};
