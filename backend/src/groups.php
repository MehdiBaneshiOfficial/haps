<?php
/**
 * Study groups: the group competition.
 *
 * - A group has an owner (who can rename it, make it public/private, renew the invite code, remove members, delete it).
 * - Public groups are listed in the group ranking and anyone can join them. Private groups are joined only with the code / link
 *   and never appear in the public ranking (their members still see the standings inside the group).
 * - A group's score is the AVERAGE per member (so a big group does not win just by being big).
 *   Only public groups with at least 2 members are ranked, so one person cannot top the table with a group of one.
 * - Numbers come from study_days (already validated by /sync), same window rules as the individual ranking.
 */
const GROUP_MAX_MEMBERS = 50;
const GROUP_MAX_JOINED = 10;
const GROUP_MAX_OWNED = 5;
const GROUP_MIN_RANKED = 2;
const GROUP_CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';   // no 0/O/1/I

function groups_route($m, $p, $u) {
    if (preg_match('#^/groups/(\d+)/presence$#', $p, $r)) {
        $gid = (int)$r[1];
        if (!group_is_member($gid, $u['id'])) fail(403, 'members_only');
        if ($m === 'POST') {
            $b = body();
            $state = $b['activity'] ?? (($b['active'] ?? false) === true ? 'study' : 'off');
            // Positive timestamps remain compatible with older clients' studying-only presence list.
            $seen = $state === 'study' ? time() : ($state === 'rest' ? -time() : 0);
            $started = $state === 'study' ? ranking_started_at($b) : 0;
            db()->prepare('UPDATE study_group_members SET seen_studying=?, presence_started_at=? WHERE group_id=? AND user_id=?')
                ->execute([$seen, $started, $gid, $u['id']]);
            out(['ok' => true]);
        }
        if ($m === 'GET') {
            $q = db()->prepare('SELECT u.full_name, u.display_name FROM study_group_members m JOIN users u ON u.id=m.user_id WHERE m.group_id=? AND m.seen_studying>? ORDER BY m.user_id');
            $q->execute([$gid, time()-90]);
            out(['names' => array_map('public_name', $q->fetchAll())]);
        }
    }
    if ($m === 'GET' && $p === '/groups/rank') return groups_rank($u);
    if ($m === 'GET' && $p === '/groups/mine') out(['groups' => groups_of_user($u['id'])]);
    if ($m === 'POST' && $p === '/groups') return group_create($u, body());
    if ($m === 'POST' && $p === '/groups/join') return group_join_by_code($u, strtoupper(trim((string)(body()['code'] ?? ''))));
    if ($m === 'GET' && preg_match('#^/groups/code/([A-Za-z0-9]{8})$#', $p, $r)) return group_preview($u, strtoupper($r[1]));
    if (preg_match('#^/groups/(\d+)$#', $p, $r)) {
        $id = (int)$r[1];
        if ($m === 'GET') return group_detail($u, $id);
        if ($m === 'PUT') return group_update($u, $id, body());
        if ($m === 'DELETE') return group_delete($u, $id);
    }
    if ($m === 'POST' && preg_match('#^/groups/(\d+)/join$#', $p, $r)) return group_join_public($u, (int)$r[1]);
    if ($m === 'POST' && preg_match('#^/groups/(\d+)/leave$#', $p, $r)) return group_leave($u, (int)$r[1]);
    if ($m === 'DELETE' && preg_match('#^/groups/(\d+)/members/(\d+)$#', $p, $r)) return group_kick($u, (int)$r[1], (int)$r[2]);
    fail(404, 'not_found');
}

function group_metric_and_range() {
    $from = (int)($_GET['from'] ?? 0); $to = (int)($_GET['to'] ?? 0);
    if ($from <= 0 || $to < $from || $to - $from > 40) fail(422, 'bad_range');
    $metric = in_array($_GET['metric'] ?? '', ['tests', 'goal_days'], true) ? $_GET['metric'] : 'minutes';   // whitelisted: used as a column name
    return [$from, $to, $metric];
}

