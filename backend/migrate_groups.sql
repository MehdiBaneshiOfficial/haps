-- یک‌بار روی دیتابیس موجود اجرا کن (phpMyAdmin) — قبل از آپلود فایل‌های جدید بک‌اند
CREATE TABLE IF NOT EXISTS study_groups (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(40) NOT NULL,
  code CHAR(8) NOT NULL UNIQUE,
  is_public TINYINT(1) NOT NULL DEFAULT 1,
  owner_id INT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL,
  KEY (is_public),
  FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS study_group_members (
  group_id INT UNSIGNED NOT NULL,
  user_id INT UNSIGNED NOT NULL,
  joined_at DATETIME NOT NULL,
  PRIMARY KEY (group_id, user_id),
  KEY (user_id),
  FOREIGN KEY (group_id) REFERENCES study_groups(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
