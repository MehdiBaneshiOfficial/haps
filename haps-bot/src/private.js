import { BTN, HELP_TEXT, fa } from './config.js';
import { say, mainMenu, isAdmin } from './tg.js';
import { getUser, putUser } from './store.js';
import { getSettings, labelsOf, rulesText } from './settings.js';
import { giveLink, linkText, trialInfo, groupFor } from './camp.js';
import { startRegistration, registrationStep, hasState, clearState } from './register.js';
import { showHome, adminAwaiting, handleAwaited } from './panel.js';

async function statusText(env, rec) {
  const S = await getSettings(env), g = labelsOf(S)[groupFor(rec)];
  if (rec.st === 'trial') {
    const t = trialInfo(rec, S.trialDays);
    const body = t.due
      ? 'هفته‌ی آزمایشی‌ت تموم شده؛ به‌زودی تیمت اعلام میشه ⏳'
      : `هفته‌ی آزمایشی: ${fa(t.daysLeft)} روز باقی مونده\nمطالعه و تست‌هات رو توی اپ ثبت کن تا تیمت مشخص بشه.`;
    return `📊 وضعیت تو\n\nگروه فعلی: ${g}\n${body}`;
  }
  const s = rec.stats;
  const lines = s ? `\nمیانگین هفته‌ی آزمایشی: ${fa((s.avg_minutes / 60).toFixed(1))} ساعت در روز\nتعداد تست: ${fa(s.tests || 0)}` : '';
  return `📊 وضعیت تو\n\nتیم: ${g}${lines}`;
}

async function sendLink(env, chat, rec) {
  const res = await giveLink(env, rec);
  await putUser(env, rec);
  return say(env, chat, linkText(res), mainMenu());
}

export async function handlePrivate(env, msg) {
  const chat = msg.chat.id, from = msg.from.id, text = (msg.text || '').trim();
  const cmd = text.startsWith('/') ? text.split(/[\s@]/)[0].toLowerCase() : '';

  if (cmd === '/admin' && isAdmin(env, from)) return showHome(env, chat);
  if (cmd === '/register') return startRegistration(env, chat, from);
  if (cmd === '/cancel') { await clearState(env, from); return say(env, chat, 'لغو شد.', mainMenu()); }
  if (cmd === '/start') {
    const rec = await getUser(env, from);
    if (!rec) return startRegistration(env, chat, from);
    await clearState(env, from);
    if (text.split(/\s+/)[1] === 'club') return sendLink(env, chat, rec);
    return say(env, chat, `سلام ${rec.name}! 👋\nاز منوی پایین استفاده کن. (برای تعیین رمز جدید: /register)`, mainMenu());
  }

  if (isAdmin(env, from) && !cmd && await adminAwaiting(env, from)) return handleAwaited(env, chat, from, text);

  const s = await hasState(env, from);
  if (s) return registrationStep(env, msg, s);

  const rec = await getUser(env, from);
  if (!rec) return say(env, chat, 'برای ثبت‌نام /start رو بزن.');

  if (text === BTN.status || cmd === '/status') return say(env, chat, await statusText(env, rec), mainMenu());
  if (text === BTN.link || cmd === '/link') return sendLink(env, chat, rec);
  if (text === BTN.rules || cmd === '/rules') return say(env, chat, rulesText(await getSettings(env)), mainMenu());
  if (text === BTN.help || cmd === '/help' || cmd === '/menu') return say(env, chat, HELP_TEXT, mainMenu());
  return say(env, chat, 'از دکمه‌های منوی پایین استفاده کن 👇', mainMenu());
}
