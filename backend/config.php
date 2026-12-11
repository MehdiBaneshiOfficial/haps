<?php
// Copy to config.php and fill in. Never commit config.php.
return [
    'db' => ['host' => 'localhost', 'name' => 'h375816_haps', 'user' => 'h375816_user', 'pass' => 'B0y1HayqCfmx2Bkp'],
    'bot_key'      => '2aa852ff6eef66ba50aa48b88c4a574bf613805fb57615934712d1a63042c991',  // the Worker sends it as X-Bot-Key
    'worker_url'   => 'https://haps-bot.baneshi.workers.dev', 
    'admin_key'    => '1a4d8aa37e88f0121b854c571c44755811f1e276d6865c4fdcff3824b503b7b6',          // sent as X-Admin-Key by the admin panel
    'install_key'  => '9e8a26e1d413347b009448bc957bb3ec5a88b04f7b83d518bf96bd3ed5f66510',       // for install.php; delete install.php afterwards
    'token_days'   => 365,
    'timezone'     => 'Asia/Tehran',
];
