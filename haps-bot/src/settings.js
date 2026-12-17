import { fa, GROUP_KEYS } from './config.js';

// مقدارهای پیش‌فرض؛ هر چیزی که ادمین از پنل عوض کند در KV (cfg:settings) می‌ماند.
export const DEFAULTS = {
  perDay: 40, perMinute: 6, strikesToMute: 3, muteMinutes: 60,
  inviteHours: 48, defaultGraceDays: 3, trialDays: 7,
  blockLinks: true, blockForwards: true, blockMedia: true, cleanService: true,
  tiers: { t10: 10, t8: 8, t6: 6, t4: 4 },
};
export const NUM_META = {
  perDay: { label: 'سقف پیام روزانه‌ی هر نفر', unit: 'پیام', min: 0, max: 500, steps: [1, 10], note: '۰ = بدون سقف' },
  perMinute: { label: 'ضدفلود: حداکثر پیام در دقیقه', unit: 'پیام', min: 2, max: 30, steps: [1] },
  strikesToMute: { label: 'تعداد تذکر تا سکوت', unit: 'تذکر', min: 1, max: 10, steps: [1] },
  muteMinutes: { label: 'مدت سکوت', unit: 'دقیقه', min: 5, max: 1440, steps: [5, 30] },
  inviteHours: { label: 'اعتبار لینک دعوت', unit: 'ساعت', min: 1, max: 168, steps: [1, 12] },
  defaultGraceDays: { label: 'مهلت ماندن در گروه اصلی بعد از تعیین تیم', unit: 'روز', min: 0, max: 14, steps: [1] },
  trialDays: { label: 'طول هفته‌ی آزمایشی', unit: 'روز', min: 1, max: 30, steps: [1], note: 'برای کسانی که هنوز تیم نگرفته‌اند هم اعمال میشه' },
};
export const FLAG_META = {
  blockLinks: 'حذف لینک و تبلیغ',
  blockForwards: 'حذف فوروارد از کانال/گروه',
  blockMedia: 'حذف گیف، نظرسنجی، مخاطب، لوکیشن',
  cleanService: 'پاک‌کردن پیام‌های ورود و خروج',
};
export const TIER_KEYS = ['t10', 't8', 't6', 't4'];

let cache = { at: 0, v: null };
const merge = (raw) => ({ ...DEFAULTS, ...raw, tiers: { ...DEFAULTS.tiers, ...(raw.tiers || {}) } });
export async function getSettings(env) {
  if (cache.v && Date.now() - cache.at < 30000) return cache.v;
  const raw = JSON.parse((await env.STATE.get('cfg:settings')) || '{}');
  cache = { at: Date.now(), v: merge(raw) };
  return cache.v;
}
/** fn gets the stored overrides object and edits it in place */
export async function patchSettings(env, fn) {
  const raw = JSON.parse((await env.STATE.get('cfg:settings')) || '{}');
  raw.tiers = raw.tiers || {};
  fn(raw);
  await env.STATE.put('cfg:settings', JSON.stringify(raw));
  cache = { at: Date.now(), v: merge(raw) };
  return cache.v;
}

const leagueNames = { t0: 'سهراب', t4: 'لیگ سرخ', t6: 'شاهین', t8: 'مهر', t10: 'سیمرغ' };
export const tiersOf = (S) => [
  ...TIER_KEYS.map(k => ({ key: k, min: S.tiers[k], label: `تیم +${fa(S.tiers[k])} ساعت · ${leagueNames[k]}` })),
  { key: 't0', min: 0, label: `تیم زیر ${fa(S.tiers.t4)} ساعت · ${leagueNames.t0}` },
];
export const labelsOf = (S) => ({ default: 'گروه اصلی (هفته‌ی آزمایشی)', ...Object.fromEntries(tiersOf(S).map(t => [t.key, t.label])) });

// Rules text is built from the live settings, so it always matches what the bot enforces.
export function rulesText(S) {
  const banned = [];
  if (S.blockLinks) banned.push('لینک و تبلیغ');
  if (S.blockForwards) banned.push('فوروارد از کانال/گروه');
  if (S.blockMedia) banned.push('گیف، نظرسنجی، مخاطب و لوکیشن');
  const rules = [];
  if (S.perDay > 0) rules.push(`هر نفر روزی حداکثر ${fa(S.perDay)} پیام در هر گروه داره. بعدش پیام‌ها حذف میشن، فردا دوباره از اول.`);
  rules.push(`بیشتر از ${fa(S.perMinute)} پیام در یک دقیقه = فلود؛ حذف میشه.`);
  if (banned.length) rules.push(`این‌ها ممنوعه: ${banned.join('، ')}.`);
  rules.push(`هر پیام حذف‌شده یک تذکره؛ با ${fa(S.strikesToMute)} تذکر، ${fa(S.muteMinutes)} دقیقه سکوت میشی.`);
  rules.push('فقط اعضای ثبت‌نام‌شده‌ی کمپ می‌تونن توی گروه بمونن.');
  return `📜 قوانین گروه‌های کمپ مطالعه هاپس

گروه‌ها فقط برای سه کار هستن:
• کل‌کل دوستانه 😄
• انگیزه دادن به همدیگه 💪
• رفع اشکال درسی 📚

برای اینکه گروه شلوغ و بی‌حاصل نشه:
${rules.map((r, i) => `${fa(i + 1)}) ${r}`).join('\n')}

سؤال درسی داری؟ عکس سؤال رو بفرست و بنویس کجاش گیر کردی. پیام‌ها کوتاه، مفید و بدون حاشیه 🙏`;
}
export { GROUP_KEYS };
