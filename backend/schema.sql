CREATE TABLE IF NOT EXISTS users (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  telegram_id BIGINT NOT NULL UNIQUE,
  phone CHAR(11) NOT NULL UNIQUE,            -- 09xxxxxxxxx
  full_name VARCHAR(100) NOT NULL,
  grade VARCHAR(40) NOT NULL DEFAULT '',
  field VARCHAR(40) NOT NULL DEFAULT '',
  age TINYINT UNSIGNED NULL,
  password_hash VARCHAR(255) NOT NULL,
  display_name VARCHAR(100) NULL,
  created_at DATETIME NOT NULL,
  last_seen_at DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ranking_presence (
  user_id INT UNSIGNED NOT NULL PRIMARY KEY,
  activity VARCHAR(8) NOT NULL,
  seen_at BIGINT NOT NULL,
  started_at BIGINT NOT NULL DEFAULT 0,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS login_attempts (
  phone CHAR(11) NOT NULL, ip VARCHAR(45) NOT NULL, at DATETIME NOT NULL,
  KEY (phone), KEY (ip), KEY (at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS api_tokens (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  user_id INT UNSIGNED NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  created_at DATETIME NOT NULL,
  expires_at DATETIME NOT NULL,
  KEY (user_id),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- rules is JSON text, see README "Challenge rules". type: checkin | study
CREATE TABLE IF NOT EXISTS challenges (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  description TEXT NULL,
  type VARCHAR(20) NOT NULL,
  rules TEXT NOT NULL,
  start_day INT NOT NULL,          -- epoch day (same as the app's dateEpochDay)
  end_day INT NOT NULL,            -- inclusive
  status VARCHAR(12) NOT NULL DEFAULT 'draft',   -- draft | active | closed
  created_at DATETIME NOT NULL,
  KEY (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS challenge_members (
  challenge_id INT UNSIGNED NOT NULL,
  user_id INT UNSIGNED NOT NULL,
  status VARCHAR(12) NOT NULL DEFAULT 'active',  -- active | suspended | left
  suspended_until_day INT NULL,
  strikes INT NOT NULL DEFAULT 0,
  joined_at DATETIME NOT NULL,
  PRIMARY KEY (challenge_id, user_id),
  KEY (user_id),
  FOREIGN KEY (challenge_id) REFERENCES challenges(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Offline-first events. client_uuid makes re-sending harmless.
CREATE TABLE IF NOT EXISTS events (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  client_uuid CHAR(36) NOT NULL UNIQUE,
  user_id INT UNSIGNED NOT NULL,
  challenge_id INT UNSIGNED NOT NULL,
  type VARCHAR(20) NOT NULL,
  client_ts BIGINT NOT NULL,        -- phone clock, epoch ms
  tz_offset_min INT NOT NULL DEFAULT 0,
  local_day INT NOT NULL,           -- epoch day in the user's local time
  in_window TINYINT(1) NOT NULL DEFAULT 0,
  unverified TINYINT(1) NOT NULL DEFAULT 0,  -- synced long after it happened (phone clock trusted)
  received_at DATETIME NOT NULL,
  KEY (challenge_id, local_day),
  KEY (user_id, local_day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Latest known study total per user per day (app sends its own total, last write wins)
CREATE TABLE IF NOT EXISTS study_days (
  user_id INT UNSIGNED NOT NULL,
  day INT NOT NULL,
  minutes INT NOT NULL,
  goal_days TINYINT NOT NULL DEFAULT 0,
  tests INT NOT NULL DEFAULT 0,      -- tests solved that day (app sends it; used for the camp tiers)
  updated_at DATETIME NOT NULL,
  PRIMARY KEY (user_id, day),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Cloud backup of the app's own data (subjects, plans, study log, exams). One row per user.
-- data is opaque to the server (gzip + base64 JSON made by the app). rev grows by 1 on every upload.
CREATE TABLE IF NOT EXISTS user_backups (
  user_id INT UNSIGNED NOT NULL PRIMARY KEY,
  rev INT UNSIGNED NOT NULL DEFAULT 0,
  device VARCHAR(64) NOT NULL DEFAULT '',
  data LONGTEXT NOT NULL,
  size INT UNSIGNED NOT NULL DEFAULT 0,
  updated_ms BIGINT NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Study groups (the in-app group competition). Private groups are joined only by code / link and never listed in the public ranking.
CREATE TABLE IF NOT EXISTS study_groups (
  id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(40) NOT NULL,
  code CHAR(8) NOT NULL UNIQUE,               -- invite code (A-Z 2-9 without look-alikes); the owner can regenerate it
  is_public TINYINT(1) NOT NULL DEFAULT 1,
  owner_id INT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL,
  KEY (is_public),
  FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS study_group_members (
  group_id INT UNSIGNED NOT NULL,
  user_id INT UNSIGNED NOT NULL,
  seen_studying BIGINT NOT NULL DEFAULT 0,
  presence_started_at BIGINT NOT NULL DEFAULT 0,
  joined_at DATETIME NOT NULL,
  PRIMARY KEY (group_id, user_id),
  KEY (user_id),
  FOREIGN KEY (group_id) REFERENCES study_groups(id) ON DELETE CASCADE,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
