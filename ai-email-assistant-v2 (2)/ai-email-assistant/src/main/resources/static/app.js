/* MailPilot UI - vanilla JS, no external dependencies.
   SECURITY: all email-derived text is untrusted. It is only ever inserted through esc() or textContent. */
'use strict';

const COLORS = { IMPORTANT: '#2563eb', PROMOTIONAL: '#8b5cf6', DOUBTFUL: '#f59e0b', TRASH: '#ef4444' };
const VIEWS = {
  dashboard:   { title: 'Overview', sub: 'What needs you today. Nothing is sent or permanently deleted without your confirmation.' },
  inbox:       { title: 'All mail', sub: 'Everything synced from Gmail, newest first.', category: '' },
  important:   { title: 'Important', sub: 'Personal, work, bills, security and anything that needs action.', category: 'IMPORTANT' },
  promotional: { title: 'Promotions', sub: 'Marketing and newsletters. Safe to skim or unsubscribe.', category: 'PROMOTIONAL' },
  doubtful:    { title: 'Doubtful', sub: 'The AI was unsure or saw scam signals. Review before trusting.', category: 'DOUBTFUL' },
  subscriptions: { title: 'Subscriptions', sub: 'Every recurring charge found in your mail, with the next date and a one-click way to stop or remember it.' },
  ask:         { title: 'Ask your inbox', sub: 'Ask in plain words, e.g. “what did the bank email me about?”. Answers use only your own emails.' },
  autopay:     { title: 'Autopay alerts', sub: 'Money may be deducted automatically. Cancel here in time if you do not want it.' },
  drafts:      { title: 'Draft replies', sub: 'AI wrote these. Edit them, then send or discard. Nothing goes out until you press Send.' },
  trash:       { title: 'Trash', sub: 'Spam lands here. Only you can delete from it, and deleting here also deletes it in Gmail.' },
  audit:       { title: 'Activity log', sub: 'Every action that changed your mailbox.' },
};

let view = 'dashboard';
let stats = null;

