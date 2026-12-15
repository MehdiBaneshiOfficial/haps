-- یک‌بار روی دیتابیس موجود اجرا کن (phpMyAdmin) — قبل از آپلود routes.php جدید
ALTER TABLE study_days ADD COLUMN tests INT NOT NULL DEFAULT 0 AFTER minutes;
