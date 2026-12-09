<?php
// cPanel cron (every minute):  php /home/USER/public_html/haps/cron/pull.php
if (PHP_SAPI !== 'cli') { http_response_code(403); exit; }
require __DIR__ . '/../src/core.php';
require __DIR__ . '/../src/routes.php';
require __DIR__ . '/../src/pull.php';
echo date('c') . ' stored=' . pull_registrations() . "\n";
