import { GRADES, FIELDS, PBKDF2_ITER } from './config.js';
import { say, keyboard, mainMenu, faDigits, hex, tg } from './tg.js';
import { getUser, putUser } from './store.js';
import { giveLink, linkText } from './camp.js';

async function hashPassword(pw) {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(pw), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: PBKDF2_ITER }, key, 256);
  return `pbkdf2$${PBKDF2_ITER}$${hex(salt)}$${hex(bits)}`;
}

// Push is a bonus: it only works if the host lets Cloudflare in. Only a JSON verdict from our own backend
// counts; a firewall page or timeout just means "queue it, the host will pull it".
async function pushToHost(env, reg) {
  try {
    const r = await fetch(`${env.HOST_URL}/bot/register`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'x-bot-key': env.BOT_KEY, 'user-agent': 'Mozilla/5.0 (compatible; HapsBot/1.0)' },
      body: JSON.stringify(reg),
    });
    if (r.ok && (r.headers.get('content-type') || '').includes('json') && (await r.json()).ok === true) return 'ok';
    const t = await r.text();
    console.log('push blocked/failed', r.status, t.replace(/\s+/g, ' ').slice(0, 200));
    if ((r.headers.get('content-type') || '').includes('json') && (r.status === 409 || r.status === 422)) return 'rejected:' + t.slice(0, 80);
    return 'retry';
  } catch (e) { console.log('push error', e && e.message); return 'retry'; }
}

const getState = async (env, id) => JSON.parse((await env.STATE.get('s:' + id)) || 'null');
const setState = (env, id, s) => env.STATE.put('s:' + id, JSON.stringify(s), { expirationTtl: 3600 });
export const hasState = getState;
export const clearState = (env, id) => env.STATE.delete('s:' + id);

export async function startRegistration(env, chat, from) {
  await setState(env, from, { step: 'name' });
  return say(env, chat, 'سلام! به هاپس خوش اومدی 👋\nبرای ثبت‌نام، اسم و فامیلت رو بفرست:');
}

export async function registrationStep(env, msg, s) {
  const chat = msg.chat.id, from = msg.from.id, text = (msg.text || '').trim();
  switch (s.step) {
    case 'name':
      if (text.length < 2 || text.length > 60) return say(env, chat, 'اسم معتبر بفرست (۲ تا ۶۰ حرف).');
      s.name = text; s.step = 'grade'; await setState(env, from, s);
      return say(env, chat, 'پایه‌ی تحصیلیت؟', keyboard([GRADES.slice(0, 2), GRADES.slice(2)]));
    case 'grade':
      if (!text || text.length > 40) return say(env, chat, 'پایه‌ات رو بفرست.');
      s.grade = text; s.step = 'field'; await setState(env, from, s);
      return say(env, chat, 'رشته‌ات؟', keyboard([FIELDS.slice(0, 3), FIELDS.slice(3)]));
    case 'field':
      if (!text || text.length > 40) return say(env, chat, 'رشته‌ات رو بفرست.');
      s.field = text; s.step = 'age'; await setState(env, from, s);
      return say(env, chat, 'سنت؟ (فقط عدد)');
    case 'age': {
      const a = parseInt(faDigits(text), 10);
      if (!(a >= 8 && a <= 80)) return say(env, chat, 'سن رو به‌صورت عدد بفرست، مثلاً 17');
      s.age = a; s.step = 'phone'; await setState(env, from, s);
      return say(env, chat, 'حالا شماره‌ات رو با دکمه‌ی زیر به اشتراک بذار (دستی نوشتن قبول نیست):',
        keyboard([[{ text: '📱 اشتراک‌گذاری شماره', request_contact: true }]]));
    }
    case 'phone': {
      const c = msg.contact;
      if (!c) return say(env, chat, 'لطفاً فقط با دکمه‌ی «اشتراک‌گذاری شماره» بفرست.');
      if (c.user_id !== from) return say(env, chat, 'این شماره مال اکانت خودت نیست. شماره‌ی خودت رو بفرست.');
      s.phone = c.phone_number; s.step = 'password'; await setState(env, from, s);
      return say(env, chat, 'آخرین قدم: یک رمز برای ورود به اپ تعیین کن (حداقل ۶ کاراکتر).\nپیام رمزت بلافاصله پاک میشه.');
    }
    case 'password': {
      await tg(env, 'deleteMessage', { chat_id: chat, message_id: msg.message_id });
      if (text.length < 6 || text.length > 64) return say(env, chat, 'رمز باید بین ۶ تا ۶۴ کاراکتر باشه. دوباره بفرست.');
      const reg = { telegram_id: from, phone: s.phone, name: s.name, grade: s.grade, field: s.field, age: s.age, password_hash: await hashPassword(text) };
      await clearState(env, from);
      const res = await pushToHost(env, reg);
      if (res !== 'ok' && res !== 'retry') {
        return say(env, chat, '⚠️ ثبت‌نام قبول نشد. اگه این شماره قبلاً با اکانت تلگرام دیگه‌ای ثبت شده، به پشتیبانی بگو.');
      }
      if (res === 'retry') {
        await env.STATE.put('p:' + from, JSON.stringify(reg), { expirationTtl: 7 * 86400 });
        return say(env, chat, 'درخواست ثبت شد و منتظر تأیید سروره. بعد از تأیید، پیام ورود رو می‌فرستم.');
      }
      await env.STATE.delete('p:' + from);
      return finishRegistration(env, chat, from, s);
    }
  }
}

// A repeat registration (new password) keeps the trial start and the tier.
async function finishRegistration(env, chat, from, s) {
  let rec = await getUser(env, from);
  if (!rec) rec = { tg: from, name: s.name, reg_at: Date.now(), st: 'trial', tier: null, in: {}, link: null };
  else rec.name = s.name;
  const link = await giveLink(env, rec);
  await putUser(env, rec);
  const first = rec.st === 'trial'
    ? '\n\nیک هفته‌ی آزمایشی داری: مطالعه‌ات رو توی اپ ثبت کن؛ بعدش بر اساس میانگین ساعت مطالعه و تعداد تست‌هات توی تیم خودت قرار می‌گیری.'
    : '';
  return say(env, chat, `✅ ثبت‌نام انجام شد.\nحالا با شماره‌ات و همین رمز وارد اپ هاپس شو.\n\n${linkText(link)}${first}`, mainMenu());
}

export async function confirmRegistration(env, pending, accepted) {
  const id = pending.telegram_id;
  if (accepted) return finishRegistration(env, id, id, pending);
  return say(env, id, 'ثبت‌نام تأیید نشد. اگر شماره قبلاً به حساب دیگری وصل شده، با پشتیبانی تماس بگیر.');
}
