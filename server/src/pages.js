const esc = t => String(t ?? '').replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
const num = n => Number(n ?? 0).toLocaleString('en');
const names = new Intl.DisplayNames('en', { type: 'region', fallback: 'code' });
const country = c => c === 'XX' || !c ? 'Unknown' : c === 'T1' ? 'Tor network' : names.of(c);
const flag = c => /^[A-Z]{2}$/.test(c ?? '') && c !== 'XX' ? String.fromCodePoint(...[...c].map(x => 127397 + x.charCodeAt(0))) : '🌐';
const time = t => new Date(t).toLocaleString('en-GB', { timeZone: 'Asia/Riyadh', day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true });

const CSS = `*{box-sizing:border-box}body{margin:0;min-height:100vh;font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;color:#12302D;background:#EAF3F1}
main{max-width:860px;margin:0 auto;padding:18px 16px 48px}header{display:flex;align-items:center;gap:12px;margin-bottom:16px}h1{font-size:20px;margin:0;flex:1}h2{font-size:16px;margin:0 0 12px}
button{font:inherit;cursor:pointer;border:1px solid #BFD3CF;background:#fff;color:#12302D;border-radius:10px;padding:7px 13px;min-height:40px}
nav{display:grid;grid-template-columns:repeat(3,1fr);gap:6px;background:#D5E6E2;padding:6px;border-radius:14px;margin-bottom:18px}nav a{text-align:center;padding:10px 4px;font-size:clamp(12.5px,3.7vw,16px);border-radius:10px;text-decoration:none;color:#12302D;font-weight:600}nav a.on{background:#0D5C55;color:#fff}
.c{background:#fff;border:1px solid #D3E2DF;border-radius:14px;padding:16px;margin-bottom:12px}.m{color:#4C6763;font-size:14px;overflow-wrap:anywhere}.t{white-space:pre-wrap;overflow-wrap:anywhere;margin:8px 0;unicode-bidi:plaintext}
.r{display:flex;justify-content:space-between;align-items:center;gap:10px}.r button{color:#A1261B;border-color:#E3C6C2}
.k{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px;margin-bottom:12px}.k .c{margin:0}.k b{display:block;font-size:30px;line-height:1.2;font-variant-numeric:tabular-nums}
table{width:100%;border-collapse:collapse}th{font-size:13px;color:#4C6763;font-weight:600}th,td{text-align:right;padding:9px 0;border-top:1px solid #E3EDEB;font-variant-numeric:tabular-nums}tr:first-child th{border:0}th:first-child,td:first-child{text-align:left}
svg{display:block;width:100%;height:auto}.e{text-align:center;padding:36px 16px;color:#4C6763}.p{display:flex;justify-content:space-between}.p a{color:#0D5C55;font-weight:600;padding:8px 0}
.l{max-width:360px;margin:14vh auto 0}input{width:100%;font:inherit;padding:11px 12px;border:1px solid #9DB7B2;border-radius:10px;margin:6px 0 14px}.l button{width:100%;background:#0D5C55;color:#fff;border:0;font-weight:600}.err{color:#A1261B;margin:0 0 12px}
.f label{display:block;font-weight:600;font-size:14px}.f select,.f textarea{width:100%;font:inherit;padding:11px 12px;border:1px solid #9DB7B2;border-radius:10px;margin:6px 0 14px;background:#fff;color:inherit}.f textarea{min-height:130px;resize:vertical}.f input,.f textarea{unicode-bidi:plaintext}.g{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:0 12px}
.go{background:#0D5C55;color:#fff;border:0;font-weight:600;width:100%;min-height:46px}.two{display:grid;grid-template-columns:1fr 2fr;gap:10px}.pre{border:2px solid #CE9535}.big{font-size:19px;font-weight:700;margin:6px 0;unicode-bidi:plaintext;overflow-wrap:anywhere}.tag{display:inline-block;background:#D5E6E2;border-radius:8px;padding:2px 9px;font-size:13px;font-weight:600}.tag.live{background:#0D5C55;color:#fff}
:focus-visible{outline:3px solid #CE9535;outline-offset:2px}`;
const shell = (title, inner) => `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${title} · Saqi-e-Kausar</title><style>${CSS}</style></head><body><main>${inner}</main></body></html>`;
const frame = (at, inner) => shell(at, `<header><h1>Saqi-e-Kausar</h1><form method="post" action="/logout"><button>Sign out</button></form></header>
<nav><a href="/feedback"${at === 'Feedback' ? ' class="on" aria-current="page"' : ''}>Feedback</a><a href="/installs"${at === 'Installs' ? ' class="on" aria-current="page"' : ''}>Installs</a><a href="/announcements"${at === 'Announcements' ? ' class="on" aria-current="page"' : ''}>Announcements</a></nav>${inner}`);

