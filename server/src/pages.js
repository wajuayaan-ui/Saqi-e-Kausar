const esc = t => String(t ?? '').replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
const num = n => Number(n ?? 0).toLocaleString('en');
const names = new Intl.DisplayNames('en', { type: 'region', fallback: 'code' });
const country = c => c === 'XX' || !c ? 'Unknown' : c === 'T1' ? 'Tor network' : names.of(c);
const flag = c => /^[A-Z]{2}$/.test(c ?? '') && c !== 'XX' ? String.fromCodePoint(...[...c].map(x => 127397 + x.charCodeAt(0))) : '🌐';
const time = t => new Date(t).toLocaleString('en-GB', { timeZone: 'Asia/Riyadh', day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true });

const CSS = `:root{color-scheme:light dark;--bg:#EEF4F2;--card:#fff;--ink:#0F2A27;--dim:#56706C;--line:#DCE7E4;--soft:#EDF5F3;--brand:#0D5C55;--on:#fff;--gold:#B9822B;--field:#fff;--edge:#B9CDC8;--red:#A8281C;--redbg:#FBECEA;--ok:#177245;--okbg:#E3F4EA;--sh:0 1px 2px rgba(10,50,45,.05),0 8px 24px rgba(10,50,45,.06)}
@media (prefers-color-scheme:dark){:root{--bg:#081917;--card:#0F2623;--ink:#E9F4F1;--dim:#9DB8B2;--line:#1D3B37;--soft:#16332F;--brand:#7CD3C5;--on:#06231F;--gold:#E6B75F;--field:#0B1F1C;--edge:#345550;--red:#FF9F94;--redbg:#3A1B18;--ok:#86DDAA;--okbg:#143626;--sh:none}}
*{box-sizing:border-box}body{margin:0;min-height:100vh;font:15.5px/1.55 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;color:var(--ink);background:var(--bg);-webkit-text-size-adjust:100%}
h1,h2,p{margin:0}a{color:inherit}svg{display:block}button,input,select,textarea{font:inherit;color:inherit}button{cursor:pointer}
.side{background:linear-gradient(160deg,#0F6A61,#083F3A 70%);color:#fff;position:sticky;top:0;z-index:2}
.top{display:flex;align-items:center;gap:12px;padding:12px 16px}.logo{flex:none;width:40px;height:40px;border-radius:12px;background:rgba(255,255,255,.12);color:#F3CF87;padding:9px}.logo svg{width:22px;height:22px}
.name{flex:1;min-width:0;font-weight:700;font-size:17px;line-height:1.25}.name small{display:block;font-weight:500;font-size:12.5px;color:#BFE0DA}
.out{border:1px solid rgba(255,255,255,.28);background:none;color:#fff;border-radius:10px;padding:0 13px;min-height:40px;font-size:14px;font-weight:600}
nav{display:grid;grid-template-columns:repeat(4,1fr);gap:4px;padding:0 8px 8px}nav a{display:flex;flex-direction:column;align-items:center;gap:3px;padding:8px 2px;border-radius:12px;text-decoration:none;font-weight:600;font-size:clamp(10.5px,3vw,13px);color:#CDE8E3}nav svg{width:21px;height:21px}nav a.on{background:rgba(255,255,255,.16);color:#fff;box-shadow:inset 0 -2px #F3CF87}
main{max-width:1080px;margin:0 auto;padding:20px 16px 56px}.title{margin-bottom:16px}.title h1{font-size:23px;line-height:1.3;letter-spacing:-.01em}.title p{color:var(--dim)}
@media (min-width:900px){body.in{display:grid;grid-template-columns:236px 1fr}.side{height:100vh;display:flex;flex-direction:column}.top{padding:22px 18px 20px}nav{grid-template-columns:1fr;gap:6px;padding:0 12px}nav a{flex-direction:row;gap:12px;padding:11px 13px;font-size:15px}nav a.on{box-shadow:inset 3px 0 #F3CF87}.side form{margin:auto 18px 20px;order:3}.out{width:100%}.top form{display:none}main{width:100%;padding:32px 32px 64px}.title h1{font-size:27px}.split{display:grid;grid-template-columns:minmax(0,1.15fr) minmax(0,1fr);gap:20px;align-items:start}}
@media (max-width:899px){.side>form{display:none}}
.c{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:18px;margin-bottom:14px;box-shadow:var(--sh)}.c h2,.h{font-size:16.5px;line-height:1.35;font-weight:700;margin-bottom:14px}.h{margin:6px 2px 12px;display:flex;align-items:center;gap:8px}.h i{font-style:normal;font-size:13px;font-weight:700;background:var(--soft);color:var(--brand);border-radius:20px;padding:1px 9px}
.m{color:var(--dim);font-size:13.5px;overflow-wrap:anywhere}.t{white-space:pre-wrap;overflow-wrap:anywhere;margin:12px 0;unicode-bidi:plaintext}.q{font-size:18px;line-height:2;padding:14px 16px;background:var(--soft);border-radius:14px;border-inline-start:3px solid var(--gold);-webkit-user-select:all;user-select:all}
.who{display:flex;align-items:center;gap:11px}.who>div:not(.av){flex:1;min-width:0}.who b{display:block;line-height:1.35;overflow-wrap:anywhere}.av{flex:none;width:40px;height:40px;border-radius:50%;background:var(--soft);color:var(--brand);display:flex;align-items:center;justify-content:center;font-weight:700}
.r{display:flex;justify-content:space-between;align-items:center;gap:10px}.del{flex:none;border:0;background:var(--redbg);color:var(--red);border-radius:10px;min-height:40px;padding:0 13px;font-size:14px;font-weight:600}
.k{display:grid;grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:12px;margin-bottom:16px}.k .c{margin:0;padding:16px}.k3{grid-template-columns:repeat(3,1fr)}.k3 .c{padding:14px 12px}.k3 .m{line-height:1.35;display:block}.k b{display:block;font-size:29px;line-height:1.2;letter-spacing:-.02em;font-variant-numeric:tabular-nums;color:var(--brand)}
table{width:100%;border-collapse:collapse}th{font-size:13px;color:var(--dim);font-weight:600}th,td{text-align:right;padding:10px 0;border-top:1px solid var(--line);font-variant-numeric:tabular-nums}tr:first-child th{border:0;padding-top:0}th:first-child,td:first-child{text-align:left}
.g svg{width:100%;height:auto}.bar{fill:var(--brand)}.axis{stroke:var(--edge)}
.e{text-align:center;padding:40px 18px;color:var(--dim)}.e svg{width:34px;height:34px;margin:0 auto 10px;color:var(--brand)}
.p{display:flex;justify-content:space-between}.p a{color:var(--brand);font-weight:600;padding:9px 0}
label,legend{display:block;font-weight:600;font-size:14px;padding:0}input:not([type=radio]),select,textarea{width:100%;font-size:16px;padding:12px 13px;border:1px solid var(--edge);border-radius:12px;margin:7px 0 16px;background:var(--field)}textarea{min-height:140px;resize:vertical;line-height:1.7}.f input,.f textarea{unicode-bidi:plaintext}
fieldset{border:0;margin:0 0 16px;padding:0;min-width:0}.pick{display:grid;gap:8px;margin-top:7px;grid-template-columns:repeat(2,1fr)}.pick.days{grid-template-columns:repeat(3,1fr)}.pick label{position:relative;display:block;font-size:14.5px}.pick input{position:absolute;opacity:0;inset:0;margin:0;width:100%;height:100%;cursor:pointer}
.pick span{display:flex;align-items:center;justify-content:center;gap:8px;min-height:46px;padding:4px 10px;border:1px solid var(--edge);border-radius:12px;background:var(--field);text-align:center}.pick:not(.days) span{justify-content:flex-start}.pick input:checked+span{border-color:var(--brand);box-shadow:inset 0 0 0 1px var(--brand);background:var(--soft);color:var(--brand);font-weight:700}.pick input:focus-visible+span{outline:3px solid var(--gold);outline-offset:2px}
.go,.no{width:100%;min-height:50px;border-radius:13px;font-weight:700;border:0;background:var(--brand);color:var(--on)}.no{background:var(--card);color:var(--ink);border:1px solid var(--edge)}.go+.m{margin-top:10px;text-align:center}.two{display:grid;grid-template-columns:1fr 2fr;gap:10px;margin-top:16px}
.big{font-size:19px;line-height:1.7;font-weight:700;margin-top:10px;unicode-bidi:plaintext;overflow-wrap:anywhere}.tag{display:inline-block;background:var(--soft);color:var(--dim);border-radius:20px;padding:2px 11px;font-size:13px;font-weight:700}.tag.live{background:var(--okbg);color:var(--ok)}.tag.of{color:var(--brand)}
.phone{max-width:380px;margin:0 auto 16px;border:8px solid #12211F;border-radius:34px;padding:22px 12px;background:linear-gradient(160deg,#D6ECE7,#F5ECD6)}.pre{background:#fff;color:#12302D;border:1px solid #CE9535;border-radius:20px;padding:15px 16px}.pre .m{color:#4C6763}.pre .tag{background:#E4F1EE;color:#0D5C55}
dl{margin:0}dl div{display:flex;justify-content:space-between;gap:14px;padding:11px 0;border-top:1px solid var(--line)}dl div:first-child{border:0;padding-top:0}dt{color:var(--dim)}dd{margin:0;font-weight:700;text-align:right}
.l{max-width:390px;margin:12vh auto 0;padding:28px 24px;text-align:center}.l .logo{margin:0 auto 14px;width:58px;height:58px;border-radius:18px;padding:13px;background:linear-gradient(160deg,#0F6A61,#083F3A)}.l .logo svg{width:32px;height:32px}.l h1{font-size:22px}.l label{text-align:left;margin-top:20px}
.err{color:var(--red);background:var(--redbg);border-radius:12px;padding:10px 13px;margin:0 0 14px;font-weight:600}.l .err{margin-top:16px}
:focus-visible{outline:3px solid var(--gold);outline-offset:2px}`;
const ic = d => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${d}"/></svg>`;
const DROP = 'M12 3C9.500 7 6 10.500 6 14.500a6 6 0 0 0 12 0C18 10.500 14.500 7 12 3z', PAGES = [
  ['Announcements', 'Announce', 'M4 10v4h3l7 4.500v-13L7 10zM17.500 9a4 4 0 0 1 0 6M7.500 14.500l1.500 5'],
  ['Feedback', 'Feedback', 'M5 5h14a1.500 1.500 0 0 1 1.500 1.500v9A1.500 1.500 0 0 1 19 17h-7l-4.500 3.500V17H5a1.500 1.500 0 0 1-1.500-1.500v-9A1.500 1.500 0 0 1 5 5zM8 9.500h8M8 12.800h5'],
  ['Suggestions', 'Suggestions', 'M12 6.500C10 5 7 4.500 3.500 4.800v13.700c3.500-.3 6.500.2 8.500 1.700 2-1.500 5-2 8.500-1.700V4.800C17 4.500 14 5 12 6.500zm0 0V20'],
  ['Installs', 'Installs', 'M4 20h16M7 20v-7M12 20V5M17 20v-10']];
