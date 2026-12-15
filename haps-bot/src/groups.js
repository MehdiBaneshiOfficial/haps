import { GROUP_KEYS } from './config.js';
import { getSettings, labelsOf, rulesText } from './settings.js';
import { tg, dm, isAdmin } from './tg.js';
import { getUser, putUser, getGroups, bindGroup, keyOfChat, epochDay } from './store.js';
import { kick } from './camp.js';

const guard = (env, chat, body) =>
  env.GUARD.get(env.GUARD.idFromName(String(chat))).fetch('https://guard/', { method: 'POST', body: JSON.stringify(body) }).then(r => r.json());

// group admins are never moderated (cached per isolate; admin changes show up within 10 min)
const adminCache = new Map();
async function isGroupAdmin(env, chat, uid) {
  if (isAdmin(env, uid)) return true;
  const k = chat + ':' + uid, c = adminCache.get(k);
  if (c && c.t > Date.now()) return c.v;
  const r = await tg(env, 'getChatMember', { chat_id: chat, user_id: uid });
  const v = !!r.result && ['administrator', 'creator'].includes(r.result.status);
  adminCache.set(k, { v, t: Date.now() + 600000 });
  return v;
}

const SERVICE = ['new_chat_members', 'left_chat_member', 'new_chat_title', 'new_chat_photo', 'delete_chat_photo', 'pinned_message',
  'video_chat_started', 'video_chat_ended', 'video_chat_scheduled', 'video_chat_participants_invited', 'message_auto_delete_timer_changed'];

export function violation(msg, S) {
  const ents = [...(msg.entities || []), ...(msg.caption_entities || [])];
  if (S.blockLinks && ents.some(e => e.type === 'url' || e.type === 'text_link')) return 'لینک ممنوعه';
  if (S.blockForwards && (msg.forward_origin ? ['channel', 'chat'].includes(msg.forward_origin.type) : msg.forward_from_chat)) return 'فوروارد از کانال/گروه ممنوعه';
  if (S.blockMedia && (msg.via_bot || msg.game || msg.poll || msg.contact || msg.location || msg.venue || msg.animation)) return 'این نوع پیام (گیف، نظرسنجی، مخاطب، لوکیشن، بازی...) ممنوعه';
  return null;
}

const name = u => u.first_name || u.username || String(u.id);

async function strike(env, chat, user, why, S) {
  const r = await guard(env, chat, { op: 'strike', uid: user.id, now: Date.now(), limit: S.strikesToMute });
  if (r.mute) {
    await tg(env, 'restrictChatMember', { chat_id: chat, user_id: user.id, permissions: { can_send_messages: false }, until_date: Math.floor(Date.now() / 1000) + S.muteMinutes * 60 });
    await dm(env, chat, `🔇 ${name(user)} به‌خاطر تکرار تخلف ${S.muteMinutes} دقیقه سکوت شد.`);
    await dm(env, user.id, `🔇 بعد از ${S.strikesToMute} تذکر، ${S.muteMinutes} دقیقه توی گروه سکوت شدی. قوانین: /rules`);
  } else {
    await dm(env, user.id, `⚠️ پیامت توی گروه حذف شد: ${why}\nتذکر ${r.strikes} از ${S.strikesToMute} — قوانین: /rules`);
  }
}

async function doBind(env, chat, key) {
  await bindGroup(env, key, chat);
  const warn = await botBindCheck(env, chat), L = labelsOf(await getSettings(env));
  return { text: `✅ این گروه ثبت شد: ${L[key]}${warn ? '\n' + warn : ''}` };
}
export async function onBindCallback(env, q) {
  const msg = q.message, key = String(q.data).slice(2);
  if (!msg || !isAdmin(env, q.from.id) || !GROUP_KEYS.includes(key)) return tg(env, 'answerCallbackQuery', { callback_query_id: q.id, text: 'دسترسی نداری' });
  const r = await doBind(env, msg.chat.id, key);
  await tg(env, 'answerCallbackQuery', { callback_query_id: q.id });
  return tg(env, 'editMessageText', { chat_id: msg.chat.id, message_id: msg.message_id, text: r.text });
}