export const login = error => shell('Sign in', `<form class="c l" method="post" action="/login"><h1>Saqi-e-Kausar</h1><p class="m">Private dashboard</p>${error ? `<p class="err" role="alert">${error}</p>` : ''}
<label for="p">Password</label><input id="p" name="password" type="password" autocomplete="current-password" required autofocus><button>Sign in</button></form>`);

export function feedbackPage({ total, rows }, page) {
  const list = rows.map(f => `<article class="c"><div class="m">${[f.via === 'App' ? 'Inside the app' : 'Telegram', time(f.at), f.country && flag(f.country) + ' ' + esc(country(f.country)), f.version && 'app ' + esc(f.version), f.phone && esc(f.phone)].filter(Boolean).join(' · ')}</div>
<p class="t">${esc(f.text)}</p><div class="r"><span class="m">${f.via === 'App' ? 'Name: ' + esc(f.who || 'not given') + (f.contact ? ' · Contact: ' + esc(f.contact) : '') : 'From ' + esc(f.who) + '. Answer in Telegram'}</span>
<form method="post" action="/feedback/delete"><input type="hidden" name="id" value="${f.id}"><button aria-label="Delete this feedback">Delete</button></form></div></article>`).join('');
  const more = (page + 1) * 50 < total;
  return frame('Feedback', `<h2>${num(total)} ${total === 1 ? 'message' : 'messages'}</h2>${list || '<div class="c e">No feedback yet. New messages come here and to your Telegram.</div>'}
<div class="p">${page ? `<a href="/feedback?page=${page - 1}">Newer</a>` : '<span></span>'}${more ? `<a href="/feedback?page=${page + 1}">Older</a>` : ''}</div>`);
}

function chart(days) {
  const today = Math.floor((Date.now() + 10800000) / 86400000), by = new Map(days.map(d => [d.day, d.n])), n = [];
  for (let d = today - 29; d <= today; d++) n.push([d, by.get(d) ?? 0]);
  const top = Math.max(1, ...n.map(x => x[1])), day = d => new Date(d * 86400000).toLocaleDateString('en-GB', { timeZone: 'UTC', day: 'numeric', month: 'short' });
  const bars = n.map(([d, v], i) => { const h = v / top * 120; return v ? `<rect x="${i * 20 + 2}" y="${(140 - h).toFixed(1)}" width="16" height="${h.toFixed(1)}" rx="3" fill="#0D5C55"><title>${day(d)}: ${v}</title></rect>` : ''; }).join('');
  return `<svg viewBox="0 0 600 164" role="img" aria-label="New installs on each of the last 30 days, at most ${top} in a day"><text x="0" y="12" font-size="12" fill="#4C6763">Most in a day: ${num(top === 1 && !days.length ? 0 : top)}</text>${bars}<path d="M0 140.5H600" stroke="#9DB7B2"/><text x="0" y="158" font-size="12" fill="#4C6763">${day(today - 29)}</text><text x="600" y="158" font-size="12" text-anchor="end" fill="#4C6763">Today</text></svg>`;
}
export function installsPage(s) {
  if (!s.total) return frame('Installs', '<div class="c e">No installs counted yet. A phone is counted when it opens app version 1.7.0 or newer with internet.</div>');
  return frame('Installs', `<div class="k">${[['All installs', s.total], ['New in 7 days', s.fresh], ['Used in 7 days', s.week], ['Used in 30 days', s.month]].map(([t, n]) => `<div class="c"><b>${num(n)}</b><span class="m">${t}</span></div>`).join('')}</div>
<section class="c"><h2>New installs, last 30 days</h2>${chart(s.days)}</section>
<section class="c"><h2>Countries</h2><table><tr><th>Country</th><th>Installs</th><th>Used in 30 days</th></tr>${s.countries.map(c => `<tr><td>${flag(c.country)} ${esc(country(c.country))}</td><td>${num(c.n)}</td><td>${num(c.active)}</td></tr>`).join('')}</table></section>
<section class="c"><h2>App versions</h2><table><tr><th>Version</th><th>Installs</th></tr>${s.versions.map(v => `<tr><td>${esc(v.version)}</td><td>${num(v.n)}</td></tr>`).join('')}</table></section>
<p class="m">“Used” means the app was on a phone with internet, even if it was not opened. Installing again after removing the app counts as a new install. Phones with a version older than 1.7.0 are not here. A VPN can show another country.</p>`);
}

