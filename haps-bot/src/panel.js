// پنل ادمین (/admin): همه‌چیز با دکمه‌ی اینلاین. callback_data: a:<view>:<args...>
import { fa, GROUP_KEYS, BTN } from './config.js';
import { tg, say, dm, isAdmin, mainMenu } from './tg.js';
import { getUser, putUser, listUsers, getGroups, bindGroup, unbindGroup, epochDay } from './store.js';
import { getSettings, patchSettings, tiersOf, labelsOf, rulesText, DEFAULTS, NUM_META, FLAG_META, TIER_KEYS } from './settings.js';
import { assignTier, giveLink, linkText, isInChat } from './camp.js';

const b = (text, data) => ({ text, callback_data: data });
const HOME = [b('🔙 منوی اصلی', 'a:home')];
const AWAIT = id => 'adm:' + id;
export const adminAwaiting = (env, id) => env.STATE.get(AWAIT(id));

// ---------- views: each returns {text, kb} ----------
async function vHome(env) {
  const S = await getSettings(env), g = await getGroups(env);
  const unbound = GROUP_KEYS.filter(k => !g[k]).length;
  const catalogUrl = (env.HOST_URL || "https://mehdibaneshi.ir/haps").replace(/\/+$/, "") + "/admin/curriculum";
  return {
    text: `🛠 پنل مدیریت کمپ هاپس${unbound ? `\n\n⚠️ ${fa(unbound)} گروه هنوز ثبت نشده` : ''}\n\nسقف پیام روزانه: ${S.perDay ? fa(S.perDay) : 'نامحدود'} · ضدفلود: ${fa(S.perMinute)}/دقیقه · هفته‌ی آزمایشی: ${fa(S.trialDays)} روز`,
    kb: [
      [b('👥 آمار', 'a:st'), b('👤 کاربر', 'a:u')],
      [b('⚙️ محدودیت‌ها', 'a:lim'), b('🛡 فیلترها', 'a:flt')],
      [b('🏅 تیم‌ها', 'a:tr'), b('🗂 گروه‌ها', 'a:gr')],
      [b('📜 پیش‌نمایش قوانین', 'a:ru')],
      [{ text: 'بانک درس‌ها و سرفصل‌ها', url: catalogUrl }],
    ],
  };
}

async function vStats(env) {
  const S = await getSettings(env), tiers = tiersOf(S), users = await listUsers(env);
  const c = { trial: 0 }; for (const t of tiers) c[t.key] = 0;
  for (const u of users) { if (u.m.st === 'trial') c.trial++; else if (c[u.m.tier] !== undefined) c[u.m.tier]++; }
  return {
    text: `👥 آمار کمپ\n\nکل: ${fa(users.length)}\nهفته‌ی آزمایشی: ${fa(c.trial)}\n` + tiers.map(t => `${t.label}: ${fa(c[t.key])}`).join('\n'),
    kb: [[b('🔄 تازه‌سازی', 'a:st')], HOME],
  };
}

async function vLimits(env) {
  const S = await getSettings(env);
  return {
    text: '⚙️ محدودیت‌ها\nروی هر مورد بزن تا مقدارش رو با دکمه تغییر بدی. تغییرها فوری اعمال میشن و قوانین هم خودکار به‌روز میشن.',
    kb: [...Object.keys(NUM_META).map(k => [b(`${NUM_META[k].label}: ${k === 'perDay' && !S[k] ? 'نامحدود' : fa(S[k]) + ' ' + NUM_META[k].unit}`, `a:n:${k}`)]), HOME],
  };
}

async function vNum(env, k, delta) {
  const m = NUM_META[k]; if (!m) return vLimits(env);
  if (delta) {
    await patchSettings(env, raw => {
      const cur = raw[k] ?? DEFAULTS[k];
      const next = delta === 'r' ? DEFAULTS[k] : Math.max(m.min, Math.min(m.max, cur + Number(delta)));
      raw[k] = next;
    });
  }
  const S = await getSettings(env);
  const neg = [...m.steps].reverse().map(s => b('−' + fa(s), `a:n:${k}:-${s}`)), pos = m.steps.map(s => b('+' + fa(s), `a:n:${k}:+${s}`));
  return {
    text: `${m.label}\n\nمقدار فعلی: ${k === 'perDay' && !S[k] ? 'نامحدود' : fa(S[k]) + ' ' + m.unit}\nپیش‌فرض: ${fa(DEFAULTS[k])}${m.note ? '\n(' + m.note + ')' : ''}\nبازه‌ی مجاز: ${fa(m.min)} تا ${fa(m.max)}`,
    kb: [[...neg, ...pos], [b('↩️ پیش‌فرض', `a:n:${k}:r`), b('🔙 محدودیت‌ها', 'a:lim')]],
  };
}