const shell = (title, inner, cls = '') => `<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${title} · Saqi-e-Kausar</title><style>${CSS}</style></head><body${cls && ` class="${cls}"`}>${inner}</body></html>`;
const out = '<form method="post" action="/logout"><button class="out">Sign out</button></form>';
const frame = (at, about, inner) => shell(at, `<div class="side"><div class="top"><div class="logo">${ic(DROP)}</div><div class="name">Saqi-e-Kausar<small>Dashboard</small></div>${out}</div>
<nav aria-label="Sections">${PAGES.map(([p, short, d]) => `<a href="/${p.toLowerCase()}"${at === p ? ' class="on" aria-current="page"' : ''}>${ic(d)}<span>${short}</span></a>`).join('')}</nav>${out}</div>
<main><div class="title"><h1>${at}</h1><p>${about}</p></div>${inner}</main>`, 'in');
const empty = (at, text) => `<div class="c e">${ic(PAGES.find(p => p[0] === at)[2])}${text}</div>`;
const card = (n, t) => `<div class="c"><b>${num(n)}</b><span class="m">${t}</span></div>`;
const face = who => `<div class="av" aria-hidden="true">${esc([...String(who || '').trim()][0]?.toUpperCase() ?? '?')}</div>`;
const pages = (path, page, total) => `<div class="p">${page ? `<a href="${path}?page=${page - 1}">Newer</a>` : '<span></span>'}${(page + 1) * 50 < total ? `<a href="${path}?page=${page + 1}">Older</a>` : ''}</div>`;
const remove = (path, id, what) => `<form method="post" action="${path}/delete"><input type="hidden" name="id" value="${id}"><button class="del" aria-label="Delete this ${what}">Delete</button></form>`;

