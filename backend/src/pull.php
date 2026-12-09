<?php
// Host -> Worker (pull). The Worker cannot reach this host (firewall), but this host can reach the Worker,
// so registrations wait in the Worker's KV and we fetch them from here (cron + lazily on login).
function worker_call($method, $path, $payload = null) {
    $url = rtrim((string)cfg('worker_url'), '/') . $path;
    for ($try = 0; $try < 2; $try++) {            // one quick retry on network-level failure
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true, CURLOPT_FOLLOWLOCATION => false,
            CURLOPT_TIMEOUT => 8, CURLOPT_CONNECTTIMEOUT => 3, CURLOPT_SSL_VERIFYPEER => true,
            CURLOPT_DNS_CACHE_TIMEOUT => 300, CURLOPT_TCP_KEEPALIVE => 1,
            CURLOPT_CUSTOMREQUEST => $method,
            CURLOPT_HTTPHEADER => ['X-Bot-Key: ' . cfg('bot_key'), 'Content-Type: application/json'],
        ]);
        @curl_setopt($ch, CURLOPT_DNS_SERVERS, '1.1.1.1,8.8.8.8');   // this host's own resolver is slow for *.workers.dev
        if ($payload !== null) curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($payload));
        $body = curl_exec($ch); $code = curl_getinfo($ch, CURLINFO_HTTP_CODE); curl_close($ch);
        if ($body !== false) return [$body, $code];
    }
    return [false, 0];
}
/** Returns how many registrations were stored. $throttle: skip if we pulled in the last 5 s (used on login). */
function pull_registrations($throttle = false) {
    if (!cfg('worker_url')) return 0;
    $lock = sys_get_temp_dir() . '/haps_pull.stamp';
    if ($throttle) { if (is_file($lock) && time() - filemtime($lock) < 5) return 0; touch($lock); }
    [$body, $code] = worker_call('GET', '/pending');
    if ($body === false || $code !== 200) return 0;
    $items = (json_decode($body, true) ?: [])['items'] ?? [];
    $stored = 0; $ack = [];
    foreach ($items as $it) {
        $r = register_user($it);
        if ($r['code'] === 200 || $r['code'] === 201) $stored++;
        if ($r['code'] < 500) $ack[] = ['telegram_id' => $it['telegram_id'] ?? 0, 'password_hash' => $it['password_hash'] ?? ''];  // stored, or permanently unusable
    }
    if ($ack) worker_call('POST', '/ack', ['items' => $ack]);
    return $stored;
}