function group_row($id) {
    $st = db()->prepare('SELECT * FROM study_groups WHERE id = ?'); $st->execute([$id]);
    $g = $st->fetch();
    if (!$g) fail(404, 'no_such_group');
    return $g;
}
function group_is_member($gid, $uid) {
    $st = db()->prepare('SELECT 1 FROM study_group_members WHERE group_id = ? AND user_id = ?'); $st->execute([$gid, $uid]);
    return (bool)$st->fetchColumn();
}
function group_member_count($gid) {
    $st = db()->prepare('SELECT COUNT(*) FROM study_group_members WHERE group_id = ?'); $st->execute([$gid]);
    return (int)$st->fetchColumn();
}
function group_clean_name($raw) {
    $n = trim(preg_replace('/\s+/u', ' ', (string)$raw));
    if (mb_strlen($n) < 2 || mb_strlen($n) > 40) fail(422, 'bad_group_name');
    return $n;
}
function group_new_code() {
    for ($try = 0; $try < 20; $try++) {
        $c = '';
        for ($i = 0; $i < 8; $i++) $c .= GROUP_CODE_CHARS[random_int(0, strlen(GROUP_CODE_CHARS) - 1)];
        $st = db()->prepare('SELECT 1 FROM study_groups WHERE code = ?'); $st->execute([$c]);
        if (!$st->fetchColumn()) return $c;
    }
    fail(500, 'code_generation_failed');
}
function group_invite_url($code) {
    return rtrim((string)(cfg('public_base_url') ?: 'https://mehdibaneshi.ir/haps'), '/') . '/g/' . $code;
}

/** Rank with ties: equal values share a place. $rows must already be sorted by value, best first. */
function group_assign_ranks(array $rows) {
    $prev = null; $prevRank = 0; $i = 0;
    foreach ($rows as &$r) {
        $i++;
        $r['rank'] = ($r['value'] === $prev) ? $prevRank : $i;
        $prev = $r['value']; $prevRank = $r['rank'];
    }
    return $rows;
}