export const login = error => shell('Sign in', `<main><form class="c l" method="post" action="/login"><div class="logo">${ic(DROP)}</div><h1>Saqi-e-Kausar</h1><p class="m">Private dashboard</p>${error ? `<p class="err" role="alert">${error}</p>` : ''}
<label for="p">Password</label><input id="p" name="password" type="password" autocomplete="current-password" required autofocus><button class="go">Sign in</button></form></main>`);

export function feedbackPage({ total, rows }, page) {
  const list = rows.map(f => `<article class="c"><div class="who">${face(f.who)}<div><b>${esc(f.who || 'No name')}</b><span class="m">${[f.via === 'App' ? 'Inside the app' : 'Telegram, answer there', time(f.at)].join(' · ')}</span></div>${remove('/feedback', f.id, 'feedback')}</div>
<p class="t">${esc(f.text)}</p><div class="m">${[f.country && flag(f.country) + ' ' + esc(country(f.country)), f.version && 'app ' + esc(f.version), f.phone && esc(f.phone), f.contact && 'Contact: ' + esc(f.contact)].filter(Boolean).join(' · ')}</div></article>`).join('');
  return frame('Feedback', `${num(total)} ${total === 1 ? 'message' : 'messages'}. Every new one also comes to your Telegram.`, (list || empty('Feedback', 'No feedback yet.')) + pages('/feedback', page, total));
}

