<?php
// Host -> Worker (pull). The Worker cannot reach this host (firewall), but this host can reach the Worker,
// so registrations wait in the Worker's KV and we fetch them from here (cron + lazily on login).
// $fast = login path: one short attempt, so a slow Worker can never make the app time out (app read timeout is 12 s).
function worker_call($method, $path, $payload = null, $fast = false) {
    if (!function_exists('curl_init')) { hlog('ERROR', 'curl extension is missing'); return [false, 0]; }
    $url = rtrim((string)cfg('worker_url'), '/') . $path;
    $tries = $fast ? 1 : 2;
    for ($try = 0; $try < $tries; $try++) {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true, CURLOPT_FOLLOWLOCATION => false,
            CURLOPT_TIMEOUT => $fast ? 4 : 8, CURLOPT_CONNECTTIMEOUT => $fast ? 2 : 3, CURLOPT_SSL_VERIFYPEER => true,
            CURLOPT_TCP_KEEPALIVE => 1,
            CURLOPT_CUSTOMREQUEST => $method,
            CURLOPT_HTTPHEADER => ['X-Bot-Key: ' . cfg('bot_key'), 'Content-Type: application/json'],
        ]);
        if (defined('CURLOPT_DNS_SERVERS')) @curl_setopt($ch, CURLOPT_DNS_SERVERS, '1.1.1.1,8.8.8.8');   // this host's own resolver is slow for *.workers.dev
        if (defined('CURLOPT_DNS_CACHE_TIMEOUT')) @curl_setopt($ch, CURLOPT_DNS_CACHE_TIMEOUT, 300);
        if ($payload !== null) curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($payload));
        $body = curl_exec($ch); $code = curl_getinfo($ch, CURLINFO_HTTP_CODE); $err = curl_error($ch); curl_close($ch);
        if ($body !== false) return [$body, $code];
        hlog('WARN', "worker $method $path failed (try " . ($try + 1) . "/$tries)", ['curl' => $err]);
    }
    return [false, 0];
}
/** Returns how many registrations were stored. $throttle: skip if we pulled in the last 5 s (used on login).
 *  Never throws: a problem here must not break login. */
function pull_registrations($throttle = false) {
    try {
        if (!cfg('worker_url')) return 0;
        $lock = sys_get_temp_dir() . '/haps_pull.stamp';
        if ($throttle) { if (is_file($lock) && time() - filemtime($lock) < 5) return 0; @touch($lock); }
        [$body, $code] = worker_call('GET', '/pending', null, (bool)$throttle);
        if ($body === false) return 0;
        if ($code !== 200) { hlog('WARN', "worker /pending returned http $code"); return 0; }
        $items = (json_decode($body, true) ?: [])['items'] ?? [];
        $stored = 0; $ack = [];
        foreach ($items as $it) {
            $tg = $it['telegram_id'] ?? 0;
            try {
                $r = register_user($it);
            } catch (Throwable $e) {
                log_exception($e, "register_user telegram_id=$tg");
                // Data problems (duplicate telegram_id, value out of range...) will never succeed: ack them so they stop coming back.
                // Anything else (DB down, missing table...) is temporary: leave it in the Worker and retry next time.
                $permanent = $e instanceof PDOException && in_array($e->errorInfo[0] ?? '', ['23000', '22001', '22003', '22007'], true);
                $r = ['code' => $permanent ? 422 : 500];
            }
            if ($r['code'] === 200 || $r['code'] === 201) $stored++;
            else hlog('WARN', "registration not stored: code " . $r['code'], ['telegram_id' => $tg]);
            if ($r['code'] < 500) $ack[] = ['accepted' => in_array($r['code'], [200, 201], true), 'telegram_id' => $tg, 'password_hash' => $it['password_hash'] ?? ''];   // stored, or permanently unusable
        }
        if ($ack) worker_call('POST', '/ack', ['items' => $ack]);
        if ($items) hlog('INFO', 'pull: ' . count($items) . ' pending, ' . $stored . ' stored, ' . count($ack) . ' acked');
        return $stored;
    } catch (Throwable $e) {
        log_exception($e, 'pull_registrations');
        return 0;
    }
}
