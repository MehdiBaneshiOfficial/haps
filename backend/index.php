<?php
require __DIR__ . '/src/core.php';

// Catch PHP warnings and fatal errors too, not only exceptions.
set_error_handler(function ($no, $str, $file, $line) {
    if (!(error_reporting() & $no)) return false;            // respects the @ operator
    if ($no & (E_WARNING | E_USER_WARNING | E_RECOVERABLE_ERROR)) hlog('WARN', "PHP[$no] $str", ['at' => basename($file) . ':' . $line]);
    return true;
});
register_shutdown_function(function () {
    $e = error_get_last();
    if ($e && in_array($e['type'], [E_ERROR, E_PARSE, E_CORE_ERROR, E_COMPILE_ERROR], true)) {
        hlog('FATAL', $e['message'], ['at' => basename($e['file']) . ':' . $e['line']]);
    }
});

require __DIR__ . '/src/rules.php';
require __DIR__ . '/src/routes.php';
require __DIR__ . '/src/groups.php';
require __DIR__ . '/src/pull.php';
require __DIR__ . '/src/curriculum.php';
require __DIR__ . '/src/curriculum-admin.php';

$base = rtrim(str_replace('\\', '/', dirname($_SERVER['SCRIPT_NAME'])), '/');
$path = '/' . trim(substr(parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH), strlen($base)), '/');
$method = $_SERVER['REQUEST_METHOD'];
if ($method === 'OPTIONS') { http_response_code(204); exit; }

try {
    if ($method === 'GET' && $path === '/logs') serve_logs();
    if ($method === 'GET' && $path === '/health') serve_health();
    if ($method === 'GET' && $path === '/curriculum') out(curriculum_read());
    if ($path === '/admin/curriculum') curriculum_admin($method, $base . '/admin/curriculum');
    route($method, $path);
} catch (Throwable $e) {
    log_exception($e, "$method $path");
    // With 'debug' => true in config.php the app shows the real cause: "خطا (server_error [PDOException: ...])". Turn it off afterwards.
    $detail = cfg('debug') ? ' [' . get_class($e) . ': ' . substr(preg_replace('/\s+/', ' ', $e->getMessage()), 0, 160) . ']' : '';
    fail(500, 'server_error' . $detail);
}