/** By their number in the app. 0 = not sure. */
export const MASOOMEEN = ['Not sure', 'Prophet Muhammad (s.a.w.w.)', 'Bibi Fatima al-Zahra (s.a.)', 'Imam Ali (a.s.)', 'Imam Hasan (a.s.)', 'Imam Husayn (a.s.)', 'Imam Zayn al-Abidin (a.s.)', 'Imam Muhammad al-Baqir (a.s.)',
  'Imam Jafar al-Sadiq (a.s.)', 'Imam Musa al-Kazim (a.s.)', 'Imam Ali al-Rida (a.s.)', 'Imam Muhammad al-Taqi (a.s.)', 'Imam Ali al-Naqi (a.s.)', 'Imam Hasan al-Askari (a.s.)', 'Imam al-Mahdi (a.t.f.s.)'];
export function suggestionsPage({ total, rows }, page) {
  const list = rows.map(q => `<article class="c"><div class="who">${face(q.who)}<div><b>${esc(q.who || 'No name')}</b><span class="m">${[time(q.at), q.country && flag(q.country) + ' ' + esc(country(q.country)), q.version && 'app ' + esc(q.version)].filter(Boolean).join(' · ')}</span></div>${remove('/suggestions', q.id, 'suggestion')}</div>
<p class="t q" dir="auto">${esc(q.text)}</p><span class="tag of">${MASOOMEEN[q.of] ?? MASOOMEEN[0]}</span> <span class="m">Source: ${esc(q.source || 'not given')}</span></article>`).join('');
  return frame('Suggestions', `${num(total)} ${total === 1 ? 'quote' : 'quotes'} from your users. Check each one with its book before it goes into the app.`, (list || empty('Suggestions', 'No suggested quotes yet. They come from the button at the end of the Quotes tab.')) + pages('/suggestions', page, total));
}

