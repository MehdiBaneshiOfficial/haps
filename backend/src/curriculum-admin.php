<?php
function curriculum_admin($method, $cookiePath) {
    header('Cache-Control: no-store');
    header('X-Content-Type-Options: nosniff');
    header('Referrer-Policy: no-referrer');

    if ($method === 'GET' && ($_GET['asset'] ?? '') === 'js') {
        header('Content-Type: application/javascript; charset=utf-8');
        readfile(__DIR__ . '/curriculum-admin.js');
        exit;
    }

    $secure = !empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off';
    if (!$secure && !in_array($_SERVER['REMOTE_ADDR'] ?? '', ['127.0.0.1', '::1'], true)) {
        fail(403, 'https_required');
    }
    $hash = getenv('HAPS_CURRICULUM_ADMIN_PASSWORD_HASH');
    if (!$hash && is_file(__DIR__ . '/curriculum-password.local.php')) {
        $hash = require __DIR__ . '/curriculum-password.local.php';
    }
    if (!is_string($hash) || !preg_match('/^pbkdf2\$600000\$[a-f0-9]{32}\$[a-f0-9]{64}$/D', $hash)) {
        fail(503, 'panel_password_not_configured');
    }

    ini_set('session.use_strict_mode', '1');
    session_name('HAPS_CURRICULUM');
    session_set_cookie_params([
        'lifetime' => 0, 'path' => $cookiePath, 'secure' => $secure,
        'httponly' => true, 'samesite' => 'Strict',
    ]);
    session_start();
    $fingerprint = hash('sha256', $hash);
    $active = isset($_SESSION['credential'], $_SESSION['until']) &&
        hash_equals($fingerprint, $_SESSION['credential']) && $_SESSION['until'] >= time();
    if (empty($_SESSION['csrf'])) $_SESSION['csrf'] = bin2hex(random_bytes(32));
    $csrf = $_SESSION['csrf'];
    $error = '';

    if ($method === 'POST') {
        $provided = $_SERVER['HTTP_X_CSRF_TOKEN'] ?? ($_POST['csrf'] ?? '');
        if (!is_string($provided) || !hash_equals($csrf, $provided)) fail(403, 'bad_csrf');
        $action = $_POST['action'] ?? '';
        if ($action === 'login') {
            if (($_SESSION['retry_after'] ?? 0) > time()) {
                http_response_code(429);
                $error = 'چند لحظه صبر کنید و دوباره وارد شوید.';
            } else {
                $password = $_POST['password'] ?? '';
                if (is_string($password) && strlen($password) <= 256 && verify_password($password, $hash)) {
                    session_regenerate_id(true);
                    $_SESSION = ['credential' => $fingerprint, 'until' => time() + 1800, 'csrf' => bin2hex(random_bytes(32))];
                    header('Location: ' . $cookiePath, true, 303);
                    exit;
                }
                $_SESSION['retry_after'] = time() + 2;
                http_response_code(401);
                $error = 'رمز ورود درست نیست.';
            }
        } elseif ($action === 'logout') {
            $_SESSION = [];
            session_regenerate_id(true);
            header('Location: ' . $cookiePath, true, 303);
            exit;
        } else {
            if (!$active) fail(401, 'login_required');
            $input = file_get_contents('php://input', false, null, 0, CURRICULUM_MAX_BYTES + 1);
            if (!is_string($input) || strlen($input) > CURRICULUM_MAX_BYTES) fail(413, 'catalog_too_large');
            try {
                $data = json_decode($input, true, 64, JSON_THROW_ON_ERROR);
                if (!is_int($data['revision'] ?? null)) fail(422, 'invalid_revision');
                $result = curriculum_publish($data['revision'], curriculum_normalize($data['grades'] ?? null));
                if ($result === null) fail(409, 'newer_revision');
                out($result);
            } catch (InvalidArgumentException $e) {
                fail(422, $e->getMessage());
            } catch (JsonException $e) {
                fail(422, 'invalid_json');
            }
        }
    }

    if ($method === 'GET' && isset($_GET['data'])) {
        if (!$active) fail(401, 'login_required');
        out(curriculum_read());
    }
    if ($method !== 'GET' && $method !== 'POST') fail(405, 'method_not_allowed');

    $nonce = bin2hex(random_bytes(16));
    header("Content-Security-Policy: default-src 'self'; style-src 'nonce-$nonce'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
    header('Content-Type: text/html; charset=utf-8');
    require __DIR__ . '/curriculum-view.php';
    exit;
}