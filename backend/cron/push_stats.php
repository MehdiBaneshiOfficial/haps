<?php
// cPanel cron (every 30 min):  php /home/USER/public_html/haps/cron/push_stats.php
// Asks the bot which users finished their trial week, measures them from study_days, sends the numbers back.
// The bot (Cloudflare Worker) decides the tier and talks to Telegram; this host never does.
if (PHP_SAPI !== 'cli') { http_response_code(403); exit; }
require __DIR__ . '/../src/core.php';
require __DIR__ . '/../src/pull.php';

[$body, $code] = worker_call('GET', '/trial-due');
if ($body === false || $code !== 200) { echo "trial-due failed ($code)\n"; exit(1); }
$due = (json_decode($body, true) ?: [])['items'] ?? [];
if (!$due) { echo date('c') . " nothing due\n"; exit; }

$items = [];
$q = db()->prepare('SELECT SUM(s.minutes) AS m, SUM(s.tests) AS t, COUNT(*) AS d
                    FROM study_days s JOIN users u ON u.id = s.user_id
                    WHERE u.telegram_id = ? AND s.day BETWEEN ? AND ? AND s.minutes > 0');
foreach ($due as $d) {
    $days = max(1, (int)$d['end_day'] - (int)$d['start_day'] + 1);
    $q->execute([(int)$d['telegram_id'], (int)$d['start_day'], (int)$d['end_day']]);
    $r = $q->fetch();
    // average over ALL days of the trial, so skipped days count as zero
    $items[] = ['telegram_id' => (int)$d['telegram_id'], 'avg_minutes' => round(((int)$r['m']) / $days, 1), 'tests' => (int)$r['t'], 'days_logged' => (int)$r['d']];
}
[$b, $c] = worker_call('POST', '/stats', ['items' => $items]);
hlog('INFO', 'push_stats', ['due' => count($due), 'http' => $c, 'reply' => $b]);
echo date('c') . " due=" . count($due) . " reply=$b\n";