/* ---------------------------------------------------------------- helpers */
const $ = (s, r = document) => r.querySelector(s);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const safeUrl = (u) => (/^https?:\/\//i.test(u || '') ? u : null);

async function api(path, opts = {}) {
  const res = await fetch(path, {
    ...opts,
    headers: { 'X-Requested-With': 'aimail', ...(opts.body ? { 'Content-Type': 'application/json' } : {}), ...(opts.headers || {}) },
  });
  if (res.status === 401) { showLogin(); throw new Error('Not signed in'); }
  if (!res.ok) {
    let msg = res.statusText;
    try { const j = await res.json(); msg = j.message || j.error || msg; } catch (_) { /* ignore */ }
    throw new Error(msg);
  }
  if (res.status === 204) return null;
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

function toast(msg, err = false) {
  const t = $('#toast');
  t.textContent = msg;
  t.className = 'toast' + (err ? ' err' : '');
  clearTimeout(toast.h);
  toast.h = setTimeout(() => t.classList.add('hidden'), 3500);
}

function ago(iso) {
  if (!iso) return '';
  const s = (Date.now() - new Date(iso).getTime()) / 1000;
  if (s < 60) return 'just now';
  if (s < 3600) return Math.floor(s / 60) + 'm ago';
  if (s < 86400) return Math.floor(s / 3600) + 'h ago';
  if (s < 86400 * 7) return Math.floor(s / 86400) + 'd ago';
  return new Date(iso).toLocaleDateString();
}
const SYM = { INR: '₹', USD: '$', EUR: '€', GBP: '£' };
const money1 = (amt, cur) => (SYM[cur] || (cur + ' ')) + Number(amt).toLocaleString(undefined, { maximumFractionDigits: 2 });
const moneyList = (list) => (list && list.length ? list.map((m) => money1(m.amount, m.currency)).join(' + ') : '—');
const senderName = (s) => (s || '').replace(/<.*>/, '').replace(/"/g, '').trim() || s;

/* ---------------------------------------------------------------- small visual helpers */
const ICONS = {
  overview: '<rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/>',
  inbox: '<path d="M3 13l3-8h12l3 8"/><path d="M3 13v6h18v-6h-5l-1 2h-6l-1-2z"/>',
  star: '<path d="m12 3 2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z"/>',
  repeat: '<path d="M17 2l3 3-3 3"/><path d="M4 11V9a4 4 0 0 1 4-4h12"/><path d="M7 22l-3-3 3-3"/><path d="M20 13v2a4 4 0 0 1-4 4H4"/>',
  card: '<rect x="2.5" y="5" width="19" height="14" rx="2"/><path d="M2.5 10h19"/>',
  edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/>',
  alert: '<path d="M12 3 2 20h20z"/><path d="M12 10v4"/><path d="M12 17.5v.01"/>',
  tag: '<path d="M3 12V4h8l10 10-8 8z"/><circle cx="7.5" cy="8.5" r="1"/>',
  trash: '<path d="M4 7h16"/><path d="M9 7V4h6v3"/><path d="M6 7l1 13h10l1-13"/>',
  ask: '<path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z"/>',
  log: '<path d="M8 6h12M8 12h12M8 18h12"/><path d="M4 6h.01M4 12h.01M4 18h.01"/>',
  arrow: '<path d="M9 6l6 6-6 6"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
};
const icon = (n) => `<svg class="ico" viewBox="0 0 24 24">${ICONS[n] || ''}</svg>`;

const NAV = [
  { label: 'Workspace' },
  { v: 'dashboard', t: 'Overview', i: 'overview' },
  { v: 'inbox', t: 'All mail', i: 'inbox' },
  { v: 'important', t: 'Important', i: 'star' },
  { label: 'Money & replies' },
  { v: 'subscriptions', t: 'Subscriptions', i: 'repeat', n: 'nSubs' },
  { v: 'autopay', t: 'Autopay alerts', i: 'card', n: 'nAutopay' },
  { v: 'drafts', t: 'Draft replies', i: 'edit', n: 'nDrafts' },
  { label: 'Filtered' },
  { v: 'doubtful', t: 'Doubtful', i: 'alert', n: 'nDoubtful' },
  { v: 'promotional', t: 'Promotions', i: 'tag' },
  { v: 'trash', t: 'Trash', i: 'trash', n: 'nTrash' },
  { label: 'Tools' },
  { v: 'ask', t: 'Ask your inbox', i: 'ask' },
  { v: 'audit', t: 'Activity log', i: 'log' },
];

function buildNav() {
  $('#nav').innerHTML = NAV.map((x) => x.label
    ? `<div class="nav-label">${x.label}</div>`
    : `<a data-view="${x.v}">${icon(x.i)}<span class="t">${x.t}</span>${x.n ? `<span class="pill" id="${x.n}"></span>` : ''}</a>`).join('');
  document.querySelectorAll('#nav a').forEach((a) => a.addEventListener('click', () => go(a.dataset.view)));
}

function splitBar(parts) {
  const total = parts.reduce((s, p) => s + p.value, 0);
  if (!total) return '<div class="splitbar"></div><div class="legend"><span>No mail yet</span></div>';
  return `<div class="splitbar">${parts.map((p) => `<span style="width:${(p.value / total) * 100}%;background:${p.color}"></span>`).join('')}</div>
    <div class="legend">${parts.map((p) => `<span><i style="background:${p.color}"></i>${esc(p.label)} ${p.value}</span>`).join('')}</div>`;
}

function hbars(items, color) {
  const max = Math.max(1, ...items.map((i) => i.value));
  return items.map((i) => `<div class="hbar"><div class="hbar-top"><span>${esc(i.label)}</span><b>${esc(i.right ?? i.value)}</b></div>
    <div class="hbar-track"><div class="hbar-fill" style="width:${(i.value / max) * 100}%;background:${i.color || color}"></div></div></div>`).join('')
    || '<div class="empty" style="padding:14px">Nothing yet</div>';
}

const AV_COLORS = ['#0f766e', '#2563eb', '#7c3aed', '#c2410c', '#be123c', '#4d7c0f', '#0369a1', '#a16207'];
function avatarFor(name) {
  const n = (name || '?').trim();
  let h = 0; for (const ch of n) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
  return { letter: (n.match(/[A-Za-z0-9]/) || ['?'])[0].toUpperCase(), color: AV_COLORS[h % AV_COLORS.length] };
}

/* ---------------------------------------------------------------- shared renderers */
function badges(e) {
  let h = `<span class="badge b-${esc(e.category)}">${esc(e.category.toLowerCase())}</span>`;
  if (e.autopay) h += `<span class="badge b-autopay">autopay${e.autopayAmount ? ' ' + esc(e.autopayAmount) : ''}</span>`;
  if (e.flags && e.flags.length) h += `<span class="badge b-flag">${e.flags.length} scam signal${e.flags.length > 1 ? 's' : ''}</span>`;
  if (e.autoTrashed) h += `<span class="badge b-auto">auto-trashed</span>`;
  return h;
}

function emailTable(list, opts = {}) {
  if (!list.length) return '<div class="card empty">Nothing here yet. Press “Sync Gmail” to fetch your mail.</div>';
  const rows = list.map((e) => {
    const name = senderName(e.sender), av = avatarFor(name);
    const cls = e.autopay ? 'autopay' : e.category === 'DOUBTFUL' ? 'doubtful' : e.category === 'TRASH' ? 'trash' : '';
    return `<div class="mail ${cls}" data-id="${e.id}">
      <div class="av" style="background:${av.color}">${esc(av.letter)}</div>
      <div class="mail-main">
        <div class="mail-top"><span class="mail-from">${esc(name)}</span><span class="mail-addr">${esc(e.senderEmail)}</span></div>
        <div class="mail-subj">${esc(e.subject)}</div>
        <div class="mail-sum">${esc(e.summary)}</div>
        <div class="mail-badges">${badges(e)}</div>
      </div>
      <div class="mail-side">
        <div class="mail-time">${ago(e.receivedAt)}</div>
        ${opts.trash ? `<div class="mail-actions"><button class="btn small" data-restore="${e.id}">Restore</button><button class="btn small danger" data-del="${e.id}">Delete forever</button></div>` : ''}
      </div></div>`;
  }).join('');
  return `<div class="card mail-list">${rows}</div>`;
}

function bindRows(root) {
  root.querySelectorAll('.mail').forEach((row) => row.addEventListener('click', (ev) => {
    if (ev.target.closest('button')) return;
    openEmail(row.dataset.id);
  }));
  root.querySelectorAll('tr.row').forEach((tr) => tr.addEventListener('click', (ev) => {
    if (ev.target.closest('button')) return;
    openEmail(tr.dataset.id);
  }));
}

/* ---------------------------------------------------------------- views */
async function renderDashboard() {
  stats = await api('/api/stats');
  const s = stats, c = s.byCategory;
  const hour = new Date().getHours();
  const hello = hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening';

  // "Needs your attention" - the only part of the overview that asks for action.
  const items = [];
  (s.renewalsSoon || []).slice(0, 3).forEach((r) => items.push({
    c: r.daysLeft <= 3 ? 'red' : 'amber', i: 'card', go: 'subscriptions',
    t: `${r.merchant} renews ${r.daysLeft <= 0 ? 'today' : 'in ' + r.daysLeft + ' day' + (r.daysLeft === 1 ? '' : 's')}`,
    d: `${r.amount != null ? money1(r.amount, r.currency) : 'Amount not found'}${r.nextCharge ? ' · ' + r.nextCharge : ''} — cancel before it is charged if you do not want it`,
  }));
  if (s.pendingDrafts) items.push({ c: 'blue', i: 'edit', go: 'drafts', t: `${s.pendingDrafts} reply draft${s.pendingDrafts === 1 ? '' : 's'} waiting for your OK`, d: 'Nothing is sent until you press Send' });
  if (c.DOUBTFUL) items.push({ c: 'purple', i: 'alert', go: 'doubtful', t: `${c.DOUBTFUL} doubtful email${c.DOUBTFUL === 1 ? '' : 's'} to review`, d: 'The AI was unsure or saw scam signals' });
  if (s.flaggedCount) items.push({ c: 'red', i: 'alert', go: 'doubtful', t: `${s.flaggedCount} email${s.flaggedCount === 1 ? '' : 's'} with scam signals`, d: 'Do not click links in these' });
  const attn = items.length
    ? `<div class="attn">${items.map((x) => `<div class="attn-item" data-go="${x.go}"><div class="attn-dot ${x.c}">${icon(x.i)}</div>
        <div class="attn-body"><b></b><span></span></div><span class="attn-go">${icon('arrow')}</span></div>`).join('')}</div>`
    : '<div class="all-clear"><b>You are all caught up</b>Nothing needs your attention right now.</div>';

  const stat = (label, val, hint, cls, go) => `<div class="card stat ${go ? 'link' : ''}" ${go ? `data-go="${go}"` : ''}>
      <div class="stat-label">${label}</div><div class="stat-val ${cls || ''}">${val}</div><div class="stat-hint">${hint}</div></div>`;

  $('#content').innerHTML = `
    <div class="hello"><b style="font-size:16px">${hello}.</b> <span class="sub" style="display:inline">${s.total ? `${s.total} emails synced.` : 'Press “Sync Gmail” to fetch your mail.'}</span></div>
    <div class="grid g4">
      ${stat('Important', c.IMPORTANT, 'needs your eyes', 'ok', 'important')}
      ${stat('Reply drafts', s.pendingDrafts, 'waiting for your OK', s.pendingDrafts ? 'ok' : '', 'drafts')}
      ${stat('Subscriptions / month', esc(moneyList(s.monthlySpend)), (s.renewalsSoon || []).length + ' renewing in 14 days', (s.renewalsSoon || []).length ? 'warn' : '', 'subscriptions')}
      ${stat('In Trash', s.trashHeld, 'only you can delete', '', 'trash')}
    </div>

    <div class="section-title">Needs your attention</div>
    <div class="card" style="padding:6px 16px" id="attnCard">${attn}</div>

    <div class="section-title">Where your mail goes</div>
    <div class="grid g2">
      <div class="card"><h3>Categories</h3>${splitBar(Object.keys(COLORS).map((k) => ({ label: k.charAt(0) + k.slice(1).toLowerCase(), value: c[k], color: COLORS[k] })))}
        <h3 style="margin-top:22px">Top senders</h3>${hbars((s.topSenders || []).map((t) => ({ label: t.sender, value: t.count })), '#0f766e')}</div>
      <div class="card" id="evalCard"><h3>Classifier accuracy</h3><div class="sub">Loading…</div></div>
    </div>

    <div class="section-title">Latest mail <a data-go="inbox">View all</a></div>
    <div id="latest"></div>`;

  // fill attention text via textContent (merchant names come from email text)
  $('#attnCard').querySelectorAll('.attn-item').forEach((el, i) => {
    el.querySelector('b').textContent = items[i].t;
    el.querySelector('.attn-body span').textContent = items[i].d;
  });

  const latest = await api('/api/emails?size=6');
  $('#latest').innerHTML = emailTable(latest);
  bindRows($('#latest'));
  $('#content').querySelectorAll('[data-go]').forEach((b) => b.addEventListener('click', () => go(b.dataset.go)));
  loadEval();
  updateBadges();
}

async function loadEval() {
  const el = $('#evalCard');
  if (!el) return;
  try { drawEval(el, await api('/api/eval')); } catch (_) { /* ignore */ }
}

function drawEval(el, d) {
  const run = '<button class="btn small primary" id="runEval" style="margin-top:14px">Run evaluation (44 labelled emails)</button>';
  if (!d || !d.report) {
    el.innerHTML = `<h3>Classifier accuracy</h3><div class="sub">Not measured yet. Runs the classifier on a hand-labelled set and reports accuracy and the false-trash rate.</div>${run}`;
  } else {
    const r = d.report, pct = (x) => (x * 100).toFixed(1) + '%';
    el.innerHTML = `<h3>Classifier accuracy <small>${esc(d.model)}</small></h3>
      <div class="metric"><span>Accuracy</span><b>${pct(r.accuracy)}</b></div>
      <div class="metric"><span>Good mail wrongly trashed</span><b class="${r.falseTrashRate === 0 ? 'good' : 'bad'}">${pct(r.falseTrashRate)}</b></div>
      <div class="metric"><span>Important mail trashed</span><b class="${r.unsafeTrashes === 0 ? 'good' : 'bad'}">${r.unsafeTrashes}</b></div>
      <div class="metric"><span>Samples</span><b>${r.total}</b></div>
      <div class="sub">Ran ${ago(d.ranAt)}</div>${run}`;
  }
  $('#runEval').onclick = async (ev) => {
    ev.target.disabled = true; ev.target.textContent = 'Running…';
    try { drawEval(el, await api('/api/eval/run', { method: 'POST' })); } catch (e) { toast(e.message, true); ev.target.disabled = false; ev.target.textContent = 'Run evaluation'; }
  };
}

async function renderMail(v) {
  const cfg = VIEWS[v];
  $('#content').innerHTML = `<div class="toolbar"><input type="search" id="q" placeholder="Search sender, subject or summary…"></div><div id="list"></div>`;
  const load = async () => {
    const q = $('#q').value.trim();
    const list = await api(`/api/emails?category=${encodeURIComponent(cfg.category || '')}&q=${encodeURIComponent(q)}&size=100`);
    $('#list').innerHTML = emailTable(list);
    bindRows($('#list'));
  };
  let t; $('#q').addEventListener('input', () => { clearTimeout(t); t = setTimeout(load, 250); });
  await load();
}

async function renderSubscriptions() {
  const d = await api('/api/subscriptions');
  const items = d.items || [];
  const rows = items.map((x) => {
    const left = x.daysLeft;
    const cls = left == null ? '' : left <= 3 ? 'soon' : left <= 10 ? 'mid' : '';
    const when = left == null ? '—' : left < 0 ? `${-left}d ago` : left === 0 ? 'today' : `in ${left}d`;
    return `<tr data-sid="${x.id}"><td><b>${esc(x.merchant)}</b><div class="sub">${esc(x.period.toLowerCase())}</div></td>
      <td>${x.amount != null ? esc(money1(x.amount, x.currency)) : '—'}</td>
      <td>${esc(x.nextCharge || '—')}<div class="sub-days ${cls}">${esc(when)}</div></td>
      <td><select data-status="${x.id}">${['ACTIVE', 'CANCELLED', 'DISMISSED'].map((o) => `<option ${o === x.status ? 'selected' : ''}>${o}</option>`).join('')}</select></td>
      <td class="nowrap">${x.nextCharge ? `<a class="btn small" href="/api/subscriptions/${x.id}/reminder.ics">📅 Reminder</a> ` : ''}
        <button class="btn small" data-cancel="${x.id}">✍ Draft cancellation</button>
        ${x.sourceEmailId ? `<button class="btn small ghost" data-open="${x.sourceEmailId}">Email</button>` : ''}</td></tr>`;
  }).join('');
  $('#content').innerHTML = `
    <div class="grid g3">
      <div class="card kpi"><div class="kpi-label">Monthly total (active)</div><div class="kpi-val" style="color:#d97706">${esc(moneyList(d.monthly))}</div></div>
      <div class="card kpi"><div class="kpi-label">Active subscriptions</div><div class="kpi-val">${items.filter((i) => i.status === 'ACTIVE').length}</div></div>
      <div class="card kpi"><div class="kpi-label">Charging within 7 days</div><div class="kpi-val" style="color:#dc2626">${items.filter((i) => i.status === 'ACTIVE' && i.daysLeft != null && i.daysLeft >= 0 && i.daysLeft <= 7).length}</div></div>
    </div>
    ${items.length ? `<div class="card sub-table" style="padding:0;overflow:auto"><table><thead><tr><th>Merchant</th><th>Amount</th><th>Next charge</th><th>Status</th><th></th></tr></thead><tbody>${rows}</tbody></table></div>`
      : '<div class="card empty">No subscriptions found yet. They appear automatically when autopay, renewal or trial emails arrive.</div>'}`;
  $('#content').querySelectorAll('[data-status]').forEach((sel) => sel.addEventListener('change', async () => {
    try { await api(`/api/subscriptions/${sel.dataset.status}/status`, { method: 'POST', body: JSON.stringify({ status: sel.value }) }); toast('Updated'); refresh(); } catch (e) { toast(e.message, true); }
  }));
  $('#content').querySelectorAll('[data-open]').forEach((b) => b.addEventListener('click', () => openEmail(b.dataset.open)));
  $('#content').querySelectorAll('[data-cancel]').forEach((b) => b.addEventListener('click', async () => {
    b.disabled = true;
    try { const dr = await api(`/api/subscriptions/${b.dataset.cancel}/cancel-draft`, { method: 'POST' }); toast('Cancellation draft ready - review and send'); openEmail(dr.emailId); }
    catch (e) { toast(e.message, true); } finally { b.disabled = false; }
  }));
}

async function renderAsk() {
  $('#content').innerHTML = `<div class="ask-box"><input id="askQ" placeholder="e.g. What did HDFC email me about the mandate?" autofocus><button class="btn primary" id="askGo">Ask</button></div><div id="askOut"></div>`;
  const go1 = async () => {
    const q = $('#askQ').value.trim(); if (!q) return;
    $('#askOut').innerHTML = '<div class="card empty">Thinking…</div>';
    try {
      const r = await api('/api/ask', { method: 'POST', body: JSON.stringify({ question: q }) });
      $('#askOut').innerHTML = `<div class="card"><h3>Answer ${r.aiUsed ? '' : '<small>(no AI - keyword matches only)</small>'}</h3><div class="answer" id="ansText"></div></div>
        <div class="section-title">Emails used</div><div id="ansSrc"></div>`;
      $('#ansText').textContent = r.answer;
      $('#ansSrc').innerHTML = emailTable(r.sources);
      bindRows($('#ansSrc'));
    } catch (e) { $('#askOut').innerHTML = ''; toast(e.message, true); }
  };
  $('#askGo').onclick = go1;
  $('#askQ').addEventListener('keydown', (e) => { if (e.key === 'Enter') go1(); });
}

async function renderAutopay() {
  const list = await api('/api/autopay');
  $('#content').innerHTML = `<div class="notice warn">💳 These emails mention autopay, subscriptions, trials or upcoming deductions. They are always kept <b>Important</b> and cannot be auto-trashed.
    Open one to see the amount, date and the draft cancellation request.</div>${emailTable(list)}`;
  bindRows($('#content'));
}

async function renderDrafts() {
  const list = await api('/api/drafts');
  if (!list.length) { $('#content').innerHTML = '<div class="card empty">No pending drafts.</div>'; return; }
  $('#content').innerHTML = `<div class="card" style="padding:0;overflow:auto"><table><thead><tr><th>To</th><th>Re: subject</th><th>Draft preview</th><th></th></tr></thead><tbody>${
    list.map((d) => `<tr class="row" data-id="${d.emailId}"><td class="nowrap"><b>${esc(senderName(d.sender))}</b></td><td>${esc(d.subject)}</td>
      <td><div class="sub">${esc((d.body || '').slice(0, 160))}…</div></td><td class="nowrap"><span class="badge b-ok">${esc(d.tone)}</span></td></tr>`).join('')}</tbody></table></div>`;
  bindRows($('#content'));
}

async function renderTrash() {
  const list = await api('/api/trash');
  $('#content').innerHTML = `<div class="notice">🔒 Only <b>you</b> can permanently delete from here. The assistant never empties Trash, and no timer does either.
    Deleting here removes the email from Gmail too. (Gmail itself also purges its own Trash after 30 days.)</div>
    <div class="toolbar"><button class="btn danger" id="emptyBtn" ${list.length ? '' : 'disabled'}>Empty trash (${list.length})</button></div>${emailTable(list, { trash: true })}`;
  bindRows($('#content'));
  $('#content').querySelectorAll('[data-restore]').forEach((b) => b.addEventListener('click', async () => {
    try { await api(`/api/trash/${b.dataset.restore}/restore`, { method: 'POST' }); toast('Restored — it is now in Doubtful'); refresh(); } catch (e) { toast(e.message, true); }
  }));
  $('#content').querySelectorAll('[data-del]').forEach((b) => b.addEventListener('click', async () => {
    if (!confirm('Delete this email permanently from the app AND from Gmail? This cannot be undone.')) return;
    try { await api(`/api/trash/${b.dataset.del}?confirm=true`, { method: 'DELETE' }); toast('Deleted permanently'); refresh(); } catch (e) { toast(e.message, true); }
  }));
  const eb = $('#emptyBtn');
  if (eb) eb.addEventListener('click', async () => {
    if (!confirm(`Permanently delete ALL ${list.length} emails in Trash, here and in Gmail? This cannot be undone.`)) return;
    try { const r = await api('/api/trash?confirm=true', { method: 'DELETE' }); toast(`${r.deleted} emails deleted permanently`); refresh(); } catch (e) { toast(e.message, true); }
  });
}

async function renderAudit() {
  const list = await api('/api/audit');
  $('#content').innerHTML = `<div class="card" style="padding:0;overflow:auto"><table><thead><tr><th>When</th><th>Action</th><th>Detail</th></tr></thead><tbody>${
    list.map((a) => `<tr><td class="nowrap">${new Date(a.at).toLocaleString()}</td><td><span class="badge b-auto">${esc(a.action)}</span></td><td>${esc(a.detail)}</td></tr>`).join('')
    || '<tr><td colspan="3" class="empty">Nothing yet</td></tr>'}</tbody></table></div>`;
}

/* ---------------------------------------------------------------- drawer */
async function openEmail(id) {
  const d = await api(`/api/emails/${id}`);
  const e = d.email, dr = d.draft;
  const unsub = safeUrl(e.unsubscribeUrl);
  const dw = $('#drawer');
  dw.innerHTML = `
    <div style="display:flex;justify-content:space-between;gap:10px"><div><h2>${esc(e.subject)}</h2>
      <div class="meta">${esc(e.sender)} · ${new Date(e.receivedAt).toLocaleString()}</div></div>
      <button class="btn ghost small" id="closeDrawer">✕</button></div>
    <div>${badges(e)}</div>
    <div class="box ai"><h4>AI summary</h4>${esc(e.summary)}<div class="sub" style="margin-top:6px">Why ${esc(e.category.toLowerCase())}: ${esc(e.reason)}</div></div>
    ${e.autopay ? `<div class="box warn"><h4>💳 Autopay / subscription</h4>${e.autopayAmount ? `Amount: <b>${esc(e.autopayAmount)}</b><br>` : ''}${e.autopayDate ? `Date: <b>${esc(e.autopayDate)}</b><br>` : ''}
      ${e.autopayUpcoming ? 'This looks <b>upcoming</b> — cancel before it is deducted if you do not want it.' : 'This may already have been charged.'}
      <div class="sub">Tip: use “Regenerate” below with the note “cancel this subscription” to draft a cancellation request.</div></div>` : ''}
    ${e.flags.length ? `<div class="box danger"><h4>⚠ Scam signals</h4><ul>${e.flags.map((f) => `<li>${esc(f)}</li>`).join('')}</ul><div class="sub">Do not click links or share details unless you are certain this is genuine.</div></div>` : ''}
    <div class="box"><h4>Move to</h4><div class="row-actions" style="margin-top:0">
      ${['IMPORTANT', 'PROMOTIONAL', 'DOUBTFUL', 'TRASH'].map((c) => `<button class="btn small ${c === e.category ? 'primary' : ''}" data-cat="${c}">${c.toLowerCase()}</button>`).join('')}</div>
      <div class="sub">Your choice is remembered for this sender. Trash is reversible.</div>
      ${unsub ? `<div class="sub" style="margin-top:6px"><a href="${esc(unsub)}" target="_blank" rel="noopener noreferrer" style="color:#2563eb">Unsubscribe link ↗</a> (from the sender's header)</div>` : ''}</div>
    <div class="box"><h4>🤖 AI tools</h4><div class="row-actions" style="margin-top:0">
      <button class="btn small" id="explainBtn">🛡 Explain the risk</button><button class="btn small" id="actionsBtn">⚡ Extract actions</button></div>
      <div id="aiOut"></div></div>
    <div class="box"><h4>Original message</h4><pre class="body" id="orig"></pre></div>
    <div class="box"><h4>✍️ Reply draft</h4>${e.trashed ? '<div class="sub">Restore this email to reply.</div>' : `
      <div class="two"><select id="tone"><option>professional</option><option>friendly</option><option>short and direct</option><option>formal</option><option>apologetic</option></select>
      <input class="txt" id="notes" placeholder="Optional notes for the AI (e.g. “decline politely”)"></div>
      <textarea id="draftBody" placeholder="${dr ? '' : 'No draft (no-reply sender or none generated). Press Regenerate.'}"></textarea>
      <div class="row-actions"><button class="btn" id="regen">↻ Regenerate</button><button class="btn" id="saveDraft">Save edits</button>
        <button class="btn green" id="sendDraft" ${dr ? '' : 'disabled'}>Send reply</button><button class="btn ghost" id="discardDraft" ${dr ? '' : 'disabled'}>Discard</button></div>
      <div class="sub">Sends to ${esc(e.senderEmail)} only after you confirm.</div>`}</div>`;

  $('#orig').textContent = d.body || '(empty)';
  const tb = $('#draftBody'); if (tb) tb.value = dr ? dr.body : '';
  let draftId = dr ? dr.id : null;

  dw.classList.remove('hidden'); $('#drawerMask').classList.remove('hidden');
  $('#closeDrawer').onclick = closeDrawer;
  dw.querySelectorAll('[data-cat]').forEach((b) => b.addEventListener('click', async () => {
    try { await api(`/api/emails/${e.id}/category`, { method: 'POST', body: JSON.stringify({ category: b.dataset.cat }) }); toast('Moved to ' + b.dataset.cat.toLowerCase()); closeDrawer(); refresh(); }
    catch (err) { toast(err.message, true); }
  }));
  $('#explainBtn').onclick = async (ev) => {
    ev.target.disabled = true;
    try {
      const r = await api(`/api/emails/${e.id}/explain`, { method: 'POST' });
      $('#aiOut').innerHTML = '<div class="answer sub" style="margin-top:8px;max-width:none"></div>';
      $('#aiOut .answer').textContent = r.explanation;
    } catch (err) { toast(err.message, true); } finally { ev.target.disabled = false; }
  };
  $('#actionsBtn').onclick = async (ev) => {
    ev.target.disabled = true;
    try { showActions(await api(`/api/emails/${e.id}/actions`, { method: 'POST' }), e); } catch (err) { toast(err.message, true); } finally { ev.target.disabled = false; }
  };
  if (e.trashed) return;

  $('#regen').onclick = async (ev) => {
    ev.target.disabled = true;
    try {
      const r = await api(`/api/emails/${e.id}/draft/regenerate`, { method: 'POST', body: JSON.stringify({ tone: $('#tone').value, notes: $('#notes').value }) });
      draftId = r.id; tb.value = r.body; $('#sendDraft').disabled = false; $('#discardDraft').disabled = false; toast('New draft ready');
    } catch (err) { toast(err.message, true); } finally { ev.target.disabled = false; }
  };
  $('#saveDraft').onclick = async () => {
    if (!draftId) return toast('No draft to save', true);
    try { await api(`/api/drafts/${draftId}`, { method: 'PUT', body: JSON.stringify({ body: tb.value }) }); toast('Saved'); } catch (err) { toast(err.message, true); }
  };
  $('#sendDraft').onclick = async () => {
    if (!draftId) return;
    if (e.flags.length && !confirm('This email has scam signals. Reply anyway?')) return;
    if (!confirm(`Send this reply to ${e.senderEmail}?`)) return;
    try { await api(`/api/drafts/${draftId}/send`, { method: 'POST', body: JSON.stringify({ body: tb.value, confirmed: true }) }); toast('Reply sent'); closeDrawer(); refresh(); }
    catch (err) { toast(err.message, true); }
  };
  $('#discardDraft').onclick = async () => {
    try { await api(`/api/drafts/${draftId}/discard`, { method: 'POST' }); toast('Draft discarded'); closeDrawer(); refresh(); } catch (err) { toast(err.message, true); }
  };
}

function icsEscape(t) { return String(t ?? '').replace(/\\/g, '\\\\').replace(/;/g, '\\;').replace(/,/g, '\\,').replace(/\r?\n/g, '\\n'); }

function downloadIcs(ev) {
  const fmt = (v) => {
    if (!v) return null;
    return /T/.test(v) ? v.replace(/[-:]/g, '').slice(0, 15) : v.replace(/-/g, '');
  };
  const start = fmt(ev.start);
  if (!start) return toast('This event has no usable date', true);
  const allDay = !/T/.test(ev.start);
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//MailPilot//EN', 'BEGIN:VEVENT',
    `UID:mailpilot-${Date.now()}@mailpilot.local`,
    `DTSTAMP:${new Date().toISOString().replace(/[-:]/g, '').slice(0, 15)}Z`,
    allDay ? `DTSTART;VALUE=DATE:${start}` : `DTSTART:${start}`];
  const end = fmt(ev.end);
  if (end) lines.push(allDay ? `DTEND;VALUE=DATE:${end}` : `DTEND:${end}`);
  lines.push(`SUMMARY:${icsEscape(ev.title)}`);
  if (ev.location) lines.push(`LOCATION:${icsEscape(ev.location)}`);
  lines.push('END:VEVENT', 'END:VCALENDAR');
  const blob = new Blob([lines.join('\r\n') + '\r\n'], { type: 'text/calendar' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob); a.download = 'event.ics'; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}

function showActions(r, e) {
  const out = $('#aiOut');
  if (!r.available) { out.innerHTML = '<div class="sub" style="margin-top:8px">Action extraction needs an AI model. Set ANTHROPIC_API_KEY (or use Ollama).</div>'; return; }
  const a = r.actions || {}, items = [];
  (a.events || []).forEach((ev, i) => items.push(`<div class="act-item">📅 <b></b> <span class="sub"></span> <button class="btn small" data-ev="${i}">Add to calendar (.ics)</button></div>`));
  if (a.invoice) items.push('<div class="act-item" data-inv>🧾 </div>');
  if (a.followUp && a.followUp.needed) items.push('<div class="act-item" data-fu>⏰ </div>');
  out.innerHTML = `<div style="margin-top:8px">${items.join('') || '<div class="sub">No actions found in this email.</div>'}</div>`;
  (a.events || []).forEach((ev, i) => {
    const row = out.querySelector(`[data-ev="${i}"]`).parentElement;
    row.querySelector('b').textContent = ev.title || 'Event';
    row.querySelector('.sub').textContent = `${ev.start || ''}${ev.location ? ' · ' + ev.location : ''}`;
    row.querySelector('button').onclick = () => downloadIcs(ev);
  });
  const inv = out.querySelector('[data-inv]');
  if (inv) inv.append(`Invoice from ${a.invoice.vendor || '?'}: ${a.invoice.amount ?? '?'} ${a.invoice.currency || ''}${a.invoice.dueDate ? ' due ' + a.invoice.dueDate : ''}${a.invoice.reference ? ' (' + a.invoice.reference + ')' : ''}`);
  const fu = out.querySelector('[data-fu]');
  if (fu) fu.append(`Follow up in ${a.followUp.afterDays} days if no reply — ${a.followUp.reason || ''}`);
}

function closeDrawer() { $('#drawer').classList.add('hidden'); $('#drawerMask').classList.add('hidden'); }

/* ---------------------------------------------------------------- shell */
async function updateBadges() {
  try {
    const s = stats || await api('/api/stats');
    const set = (id, n) => { const el = $(id); if (el) el.textContent = n ? n : ''; };
    set('#nAutopay', s.autopayCount); set('#nSubs', (s.renewalsSoon || []).length); set('#nDrafts', s.pendingDrafts); set('#nDoubtful', s.byCategory.DOUBTFUL); set('#nTrash', s.trashHeld);
    $('#lastSync').textContent = s.lastSyncAt ? 'Synced ' + ago(s.lastSyncAt) : 'Not synced yet';
  } catch (_) { /* ignore */ }
}

async function refresh() {
  stats = null;
  const cfg1 = VIEWS[view];
  $('#title').textContent = cfg1.title; $('#subtitle').textContent = cfg1.sub;
  document.querySelectorAll('#nav a').forEach((a) => a.classList.toggle('active', a.dataset.view === view));
  try {
    if (view === 'dashboard') await renderDashboard();
    else if (view === 'subscriptions') await renderSubscriptions();
    else if (view === 'ask') await renderAsk();
    else if (view === 'autopay') await renderAutopay();
    else if (view === 'drafts') await renderDrafts();
    else if (view === 'trash') await renderTrash();
    else if (view === 'audit') await renderAudit();
    else await renderMail(view);
    if (view !== 'dashboard') await updateBadges();
  } catch (e) { if (e.message !== 'Not signed in') toast(e.message, true); }
}

function go(v) { view = v; closeDrawer(); refresh(); }

function showLogin() {
  $('#boot').classList.add('hidden'); $('#app').classList.add('hidden'); $('#login').classList.remove('hidden');
}

let cfg = {};

async function loadConfig() {
  try {
    cfg = await api('/api/config');
    $('#aiChip').textContent = cfg.ai === 'offline' ? 'AI: offline rules' : `AI: ${cfg.ai} · ${cfg.aiModel}`;
    const warn = $('#cfgWarn');
    if (!cfg.googleConfigured) {
      warn.textContent = 'Google sign-in is not configured yet. Add GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET (see README), then restart.';
      warn.classList.remove('hidden');
      $('#googleBtn').style.opacity = '.5';
    }
    $('#cfgLine').textContent = [cfg.kafka ? 'Kafka pipeline on' : '', cfg.redis ? 'Redis on' : ''].filter(Boolean).join(' · ');
  } catch (_) { /* ignore */ }
}

async function start() {
  buildNav();
  await loadConfig();
  try {
    const me = await api('/api/me');
    $('#boot').classList.add('hidden'); $('#login').classList.add('hidden'); $('#app').classList.remove('hidden');
    $('#acct').textContent = me.email;
    $('#meAvatar').textContent = (me.email || '?').charAt(0).toUpperCase();
    refresh();
  } catch (_) { showLogin(); }
}

$('#drawerMask').addEventListener('click', closeDrawer);
document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeDrawer(); });
$('#logoutBtn').addEventListener('click', async () => { await fetch('/auth/logout', { method: 'POST', headers: { 'X-Requested-With': 'aimail' } }); showLogin(); });
$('#syncBtn').addEventListener('click', async (ev) => {
  const b = ev.currentTarget; b.disabled = true; b.textContent = 'Syncing…';
  try {
    const r = await api('/api/sync', { method: 'POST' });
    toast(r.skipped ? 'A sync is already running'
      : `${r.queued} new email${r.queued === 1 ? '' : 's'} queued${r.removedInGmail ? ' · ' + r.removedInGmail + ' removed in Gmail' : ''}`);
    refresh();
    if (r.queued && cfg.kafka) setTimeout(refresh, 3000);   // Kafka workers finish a moment later
  } catch (e) { toast(e.message, true); } finally { b.disabled = false; b.textContent = 'Sync Gmail'; }
});

start();
