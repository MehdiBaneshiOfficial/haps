# Haps backend (PHP 7.4+ / MySQL, cPanel)

## نصب
1. پوشه‌ی `backend` را روی هاست آپلود کن (داخل `public_html/haps`).
2. در cPanel یک دیتابیس MySQL + کاربر بساز. `config.sample.php` را کپی کن به `config.php` و پر کن.
3. باز کن: `https://mehdibaneshi.ir/haps/install.php?key=INSTALL_KEY` → نسخه‌ی PHP، افزونه‌ها و ساخت جدول‌ها را نشان می‌دهد. بعدش `install.php` را پاک کن.
4. تست: `https://mehdibaneshi.ir/haps/ping`
5. اگر قبلاً نسخه‌ی قبلی را نصب کرده بودی: `install.php?key=...&reset=1&confirm=DROP_ALL` (همه‌ی جدول‌ها را پاک و دوباره می‌سازد).

## API (همه JSON، کاربر با `Authorization: Bearer <token>`)
- `GET /ping` — ساعت سرور
- `POST /auth/login {phone,password}` → `{token,user}` (محدودیت تلاش ناموفق)
- `POST /bot/register` — push مستقیم از ربات (اختیاری؛ اگر هاست Cloudflare را بلاک کند کار نمی‌کند)
- ثبت‌نام‌ها اصولاً **pull** می‌شوند: هاست از `worker_url/pending` می‌خواند و بعد `/ack` می‌زند — با cron و همین‌طور لحظه‌ی ورودِ شماره‌ی ناشناس
- `GET /me`, `PUT /me {display_name}`
- `GET /challenges`, `GET /challenges/{id}`, `POST /challenges/{id}/join|leave`
- `GET /leaderboard?from=<epochDay>&to=<epochDay>&metric=minutes|tests` — رتبه‌بندی فردی؛ ۵۰ نفر برتر + رتبه‌ی خود کاربر (`me`). بازه را اپ تعیین می‌کند (روز/هفته/ماه شمسی، حداکثر ۴۱ روز). ارزش‌های برابر رتبه‌ی یکسان می‌گیرند. فقط نام کوچک + حرف اول فامیل نمایش داده می‌شود.
- گروه‌ها (رقابت گروهی) — `GET /groups/rank?from&to&metric` (۵۰ گروه عمومی برتر با میانگین هر عضو + گروه‌های خود کاربر) · `GET /groups/mine` · `POST /groups {name,public}` · `POST /groups/join {code}` · `GET /groups/code/{CODE}` (پیش‌نمایش لینک) · `GET /groups/{id}?from&to&metric` (رتبه‌ی اعضا) · `PUT /groups/{id} {name,public,new_code}` (مدیر) · `DELETE /groups/{id}` (مدیر) · `POST /groups/{id}/join` (فقط عمومی) · `POST /groups/{id}/leave` · `DELETE /groups/{id}/members/{uid}` (مدیر). صفحه‌ی لینک دعوت بدون ورود: `GET /g/{CODE}`.
- `POST /sync` — `{events:[{uuid,challenge_id,type:"checkin",ts_ms,tz_offset_min}], study_days:[{day,minutes}]}`
  ارسال دوباره‌ی یک uuid بی‌ضرر است. روزهای `study_days` فقط از ۳۰ روز قبل تا ۲ روز بعد پذیرفته می‌شوند. حاضری‌های دیرهنگام `unverified` علامت می‌خورند.
- ادمین (هدر `X-Admin-Key`): `GET/POST /admin/challenges`, `GET/PUT/DELETE /admin/challenges/{id}`

## قوانین چالش (`rules`)
سحرخیزی: `{"from":"04:30","to":"07:30","period":"daily","max_misses":0}`
مطالعه: `{"min_minutes":480,"period":"weekly","max_misses":3,"penalty":"suspend_until_period_end"}`
`penalty`: `none | suspend_until_period_end | remove`. روزها epoch-day هستند (مثل `dateEpochDay` اپ).

## مراحل بعد
2 پنل ادمین · 3 ورود و صفحه‌ی چالش‌ها در اپ + صف آفلاین · 4 موتور ارزیابی شبانه (cron) و رتبه‌بندی

## cron (هر ۱ دقیقه)
`php /home/<کاربر-cPanel>/public_html/haps/cron/pull.php`
اگر cron نداشتی، pull هنگام ورود هم کار می‌کند (فقط تأخیر تا اولین تلاش ورود).

## کمپ مطالعه (ربات)
- `migrate_tests.sql`: ستون `tests` به `study_days` (یک‌بار اجرا شود، قبل از آپلود `routes.php`). `POST /sync` حالا در هر `study_days` فیلد اختیاری `tests` را هم می‌پذیرد.
- cron هر ۳۰ دقیقه: `php /home/<کاربر>/public_html/haps/cron/push_stats.php` — از ربات می‌پرسد چه کسانی هفته‌ی آزمایشی را تمام کرده‌اند، میانگین مطالعه و تعداد تست را از `study_days` حساب می‌کند و به ربات برمی‌گرداند. تیم‌بندی و کار با تلگرام فقط داخل ربات است.

## گروه‌ها (نصب)
- یک‌بار `migrate_groups.sql` را در phpMyAdmin اجرا کن (نصب تازه با `schema.sql` خودش می‌سازد)، بعد فایل‌های `index.php`، `src/routes.php`، `src/groups.php`، `src/core.php` را آپلود کن.
- در `config.php` اختیاری: `'public_base_url' => 'https://mehdibaneshi.ir/haps'` (پیش‌فرض همین است؛ لینک دعوت `<این>/g/<کد>` می‌شود).


## مدیریت بانک درس‌ها

مسیر پنل وب /admin/curriculum است. در منوی /admin ربات، گزینهٔ «بانک درس‌ها و سرفصل‌ها» همین صفحه را باز می‌کند. رمز پنل وب مستقل از شناسه‌های ادمین ربات و کلید API است.

فایل‌های جدید backend را روی هاست آپلود کنید. هش رمز را با متغیر محیطی HAPS_CURRICULUM_ADMIN_PASSWORD_HASH یا با فایل خصوصی src/curriculum-password.local.php روی هاست تنظیم کنید. این فایل فقط باید هش را برگرداند و به Git اضافه نشود. در نصب Apache، فایل .htaccess داخل src را همراه فایل‌ها نگه دارید.

داده‌های منتشرشده به‌صورت پیش‌فرض در src/curriculum-published.local.json ذخیره می‌شوند. در صورت نیاز HAPS_CURRICULUM_DATA_DIR را روی یک پوشهٔ خصوصی، خارج از ریشهٔ وب و قابل نوشتن برای PHP، بگذارید. فایل منتشرشده را هنگام به‌روزرسانی کد حفظ کنید. نیازی به مهاجرت MySQL نیست. نسخهٔ اولیه از src/curriculum-seed.json خوانده می‌شود و اپ آخرین نسخهٔ دریافتی را برای استفادهٔ آفلاین نگه می‌دارد.