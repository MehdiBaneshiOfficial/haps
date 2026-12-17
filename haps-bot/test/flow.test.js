import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from '../src/index.js';
import { Guard } from '../src/guard.js';

const DEF = -100111, T8 = -100808, ADMIN = 8013027800, U = 555;
function mkEnv() {
  const kv = new Map();
  const STATE = {
    get: async k => (kv.has(k) ? kv.get(k).v : null),
    put: async (k, v, o) => { kv.set(k, { v, m: o && o.metadata }); },
    delete: async k => { kv.delete(k); },
    list: async ({ prefix }) => ({ keys: [...kv.entries()].filter(([k]) => k.startsWith(prefix)).map(([name, x]) => ({ name, metadata: x.m })), list_complete: true }),
  };
  const objs = new Map();
  const GUARD = { idFromName: n => n, get: id => { if (!objs.has(id)) { const s = new Map(); objs.set(id, new Guard({ storage: { get: async k => s.get(k), put: async (k, v) => { if (typeof k === 'object') for (const x in k) s.set(x, k[x]); else s.set(k, v); } } })); } const g = objs.get(id); return { fetch: (u, i) => g.fetch(new Request(u, i)) }; } };
  return { STATE, GUARD, BOT_TOKEN: 't', WEBHOOK_SECRET: 'w', BOT_KEY: 'k', ADMIN_IDS: String(ADMIN), HOST_URL: 'http://host', _kv: kv };
}
const calls = [];
let members = new Set();
globalThis.fetch = async (url, init) => {
  const u = String(url);
  if (u.startsWith('http://host')) return new Response('x', { status: 500 });
  const method = u.split('/').pop(), body = JSON.parse(init.body); calls.push({ method, body });
  let result = {};
  if (method === 'createChatInviteLink') result = { invite_link: `https://t.me/+${body.chat_id}_${body.name}_${calls.length}` };
  if (method === 'getChatMember') result = { status: members.has(body.chat_id + ':' + body.user_id) ? 'member' : (body.user_id === 999 ? 'administrator' : 'left'), can_delete_messages: true, can_restrict_members: true, can_invite_users: true };
  if (method === 'getMe') result = { id: 999 };
  return new Response(JSON.stringify({ ok: true, result }));
};
const post = (env, upd, path = '/') => worker.fetch(new Request('http://w' + path, { method: 'POST', headers: { 'x-telegram-bot-api-secret-token': 'w', 'x-bot-key': 'k' }, body: JSON.stringify(upd) }), env, { waitUntil: p => (env._p = p) }).then(async r => { if (env._p) await env._p; env._p = null; return r; });
const dmMsg = (from, text, extra = {}) => ({ message: { message_id: Math.random(), chat: { id: from, type: 'private' }, from: { id: from }, text, ...extra } });
const grpMsg = (chat, from, extra) => ({ message: { message_id: Math.random(), chat: { id: chat, type: 'supergroup' }, from: { id: from, first_name: 'x' }, ...extra } });
const sent = m => calls.filter(c => c.method === m);
const lastText = () => sent('sendMessage').at(-1).body.text;
const host = (env, path, body) => worker.fetch(new Request('http://w' + path, { method: body ? 'POST' : 'GET', headers: { 'x-bot-key': 'k' }, body: body && JSON.stringify(body) }), env, {}).then(r => r.json());

