# haps-bot (Cloudflare Worker)
ثبت‌نام: /start → نام → پایه → رشته → سن → اشتراک شماره (فقط دکمه، و باید شماره‌ی خود اکانت باشد) → رمز.
رمز در همان Worker هش می‌شود (PBKDF2) و هیچ‌جا به‌صورت خام ذخیره نمی‌شود؛ ثبت‌نام در KV می‌ماند و هاست (cron یا هنگام ورود) آن را از `/pending` می‌خواند و با `/ack` پاک می‌کند، چون Worker به هاست نمی‌رسد ولی هاست به Worker می‌رسد. یک push مستقیم هم اول امتحان می‌شود (بی‌ضرر).

## راه‌اندازی
1. `npm i -g wrangler` و `wrangler login`
2. `wrangler kv namespace create STATE` → id را در `wrangler.toml` بگذار
3. `wrangler secret put BOT_TOKEN` · `wrangler secret put WEBHOOK_SECRET` (یک رشته‌ی تصادفی) · `wrangler secret put BOT_KEY` (همان `bot_key` در config.php هاست)
4. `wrangler deploy`
5. وب‌هوک: `https://api.telegram.org/bot<TOKEN>/setWebhook?url=https://haps-bot.<ساب‌دامین‌ات>.workers.dev&secret_token=<WEBHOOK_SECRET>`

`BOT_KEY` همان کلید `bot_key` در config.php است و برای `/pending` و `/ack` هم لازم است. بعد از تغییر کد دوباره `wrangler deploy` بزن.
