import { TZ_OFFSET_MIN } from './config.js';

export const epochDay = (ms) => Math.floor((ms / 1000 + TZ_OFFSET_MIN * 60) / 86400);
export const tierFor = (tiers, hoursPerDay) => tiers.find(t => hoursPerDay >= t.min) || tiers[tiers.length - 1];

// User record (KV u:<telegram id>):
// { tg, name, reg_at, st:'trial'|'assigned', tier, ta, stats, in:{<groupKey>:bool}, link:{key,url,at} }
// The fields the scheduled jobs need are mirrored into KV metadata so `list` can filter without reading each value.
export const getUser = async (env, id) => JSON.parse((await env.STATE.get('u:' + id)) || 'null');
export const putUser = (env, r) => env.STATE.put('u:' + r.tg, JSON.stringify(r), {
  metadata: { st: r.st, tier: r.tier || null, reg: r.reg_at, ta: r.ta || 0, d: r.in && r.in.default ? 1 : 0 },
});

export async function listUsers(env, max = 5000) {
  const out = []; let cursor;
  do {
    const r = await env.STATE.list({ prefix: 'u:', cursor, limit: 1000 });
    for (const k of r.keys) out.push({ id: Number(k.name.slice(2)), m: k.metadata || {} });
    cursor = r.list_complete ? null : r.cursor;
  } while (cursor && out.length < max);
  return out;
}

// group key -> telegram chat id, bound by an admin with /bind inside each group
let gcache = { at: 0, v: {} };
export async function getGroups(env) {
  if (Date.now() - gcache.at < 30000) return gcache.v;
  const v = JSON.parse((await env.STATE.get('cfg:groups')) || '{}');
  gcache = { at: Date.now(), v };
  return v;
}
export async function bindGroup(env, key, chatId) {
  const v = { ...(await getGroups(env)) };
  for (const k of Object.keys(v)) if (v[k] === chatId) delete v[k];  // one chat = one role
  v[key] = chatId;
  await env.STATE.put('cfg:groups', JSON.stringify(v));
  gcache = { at: Date.now(), v };
}
export async function unbindGroup(env, key) {
  const v = { ...(await getGroups(env)) }; delete v[key];
  await env.STATE.put('cfg:groups', JSON.stringify(v));
  gcache = { at: Date.now(), v };
}
export const keyOfChat = (groups, chat) => Object.keys(groups).find(k => groups[k] === chat) || null;
