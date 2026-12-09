// Haps registration bot (Cloudflare Worker).
// Secrets: BOT_TOKEN, WEBHOOK_SECRET, BOT_KEY (same as config.php 'bot_key').
const GRADES = ['دهم', 'یازدهم', 'دوازدهم', 'فارغ‌التحصیل'];
const FIELDS = ['ریاضی', 'تجربی', 'انسانی', 'هنر', 'زبان'];
const PBKDF2_ITER = 100000; // Workers' maximum

const tg = (env, method, body) =>
  fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/${method}`, {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body),
  }).then(r => r.json()).catch(() => ({}));
const say = (env, chat, text, markup) =>
  tg(env, 'sendMessage', { chat_id: chat, text, reply_markup: markup || { remove_keyboard: true } });
const keyboard = (rows) => ({ keyboard: rows.map(r => r.map(t => (typeof t === 'string' ? { text: t } : t))), resize_keyboard: true, one_time_keyboard: true });

const faDigits = s => String(s).replace(/[۰-۹]/g, d => '۰۱۲۳۴۵۶۷۸۹'.indexOf(d)).replace(/[٠-٩]/g, d => '٠١٢٣٤٥٦٧٨٩'.indexOf(d));
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');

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
    if (r.ok) return 'ok';
    const t = await r.text();
    console.log('push blocked/failed', r.status, t.replace(/\s+/g, ' ').slice(0, 200));
    if ((r.headers.get('content-type') || '').includes('json') && (r.status === 409 || r.status === 422)) return 'rejected:' + t.slice(0, 80);
    return 'retry';
  } catch (e) { console.log('push error', e && e.message); return 'retry'; }
}

const getState = async (env, id) => JSON.parse((await env.STATE.get('s:' + id)) || 'null');
const setState = (env, id, s) => env.STATE.put('s:' + id, JSON.stringify(s), { expirationTtl: 3600 });

async function handle(env, msg) {
  const chat = msg.chat.id, from = msg.from.id, text = (msg.text || '').trim();
  if (msg.chat.type !== 'private') return;

  if (text === '/start' || text === '/register') {
    await setState(env, from, { step: 'name' });
    return say(env, chat, 'سلام! به هاپس خوش اومدی 👋\nبرای ثبت‌نام، اسم و فامیلت رو بفرست:');
  }
  const s = await getState(env, from);
  if (!s) return say(env, chat, 'برای ثبت‌نام یا تعیین رمز جدید /start رو بزن.');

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
      await env.STATE.delete('s:' + from);
      const res = await pushToHost(env, reg);
      if (res === 'ok') return say(env, chat, '✅ ثبت‌نام انجام شد.\nحالا با شماره‌ات و همین رمز وارد اپ هاپس شو.');
      if (res === 'retry') {
        await env.STATE.put('p:' + from, JSON.stringify(reg), { expirationTtl: 7 * 86400 });
        return say(env, chat, '✅ ثبت‌نام انجام شد.\nاگه اپ هنوز شماره‌ات رو نشناخت، یک دقیقه صبر کن و دوباره وارد شو.');
      }
      return say(env, chat, '⚠️ ثبت‌نام قبول نشد. اگه این شماره قبلاً با اکانت تلگرام دیگه‌ای ثبت شده، به پشتیبانی بگو.');
    }
  }
}

const json = (o, st = 200) => new Response(JSON.stringify(o), { status: st, headers: { 'content-type': 'application/json' } });

export default {
  async fetch(req, env, ctx) {
    const url = new URL(req.url);
    // ---- called by the host (pull). Auth: X-Bot-Key
    if (url.pathname === '/pending' || url.pathname === '/ack') {
      if (req.headers.get('x-bot-key') !== env.BOT_KEY) return json({ error: 'forbidden' }, 403);
      if (url.pathname === '/pending' && req.method === 'GET') {
        const list = await env.STATE.list({ prefix: 'p:', limit: 50 });
        const items = [];
        for (const k of list.keys) { const v = JSON.parse((await env.STATE.get(k.name)) || 'null'); if (v) items.push(v); }
        return json({ items });
      }
      if (url.pathname === '/ack' && req.method === 'POST') {
        const b = await req.json().catch(() => ({}));
        for (const it of (b.items || []).slice(0, 100)) {          // delete only if unchanged since we handed it out
          const cur = JSON.parse((await env.STATE.get('p:' + it.telegram_id)) || 'null');
          if (cur && cur.password_hash === it.password_hash) await env.STATE.delete('p:' + it.telegram_id);
        }
        return json({ ok: true });
      }
      return json({ error: 'bad_method' }, 405);
    }
    // ---- Telegram webhook
    if (req.method !== 'POST') return new Response('haps-bot');
    if (req.headers.get('x-telegram-bot-api-secret-token') !== env.WEBHOOK_SECRET) return new Response('no', { status: 403 });
    const upd = await req.json().catch(() => ({}));
    if (upd.message) ctx.waitUntil(handle(env, upd.message).catch(e => console.log('err', e && e.message)));
    return new Response('ok');
  },
};