function chart(days) {
  const today = Math.floor((Date.now() + 10800000) / 86400000), by = new Map(days.map(d => [d.day, d.n])), n = [];
  for (let d = today - 29; d <= today; d++) n.push([d, by.get(d) ?? 0]);
  const top = Math.max(1, ...n.map(x => x[1])), day = d => new Date(d * 86400000).toLocaleDateString('en-GB', { timeZone: 'UTC', day: 'numeric', month: 'short' });
  const bars = n.map(([d, v], i) => { const h = v / top * 120; return v ? `<rect x="${i * 20 + 2}" y="${(140 - h).toFixed(1)}" width="16" height="${h.toFixed(1)}" rx="3" class="bar"><title>${day(d)}: ${v}</title></rect>` : ''; }).join('');
  return `<p class="m">Most in a day: ${num(days.length ? top : 0)}</p><svg viewBox="0 16 600 126" role="img" aria-label="New installs on each of the last 30 days, at most ${top} in a day">${bars}<path d="M0 140.5H600" class="axis"/></svg><div class="r m"><span>${day(today - 29)}</span><span>Today</span></div>`;
}
export function installsPage(s) {
  const about = 'Anonymous count of the phones that use the app.';
  if (!s.total) return frame('Installs', about, empty('Installs', 'No installs counted yet. A phone is counted when it opens app version 1.7.0 or newer with internet.'));
  return frame('Installs', about, `<div class="k">${[['All installs', s.total], ['New in 7 days', s.fresh], ['Used in 7 days', s.week], ['Used in 30 days', s.month]].map(([t, n]) => card(n, t)).join('')}</div>
<section class="c g"><h2>New installs, last 30 days</h2>${chart(s.days)}</section>
<div class="split"><section class="c"><h2>Countries</h2><table><tr><th>Country</th><th>Installs</th><th>Used in 30 days</th></tr>${s.countries.map(c => `<tr><td>${flag(c.country)} ${esc(country(c.country))}</td><td>${num(c.n)}</td><td>${num(c.active)}</td></tr>`).join('')}</table></section>
<section class="c"><h2>App versions</h2><table><tr><th>Version</th><th>Installs</th></tr>${s.versions.map(v => `<tr><td>${esc(v.version)}</td><td>${num(v.n)}</td></tr>`).join('')}</table></section></div>
<p class="m">“Used” means the app was on a phone with internet, even if it was not opened. Installing again after removing the app counts as a new install. Phones with a version older than 1.7.0 are not here. A VPN can show another country.</p>`);
}

export const KINDS = { dua: 'Dua request', condolence: 'Condolence', greeting: 'Greeting', news: 'Announcement' };
const SIGNS = { dua: '🤲', condolence: '🕯️', greeting: '🌙', news: '📢' };
export const DAYS = [1, 2, 3, 7, 14, 30];
const length = d => d === 1 ? '1 day' : d + ' days';
const everyone = c => c ? flag(c) + ' ' + esc(country(c)) : 'Everyone';
/** Phones used in the last 7 days with a version that can show announcements. */
const reach = (s, c) => s.phones.filter(p => { const [a, b] = String(p.version).split('.').map(Number); return (a > 1 || (a === 1 && b >= 9)) && (!c || p.country === c); }).reduce((n, p) => n + p.n, 0);
const hidden = n => ['once', 'kind', 'days', 'country', 'title', 'text'].map(k => `<input type="hidden" name="${k}" value="${esc(n[k])}">`).join('');

