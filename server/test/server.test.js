import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { Miniflare } from 'miniflare';

const sent = []; let broken = 0;
const tg = http.createServer((q, r) => { let b = ''; q.on('data', d => b += d); q.on('end', () => {
  const m = q.url.split('/').pop(); if (broken) { r.statusCode = broken; return r.end('{}'); }
  sent.push([m, JSON.parse(b)]); r.end(JSON.stringify({ ok: true, result: { message_id: sent.length } })); }); });
await new Promise(ok => tg.listen(0, '127.0.0.1', ok));
execFileSync('npx', ['wrangler', 'deploy', '--dry-run', '--outdir', '.out'], { stdio: 'pipe', env: { ...process.env, WRANGLER_SEND_METRICS: 'false' } });
const TOKEN = '1:t', H = 'https://x.test', mf = new Miniflare({ modules: true, modulesRules: [{ type: 'ESModule', include: ['**/*.js'] }], scriptPath: '.out/index.js', compatibilityDate: '2025-10-01',
  durableObjects: { BOX: { className: 'Box', useSQLite: true } }, bindings: { TELEGRAM_BOT_TOKEN: TOKEN, TELEGRAM_CHAT_ID: '99', DASHBOARD_PASSWORD: 'correct horse battery', TELEGRAM_API: `http://127.0.0.1:${tg.address().port}` } });
after(async () => { await mf.dispose(); tg.close(); });
const post = (p, o, h = {}, cf = { country: 'SA' }, ip = '1.1.1.1') => mf.dispatchFetch(H + p, { method: 'POST', body: typeof o === 'string' ? o : JSON.stringify(o), headers: { 'CF-Connecting-IP': ip, ...h }, cf, redirect: 'manual' });
const hook = createHash('sha256').update(TOKEN + ':webhook').digest('hex');
let up = 0;
const say = (from, extra, id = ++up) => post('/telegram', { update_id: id, message: { message_id: 7, chat: { id: from, type: 'private' }, from: { id: from, first_name: 'Ali', username: 'ali' }, ...extra } }, { 'X-Telegram-Bot-Api-Secret-Token': hook });
const id = n => '00000000-0000-4000-8000-' + String(n).padStart(12, '0');
let cookie = '';
const see = p => mf.dispatchFetch(H + p, { headers: { Cookie: cookie }, redirect: 'manual' });