test('full camp lifecycle', async () => {
  const env = mkEnv(); const realNow = Date.now; let t = realNow();
  Date.now = () => t;
  try {
    // admin binds groups
    await post(env, grpMsg(DEF, ADMIN, { text: '/bind default' }));
    await post(env, grpMsg(T8, ADMIN, { text: '/bind t8' }));
    assert.match(sent('sendMessage').at(-1).body.text, /ثبت شد/);

    // registration -> single-use link to default group
    await post(env, dmMsg(U, '/start'));
    for (const x of ['علی رضایی', 'دوازدهم', 'ریاضی', '۱۷']) await post(env, dmMsg(U, x));
    await post(env, dmMsg(U, '', { text: undefined, contact: { user_id: U, phone_number: '+989121234567' } }));
    await post(env, dmMsg(U, 'secret1'));
    assert.equal(sent('createChatInviteLink').length, 0);
    assert.match(lastText(), /منتظر تأیید/);
    const queued = JSON.parse(await env.STATE.get('p:' + U));
    await host(env, '/ack', { items: [{ telegram_id: U, password_hash: 'stale', accepted: true }] });
    assert.equal(sent('createChatInviteLink').length, 0);
    await host(env, '/ack', { items: [{ telegram_id: U, password_hash: queued.password_hash, accepted: true }] });
    const link = sent('createChatInviteLink').at(-1).body;
    assert.equal(link.chat_id, DEF); assert.equal(link.member_limit, 1); assert.equal(link.name, 'u' + U);
    assert.match(lastText(), /https:\/\/t\.me\/\+/);
    assert.equal(await env.STATE.get('p:' + U), null);

    // joins default group -> allowed; stranger -> kicked
    const join = (chat, id, st = 'member') => ({ chat_member: { chat: { id: chat }, new_chat_member: { status: st, user: { id } }, old_chat_member: { status: 'left' } } });
    calls.length = 0; await post(env, join(DEF, U));
    assert.equal(sent('banChatMember').length, 0);
    await post(env, join(DEF, 777));
    assert.equal(sent('banChatMember').at(-1).body.user_id, 777);
    assert.equal(sent('unbanChatMember').length, 1);

    // moderation
    calls.length = 0;
    await post(env, grpMsg(DEF, U, { text: 'http://x.ir', entities: [{ type: 'url' }] }));
    assert.equal(sent('deleteMessage').length, 1);
    assert.match(sent('sendMessage').at(-1).body.text, /تذکر ۱|تذکر 1/);
    calls.length = 0;
    for (let i = 0; i < 8; i++) await post(env, grpMsg(DEF, U, { text: 'hi' }));
    assert.equal(sent('deleteMessage').length, 2);                        // msgs 7 and 8 are flood
    await post(env, grpMsg(DEF, ADMIN, { text: 'hi' }));                  // admin never moderated
    assert.equal(sent('deleteMessage').length, 2);

    // trial not over yet
    assert.deepEqual((await host(env, '/trial-due')).items, []);
    t += 9 * 86400000;
    const due = (await host(env, '/trial-due')).items;
    assert.equal(due.length, 1); assert.equal(due[0].end_day - due[0].start_day, 6);

    // host sends stats -> tier t8 + link to t8 group
    calls.length = 0;
    const r = await host(env, '/stats', { items: [{ telegram_id: U, avg_minutes: 8.5 * 60, tests: 120, days_logged: 7 }] });
    assert.equal(r.assigned, 1);
    assert.equal(sent('createChatInviteLink').at(-1).body.chat_id, T8);
    assert.match(lastText(), /تیم \+۸ ساعت/);
    assert.deepEqual((await host(env, '/trial-due')).items, []);
    assert.equal((await host(env, '/stats', { items: [{ telegram_id: U, avg_minutes: 0 }] })).assigned, 0); // idempotent

    // joins tier group: kicked from default; a non-tier user can't enter t8
    calls.length = 0; await post(env, join(T8, U));
    assert.equal(sent('banChatMember').at(-1).body.chat_id, DEF);
    await post(env, join(T8, 777)); assert.equal(sent('banChatMember').at(-1).body.user_id, 777);

    // status + /link when already a member
    members.add(T8 + ':' + U);
    await post(env, dmMsg(U, '📊 وضعیت من')); assert.match(lastText(), /تیم \+۸ ساعت/);
    await post(env, dmMsg(U, '🔗 لینک گروه من')); assert.match(lastText(), /عضو/);

    // bad host key
    const bad = await worker.fetch(new Request('http://w/stats', { method: 'POST', headers: { 'x-bot-key': 'no' }, body: '{}' }), env, {});
    assert.equal(bad.status, 403);
  } finally { Date.now = realNow; }
});

