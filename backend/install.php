<?php
// One-time: creates tables + shows host capabilities. DELETE THIS FILE after use.
header('Content-Type: text/plain; charset=utf-8');
$cfgf = __DIR__ . '/config.php';
if (!is_file($cfgf)) exit("config.php missing (copy config.sample.php)\n");
$c = require $cfgf;
if (($_GET['key'] ?? '') === '' || !hash_equals((string)$c['install_key'], $_GET['key'])) { http_response_code(403); exit("forbidden\n"); }
echo "PHP " . PHP_VERSION . "\n";
foreach (['pdo_mysql', 'mbstring', 'openssl', 'json'] as $x) echo str_pad($x, 12) . (extension_loaded($x) ? 'OK' : 'MISSING') . "\n";
echo "random_bytes " . (function_exists('random_bytes') ? 'OK' : 'MISSING') . "\n";
echo "mod_rewrite  (test /ping after install)\n";
require __DIR__ . '/src/core.php';
if (isset($_GET['reset']) && ($_GET['confirm'] ?? '') !== 'DROP_ALL') exit("reset drops ALL tables. Add &confirm=DROP_ALL to really do it.\n");
if (isset($_GET['reset'])) { db()->exec('SET FOREIGN_KEY_CHECKS=0'); foreach (['ranking_presence','study_group_members','study_groups','user_backups','study_days','events','challenge_members','challenges','api_tokens','login_attempts','users'] as $t) db()->exec("DROP TABLE IF EXISTS $t"); echo "All tables dropped (reset).\n"; }
$schema = preg_replace('/--[^\n]*/', '', file_get_contents(__DIR__ . '/schema.sql'));   // comments may contain ';'
foreach (array_filter(array_map('trim', explode(';', $schema))) as $sql) db()->exec($sql);
echo "\nTables ready. Now delete install.php.\nPOST-install checks: GET /ping ; (no Telegram setup needed on this host)\n";
echo "Cron (step 4): php " . __DIR__ . "/cron/evaluate.php  (daily, after midnight)\n";
