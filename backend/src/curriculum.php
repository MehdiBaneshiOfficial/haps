<?php
const CURRICULUM_MAX_BYTES = 524288;

function curriculum_file() {
    $directory = getenv('HAPS_CURRICULUM_DATA_DIR') ?: __DIR__;
    return $directory . DIRECTORY_SEPARATOR . 'curriculum-published.local.json';
}

function curriculum_read() {
    $file = curriculum_file();
    if (!is_file($file)) $file = __DIR__ . '/curriculum-seed.json';
    return json_decode(file_get_contents($file), true, 64, JSON_THROW_ON_ERROR);
}

function curriculum_list($value, $limit) {
    if (!is_array($value) || count($value) > $limit || array_values($value) !== $value) {
        throw new InvalidArgumentException('invalid_list');
    }
    return $value;
}

function curriculum_name($value) {
    if (!is_string($value) || trim($value) === '' || strlen($value) > 400 ||
        preg_match('/[\x00-\x1f\x7f]/', $value)) {
        throw new InvalidArgumentException('invalid_name');
    }
    return trim($value);
}

function curriculum_unique($key, &$seen) {
    if (isset($seen[$key])) throw new InvalidArgumentException('duplicate_item');
    $seen[$key] = true;
}

function curriculum_normalize($value) {
    $grades = [];
    $gradeIds = [];
    foreach (curriculum_list($value, 99) as $grade) {
        $id = $grade['id'] ?? null;
        if (!is_int($id) || $id < 1 || $id > 99) throw new InvalidArgumentException('invalid_grade');
        curriculum_unique($id, $gradeIds);
        $tracks = [];
        $trackIds = [];
        foreach (curriculum_list($grade['tracks'] ?? null, 50) as $track) {
            $trackId = $track['id'] ?? null;
            if (!is_string($trackId) || !preg_match('/^[A-Za-z0-9_-]{0,40}$/D', $trackId)) {
                throw new InvalidArgumentException('invalid_track');
            }
            curriculum_unique($trackId, $trackIds);
            $books = [];
            $bookIds = [];
            foreach (curriculum_list($track['books'] ?? null, 200) as $book) {
                $bookId = $book['id'] ?? null;
                if (!is_string($bookId) || !preg_match('/^[A-Za-z0-9_-]{1,60}$/D', $bookId)) {
                    throw new InvalidArgumentException('invalid_book');
                }
                curriculum_unique($bookId, $bookIds);
                $chapters = [];
                $chapterNames = [];
                foreach (curriculum_list($book['chapters'] ?? null, 250) as $chapter) {
                    $name = curriculum_name($chapter['name'] ?? null);
                    curriculum_unique($name, $chapterNames);
                    $topics = [];
                    $topicNames = [];
                    foreach (curriculum_list($chapter['topics'] ?? null, 250) as $topic) {
                        $topic = curriculum_name($topic);
                        curriculum_unique($topic, $topicNames);
                        $topics[] = $topic;
                    }
                    $chapters[] = ['name' => $name, 'topics' => $topics];
                }
                $books[] = ['id' => $bookId, 'name' => curriculum_name($book['name'] ?? null), 'chapters' => $chapters];
            }
            $tracks[] = ['id' => $trackId, 'name' => curriculum_name($track['name'] ?? null), 'books' => $books];
        }
        $grades[] = ['id' => $id, 'name' => curriculum_name($grade['name'] ?? null), 'tracks' => $tracks];
    }
    usort($grades, function ($a, $b) { return $a['id'] <=> $b['id']; });
    return $grades;
}

/** All hierarchy edits publish together. Concurrent editors cannot overwrite a newer revision. */
function curriculum_publish($expected, $grades) {
    $file = curriculum_file();
    $lock = fopen($file . '.lock', 'c');
    if ($lock === false) throw new RuntimeException('curriculum_storage_unavailable');
    $tmp = null;
    try {
        if (!flock($lock, LOCK_EX)) throw new RuntimeException('curriculum_lock_failed');
        $revision = curriculum_read()['revision'];
        if ($expected !== $revision) return null;
        $result = ['revision' => $revision + 1, 'grades' => $grades];
        $json = json_encode($result, JSON_UNESCAPED_UNICODE | JSON_THROW_ON_ERROR);
        if (strlen($json) > CURRICULUM_MAX_BYTES) throw new InvalidArgumentException('catalog_too_large');
        $tmp = tempnam(dirname($file), 'curriculum-');
        if ($tmp === false || file_put_contents($tmp, $json) !== strlen($json) || !rename($tmp, $file)) {
            throw new RuntimeException('curriculum_write_failed');
        }
        return $result;
    } finally {
        if (is_string($tmp) && is_file($tmp)) unlink($tmp);
        fclose($lock);
    }
}