test('health', async () => assert.deepEqual(await (await mf.dispatchFetch(H + '/health')).json(), { ok: true }));
test('feedback from the app reaches the developer', async () => {
  const r = await post('/api/feedback', { text: 'صبر quote <b>typo</b>', name: 'Ali Raza', version: '1.7.0', phone: 'Samsung S26 Ultra' });
  assert.equal(r.status, 200);
  const [m, d] = sent.at(-1); assert.equal(m, 'sendMessage'); assert.equal(d.chat_id, '99'); assert.match(d.text, /Saudi Arabia · app 1\.7\.0 · Samsung S26 Ultra\nName: Ali Raza\n\nصبر/);
  assert.equal((await post('/api/feedback', { text: ' ' })).status, 400); assert.equal((await post('/api/feedback', 'x')).status, 400);
  assert.equal((await post('/api/feedback', { text: 'a'.repeat(20000) })).status, 400);
});
test('app feedback is limited, and kept when Telegram is down', async () => {
  broken = 500; assert.equal((await post('/api/feedback', { text: 'kept while down' }, {}, {}, '2.2.2.2')).status, 200); broken = 0;
  for (let i = 0; i < 5; i++) await post('/api/feedback', { text: 'again ' + i }, {}, {}, '2.2.2.2');
  assert.equal((await post('/api/feedback', { text: 'too many' }, {}, {}, '2.2.2.2')).status, 429);
});
test('telegram both ways', async () => {
  assert.equal((await post('/telegram', { update_id: 1 }, { 'X-Telegram-Bot-Api-Secret-Token': 'no' })).status, 403);
  await say(5, { text: '/start' }); assert.match(sent.at(-1)[1].text, /^Assalamu/); assert.equal(sent.at(-1)[1].chat_id, 5);
  await say(5, { text: 'hello' }); assert.match(sent.at(-2)[1].text, /^#u5\nFeedback from Ali \(@ali\)\n\nhello/); assert.match(sent.at(-1)[1].text, /^Thank you/);
  let n = sent.length; await say(5, { text: 'hello' }, up); assert.equal(sent.length, n, 'a repeat is ignored');
  await say(5, { photo: [], caption: 'see' }); assert.equal(sent.at(-1)[0], 'copyMessage');
  await say(99, { text: 'answer', reply_to_message: { from: { is_bot: true }, text: '#u5\nFeedback from Ali' } }); assert.equal(sent.at(-2)[0], 'copyMessage'); assert.equal(sent.at(-2)[1].chat_id, 5); assert.equal(sent.at(-1)[1].text, 'Reply sent.');
  n = sent.length; await say(5, { text: '#u7 hi', reply_to_message: { from: { is_bot: true }, text: '#u7' } }); assert.equal(sent.at(-1)[1].chat_id, '99', 'only the developer can answer people');
  broken = 500; const k = ++up; assert.equal((await say(6, { text: 'later' }, k)).status, 503); broken = 0; assert.equal((await say(6, { text: 'later' }, k)).status, 200); assert.match(sent.at(-2)[1].text, /later/);
});
test('suggested quotes have their own section and reach the developer', async () => {
  assert.equal((await post('/api/suggest', { text: 'علم نور ہے <i>x</i>', of: 3, source: 'Nahj al-Balagha', name: 'Zahra', version: '1.17.0' }, {}, { country: 'PK' }, '4.4.4.4')).status, 200);
  const [m, d] = sent.at(-1); assert.equal(m, 'sendMessage'); assert.equal(d.chat_id, '99'); assert.match(d.text, /^Suggested quote\nPakistan · app 1\.17\.0\nSaid by: Imam Ali \(a\.s\.\)\nSource: Nahj al-Balagha\nName: Zahra\n\nعلم/);
  for (const bad of [{ text: 'short' }, {}, 'x', { text: 'a'.repeat(20000) }]) assert.equal((await post('/api/suggest', bad, {}, {}, '4.4.4.4')).status, 400);
  broken = 500; assert.equal((await post('/api/suggest', { text: 'kept without telegram', of: 99, source: {}, name: 5 }, {}, {}, '5.5.5.5')).status, 200); broken = 0;
  for (let i = 0; i < 9; i++) await post('/api/suggest', { text: 'again and again' }, {}, {}, '5.5.5.5');
  assert.equal((await post('/api/suggest', { text: 'again and again' }, {}, {}, '5.5.5.5')).status, 429);
});
test('installs are counted once each', async () => {
  for (let i = 0; i < 3; i++) await post('/api/install', { id: id(1), version: '1.7.0' });
  await post('/api/install', { id: id(2), version: '1.7.0' }, {}, { country: 'PK' }); await post('/api/install', { id: id(3), version: '1.7.1' }, {}, { country: 'PK' }); await post('/api/install', { id: id(4), version: '1.7.0' }, {}, { country: 'XX' });
  assert.equal((await post('/api/install', { id: 'x' })).status, 400);
});
test('the dashboard is private and has two separate sections', async () => {
  for (const p of ['/feedback', '/suggestions', '/installs']) { const r = await see(p); assert.equal(r.status, 303); assert.equal(r.headers.get('Location'), '/dashboard'); }
  const form = { 'Content-Type': 'application/x-www-form-urlencoded', Origin: H };
  assert.equal((await post('/login', 'password=no', form)).status, 401);
  assert.equal((await post('/login', 'password=correct+horse+battery', { ...form, Origin: 'https://evil.test' })).status, 403);
  cookie = 's=99999999999999.' + '0'.repeat(64); assert.equal((await see('/installs')).status, 303, 'made up cookie');
  const r = await post('/login', 'password=correct+horse+battery', form); assert.equal(r.status, 303); assert.match(r.headers.get('Set-Cookie'), /HttpOnly; Secure/); cookie = r.headers.get('Set-Cookie').split(';')[0];
  const f = await (await see('/feedback')).text(), i = await (await see('/installs')).text();
  assert.match(f, /&#60;b&#62;typo/); assert.match(f, /kept while down/); assert.doesNotMatch(f, /All installs/); assert.doesNotMatch(i, /typo/);
  assert.match(i, /<b>4<\/b><span class="m">All installs/); assert.match(i, /Pakistan<\/td><td>2</); assert.match(i, /Saudi Arabia<\/td><td>1</); assert.match(i, /Unknown/);
  const q = await (await see('/suggestions')).text(), qs = q.split('<article').length; assert.match(q, /&#60;i&#62;x/); assert.match(q, /Imam Ali \(a\.s\.\)/); assert.match(q, /kept without telegram/); assert.doesNotMatch(q, /typo/); assert.doesNotMatch(f, /Nahj al-Balagha/);
  assert.equal((await mf.dispatchFetch(H + '/suggestions/delete', { method: 'POST', body: 'id=1', headers: { ...form, Cookie: cookie, Origin: 'https://evil.test' }, redirect: 'manual' })).status, 403);
  assert.equal((await mf.dispatchFetch(H + '/suggestions/delete', { method: 'POST', body: 'id=1', headers: { ...form, Cookie: cookie }, redirect: 'manual' })).status, 303);
  assert.equal((await (await see('/suggestions')).text()).split('<article').length, qs - 1);
  const first = /name="id" value="(\d+)"/.exec(f)[1], count = f.split('<article').length;
  assert.equal((await mf.dispatchFetch(H + '/feedback/delete', { method: 'POST', body: 'id=' + first, headers: { ...form, Cookie: cookie }, redirect: 'manual' })).status, 303);
  assert.equal((await (await see('/feedback')).text()).split('<article').length, count - 1);
  if (process.env.SHOW) { const fs = await import('node:fs'); fs.writeFileSync('/tmp/f.html', f); fs.writeFileSync('/tmp/i.html', i); fs.writeFileSync('/tmp/q.html', q); fs.writeFileSync('/tmp/l.html', await (await mf.dispatchFetch(H + '/dashboard')).text()); }
  for (let k = 0; k < 9; k++) await post('/login', 'password=no', form, {}, '3.3.3.3');
  assert.equal((await post('/login', 'password=correct+horse+battery', form, {}, '3.3.3.3')).status, 429);
});

test('announcements: checked first, sent once, only to the right country, and deleted', async () => {
  const form = { 'Content-Type': 'application/x-www-form-urlencoded', Origin: H, Cookie: cookie }, news = async c => (await (await mf.dispatchFetch(H + '/api/news', { cf: { country: c, latitude: '', longitude: '' } })).json());
  const send = o => post('/announcements', new URLSearchParams({ once: id(900), kind: 'dua', days: '3', country: '', title: 'زلزلہ <b>دعا</b>', text: 'سب دعا کریں', ...o }).toString(), form);
  assert.deepEqual(await news('SA'), { every: 30, link: '', here: null, news: [] });
  assert.equal((await post('/announcements', 'title=x&step=send', { ...form, Cookie: '' })).status, 303, 'only after signing in');
  assert.equal((await post('/announcements', 'title=x&step=send', { ...form, Origin: 'https://evil.test' })).status, 403);
  assert.equal((await mf.dispatchFetch(H + '/announcements', { redirect: 'manual' })).status, 303);
  const page = await (await see('/announcements')).text(); assert.match(page, /name="once" value="[0-9a-f-]{36}"/); assert.match(page, /Pakistan<\/option>/);
  const check = await send({}), html = await check.text(); assert.equal(check.status, 200); assert.match(html, /Is this right\?/); assert.match(html, /&#60;b&#62;/); assert.deepEqual((await news('SA')).news, [], 'not sent before the second step');
  for (const bad of [{ title: ' ' }, { days: '999' }, { kind: 'x' }, { country: 'ZZ' }, { once: 'x' }, { title: 'a'.repeat(130) }]) assert.equal((await send({ step: 'send', ...bad })).status, 400);
  assert.equal((await send({ step: 'send' })).status, 303); assert.equal((await send({ step: 'send' })).status, 303);
  let n = (await news('SA')).news; assert.equal(n.length, 1, 'pressing twice sends one'); assert.equal(n[0].title, 'زلزلہ <b>دعا</b>'); assert.equal(n[0].kind, 'dua'); assert.ok(n[0].end - n[0].at === 3 * 86400000); assert.equal('country' in n[0], false);
  await send({ step: 'send', once: id(901), country: 'PK', title: 'Pakistan only', text: '' });
  assert.equal((await news('PK')).news.length, 2); assert.equal((await news('SA')).news.length, 1);
  if (process.env.SHOW) { const fs = await import('node:fs'); fs.writeFileSync('/tmp/n.html', await (await see('/announcements')).text()); fs.writeFileSync('/tmp/c.html', html); }
  await post('/announcements/delete', 'id=' + n[0].id, form); assert.equal((await news('SA')).news.length, 0); assert.equal((await news('PK')).news.length, 1);
});
test('the place of the connection goes back to the phone, for the prayer times', async () => {
  const here = async cf => (await (await mf.dispatchFetch(H + '/api/news', { cf })).json()).here;
  assert.deepEqual(await here({ country: 'PK', latitude: '35.29787', longitude: '75.63372' }), { lat: 35.29787, lon: 75.63372 });
  assert.equal(await here({ country: 'PK', latitude: '', longitude: '' }), null); assert.equal(await here({ latitude: 'x', longitude: '1' }), null);
});
