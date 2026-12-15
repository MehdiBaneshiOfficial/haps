import { LIMITS, fa } from './config.js';
import { getSettings, tiersOf, labelsOf } from './settings.js';
import { tg, dm } from './tg.js';
import { getGroups, putUser, tierFor, epochDay } from './store.js';

// Which group a user belongs in right now.
export const groupFor = (rec) => (rec.st === 'assigned' && rec.tier ? rec.tier : 'default');

const IN = ['member', 'administrator', 'creator'];
export async function isInChat(env, chat, uid) {
  const r = await tg(env, 'getChatMember', { chat_id: chat, user_id: uid });
  const m = r && r.result;
  return !!m && (IN.includes(m.status) || (m.status === 'restricted' && m.is_member === true));
}

// ban + unban = removed, but able to come back with a valid link
export async function kick(env, chat, uid) {
  await tg(env, 'banChatMember', { chat_id: chat, user_id: uid });
  await tg(env, 'unbanChatMember', { chat_id: chat, user_id: uid, only_if_banned: true });
}

/**
 * Makes sure the user has what they need to get into the group they belong in.
 * Returns {state:'member'|'link'|'unbound'|'error', key, url?}. Mutates rec.link (caller saves).
 * Links are single-use (member_limit 1), named u<telegram id>, and the previous one is revoked.
 */
export async function giveLink(env, rec) {
  const key = groupFor(rec), S = await getSettings(env), label = labelsOf(S)[key];
  const chat = (await getGroups(env))[key];
  if (!chat) return { state: 'unbound', key, label };
  if (await isInChat(env, chat, rec.tg)) return { state: 'member', key, label };
  if (rec.link && rec.link.key === key && Date.now() - rec.link.at < LIMITS.linkReuseSeconds * 1000) return { state: 'link', key, label, url: rec.link.url };
  if (rec.link && rec.link.url) await tg(env, 'revokeChatInviteLink', { chat_id: (await getGroups(env))[rec.link.key] || chat, invite_link: rec.link.url });
  const r = await tg(env, 'createChatInviteLink', {
    chat_id: chat, name: 'u' + rec.tg, member_limit: 1,
    expire_date: Math.floor(Date.now() / 1000) + S.inviteHours * 3600,
  });
  if (!r.ok || !r.result) { console.log('createChatInviteLink failed', r.description); return { state: 'error', key, label }; }
  rec.link = { key, url: r.result.invite_link, at: Date.now() };
  return { state: 'link', key, label, url: r.result.invite_link };
}

export function linkText(res) {
  const where = res.label;
  switch (res.state) {
    case 'link': return `🔗 لینک ورود به «${where}»\n(یک‌بارمصرف و مخصوص خودته؛ برای کسی نفرست)\n${res.url}`;
    case 'member': return `✅ تو همین الان عضو «${where}» هستی.`;
    case 'unbound': return `گروه «${where}» هنوز آماده نشده. کمی بعد دکمه‌ی «🔗 لینک گروه من» رو بزن.`;
    default: return 'ساخت لینک الان نشد. چند دقیقه‌ی دیگه دکمه‌ی «🔗 لینک گروه من» رو بزن.';
  }
}

export const trialInfo = (rec, trialDays, now = Date.now()) => {
  const start = epochDay(rec.reg_at) + 1, end = epochDay(rec.reg_at) + trialDays;
  const today = epochDay(now);
  return { start, end, today, due: today > end, daysLeft: Math.max(0, end - today + 1) };
};

/** Puts the user in a tier (from measured stats, or by an admin) and tells them. */
export async function assignTier(env, rec, tierKey, stats) {
  const tier = tiersOf(await getSettings(env)).find(t => t.key === tierKey);
  rec.st = 'assigned'; rec.tier = tier.key; rec.ta = Date.now();
  if (stats) rec.stats = stats;
  const res = await giveLink(env, rec);
  await putUser(env, rec);                       // saved before the DM so a fast join already sees "assigned"
  const head = stats
    ? `🎉 هفته‌ی آزمایشی تموم شد!\n\nمیانگین مطالعه‌ات: ${fa((stats.avg_minutes / 60).toFixed(1))} ساعت در روز\nتعداد تست‌ها: ${fa(stats.tests || 0)}\n\nتیم تو: ${tier.label} 🏅`
    : `🏅 تیم تو تعیین شد: ${tier.label}`;
  await dm(env, rec.tg, `${head}\n\n${linkText(res)}\n\nبعد از ورود به گروه جدیدت، از گروه اصلی خارج میشی.`);
  return res;
}

export const tierOf = (S, avgMinutes) => tierFor(tiersOf(S), avgMinutes / 60);