/** Per-group totals for the window. $where narrows the groups (a SQL fragment using only the aliases g / m). */
function group_stats($metric, $from, $to, $where, array $args) {
    $st = db()->prepare("SELECT g.id, g.name, g.is_public, g.owner_id, g.code, COUNT(DISTINCT m.user_id) AS n, COALESCE(SUM(s.$metric), 0) AS total
        FROM study_groups g JOIN study_group_members m ON m.group_id = g.id
        LEFT JOIN study_days s ON s.user_id = m.user_id AND s.day BETWEEN ? AND ?
        WHERE $where GROUP BY g.id, g.name, g.is_public, g.owner_id, g.code");
    $st->execute(array_merge([$from, $to], $args));
    $rows = [];
    foreach ($st->fetchAll() as $r) {
        $n = max(1, (int)$r['n']); $total = (int)$r['total'];
        $rows[] = ['id' => (int)$r['id'], 'name' => $r['name'], 'public' => (int)$r['is_public'] === 1, 'owner_id' => (int)$r['owner_id'],
            'code' => $r['code'], 'members' => $n, 'total' => $total, 'value' => (int)round($total / $n)];
    }
    usort($rows, function ($a, $b) { return [$b['value'], $b['total'], $a['id']] <=> [$a['value'], $a['total'], $b['id']]; });
    return $rows;
}

/** GET /groups/rank?from&to&metric: top 50 public groups (average per member) + the caller's own groups. */
function groups_rank($u) {
    [$from, $to, $metric] = group_metric_and_range();
    $all = group_stats($metric, $from, $to, 'g.is_public = 1', []);
    $ranked = group_assign_ranks(array_values(array_filter($all, function ($g) { return $g['members'] >= GROUP_MIN_RANKED && $g['value'] > 0; })));
    $rankOf = [];
    foreach ($ranked as $g) $rankOf[$g['id']] = $g['rank'];
    $myIds = db()->prepare('SELECT group_id FROM study_group_members WHERE user_id = ?'); $myIds->execute([$u['id']]);
    $mine = array_map('intval', $myIds->fetchAll(PDO::FETCH_COLUMN));
    $entries = [];
    foreach (array_slice($ranked, 0, 50) as $g) {
        $entries[] = ['id' => $g['id'], 'rank' => $g['rank'], 'name' => $g['name'], 'value' => $g['value'], 'total' => $g['total'],
            'members' => $g['members'], 'mine' => in_array($g['id'], $mine, true)];
    }
    $mineOut = [];
    if ($mine) {
        $in = implode(',', array_fill(0, count($mine), '?'));
        foreach (group_stats($metric, $from, $to, "g.id IN ($in)", $mine) as $g) {
            $mineOut[] = ['id' => $g['id'], 'name' => $g['name'], 'public' => $g['public'], 'value' => $g['value'], 'total' => $g['total'],
                'members' => $g['members'], 'owner' => $g['owner_id'] === (int)$u['id'], 'rank' => $rankOf[$g['id']] ?? null];
        }
    }
    out(['metric' => $metric, 'from' => $from, 'to' => $to, 'total' => count($ranked), 'entries' => $entries, 'mine' => $mineOut]);
}

/** The caller's groups without numbers (used by the join flow and settings). */
function groups_of_user($uid) {
    $st = db()->prepare('SELECT g.id, g.name, g.is_public, g.owner_id, (SELECT COUNT(*) FROM study_group_members x WHERE x.group_id = g.id) AS n
        FROM study_groups g JOIN study_group_members m ON m.group_id = g.id WHERE m.user_id = ? ORDER BY g.name');
    $st->execute([$uid]);
    return array_map(function ($r) use ($uid) {
        return ['id' => (int)$r['id'], 'name' => $r['name'], 'public' => (int)$r['is_public'] === 1, 'members' => (int)$r['n'], 'owner' => (int)$r['owner_id'] === (int)$uid];
    }, $st->fetchAll());
}

function group_create($u, $b) {
    $name = group_clean_name($b['name'] ?? '');
    $public = !empty($b['public']) ? 1 : 0;
    $own = db()->prepare('SELECT COUNT(*) FROM study_groups WHERE owner_id = ?'); $own->execute([$u['id']]);
    if ((int)$own->fetchColumn() >= GROUP_MAX_OWNED) fail(409, 'too_many_owned_groups');
    $joined = db()->prepare('SELECT COUNT(*) FROM study_group_members WHERE user_id = ?'); $joined->execute([$u['id']]);
    if ((int)$joined->fetchColumn() >= GROUP_MAX_JOINED) fail(409, 'too_many_joined_groups');
    $pdo = db(); $pdo->beginTransaction();
    $code = group_new_code();
    $pdo->prepare('INSERT INTO study_groups (name, code, is_public, owner_id, created_at) VALUES (?,?,?,?,?)')->execute([$name, $code, $public, $u['id'], now_utc()]);
    $id = (int)$pdo->lastInsertId();
    $pdo->prepare('INSERT INTO study_group_members (group_id, user_id, joined_at) VALUES (?,?,?)')->execute([$id, $u['id'], now_utc()]);
    $pdo->commit();
    out(['id' => $id, 'code' => $code], 201);
}

function group_add_member($u, $g) {
    if (group_is_member($g['id'], $u['id'])) return;   // already in: joining again is harmless
    if (group_member_count($g['id']) >= GROUP_MAX_MEMBERS) fail(409, 'group_full');
    $joined = db()->prepare('SELECT COUNT(*) FROM study_group_members WHERE user_id = ?'); $joined->execute([$u['id']]);
    if ((int)$joined->fetchColumn() >= GROUP_MAX_JOINED) fail(409, 'too_many_joined_groups');
    db()->prepare('INSERT IGNORE INTO study_group_members (group_id, user_id, joined_at) VALUES (?,?,?)')->execute([$g['id'], $u['id'], now_utc()]);
}

function group_join_by_code($u, $code) {
    if (!preg_match('/^[A-Z0-9]{8}$/', $code)) fail(404, 'no_such_group');
    $st = db()->prepare('SELECT * FROM study_groups WHERE code = ?'); $st->execute([$code]);
    $g = $st->fetch();
    if (!$g) fail(404, 'no_such_group');
    group_add_member($u, $g);
    out(['ok' => true, 'id' => (int)$g['id']]);
}
function group_join_public($u, $id) {
    $g = group_row($id);
    if ((int)$g['is_public'] !== 1) fail(403, 'group_is_private');
    group_add_member($u, $g);
    out(['ok' => true]);
}

/** What someone sees after opening an invite link: only the name, size and whether they are in already. */
function group_preview($u, $code) {
    $st = db()->prepare('SELECT * FROM study_groups WHERE code = ?'); $st->execute([$code]);
    $g = $st->fetch();
    if (!$g) fail(404, 'no_such_group');
    out(['id' => (int)$g['id'], 'name' => $g['name'], 'public' => (int)$g['is_public'] === 1, 'members' => group_member_count($g['id']),
        'full' => group_member_count($g['id']) >= GROUP_MAX_MEMBERS, 'member' => group_is_member($g['id'], $u['id'])]);
}

/** GET /groups/{id}?from&to&metric. Members' standings inside the group. Private groups only for their members. */
function group_detail($u, $id) {
    [$from, $to, $metric] = group_metric_and_range();
    $g = group_row($id);
    $member = group_is_member($id, $u['id']);
    if (!$member && (int)$g['is_public'] !== 1) fail(403, 'group_is_private');
    $st = db()->prepare("SELECT u.id, u.full_name, u.display_name, COALESCE(SUM(s.$metric), 0) AS v,
            MAX(m.seen_studying) AS seen, MAX(m.presence_started_at) AS started, MAX(t.minutes) AS today_minutes
        FROM study_group_members m JOIN users u ON u.id = m.user_id
        LEFT JOIN study_days s ON s.user_id = u.id AND s.day BETWEEN ? AND ?
        LEFT JOIN study_days t ON t.user_id = u.id AND t.day = ?
        WHERE m.group_id = ? GROUP BY u.id, u.full_name, u.display_name ORDER BY v DESC, u.id ASC");
    $today = ranking_today();
    $st->execute([$from, $to, ranking_epoch_day($today), $id]);
    $cutoff = time() - 90;
    $rows = [];
    $total = 0;
    foreach ($st->fetchAll() as $r) {
        $total += (int)$r['v'];
        $seen = (int)$r['seen'];
        $activity = !$member || abs($seen) <= $cutoff ? 'off' : ($seen > 0 ? 'study' : 'rest');
        $rows[] = ['id' => (int)$r['id'], 'name' => public_name($r), 'value' => (int)$r['v'], 'me' => (int)$r['id'] === (int)$u['id'],
            'owner' => (int)$r['id'] === (int)$g['owner_id'], 'activity' => $activity,
            'today_minutes' => $activity === 'study' ? ranking_study_minutes($r['today_minutes'], (int)$r['started'], $today) : 0];
    }
    $rows = group_assign_ranks($rows);
    $n = max(1, count($rows));
    $isOwner = (int)$g['owner_id'] === (int)$u['id'];
    $o = ['id' => (int)$g['id'], 'name' => $g['name'], 'public' => (int)$g['is_public'] === 1, 'member' => $member, 'owner' => $isOwner,
        'members' => count($rows), 'max_members' => GROUP_MAX_MEMBERS, 'total' => $total, 'average' => (int)round($total / $n), 'metric' => $metric, 'entries' => $rows];
    if ($member) { $o['code'] = $g['code']; $o['invite_url'] = group_invite_url($g['code']); }
    out($o);
}

function group_update($u, $id, $b) {
    $g = group_row($id);
    if ((int)$g['owner_id'] !== (int)$u['id']) fail(403, 'not_group_owner');
    $name = array_key_exists('name', $b) ? group_clean_name($b['name']) : $g['name'];
    $public = array_key_exists('public', $b) ? (empty($b['public']) ? 0 : 1) : (int)$g['is_public'];
    $code = !empty($b['new_code']) ? group_new_code() : $g['code'];   // a leaked private link stops working
    db()->prepare('UPDATE study_groups SET name = ?, is_public = ?, code = ? WHERE id = ?')->execute([$name, $public, $code, $id]);
    out(['ok' => true, 'code' => $code, 'invite_url' => group_invite_url($code)]);
}

function group_delete($u, $id) {
    $g = group_row($id);
    if ((int)$g['owner_id'] !== (int)$u['id']) fail(403, 'not_group_owner');
    db()->prepare('DELETE FROM study_groups WHERE id = ?')->execute([$id]);
    out(['ok' => true]);
}

/** Leaving as the owner hands the group to the longest-standing member; the last one out closes it. */
function group_leave($u, $id) {
    $g = group_row($id);
    if (!group_is_member($id, $u['id'])) out(['ok' => true]);
    $pdo = db(); $pdo->beginTransaction();
    $pdo->prepare('DELETE FROM study_group_members WHERE group_id = ? AND user_id = ?')->execute([$id, $u['id']]);
    if ((int)$g['owner_id'] === (int)$u['id']) {
        $st = $pdo->prepare('SELECT user_id FROM study_group_members WHERE group_id = ? ORDER BY joined_at ASC, user_id ASC LIMIT 1'); $st->execute([$id]);
        $next = $st->fetchColumn();
        if ($next === false) $pdo->prepare('DELETE FROM study_groups WHERE id = ?')->execute([$id]);
        else $pdo->prepare('UPDATE study_groups SET owner_id = ? WHERE id = ?')->execute([(int)$next, $id]);
    }
    $pdo->commit();
    out(['ok' => true]);
}

function group_kick($u, $id, $uid) {
    $g = group_row($id);
    if ((int)$g['owner_id'] !== (int)$u['id']) fail(403, 'not_group_owner');
    if ($uid === (int)$u['id']) fail(422, 'owner_cannot_be_removed');
    db()->prepare('DELETE FROM study_group_members WHERE group_id = ? AND user_id = ?')->execute([$id, $uid]);
    out(['ok' => true]);
}

/**
 * Public page behind the invite link (GET /g/CODE, no sign-in). A phone with the app opens it through the app link;
 * everyone else lands here and gets a button that tries haps://join/CODE plus the code to type in by hand.
 * It deliberately says nothing about the group (a private group's name stays private).
 */
function group_invite_page($code) {
    http_response_code(200);
    header('Content-Type: text/html; charset=utf-8');
    header('Cache-Control: no-store');
    $app = 'haps://join/' . $code;
    $intent = 'intent://join/' . $code . '#Intent;scheme=haps;package=com.haps.app;end';
    echo '<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
        . '<title>دعوت به گروه هاپس</title><style>body{font-family:system-ui,Tahoma,sans-serif;background:#F7F7F7;color:#3C3C3C;margin:0;padding:32px 20px;text-align:center}'
        . '.c{max-width:380px;margin:40px auto;background:#fff;border-radius:22px;padding:28px 22px;box-shadow:0 3px 0 #E5E5E5}'
        . 'a.b{display:block;background:#58CC02;box-shadow:0 4px 0 #58A700;color:#fff;text-decoration:none;border-radius:14px;padding:14px;font-weight:bold;margin:18px 0 8px}'
        . 'code{display:inline-block;direction:ltr;font-size:24px;letter-spacing:3px;background:#F0F0F0;border-radius:10px;padding:6px 14px;margin-top:8px}'
        . 'p{line-height:1.9;color:#777;font-size:14px}</style></head><body><div class="c"><h2>دعوت به یک گروه مطالعه در هاپس</h2>'
        . '<a class="b" href="' . $intent . '">باز کردن در اپ هاپس</a>'
        . '<p>اگر دکمه کار نکرد، اپ هاپس را باز کن، در بخش رتبه‌بندی ← گروهی ← «ورود با کد» این کد را وارد کن:</p>'
        . '<code>' . $code . '</code><p><a href="' . $app . '" style="color:#1CB0F6">باز کردن با لینک مستقیم</a></p></div>'
        . '<script>if(/Android/i.test(navigator.userAgent)){setTimeout(function(){location.href=' . json_encode($intent) . '},400)}</script></body></html>';
    exit;
}