async function vFilters(env, toggle) {
  if (toggle && FLAG_META[toggle]) await patchSettings(env, raw => { raw[toggle] = !(raw[toggle] ?? DEFAULTS[toggle]); });
  const S = await getSettings(env);
  return {
    text: '🛡 فیلترهای گروه\nروشن/خاموش کن؛ قوانین هم همین‌جور تغییر می‌کنن.',
    kb: [...Object.keys(FLAG_META).map(k => [b(`${S[k] ? '✅' : '❌'} ${FLAG_META[k]}`, `a:f:${k}`)]), [b('📜 پیش‌نمایش قوانین', 'a:ru')], HOME],
  };
}

async function vTiers(env) {
  const S = await getSettings(env), tiers = tiersOf(S);
  return {
    text: '🏅 تیم‌ها\nحداقل میانگین مطالعه‌ی روزانه برای هر تیم. روی هر تیم بزن تا عوضش کنی.\nفقط روی کسانی اثر می‌ذاره که از این به بعد تیم می‌گیرن.',
    kb: [...tiers.slice(0, 4).map(t => [b(`${t.label}`, `a:t:${t.key}`)]), [b(tiers[4].label + ' (خودکار)', 'a:tr')], HOME],
  };
}
async function vTier(env, k, delta) {
  const i = TIER_KEYS.indexOf(k); if (i < 0) return vTiers(env);
  if (delta) {
    await patchSettings(env, raw => {
      const cur = { ...DEFAULTS.tiers, ...raw.tiers };
      const hi = i === 0 ? 24 : cur[TIER_KEYS[i - 1]] - 1;       // must stay strictly between its neighbours
      const lo = i === 3 ? 1 : cur[TIER_KEYS[i + 1]] + 1;
      raw.tiers[k] = Math.max(lo, Math.min(hi, cur[k] + Number(delta)));
    });
  }
  const S = await getSettings(env), t = tiersOf(S)[i];
  return {
    text: `${t.label}\n\nحداقل میانگین روزانه: ${fa(S.tiers[k])} ساعت`,
    kb: [[b('−۱', `a:t:${k}:-1`), b('+۱', `a:t:${k}:+1`)], [b('🔙 تیم‌ها', 'a:tr')]],
  };
}

async function vGroups(env) {
  const S = await getSettings(env), g = await getGroups(env), L = labelsOf(S);
  return {
    text: '🗂 گروه‌ها\nربات رو ادمین هر گروه کن (حذف پیام، محدودکردن اعضا، لینک دعوت)، بعد داخل خود گروه /bind بفرست و نقشش رو با دکمه انتخاب کن.\n\nروی هر نقش بزن تا وضعیتش رو ببینی.',
    kb: [...GROUP_KEYS.map(k => [b(`${g[k] ? '✅' : '❌'} ${L[k]}`, `a:g:${k}`)]), HOME],
  };
}
async function vGroup(env, k, unbind) {
  if (unbind) await unbindGroup(env, k);
  const S = await getSettings(env), g = await getGroups(env), L = labelsOf(S), chat = g[k];
  if (!chat) return { text: `${L[k]}\n\n❌ ثبت نشده.\nداخل گروه موردنظر (با ربات ادمین) /bind بفرست.`, kb: [[b('🔙 گروه‌ها', 'a:gr')]] };
  let perm = '';
  const me = await tg(env, 'getMe', {}), m = me.result && (await tg(env, 'getChatMember', { chat_id: chat, user_id: me.result.id })).result;
  if (!m || m.status !== 'administrator') perm = '⚠️ ربات ادمین نیست (یا از گروه خارج شده)';
  else {
    const miss = [['can_delete_messages', 'حذف پیام'], ['can_restrict_members', 'محدودکردن اعضا'], ['can_invite_users', 'لینک دعوت']].filter(([f]) => !m[f]).map(x => x[1]);
    perm = miss.length ? `⚠️ دسترسی کم: ${miss.join('، ')}` : '✅ دسترسی‌های ربات کامله';
  }
  return { text: `${L[k]}\n\nآیدی گروه: ${chat}\n${perm}`, kb: [[b('🔄 بررسی دوباره', `a:g:${k}`), b('🗑 لغو ثبت', `a:gu:${k}`)], [b('🔙 گروه‌ها', 'a:gr')]] };
}

async function vRules(env) {
  return { text: rulesText(await getSettings(env)), kb: [[b('🛡 فیلترها', 'a:flt'), b('⚙️ محدودیت‌ها', 'a:lim')], HOME] };
}

