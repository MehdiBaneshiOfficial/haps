<?php
// Copy to config.php and fill in. Never commit config.php.
return [
    'db' => ['host' => 'localhost', 'name' => 'CPANEL_DB_NAME', 'user' => 'CPANEL_DB_USER', 'pass' => 'CHANGE_ME'],
    'bot_key'      => 'CHANGE_ME_64_HEX',   // the Worker sends it as X-Bot-Key
    'bot_username' => '',                    // e.g. 'TheHapsbot' (without @); /ping returns https://t.me/<it> to the app
    'worker_url'   => 'https://YOUR-WORKER.workers.dev',
    'admin_key'    => 'CHANGE_ME_64_HEX',   // sent as X-Admin-Key by the admin panel
    'install_key'  => 'CHANGE_ME_64_HEX',   // for install.php; delete install.php afterwards
    'public_base_url' => 'https://mehdibaneshi.ir/haps',   // invite links are <this>/g/<code>
    'token_days'   => 365,
    'timezone'     => 'Asia/Tehran',
];
