<?php
/** Validates + normalises a challenge's rules. Returns [rules, error]. */
function parse_hhmm($s) {
    if (!is_string($s) || !preg_match('/^([01]?\d|2[0-3]):([0-5]\d)$/', $s, $m)) return null;
    return (int)$m[1] * 60 + (int)$m[2];
}
function validate_rules($type, $r) {
    if (!is_array($r)) return [null, 'rules must be an object'];
    // common penalty block: after max_misses misses inside one period, member is suspended until the period ends
    $period = $r['period'] ?? 'daily';
    if (!in_array($period, ['daily', 'weekly'], true)) return [null, 'period must be daily or weekly'];
    $max = isset($r['max_misses']) ? (int)$r['max_misses'] : 0;       // 0 = no penalty
    $pen = $r['penalty'] ?? 'suspend_until_period_end';
    if (!in_array($pen, ['none', 'suspend_until_period_end', 'remove'], true)) return [null, 'bad penalty'];
    $out = ['period' => $period, 'max_misses' => $max, 'penalty' => $pen];
    if ($type === 'checkin') {
        $f = parse_hhmm($r['from'] ?? null); $t = parse_hhmm($r['to'] ?? null);
        if ($f === null || $t === null || $f >= $t) return [null, 'checkin needs from < to as HH:MM'];
        $out['from'] = $r['from']; $out['to'] = $r['to'];
    } elseif ($type === 'study') {
        $m = (int)($r['min_minutes'] ?? 0);
        if ($m < 1 || $m > 1440) return [null, 'study needs min_minutes (1..1440) per day'];
        $out['min_minutes'] = $m;
    } else return [null, 'type must be checkin or study'];
    return [$out, null];
}
