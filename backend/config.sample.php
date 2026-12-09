<?php
// Copy to config.php and fill in. Never commit config.php.
return [
    'db' => ['host' => 'localhost', 'name' => 'CPANELUSER_haps', 'user' => 'CPANELUSER_haps', 'pass' => 'CHANGE_ME'],
    'bot_key'      => 'RANDOM_SECRET_SHARED_WITH_THE_BOT_WORKER',  // the Worker sends it as X-Bot-Key
    'admin_key'    => 'LONG_RANDOM_STRING',          // sent as X-Admin-Key by the admin panel
    'install_key'  => 'ANOTHER_RANDOM_STRING',       // for install.php; delete install.php afterwards
    'token_days'   => 365,
    'timezone'     => 'Asia/Tehran',
];