export function newsPage(s, n, error) {
  const choice = (name, all, at) => all.map(([v, t]) => `<label><input type="radio" name="${name}" value="${v}"${String(at) === String(v) ? ' checked' : ''}><span>${t}</span></label>`).join('');
  const now = Date.now(), live = s.rows.filter(r => r.end > now).length, list = s.rows.map(r => `<article class="c"><div class="r"><span><span class="tag${r.end > now ? ' live' : ''}">${r.end > now ? 'Showing' : 'Over'}</span> <span class="m">${SIGNS[r.kind] ?? ''} ${esc(KINDS[r.kind])} · ${everyone(r.country)}</span></span>${remove('/announcements', r.id, 'announcement')}</div>
<p class="big" dir="auto">${esc(r.title)}</p>${r.text ? `<p class="t" dir="auto">${esc(r.text)}</p>` : ''}<div class="m">Sent ${time(r.at)}<br>${r.end > now ? 'Shows until' : 'Ended'} ${time(r.end)}</div></article>`).join('');
  return frame('Announcements', 'Write to everyone who uses the app.', `<div class="k k3">${card(live, 'Showing now')}${card(reach(s), 'Phones reached')}${card(s.rows.length, 'Sent before')}</div>
<div class="split"><form class="c f" method="post" action="/announcements"><h2>New announcement</h2>${error ? `<p class="err" role="alert">${esc(error)}</p>` : ''}
<input type="hidden" name="once" value="${esc(n.once)}">
<fieldset><legend>Type</legend><div class="pick">${choice('kind', Object.entries(KINDS).map(([k, t]) => [k, `<i style="font-style:normal" aria-hidden="true">${SIGNS[k]}</i>${t}`]), KINDS[n.kind] ? n.kind : 'dua')}</div></fieldset>
<label for="title">Title</label><input id="title" name="title" maxlength="120" dir="auto" required value="${esc(n.title)}" placeholder="For example: Dua for the earthquake victims">
<label for="text">Message</label><textarea id="text" name="text" maxlength="1500" dir="auto" placeholder="Urdu, Arabic or English">${esc(n.text)}</textarea>
<fieldset><legend>Show in the app for</legend><div class="pick days">${choice('days', DAYS.map(d => [d, length(d)]), DAYS.includes(n.days) ? n.days : 3)}</div></fieldset>
<label for="country">Send to</label><select id="country" name="country">${[['', 'Everyone'], ...s.countries.map(c => [c, everyone(c)]).sort((a, b) => country(a[0]).localeCompare(country(b[0])))].map(([v, t]) => `<option value="${v}"${(n.country ?? '') === v ? ' selected' : ''}>${t}</option>`).join('')}</select>
<button class="go">Preview</button><p class="m">Nothing is sent yet. You will see it once more first.</p></form>
<section><h2 class="h">Sent before <i>${num(s.rows.length)}</i></h2>${list || empty('Announcements', 'Nothing sent yet.')}
<p class="m">Phones look for announcements about every 30 minutes, and when the app is opened. A sleeping phone or one without internet gets it later. Deleting an announcement also removes it from the phones the next time they look.</p></section></div>`);
}
export function newsCheck(s, n) {
  return frame('Announcements', 'Is this right? This is how it looks in the app.', `<div class="split"><div class="phone"><article class="pre"><span class="tag">${SIGNS[n.kind]} ${esc(KINDS[n.kind])}</span><p class="big" dir="auto">${esc(n.title)}</p>${n.text ? `<p class="t" dir="auto">${esc(n.text)}</p>` : ''}</article></div>
<div class="c"><h2>Before it goes out</h2><dl><div><dt>Send to</dt><dd>${everyone(n.country)}</dd></div><div><dt>Shown for</dt><dd>${length(n.days)}</dd></div><div><dt>Phones that can get it now</dt><dd>about ${num(reach(s, n.country))}</dd></div></dl>
<div class="two"><form method="post" action="/announcements">${hidden(n)}<button class="no" name="step" value="edit">Change</button></form><form method="post" action="/announcements">${hidden(n)}<button class="go" name="step" value="send">Send now</button></form></div></div></div>`);
}
