<?php
function cfg($k = null) {
    static $c = null;
    if ($c === null) {
        $f = __DIR__ . '/../config.php';
        if (!is_file($f)) { http_response_code(500); header('Content-Type: application/json'); echo '{"error":"config_missing"}'; exit; }
        $c = require $f;
        date_default_timezone_set($c['timezone'] ?? 'Asia/Tehran');
    }
    return $k === null ? $c : ($c[$k] ?? null);
}
function db() {
    static $pdo = null;
    if ($pdo === null) {
        $d = cfg('db');
        $pdo = new PDO("mysql:host={$d['host']};dbname={$d['name']};charset=utf8mb4", $d['user'], $d['pass'], [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        $pdo->exec("SET time_zone = '+00:00'");   // all DATETIMEs are UTC
    }
    return $pdo;
}
function now_utc() { return gmdate('Y-m-d H:i:s'); }
function out($data, $code = 200) {
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($data, JSON_UNESCAPED_UNICODE);
    exit;
}
function fail($code, $msg) { out(['error' => $msg], $code); }
function body() {
    $j = json_decode(file_get_contents('php://input'), true);
    return is_array($j) ? $j : [];
}
function make_token($user_id) {
    $raw = bin2hex(random_bytes(32));
    $days = (int)(cfg('token_days') ?: 365);
    db()->prepare('INSERT INTO api_tokens (user_id, token_hash, created_at, expires_at) VALUES (?,?,?,?)')
        ->execute([$user_id, hash('sha256', $raw), now_utc(), gmdate('Y-m-d H:i:s', time() + $days * 86400)]);
    return $raw;
}
function auth_user() {
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '';
    if (!preg_match('/^Bearer\s+([a-f0-9]{64})$/i', $h, $m)) {
        // some shared hosts strip Authorization; the app also sends X-Token
        $x = $_SERVER['HTTP_X_TOKEN'] ?? '';
        if (!preg_match('/^[a-f0-9]{64}$/i', $x)) fail(401, 'unauthorized');
        $m = [$x, $x];
    }
    $st = db()->prepare('SELECT u.* FROM api_tokens t JOIN users u ON u.id = t.user_id WHERE t.token_hash = ? AND t.expires_at > ?');
    $st->execute([hash('sha256', $m[1]), now_utc()]);
    $u = $st->fetch();
    if (!$u) fail(401, 'unauthorized');
    db()->prepare('UPDATE users SET last_seen_at = ? WHERE id = ?')->execute([now_utc(), $u['id']]);
    return $u;
}
function require_admin() {
    $k = $_SERVER['HTTP_X_ADMIN_KEY'] ?? '';
    if (!$k || !hash_equals((string)cfg('admin_key'), $k)) fail(403, 'forbidden');
}
function normalize_phone($p) {
    $p = strtr((string)$p, ['۰'=>'0','۱'=>'1','۲'=>'2','۳'=>'3','۴'=>'4','۵'=>'5','۶'=>'6','۷'=>'7','۸'=>'8','۹'=>'9','٠'=>'0','١'=>'1','٢'=>'2','٣'=>'3','٤'=>'4','٥'=>'5','٦'=>'6','٧'=>'7','٨'=>'8','٩'=>'9']);
    $p = preg_replace('/\D+/', '', $p);
    if (strpos($p, '0098') === 0) $p = substr($p, 4);
    elseif (strpos($p, '98') === 0 && strlen($p) === 12) $p = substr($p, 2);
    if (strlen($p) === 10 && $p[0] === '9') $p = '0' . $p;
    return preg_match('/^09\d{9}$/', $p) ? $p : null;
}
/** Hash format made by the bot (Cloudflare Worker): pbkdf2$<iterations>$<salt hex>$<hash hex> */
function verify_password($password, $stored) {
    $x = explode('$', (string)$stored);
    if (count($x) !== 4 || $x[0] !== 'pbkdf2') return false;
    $calc = hash_pbkdf2('sha256', (string)$password, hex2bin($x[2]), (int)$x[1], 0, false);
    return hash_equals($x[3], $calc);
}
function require_bot() {
    $k = $_SERVER['HTTP_X_BOT_KEY'] ?? '';
    if (!$k || !hash_equals((string)cfg('bot_key'), $k)) fail(403, 'forbidden');
}
function client_ip() { return $_SERVER['REMOTE_ADDR'] ?? ''; }
function public_user($u) {
    return ['id' => (int)$u['id'], 'name' => $u['display_name'] ?: $u['full_name'], 'grade' => $u['grade'], 'field' => $u['field'], 'age' => $u['age'] === null ? null : (int)$u['age']];
}