export const KINDS = { dua: 'Dua request', condolence: 'Condolence', greeting: 'Greeting', news: 'Announcement' };
export const DAYS = [1, 2, 3, 7, 14, 30];
const length = d => d === 1 ? '1 day' : d + ' days';
const everyone = c => c ? flag(c) + ' ' + esc(country(c)) : 'Everyone';
/** Phones used in the last 7 days with a version that can show announcements. */
const reach = (s, c) => s.phones.filter(p => { const [a, b] = String(p.version).split('.').map(Number); return (a > 1 || (a === 1 && b >= 9)) && (!c || p.country === c); }).reduce((n, p) => n + p.n, 0);
const hidden = n => ['once', 'kind', 'days', 'country', 'title', 'text'].map(k => `<input type="hidden" name="${k}" value="${esc(n[k])}">`).join('');

export function newsPage(s, n, error) {
  const pick = (name, all, at) => `<select id="${name}" name="${name}">${all.map(([v, t]) => `<option value="${v}"${String(at ?? '') === String(v) ? ' selected' : ''}>${t}</option>`).join('')}</select>`;
  const now = Date.now(), list = s.rows.map(r => `<article class="c"><div class="r"><span class="m"><span class="tag${r.end > now ? ' live' : ''}">${r.end > now ? 'Showing' : 'Over'}</span> ${esc(KINDS[r.kind])} · ${everyone(r.country)}</span>
<form method="post" action="/announcements/delete"><input type="hidden" name="id" value="${r.id}"><button aria-label="Delete this announcement">Delete</button></form></div>
<p class="big" dir="auto">${esc(r.title)}</p>${r.text ? `<p class="t" dir="auto">${esc(r.text)}</p>` : ''}<div class="m">Sent ${time(r.at)} · ${r.end > now ? 'until' : 'ended'} ${time(r.end)}</div></article>`).join('');
  return frame('Announcements', `<form class="c f" method="post" action="/announcements"><h2>New announcement</h2>${error ? `<p class="err" role="alert">${esc(error)}</p>` : ''}
<input type="hidden" name="once" value="${esc(n.once)}">
<label for="title">Title</label><input id="title" name="title" maxlength="120" dir="auto" required value="${esc(n.title)}" placeholder="For example: Dua for the earthquake victims">
<label for="text">Message</label><textarea id="text" name="text" maxlength="1500" dir="auto" placeholder="Urdu, Arabic or English">${esc(n.text)}</textarea>
<div class="g"><div><label for="kind">Type</label>${pick('kind', Object.entries(KINDS), n.kind)}</div><div><label for="days">Show in the app for</label>${pick('days', DAYS.map(d => [d, length(d)]), n.days || 3)}</div>
<div><label for="country">Send to</label>${pick('country', [['', 'Everyone'], ...s.countries.map(c => [c, everyone(c)]).sort((a, b) => country(a[0]).localeCompare(country(b[0])))], n.country)}</div></div>
<button class="go">Check it first</button><p class="m">Nothing is sent yet. You will see it once more before it goes out.</p></form>
<h2>Sent before</h2>${list || '<div class="c e">Nothing sent yet.</div>'}
<p class="m">Phones look for announcements about every 30 minutes, and when the app is opened. A sleeping phone or one without internet gets it later. Deleting an announcement also removes it from the phones the next time they look.</p>`);
}
export function newsCheck(s, n) {
  const phones = reach(s, n.country);
  return frame('Announcements', `<h2>Is this right?</h2><article class="c pre"><span class="tag">${esc(KINDS[n.kind])}</span><p class="big" dir="auto">${esc(n.title)}</p>${n.text ? `<p class="t" dir="auto">${esc(n.text)}</p>` : ''}</article>
<div class="c"><p class="t">To: ${everyone(n.country)}\nShown for: ${length(n.days)}\nPhones that can get it now: about ${num(phones)}</p>
<div class="two"><form method="post" action="/announcements">${hidden(n)}<button name="step" value="edit" style="width:100%;min-height:46px">Change</button></form><form method="post" action="/announcements">${hidden(n)}<button class="go" name="step" value="send">Send now</button></form></div></div>`);
}