async function botBindCheck(env, chat) {
  const me = await tg(env, 'getMe', {});
  const m = me.result && (await tg(env, 'getChatMember', { chat_id: chat, user_id: me.result.id })).result;
  if (!m || m.status !== 'administrator') return '⚠️ ربات هنوز ادمین نیست.';
  const miss = [['can_delete_messages', 'حذف پیام'], ['can_restrict_members', 'محدودکردن اعضا'], ['can_invite_users', 'ساخت لینک دعوت']].filter(([k]) => !m[k]).map(x => x[1]);
  return miss.length ? `⚠️ دسترسی‌های لازم کم است: ${miss.join('، ')}` : '';
}

export async function onGroupMessage(env, msg, edited) {
  const chat = msg.chat.id, groups = await getGroups(env);
  const text = (msg.text || '').trim();

  // /bind — bot admins only, inside the group. Without an argument: inline buttons to pick the role.
  if (!edited && /^\/bind(@\w+)?(\s|$)/i.test(text) && msg.from && isAdmin(env, msg.from.id)) {
    const key = text.split(/\s+/)[1];
    await tg(env, 'deleteMessage', { chat_id: chat, message_id: msg.message_id });
    if (key && GROUP_KEYS.includes(key)) return dm(env, chat, (await doBind(env, chat, key)).text);
    const L = labelsOf(await getSettings(env));
    return tg(env, 'sendMessage', { chat_id: chat, text: 'این گروه چه نقشی داشته باشه؟', reply_markup: { inline_keyboard: GROUP_KEYS.map(k => [{ text: L[k], callback_data: 'b:' + k }]) } });
  }

  const key = keyOfChat(groups, chat);
  if (!key) return;
  const del = () => tg(env, 'deleteMessage', { chat_id: chat, message_id: msg.message_id });

  const S = await getSettings(env);
  if (SERVICE.some(f => msg[f])) return S.cleanService ? del() : undefined;                       // keep the group free of join/leave noise
  if (!msg.from || msg.from.is_bot || msg.sender_chat) return;
  if (await isGroupAdmin(env, chat, msg.from.id)) return;

  const why = violation(msg, S);
  if (why) { await del(); return strike(env, chat, msg.from, why, S); }
  if (edited) return;

  const r = await guard(env, chat, { op: 'msg', uid: msg.from.id, now: Date.now(), day: epochDay(Date.now()), perMin: S.perMinute, perDay: S.perDay || 1e9 });
  if (r.flood) { await del(); return strike(env, chat, msg.from, 'پیام‌های پشت‌سرهم و تند (فلود)', S); }
  if (r.over) {
    await del();
    if (r.notify) await dm(env, msg.from.id, `📵 سقف پیام امروزت (${S.perDay} پیام) توی این گروه پر شد. پیام‌های بعدی تا فردا حذف میشن. وقت مطالعه‌ست 📚`);
  }
}

const isIn = m => ['member', 'administrator', 'creator'].includes(m.status) || (m.status === 'restricted' && m.is_member === true);

export async function onChatMember(env, cm) {
  const S = await getSettings(env);
  const chat = cm.chat.id, key = keyOfChat(await getGroups(env), chat);
  const u = cm.new_chat_member.user;
  if (!key || u.is_bot) return;
  const was = isIn(cm.old_chat_member), now = isIn(cm.new_chat_member);

  if (!now) {                                                        // left / removed: keep our record honest
    const rec = await getUser(env, u.id);
    if (rec && rec.in && rec.in[key]) { rec.in[key] = false; await putUser(env, rec); }
    return;
  }
  if (was) return;                                                   // only a role/permission change

  if (['administrator', 'creator'].includes(cm.new_chat_member.status) || isAdmin(env, u.id)) return;
  const rec = await getUser(env, u.id);
  const ok = rec && (key === 'default' ? true : rec.st === 'assigned' && rec.tier === key);
  if (!ok) {
    await kick(env, chat, u.id);
    return dm(env, u.id, 'این گروه مخصوص اعضای ثبت‌نام‌شده‌ی کمپ هاپسه. برای ثبت‌نام /start رو بزن و لینک اختصاصی خودت رو بگیر.');
  }
  rec.in = { ...(rec.in || {}), [key]: true };
  const groups = await getGroups(env);
  if (key !== 'default' && groups.default) {                         // moved up: leave the starter group
    await kick(env, groups.default, u.id);
    rec.in.default = false;
  }
  await putUser(env, rec);
  await dm(env, u.id, `به ${labelsOf(S)[key]} خوش اومدی 🎉\n\n${rulesText(S)}`);
}
