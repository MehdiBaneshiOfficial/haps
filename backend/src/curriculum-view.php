<!doctype html>
<html lang="fa" dir="rtl">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="csrf-token" content="<?= htmlspecialchars($csrf, ENT_QUOTES, 'UTF-8') ?>">
  <title>بانک درس‌های هاپس</title>
  <style nonce="<?= $nonce ?>">
    :root { color-scheme: light; font-family: system-ui, sans-serif; background: #f0f3ef; color: #152e28; }
    * { box-sizing: border-box; }
    body { margin: 0; }
    header, main { width: min(1200px, 100%); margin: auto; padding: 18px; }
    header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    h1 { margin: 0; font-size: clamp(24px, 5vw, 36px); }
    button, input { font: inherit; }
    button, input { border: 1px solid #bacbc1; border-radius: 10px; padding: 9px 13px; }
    button { background: white; color: #174e3c; cursor: pointer; }
    button:disabled { opacity: .48; cursor: default; }
    .primary { background: #165743; border-color: #165743; color: white; }
    .danger { color: #9e2b30; }
    [hidden] { display: none !important; }
    :focus-visible { outline: 3px solid #ac7234; outline-offset: 2px; }
    .card { border: 1px solid #d5dfd9; border-radius: 16px; background: #fff; padding: 14px; }
    .login { max-width: 430px; margin: 10vh auto; }
    label { display: grid; gap: 6px; margin-block: 10px; }
    input { width: 100%; }
    .publish { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 12px; flex-wrap: wrap; }
    #status { margin: 0; }
    #levels { display: grid; grid-template-columns: repeat(auto-fit, minmax(195px, 1fr)); gap: 10px; align-items: start; }
    section h2 { margin: 0; font-size: 16px; }
    .actions { display: flex; gap: 4px; flex-wrap: wrap; margin-block: 10px; }
    .actions button { padding: 6px 9px; font-size: .85rem; }
    .items { display: grid; gap: 5px; max-height: 55vh; overflow-y: auto; }
    .items button { text-align: start; overflow-wrap: anywhere; }
    .items button[aria-pressed="true"] { background: #e0efe7; border-color: #467e68; color: #103f31; }
    .empty { color: #53665e; font-size: .9rem; }
    dialog { border: 1px solid #bacbc1; border-radius: 16px; color: inherit; width: min(420px, 95vw); }
    dialog::backdrop { background: #162e26b0; }
  </style>
</head>
<body>
<?php if (!$active): ?>
<main>
  <form method="post" class="card login">
    <h1>بانک درس‌های هاپس</h1>
    <input type="hidden" name="action" value="login">
    <input type="hidden" name="csrf" value="<?= htmlspecialchars($csrf, ENT_QUOTES, 'UTF-8') ?>">
    <label>رمز ورود <input type="password" dir="ltr" name="password" autocomplete="current-password" maxlength="256" required></label>
    <?php if ($error !== ''): ?><p class="danger" role="alert"><?= htmlspecialchars($error, ENT_QUOTES, 'UTF-8') ?></p><?php endif ?>
    <button class="primary" type="submit">ورود</button>
  </form>
</main>
<?php else: ?>
<header>
  <h1>بانک درس‌های هاپس</h1>
  <form method="post">
    <input type="hidden" name="action" value="logout">
    <input type="hidden" name="csrf" value="<?= htmlspecialchars($csrf, ENT_QUOTES, 'UTF-8') ?>">
    <button type="submit">خروج</button>
  </form>
</header>
<main>
  <div class="publish card">
    <p id="status" role="status" aria-live="polite">در حال بارگیری…</p>
    <div>
      <button id="reload" type="button">بازخوانی</button>
      <button id="publish" class="primary" type="button" disabled>انتشار تغییرات در اپ</button>
    </div>
  </div>
  <div id="levels"></div>
</main>
<dialog id="editor">
  <form method="dialog" id="editor-form">
    <h2 id="editor-title"></h2>
    <label id="grade-number" hidden>شمارهٔ پایه
      <input type="number" id="item-number" min="1" max="99">
    </label>
    <label>نام <input id="item-name" maxlength="120" required></label>
    <p id="editor-error" class="danger" role="alert"></p>
    <div class="actions">
      <button class="primary" type="submit">ثبت در پیش‌نویس</button>
      <button id="cancel" type="button">انصراف</button>
    </div>
  </form>
</dialog>
<script src="?asset=js" defer></script>
<?php endif ?>
</body>
</html>