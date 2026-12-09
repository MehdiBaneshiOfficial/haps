<?php
require __DIR__ . '/src/core.php';
require __DIR__ . '/src/rules.php';
require __DIR__ . '/src/routes.php';
require __DIR__ . '/src/pull.php';

$base = rtrim(dirname($_SERVER['SCRIPT_NAME']), '/');
$path = '/' . trim(substr(parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH), strlen($base)), '/');
$method = $_SERVER['REQUEST_METHOD'];
if ($method === 'OPTIONS') { http_response_code(204); exit; }

try {
    route($method, $path);
} catch (Throwable $e) {
    error_log('[haps] ' . $e->getMessage());
    fail(500, 'server_error');
}
