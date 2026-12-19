<?php
function route($m, $p) {
    // ---- public
    if ($m === 'GET' && $p === '/ping') out(['ok' => true, 'server_time_ms' => (int)(microtime(true) * 1000), 'bot_url' => cfg('bot_username') ? 'https://t.me/' . cfg('bot_username') : '']);
    if ($m === 'POST' && $p === '/bot/register') { require_bot(); return bot_register(body()); }
    if ($m === 'POST' && $p === '/auth/login') return login(body());
    if ($m === 'GET' && preg_match('#^/g/([A-Za-z0-9]{8})$#', $p, $gm)) group_invite_page(strtoupper($gm[1]));   // invite link landing page
    // ---- admin
    if (strpos($p, '/admin/') === 0) { require_admin(); return admin_route($m, $p); }
    // ---- user
    $u = auth_user();
    if ($m === 'GET' && $p === '/club/status') {
        header('Cache-Control: private, no-store');
        if (!cfg('worker_url')) fail(503, 'club_unavailable');
        [$body, $status] = worker_call('POST', '/club-status', ['telegram_id' => (int)$u['telegram_id']], true);
        $club = $body ? json_decode($body, true) : null;
        if ($status !== 200 || !is_array($club)) fail(503, 'club_unavailable');
        out(['state' => $club['state'] ?? 'unlinked', 'name' => $club['name'] ?? '',
            'available' => !empty($club['available'])]);
    }
    if ($m === 'GET' && $p === '/me') out(public_user($u));
    if ($m === 'PUT' && $p === '/me') {
        $n = trim((string)(body()['display_name'] ?? ''));
        db()->prepare('UPDATE users SET display_name = ? WHERE id = ?')->execute([$n === '' ? null : mb_substr($n, 0, 100), $u['id']]);
        out(['ok' => true]);
    }
    if ($m === 'GET' && $p === '/challenges') {
        $st = db()->prepare("SELECT c.*, (SELECT COUNT(*) FROM challenge_members x WHERE x.challenge_id=c.id AND x.status<>'left') AS members,
            (SELECT status FROM challenge_members y WHERE y.challenge_id=c.id AND y.user_id=?) AS my_status
            FROM challenges c WHERE c.status IN ('active','closed') ORDER BY c.status, c.start_day DESC");
        $st->execute([$u['id']]);
        out(array_map('challenge_json', $st->fetchAll()));
    }
    if (preg_match('#^/challenges/(\d+)$#', $p, $r) && $m === 'GET') {
        out(challenge_detail((int)$r[1], $u['id']));
    }
    if (preg_match('#^/challenges/(\d+)/(join|leave)$#', $p, $r) && $m === 'POST') {
        $c = get_challenge((int)$r[1]);
        if ($r[2] === 'join') {
            if ($c['status'] !== 'active') fail(409, 'challenge_not_active');
            db()->prepare("INSERT INTO challenge_members (challenge_id,user_id,status,joined_at) VALUES (?,?, 'active', ?)
                ON DUPLICATE KEY UPDATE status = IF(status='left','active',status)")->execute([$c['id'], $u['id'], now_utc()]);
        } else {
            db()->prepare("UPDATE challenge_members SET status='left' WHERE challenge_id=? AND user_id=?")->execute([$c['id'], $u['id']]);
        }
        out(['ok' => true]);
    }
    if ($m === 'POST' && $p === '/sync') return sync($u);
    if ($m === 'GET' && $p === '/leaderboard') return leaderboard($u);
    if ($m === 'POST' && $p === '/leaderboard/presence') {
        $b = body();
        $state = $b['activity'] ?? 'off';
        $started = $state === 'study' ? ranking_started_at($b) : 0;
        if (in_array($state, ['study', 'rest'], true)) {
            db()->prepare('INSERT INTO ranking_presence (user_id, activity, seen_at, started_at) VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE activity=VALUES(activity), seen_at=VALUES(seen_at), started_at=VALUES(started_at)')
                ->execute([$u['id'], $state, time(), $started]);
        } else {
            db()->prepare('DELETE FROM ranking_presence WHERE user_id = ?')->execute([$u['id']]);
        }
        out(['ok' => true]);
    }
    if (strpos($p, '/groups') === 0) return groups_route($m, $p, $u);
    if ($p === '/backup' || $p === '/backup/meta') header('Cache-Control: private, no-store');
    if ($p === '/backup/meta' && $m === 'GET') out(backup_meta($u['id']));
    if ($p === '/backup' && $m === 'GET') {
        $st = db()->prepare('SELECT rev, device, data, updated_ms FROM user_backups WHERE user_id = ?'); $st->execute([$u['id']]);
        $r = $st->fetch();
        if (!$r) fail(404, 'no_backup');
        out(['rev' => (int)$r['rev'], 'device' => $r['device'], 'updated_ms' => (int)$r['updated_ms'], 'data' => $r['data']]);
    }
    if ($p === '/backup' && $m === 'PUT') return put_backup($u['id'], body());
    fail(404, 'not_found');
}

function get_challenge($id) {
    $st = db()->prepare('SELECT * FROM challenges WHERE id = ?'); $st->execute([$id]);
    $c = $st->fetch();
    if (!$c) fail(404, 'no_such_challenge');
    return $c;
}
function challenge_json($c) {
    return [
        'id' => (int)$c['id'], 'title' => $c['title'], 'description' => $c['description'], 'type' => $c['type'],
        'rules' => json_decode($c['rules'], true), 'start_day' => (int)$c['start_day'], 'end_day' => (int)$c['end_day'],
        'status' => $c['status'], 'members' => isset($c['members']) ? (int)$c['members'] : null,
        'my_status' => $c['my_status'] ?? null,
    ];
}
function challenge_detail($id, $uid) {
    $c = get_challenge($id);
    $st = db()->prepare("SELECT status, strikes, suspended_until_day FROM challenge_members WHERE challenge_id=? AND user_id=?");
    $st->execute([$id, $uid]);
    $j = challenge_json($c);
    $j['me'] = $st->fetch() ?: null;
    return $j;
}

/**
 * Offline-first sync. Body:
 * { "events":[{"uuid","challenge_id","type":"checkin","ts_ms","tz_offset_min"}],
 *   "study_days":[{"day":<epochDay>,"minutes":<int>}] }
 * Re-sending the same uuid is harmless. Returns per-uuid status so the app can drop them from its queue.
 */
function sync($u) {
    $b = body(); $res = []; $now = now_utc();
    foreach (array_slice($b['events'] ?? [], 0, 200) as $e) {
        $uuid = (string)($e['uuid'] ?? '');
        if (!preg_match('/^[a-f0-9-]{36}$/i', $uuid)) { $res[$uuid] = 'invalid'; continue; }
        $cid = (int)($e['challenge_id'] ?? 0); $ts = (int)($e['ts_ms'] ?? 0); $tz = (int)($e['tz_offset_min'] ?? 0);
        $st = db()->prepare("SELECT c.* FROM challenges c JOIN challenge_members m ON m.challenge_id=c.id AND m.user_id=? AND m.status<>'left' WHERE c.id=?");
        $st->execute([$u['id'], $cid]);
        $c = $st->fetch();
        if (!$c || ($e['type'] ?? '') !== 'checkin' || $c['type'] !== 'checkin' || $ts <= 0) { $res[$uuid] = 'rejected'; continue; }
        $local = intdiv($ts, 1000) + $tz * 60;
        $day = intdiv($local, 86400); $min = intdiv($local % 86400, 60);
        $r = json_decode($c['rules'], true);
        $inWin = ($min >= parse_hhmm($r['from']) && $min <= parse_hhmm($r['to']) && $day >= $c['start_day'] && $day <= $c['end_day']) ? 1 : 0;
        $unver = (time() - intdiv($ts, 1000) > 300) ? 1 : 0;
        $ins = db()->prepare('INSERT IGNORE INTO events (client_uuid,user_id,challenge_id,type,client_ts,tz_offset_min,local_day,in_window,unverified,received_at) VALUES (?,?,?,?,?,?,?,?,?,?)');
        $ins->execute([$uuid, $u['id'], $cid, 'checkin', $ts, $tz, $day, $inWin, $unver, $now]);
        $res[$uuid] = 'ok';
    }
    foreach (array_slice($b['study_days'] ?? [], 0, 400) as $s) {
        $day = (int)($s['day'] ?? 0); $min = max(0, min(1440, (int)($s['minutes'] ?? 0)));
        if ($day < intdiv(time(), 86400) - 30 || $day > intdiv(time(), 86400) + 2) continue;   // only recent days, never the future
        $tests = max(0, min(5000, (int)($s['tests'] ?? 0)));
        db()->prepare('INSERT INTO study_days (user_id,day,minutes,tests,updated_at) VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE minutes=VALUES(minutes), tests=VALUES(tests), updated_at=VALUES(updated_at)')
            ->execute([$u['id'], $day, $min, $tests, $now]);
        if (array_key_exists('goal_days', $s)) {
            db()->prepare('UPDATE study_days SET goal_days=? WHERE user_id=? AND day=?')
                ->execute([($min > 0 && (int)$s['goal_days'] === 1) ? 1 : 0, $u['id'], $day]);
        }
    }
    out(['results' => $res, 'server_time_ms' => (int)(microtime(true) * 1000)]);
}

/** First name + initial of the last name ("علی ر."), unless the user chose a display name. Never the phone or full name. */
function public_name($row) {
    $d = trim((string)($row['display_name'] ?? ''));
    if ($d !== '') return $d;
    $parts = preg_split('/\s+/u', trim((string)$row['full_name'])) ?: [];
    $first = $parts[0] ?? '';
    return count($parts) > 1 ? $first . ' ' . mb_substr($parts[count($parts) - 1], 0, 1) . '.' : $first;
}

/**
 * Individual ranking. GET /leaderboard?from=<epochDay>&to=<epochDay>&metric=minutes|tests
 * The app decides the window (day / week / Jalali month) and sends its first and last epoch day (max 40 days).
 * Returns the top 50 plus the caller's own rank, even when outside the top 50. Equal values share a rank.
 */
function ranking_today() {
    return new DateTimeImmutable('today', new DateTimeZone('Asia/Tehran'));
}

function ranking_epoch_day(DateTimeImmutable $day) {
    return intdiv((new DateTimeImmutable($day->format('Y-m-d'), new DateTimeZone('UTC')))->getTimestamp(), 86400);
}

function ranking_started_at($body) {
    $started = filter_var($body['started_at'] ?? 0, FILTER_VALIDATE_INT);
    return $started > 0 && $started <= time() ? $started : 0;
}

function ranking_study_minutes($recorded, $started, DateTimeImmutable $today) {
    $running = $started > 0 ? intdiv(max(0, time() - max($started, $today->getTimestamp())), 60) : 0;
    return (int)$recorded + $running;
}

function leaderboard($u) {
    $from = (int)($_GET['from'] ?? 0); $to = (int)($_GET['to'] ?? 0);
    if ($from <= 0 || $to < $from || $to - $from > 40) fail(422, 'bad_range');
    $metric = in_array($_GET['metric'] ?? '', ['tests', 'goal_days'], true) ? $_GET['metric'] : 'minutes';   // whitelisted: used as a column name
    $st = db()->prepare("SELECT u.id, u.full_name, u.display_name, SUM(s.$metric) AS v,
            MAX(p.activity) AS activity, MAX(p.started_at) AS started, MAX(t.minutes) AS today_minutes
        FROM study_days s JOIN users u ON u.id = s.user_id
        LEFT JOIN ranking_presence p ON p.user_id = u.id AND p.seen_at > ?
        LEFT JOIN study_days t ON t.user_id = u.id AND t.day = ?
        WHERE s.day BETWEEN ? AND ? GROUP BY u.id HAVING v > 0 ORDER BY v DESC, u.id ASC LIMIT 500");
    $today = ranking_today();
    $st->execute([time() - 90, ranking_epoch_day($today), $from, $to]);
    $entries = []; $prev = null; $prevRank = 0; $i = 0;
    foreach ($st->fetchAll() as $r) {
        $i++; $v = (int)$r['v'];
        $rank = ($v === $prev) ? $prevRank : $i;
        $prev = $v; $prevRank = $rank;
        $entries[] = ['rank' => $rank, 'name' => public_name($r), 'value' => $v, 'me' => (int)$r['id'] === (int)$u['id'],
            'activity' => $r['activity'] ?? 'off', 'today_minutes' => $r['activity'] === 'study' ? ranking_study_minutes($r['today_minutes'], (int)$r['started'], $today) : 0];
    }
    $q = db()->prepare("SELECT COALESCE(SUM($metric), 0) FROM study_days WHERE user_id = ? AND day BETWEEN ? AND ?");
    $q->execute([$u['id'], $from, $to]);
    $mine = (int)$q->fetchColumn();
    $me = null;
    if ($mine > 0) {
        $q = db()->prepare("SELECT COUNT(*) FROM (SELECT user_id FROM study_days WHERE day BETWEEN ? AND ? GROUP BY user_id HAVING SUM($metric) > ?) t");
        $q->execute([$from, $to, $mine]);
        $me = ['rank' => 1 + (int)$q->fetchColumn(), 'value' => $mine];
    }
    $q = db()->prepare("SELECT COUNT(*) FROM (SELECT user_id FROM study_days WHERE day BETWEEN ? AND ? GROUP BY user_id HAVING SUM($metric) > 0) t");
    $q->execute([$from, $to]);
    out(['metric' => $metric, 'from' => $from, 'to' => $to, 'total' => (int)$q->fetchColumn(), 'entries' => $entries, 'me' => $me]);
}

function admin_route($m, $p) {
    if ($m === 'GET' && $p === '/admin/challenges') {
        out(array_map('challenge_json', db()->query('SELECT c.*, (SELECT COUNT(*) FROM challenge_members x WHERE x.challenge_id=c.id AND x.status<>\'left\') AS members FROM challenges c ORDER BY id DESC')->fetchAll()));
    }
    if ($m === 'POST' && $p === '/admin/challenges') {
        $b = body();
        [$rules, $err] = validate_rules($b['type'] ?? '', $b['rules'] ?? null);
        if ($err) fail(422, $err);
        $title = trim((string)($b['title'] ?? ''));
        $s = (int)($b['start_day'] ?? 0); $e = (int)($b['end_day'] ?? 0);
        if ($title === '' || $s <= 0 || $e < $s) fail(422, 'title, start_day, end_day (epoch days, end >= start) required');
        $status = in_array($b['status'] ?? 'draft', ['draft', 'active', 'closed'], true) ? ($b['status'] ?? 'draft') : 'draft';
        db()->prepare('INSERT INTO challenges (title,description,type,rules,start_day,end_day,status,created_at) VALUES (?,?,?,?,?,?,?,?)')
            ->execute([$title, $b['description'] ?? null, $b['type'], json_encode($rules), $s, $e, $status, now_utc()]);
        out(['id' => (int)db()->lastInsertId()], 201);
    }
    if (preg_match('#^/admin/challenges/(\d+)$#', $p, $r)) {
        $c = get_challenge((int)$r[1]);
        if ($m === 'PUT') {
            $b = body();
            $rules = $c['rules'];
            if (isset($b['rules'])) { [$nr, $err] = validate_rules($c['type'], $b['rules']); if ($err) fail(422, $err); $rules = json_encode($nr); }
            $status = in_array($b['status'] ?? $c['status'], ['draft', 'active', 'closed'], true) ? ($b['status'] ?? $c['status']) : $c['status'];
            $title = trim((string)($b['title'] ?? $c['title']));
            $s = (int)($b['start_day'] ?? $c['start_day']); $e = (int)($b['end_day'] ?? $c['end_day']);
            if ($title === '' || $s <= 0 || $e < $s) fail(422, 'title, start_day, end_day (epoch days, end >= start) required');
            db()->prepare('UPDATE challenges SET title=?, description=?, rules=?, start_day=?, end_day=?, status=? WHERE id=?')->execute([
                $title, $b['description'] ?? $c['description'], $rules, $s, $e, $status, $c['id']]);
            out(['ok' => true]);
        }
        if ($m === 'DELETE') {
            db()->prepare('DELETE FROM events WHERE challenge_id=?')->execute([$c['id']]);
            db()->prepare('DELETE FROM challenges WHERE id=?')->execute([$c['id']]);
            out(['ok' => true]);
        }
        if ($m === 'GET') out(challenge_json($c));
    }
    fail(404, 'not_found');
}

/** Upsert a registration coming from the bot. Returns ['code'=>int,'body'=>array]. */
function register_user($b) {
    $phone = normalize_phone($b['phone'] ?? '');
    $tg = (int)($b['telegram_id'] ?? 0);
    $name = trim((string)($b['name'] ?? ''));
    $hash = (string)($b['password_hash'] ?? '');
    if (!$phone || $tg <= 0 || $name === '' || !preg_match('/^pbkdf2\\$\\d+\\$[a-f0-9]+\\$[a-f0-9]{64}$/', $hash)) return ['code' => 422, 'body' => ['error' => 'invalid_registration']];
    $age = isset($b['age']) ? (int)$b['age'] : null;
    $vals = [mb_substr($name, 0, 100), mb_substr((string)($b['grade'] ?? ''), 0, 40), mb_substr((string)($b['field'] ?? ''), 0, 40), $age, $hash];
    $st = db()->prepare('SELECT id, telegram_id FROM users WHERE phone = ?'); $st->execute([$phone]);
    $ex = $st->fetch();
    if ($ex) {
        if ((int)$ex['telegram_id'] !== $tg) return ['code' => 409, 'body' => ['error' => 'phone_belongs_to_another_telegram']];
        db()->prepare('UPDATE users SET full_name=?, grade=?, field=?, age=?, password_hash=? WHERE id=?')->execute(array_merge($vals, [$ex['id']]));
        return ['code' => 200, 'body' => ['ok' => true, 'updated' => true]];
    }
    try {
        db()->prepare('INSERT INTO users (telegram_id, phone, full_name, grade, field, age, password_hash, created_at) VALUES (?,?,?,?,?,?,?,?)')
            ->execute(array_merge([$tg, $phone], $vals, [now_utc()]));
    } catch (PDOException $e) {
        if ((int)($e->errorInfo[1] ?? 0) !== 1062) throw $e;
        $st->execute([$phone]);
        $winner = $st->fetch();
        if ($winner && (int)$winner['telegram_id'] === $tg) {
            db()->prepare('UPDATE users SET full_name=?, grade=?, field=?, age=?, password_hash=? WHERE id=?')
                ->execute(array_merge($vals, [$winner['id']]));
            return ['code' => 200, 'body' => ['ok' => true, 'updated' => true]];
        }
        return ['code' => 409, 'body' => ['error' => $winner ? 'phone_belongs_to_another_telegram' : 'telegram_already_registered']];
    }
    return ['code' => 201, 'body' => ['ok' => true, 'created' => true]];
}
/** Push path (works only if the host lets the Worker in). */
function bot_register($b) { $r = register_user($b); out($r['body'], $r['code']); }

function login($b) {
    $phone = normalize_phone($b['phone'] ?? '');
    $pw = (string)($b['password'] ?? '');
    if (!$phone || $pw === '') fail(422, 'phone_and_password_required');
    $ip = client_ip();
    db()->exec("DELETE FROM login_attempts WHERE at < '" . gmdate('Y-m-d H:i:s', time() - 900) . "'");
    // 10 failures per phone, but a much looser cap per IP: many users share one mobile-carrier (CGNAT) address.
    $cp = db()->prepare('SELECT COUNT(*) FROM login_attempts WHERE phone = ?'); $cp->execute([$phone]);
    $ci = db()->prepare('SELECT COUNT(*) FROM login_attempts WHERE ip = ?'); $ci->execute([$ip]);
    if ((int)$cp->fetchColumn() >= 10 || (int)$ci->fetchColumn() >= 60) fail(429, 'too_many_attempts');
    $st = db()->prepare('SELECT * FROM users WHERE phone = ?'); $st->execute([$phone]);
    $u = $st->fetch();
    if (!$u && pull_registrations(true) > 0) { $st->execute([$phone]); $u = $st->fetch(); }   // maybe they just registered
    if (!$u || !verify_password($pw, $u['password_hash'])) {
        db()->prepare('INSERT INTO login_attempts (phone, ip, at) VALUES (?,?,?)')->execute([$phone, $ip, now_utc()]);
        fail(401, 'wrong_phone_or_password');
    }
    db()->prepare('DELETE FROM api_tokens WHERE expires_at < ?')->execute([now_utc()]);
    out(['token' => make_token((int)$u['id']), 'user' => public_user($u)]);
}

/** {rev, device, updated_ms, size}; rev 0 = nothing stored yet. */
function backup_meta($uid) {
    $st = db()->prepare('SELECT rev, device, size, updated_ms FROM user_backups WHERE user_id = ?'); $st->execute([$uid]);
    $r = $st->fetch();
    return $r ? ['rev' => (int)$r['rev'], 'device' => $r['device'], 'size' => (int)$r['size'], 'updated_ms' => (int)$r['updated_ms']]
              : ['rev' => 0, 'device' => '', 'size' => 0, 'updated_ms' => 0];
}

/**
 * Upload. base_rev = the rev this phone last saw. If another device uploaded since (rev moved on) the upload is
 * refused with 409 so the app can ask the user which copy to keep; force=true overwrites anyway.
 */
function put_backup($uid, $b) {
    $data = (string)($b['data'] ?? '');
    $device = mb_substr((string)($b['device'] ?? ''), 0, 64);
    $max = (int)(cfg('backup_max_bytes') ?: 8 * 1024 * 1024);
    if ($data === '' || strspn($data, 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=') !== strlen($data)) fail(422, 'bad_backup');
    if (strlen($data) > $max) fail(413, 'backup_too_large');
    $pdo = db(); $pdo->beginTransaction();
    $pdo->prepare('SELECT id FROM users WHERE id = ? FOR UPDATE')->execute([$uid]);
    $st = $pdo->prepare('SELECT rev, device FROM user_backups WHERE user_id = ? FOR UPDATE'); $st->execute([$uid]);
    $cur = $st->fetch();
    $rev = $cur ? (int)$cur['rev'] : 0;
    if (empty($b['force']) && $cur && (int)($b['base_rev'] ?? -1) !== $rev) {
        $pdo->rollBack();
        out(['error' => 'conflict'] + backup_meta($uid), 409);
    }
    $ms = (int)(microtime(true) * 1000);
    $pdo->prepare('INSERT INTO user_backups (user_id, rev, device, data, size, updated_ms) VALUES (?,?,?,?,?,?)
        ON DUPLICATE KEY UPDATE rev = VALUES(rev), device = VALUES(device), data = VALUES(data), size = VALUES(size), updated_ms = VALUES(updated_ms)')
        ->execute([$uid, $rev + 1, $device, $data, strlen($data), $ms]);
    $pdo->commit();
    out(['ok' => true, 'rev' => $rev + 1, 'updated_ms' => $ms]);
}