// ---- user card
export async function vUser(env, id, note) {
  const rec = await getUser(env, id);
  if (!rec) return { text: 'کاربری با این آیدی توی کمپ نیست.', kb: [[b('🔍 جستجوی دیگر', 'a:u')], HOME] };
  const S = await getSettings(env), L = labelsOf(S), tiers = tiersOf(S);
  const where = rec.st === 'assigned' ? L[rec.tier] : 'هفته‌ی آزمایشی';
  const ins = Object.keys(rec.in || {}).filter(k => rec.in[k]).map(k => L[k]).join('، ') || '—';
  const st = rec.stats ? `\nمیانگین: ${fa((rec.stats.avg_minutes / 60).toFixed(1))} ساعت · تست: ${fa(rec.stats.tests || 0)}` : '';
  return {
    text: `${note ? note + '\n\n' : ''}👤 ${rec.name}\nآیدی: ${rec.tg}\nوضعیت: ${where}${st}\nشروع ثبت‌نام: روز ${fa(epochDay(rec.reg_at))}\nعضو: ${ins}`,
    kb: [
      ...tiers.map(t => [b(`🏅 تعیین: ${t.label}`, `a:as:${rec.tg}:${t.key}`)]),
      [b('🔗 ارسال لینک گروه', `a:ln:${rec.tg}`), b('♻️ شروع دوباره‌ی آزمایشی', `a:rt:${rec.tg}`)],
      [b('🔍 کاربر دیگر', 'a:u'), ...HOME],
    ],
  };
}

// ---------- plumbing ----------
const ik = rows => ({ inline_keyboard: rows });
export async function showHome(env, chat) {
  await env.STATE.delete(AWAIT(chat));
  const v = await vHome(env);
  return tg(env, 'sendMessage', { chat_id: chat, text: v.text, reply_markup: ik(v.kb) });
}

export async function handleAwaited(env, chat, from, text) {
  await env.STATE.delete(AWAIT(from));
  const id = parseInt(text.replace(/[۰-۹]/g, d => '۰۱۲۳۴۵۶۷۸۹'.indexOf(d)), 10);
  const v = Number.isFinite(id) ? await vUser(env, id) : { text: 'آیدی عددی معتبر نبود.', kb: [[b('🔍 دوباره', 'a:u')], HOME] };
  return tg(env, 'sendMessage', { chat_id: chat, text: v.text, reply_markup: ik(v.kb) });
}

export async function onPanelCallback(env, q) {
  const from = q.from.id, msg = q.message;
  const answer = (text) => tg(env, 'answerCallbackQuery', { callback_query_id: q.id, ...(text ? { text, show_alert: false } : {}) });
  if (!isAdmin(env, from) || !msg || msg.chat.type !== 'private') return answer('دسترسی نداری');
  const p = String(q.data || '').split(':'); // ['a', view, ...]
  let v, toast = '';
  switch (p[1]) {
    case 'home': await env.STATE.delete(AWAIT(from)); v = await vHome(env); break;
    case 'st': v = await vStats(env); break;
    case 'lim': v = await vLimits(env); break;
    case 'n': v = await vNum(env, p[2], p[3]); if (p[3]) toast = 'ذخیره شد'; break;
    case 'flt': v = await vFilters(env); break;
    case 'f': v = await vFilters(env, p[2]); toast = 'ذخیره شد'; break;
    case 'tr': v = await vTiers(env); break;
    case 't': v = await vTier(env, p[2], p[3]); if (p[3]) toast = 'ذخیره شد'; break;
    case 'gr': v = await vGroups(env); break;
    case 'g': v = await vGroup(env, p[2]); break;
    case 'gu': v = await vGroup(env, p[2], true); toast = 'لغو شد'; break;
    case 'ru': v = await vRules(env); break;
    case 'u':
      await env.STATE.put(AWAIT(from), '1', { expirationTtl: 600 });
      v = { text: '👤 آیدی عددی تلگرامِ کاربر رو بفرست.', kb: [HOME] }; break;
    case 'as': {
      const rec = await getUser(env, p[2]);
      if (!rec) { v = await vUser(env, p[2]); break; }
      await assignTier(env, rec, p[3], null);
      v = await vUser(env, p[2], '✅ تیم تعیین شد و به کاربر خبر داده شد.'); break;
    }
    case 'ln': {
      const rec = await getUser(env, p[2]);
      if (!rec) { v = await vUser(env, p[2]); break; }
      const res = await giveLink(env, rec); await putUser(env, rec);
      await dm(env, rec.tg, linkText(res));
      v = await vUser(env, p[2], res.state === 'link' || res.state === 'member' ? '✅ لینک برای کاربر فرستاده شد.' : '⚠️ ساخت لینک نشد (گروه ثبت نشده یا دسترسی ربات کمه).'); break;
    }
    case 'rt': {
      const rec = await getUser(env, p[2]);
      if (rec) { Object.assign(rec, { st: 'trial', tier: null, ta: 0, stats: null, reg_at: Date.now() }); await putUser(env, rec); }
      v = await vUser(env, p[2], '♻️ هفته‌ی آزمایشی از امروز دوباره شروع شد.'); break;
    }
    default: v = await vHome(env);
  }
  await answer(toast);
  // "message is not modified" (same view tapped twice) is harmless
  return tg(env, 'editMessageText', { chat_id: msg.chat.id, message_id: msg.message_id, text: v.text, reply_markup: ik(v.kb) });
}
