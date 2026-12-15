export const GRADES = ['دهم', 'یازدهم', 'دوازدهم', 'فارغ‌التحصیل'];
export const FIELDS = ['ریاضی', 'تجربی', 'انسانی', 'هنر', 'زبان'];
export const PBKDF2_ITER = 100000; // Workers' maximum
export const GROUP_KEYS = ['default', 't10', 't8', 't6', 't4', 't0'];
// ثابت‌های فنی (تنظیمات قابل‌تغییر از پنل ادمین در settings.js هستند)
export const LIMITS = {
  linkReuseSeconds: 120, // اگر لینک تازه‌ساخته هست، همان را دوباره بده
  maxAssignPerCall: 8,   // محدودیت subrequest در Worker
};
export const TZ_OFFSET_MIN = 210;     // Asia/Tehran (+03:30، بدون ساعت تابستانی)

export const BTN = { status: '📊 وضعیت من', link: '🔗 لینک گروه من', help: '📖 راهنما', rules: '📜 قوانین' };

export const HELP_TEXT = `📖 راهنمای ربات هاپس

مسیر کمپ:
۱) ثبت‌نام و ورود به «گروه اصلی»
۲) یک هفته مطالعه‌ات رو توی اپ ثبت کن (هفته‌ی آزمایشی)
۳) بعد از هفته، با توجه به میانگین ساعت مطالعه و تعداد تست‌هات، توی تیم خودت قرار می‌گیری و لینک گروه اختصاصی‌ت اینجا میاد

دکمه‌ها:
${BTN.status} ← تیم، روزهای باقی‌مانده‌ی هفته‌ی آزمایشی و آمار
${BTN.link} ← لینک یک‌بارمصرف ورود به گروهت (اگه گم شد یا کار نکرد)
${BTN.rules} ← قوانین گروه‌ها

دستورها: /start · /register (تعیین رمز جدید) · /status · /link · /rules · /help · /cancel`;

// ---- tiny helpers shared by copy text
export function fa(n) { return String(n).replace(/\d/g, d => '۰۱۲۳۴۵۶۷۸۹'[d]); }