test('admin panel: inline settings change behaviour and rules', async () => {
  const env = mkEnv(); env.ADMIN_IDS = String(ADMIN);
  const cb = (data, from = ADMIN) => ({ callback_query: { id: 'q', from: { id: from }, data, message: { message_id: 5, chat: { id: from, type: 'private' } } } });
  calls.length = 0;
  await post(env, dmMsg(ADMIN, '/admin'));
  const kb = sent('sendMessage').at(-1).body.reply_markup.inline_keyboard.flat().map(b => b.callback_data);
  for (const d of ['a:st', 'a:lim', 'a:flt', 'a:tr', 'a:gr', 'a:u', 'a:ru']) assert.ok(kb.includes(d), d);
  // non-admin can't open or press
  calls.length = 0; await post(env, dmMsg(U, '/admin')); assert.equal(sent('sendMessage').length, 1);
  assert.match(lastText(), /ثبت‌نام/);
  calls.length = 0; await post(env, cb('a:lim', U)); assert.equal(sent('editMessageText').length, 0);

  // daily limit: +10 twice => 60 ; rules text follows
  calls.length = 0;
  await post(env, cb('a:n:perDay:+10')); await post(env, cb('a:n:perDay:+10'));
  assert.match(sent('editMessageText').at(-1).body.text, /۶۰/);
  await post(env, cb('a:ru')); assert.match(sent('editMessageText').at(-1).body.text, /روزی حداکثر ۶۰ پیام/);
  // turn off links filter: rules drop it and a link is no longer deleted
  await post(env, cb('a:f:blockLinks'));
  await post(env, cb('a:ru')); assert.doesNotMatch(sent('editMessageText').at(-1).body.text, /لینک و تبلیغ/);
  await post(env, grpMsg(DEF, ADMIN, { text: '/bind default' }));
  calls.length = 0; await post(env, grpMsg(DEF, U, { text: 'http://x.ir', entities: [{ type: 'url' }] }));
  assert.equal(sent('deleteMessage').length, 0);
  // tier thresholds stay ordered and drive labels
  for (let i = 0; i < 5; i++) await post(env, cb('a:t:t8:+1'));
  assert.match(sent('editMessageText').at(-1).body.text, /تیم \+۹ ساعت/);   // capped below t10=10
  // group role via inline buttons inside the group
  calls.length = 0; await post(env, grpMsg(T8, ADMIN, { text: '/bind' }));
  assert.ok(sent('sendMessage').at(-1).body.reply_markup.inline_keyboard.flat().some(b => b.callback_data === 'b:t8'));
  await post(env, { callback_query: { id: 'q', from: { id: ADMIN }, data: 'b:t8', message: { message_id: 9, chat: { id: T8, type: 'supergroup' } } } });
  assert.match(sent('editMessageText').at(-1).body.text, /ثبت شد/);
  // user lookup by id
  await post(env, cb('a:u')); await post(env, dmMsg(ADMIN, '555'));
  assert.match(sent('sendMessage').at(-1).body.text, /کاربری با این آیدی/);
});

test('a rejected queued registration never grants an invite or creates a bot user', async () => {
  const env = mkEnv();
  calls.length = 0;
  await env.STATE.put('p:' + U, JSON.stringify({ telegram_id: U, password_hash: 'pending', name: 'Ali' }));
  await host(env, '/ack', { items: [{ telegram_id: U, password_hash: 'pending', accepted: false }] });
  assert.equal(await env.STATE.get('p:' + U), null);
  assert.equal(sent('createChatInviteLink').length, 0);
  assert.match(lastText(), /تأیید نشد/);
});

test('club status exposes team metadata without invite URLs', async () => {
  const env = mkEnv();
  assert.deepEqual(await host(env, '/club-status', { telegram_id: U }), { state: 'unlinked' });
  await post(env, grpMsg(DEF, ADMIN, { text: '/bind default' }));
  await env.STATE.put('p:' + U, JSON.stringify({ telegram_id: U, password_hash: 'pending', name: 'Ali' }));
  await host(env, '/ack', { items: [{ telegram_id: U, password_hash: 'pending', accepted: true }] });
  const result = await host(env, '/club-status', { telegram_id: U });
  assert.equal(result.state, 'trial');
  assert.equal(result.available, true);
  assert.deepEqual(Object.keys(result).sort(), ['available', 'name', 'state']);
});
