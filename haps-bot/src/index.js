import { confirmRegistration } from "./register.js";
// Haps camp bot (Cloudflare Worker): registration, invite links, tiers, group moderation.
// Secrets: BOT_TOKEN, WEBHOOK_SECRET, BOT_KEY (same as config.php 'bot_key'). Vars: ADMIN_IDS, HOST_URL.
import { json } from './tg.js';
import { LIMITS } from './config.js';
import { getSettings, labelsOf } from './settings.js';
import { onPanelCallback } from './panel.js';
import { getUser, putUser, listUsers, getGroups, epochDay } from './store.js';
import { handlePrivate } from './private.js';
import { onGroupMessage, onChatMember, onBindCallback } from './groups.js';
import { assignTier, tierOf, kick } from './camp.js';
export { Guard } from './guard.js';

async function dispatch(env, upd) {
  const m = upd.message;
  if (m) return m.chat.type === 'private' ? handlePrivate(env, m) : onGroupMessage(env, m, false);
  if (upd.edited_message && upd.edited_message.chat.type !== 'private') return onGroupMessage(env, upd.edited_message, true);
  if (upd.chat_member) return onChatMember(env, upd.chat_member);
  const q = upd.callback_query;
  if (q) return String(q.data || '').startsWith('b:') ? onBindCallback(env, q) : onPanelCallback(env, q);
}

// ---- host-facing API (X-Bot-Key). The host can reach us; we cannot reach the host.
async function hostApi(req, env, path) {
  if (path === '/pending' && req.method === 'GET') {
    const list = await env.STATE.list({ prefix: 'p:', limit: 50 });
    const items = [];
    for (const k of list.keys) { const v = JSON.parse((await env.STATE.get(k.name)) || 'null'); if (v) items.push(v); }
    return json({ items });
  }
  if (path === '/ack' && req.method === 'POST') {
    const b = await req.json().catch(() => ({}));
    for (const it of (b.items || []).slice(0, 100)) {          // delete only if unchanged since we handed it out
      const cur = JSON.parse((await env.STATE.get('p:' + it.telegram_id)) || 'null');
      if (cur && cur.password_hash === it.password_hash && typeof it.accepted === 'boolean') {
        await confirmRegistration(env, cur, it.accepted);
        const latest = JSON.parse((await env.STATE.get('p:' + it.telegram_id)) || 'null');
        if (latest?.password_hash === it.password_hash) await env.STATE.delete('p:' + it.telegram_id);
      }
    }
    return json({ ok: true });
  }
  if (path === '/club-status' && req.method === 'POST') {
    const body = await req.json().catch(() => ({}));
    if (!Number.isSafeInteger(body.telegram_id) || body.telegram_id <= 0) return json({error: 'invalid_user'}, 422);
    const rec = await getUser(env, body.telegram_id);
    if (!rec) return json({ state: 'unlinked' });
    const key = rec.st === 'assigned' && rec.tier ? rec.tier : 'default';
    const group = (await getGroups(env))[key];
    return json({
      state: rec.st === 'assigned' ? 'assigned' : 'trial',
      name: labelsOf(await getSettings(env))[key] || (key === 'default' ? 'کلاب آغاز' : ''),
      available: Boolean(group),
    });
  }
  // Users whose trial week is over and who have no tier yet, with the epoch-day range to measure.
  if (path === '/trial-due' && req.method === 'GET') {
    const S = await getSettings(env), today = epochDay(Date.now()), items = [];
    for (const u of await listUsers(env)) {
      if (u.m.st !== 'trial') continue;
      const d0 = epochDay(u.m.reg);
      if (today > d0 + S.trialDays) items.push({ telegram_id: u.id, start_day: d0 + 1, end_day: d0 + S.trialDays });
    }
    return json({ items: items.slice(0, 500) });
  }
  // Measured stats from the host: {items:[{telegram_id, avg_minutes, tests, days_logged}]}
  if (path === '/stats' && req.method === 'POST') {
    const b = await req.json().catch(() => ({}));
    const S = await getSettings(env);
    let done = 0, skipped = 0;
    for (const it of (b.items || [])) {
      if (done >= LIMITS.maxAssignPerCall) { skipped++; continue; }   // leftovers stay "trial" and come back via /trial-due
      const rec = await getUser(env, it.telegram_id);
      if (!rec || rec.st !== 'trial') continue;
      const avg = Math.max(0, Math.min(1440, Number(it.avg_minutes) || 0));
      await assignTier(env, rec, tierOf(S, avg).key, { avg_minutes: avg, tests: Math.max(0, Number(it.tests) || 0), days_logged: Number(it.days_logged) || 0 });
      done++;
    }
    return json({ assigned: done, deferred: skipped });
  }
  return json({ error: 'not_found' }, 404);
}

// Nightly: people who were given a tier but are still in the starter group after the grace period are removed from it.
async function sweep(env) {
  const S = await getSettings(env), def = (await getGroups(env)).default;
  if (!def) return;
  const limit = Date.now() - S.defaultGraceDays * 86400000;
  let n = 0;
  for (const u of await listUsers(env)) {
    if (u.m.st !== 'assigned' || !u.m.d || u.m.ta > limit || n >= 40) continue;
    const rec = await getUser(env, u.id);
    if (!rec) continue;
    await kick(env, def, rec.tg);
    rec.in = { ...(rec.in || {}), default: false };
    await putUser(env, rec); n++;
  }
}

export default {
  async fetch(req, env, ctx) {
    const path = new URL(req.url).pathname;
    if (['/pending', '/ack', '/trial-due', '/stats', '/club-status'].includes(path)) {
      if (req.headers.get('x-bot-key') !== env.BOT_KEY) return json({ error: 'forbidden' }, 403);
      return hostApi(req, env, path);
    }
    // ---- Telegram webhook
    if (req.method !== 'POST') return new Response('haps-bot');
    if (req.headers.get('x-telegram-bot-api-secret-token') !== env.WEBHOOK_SECRET) return new Response('no', { status: 403 });
    const upd = await req.json().catch(() => ({}));
    ctx.waitUntil(dispatch(env, upd).catch(e => console.log('err', e && e.stack || e)));
    return new Response('ok');
  },
  async scheduled(_ev, env, ctx) { ctx.waitUntil(sweep(env).catch(e => console.log('sweep err', e && e.message))); },
};
