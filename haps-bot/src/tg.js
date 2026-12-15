export const tg = (env, method, body) =>
  fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/${method}`, {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify(body),
  }).then(r => r.json()).catch(() => ({ ok: false }));

export const say = (env, chat, text, markup, extra = {}) =>
  tg(env, 'sendMessage', { chat_id: chat, text, reply_markup: markup || { remove_keyboard: true }, ...extra });

// DM without touching the user's current keyboard
export const dm = (env, chat, text, extra = {}) => tg(env, 'sendMessage', { chat_id: chat, text, ...extra });

export const keyboard = (rows) => ({
  keyboard: rows.map(r => r.map(t => (typeof t === 'string' ? { text: t } : t))),
  resize_keyboard: true, one_time_keyboard: true,
});

import { BTN } from './config.js';
export const mainMenu = () => ({
  keyboard: [[{ text: BTN.status }, { text: BTN.link }], [{ text: BTN.help }, { text: BTN.rules }]],
  resize_keyboard: true,
});

export const faDigits = s => String(s).replace(/[۰-۹]/g, d => '۰۱۲۳۴۵۶۷۸۹'.indexOf(d)).replace(/[٠-٩]/g, d => '٠١٢٣٤٥٦٧٨٩'.indexOf(d));
export const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
export const isAdmin = (env, id) => String(env.ADMIN_IDS || '').split(',').map(s => s.trim()).filter(Boolean).includes(String(id));
export const json = (o, st = 200) => new Response(JSON.stringify(o), { status: st, headers: { 'content-type': 'application/json' } });
