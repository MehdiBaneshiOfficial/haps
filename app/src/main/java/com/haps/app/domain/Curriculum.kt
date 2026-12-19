package com.haps.app.domain

import android.content.Context
import android.os.SystemClock
import android.util.AtomicFile
import com.haps.app.online.Api
import com.haps.app.online.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CurriculumScope(val grade: Int, val trackId: String?) {
    val key get() = if (trackId == null) grade.toString() else "$grade:$trackId"

    companion object {
        internal val defaultGrades = linkedMapOf(9 to "نهم", 10 to "دهم", 11 to "یازدهم", 12 to "دوازدهم")
        private val trackPattern = Regex("[A-Za-z0-9_-]{1,40}")

        fun fromKey(key: String?): CurriculumScope? {
            val encoded = key ?: return null
            val grade = encoded.substringBefore(':').toIntOrNull()?.takeIf { it in 1..99 } ?: return null
            val trackId = if (':' in encoded) encoded.substringAfter(':').takeIf(trackPattern::matches) ?: return null else null
            return CurriculumScope(grade, trackId)
        }
    }
}

data class CurriculumSelection(val scope: CurriculumScope? = null, val chapter: String = "", val topic: String = "") {
    fun encode(): String? {
        if (scope == null && chapter.isBlank() && topic.isBlank()) return null
        return JSONObject().putOpt("scope", scope?.key).put("chapter", chapter.trim()).put("topic", topic.trim()).toString()
    }

    companion object {
        fun decode(encoded: String?): CurriculumSelection = encoded?.let {
            runCatching {
                val json = JSONObject(it)
                CurriculumSelection(CurriculumScope.fromKey(json.optString("scope")),
                    json.optString("chapter"), json.optString("topic"))
            }.getOrNull()
        } ?: CurriculumSelection()
    }
}

data class CurriculumChapter(val name: String, val topics: List<String>)

data class CurriculumBook(val id: String, val name: String, val chapters: List<CurriculumChapter>) {
    fun subject(index: Int) = SubjectDef(id, name, Subjects.color(id) ?: Subjects.PALETTE[index % Subjects.PALETTE.size])
}

data class CurriculumTrack(val id: String?, val name: String)

class CurriculumBank private constructor(
    private val groups: Map<String, List<CurriculumBook>>,
    val grades: Map<Int, String>,
    private val tracksByGrade: Map<Int, List<CurriculumTrack>>,
    private val revision: Long?,
) {
    val isPublished get() = revision != null
    val subjectIds = groups.values.flatten().map { it.id }.toSet()

    fun books(scope: CurriculumScope?) = scope?.let { groups[it.key] }.orEmpty()
    fun book(scope: CurriculumScope?, id: String?) = books(scope).firstOrNull { it.id == id }
    fun tracks(grade: Int) = tracksByGrade[grade].orEmpty()
    fun gradeName(grade: Int) = grades[grade] ?: CurriculumScope.defaultGrades[grade] ?: grade.toString()
    fun scopeName(scope: CurriculumScope) = listOfNotNull(gradeName(scope.grade),
        tracks(scope.grade).firstOrNull { it.id == scope.trackId }?.name?.takeIf { scope.trackId != null })
        .joinToString(" · ")

    companion object {
        @Volatile private var cached: CurriculumBank? = null
        private val changed = MutableStateFlow<CurriculumBank?>(null)
        val updates = changed.asStateFlow()
        private val mutex = Mutex()
        private var lastAttempt: Long? = null

        private fun cacheFile(context: Context) = AtomicFile(File(context.filesDir, "curriculum-published.json"))

        fun load(context: Context): CurriculumBank = cached ?: synchronized(this) {
            cached ?: (runCatching { read(String(cacheFile(context).readFully(), Charsets.UTF_8)) }.getOrNull()
                ?: runCatching {
                    context.assets.open("curriculum.json").bufferedReader(Charsets.UTF_8).use { read(it.readText()) }
                }.getOrElse { CurriculumBank(emptyMap(), emptyMap(), emptyMap(), null) }).also { cached = it }
        }

        suspend fun refresh(context: Context) = mutex.withLock {
            val now = SystemClock.elapsedRealtime()
            if (lastAttempt?.let { now - it < 30_000 } == true) return@withLock
            lastAttempt = now
            val result = Api.call("GET", "/curriculum")
            if (result !is ApiResult.Ok || result.body.length > 524288) return@withLock
            withContext(Dispatchers.IO) {
                val bank = runCatching { read(result.body) }.getOrNull() ?: return@withContext
                if (bank.revision == null || bank.revision == load(context).revision) return@withContext
                val file = cacheFile(context)
                runCatching {
                    val stream = file.startWrite()
                    try {
                        stream.write(result.body.toByteArray(Charsets.UTF_8))
                        file.finishWrite(stream)
                    } catch (e: Exception) {
                        file.failWrite(stream)
                        throw e
                    }
                }
                cached = bank
                changed.value = bank
            }
        }

        internal fun read(content: String): CurriculumBank {
            val root = JSONObject(content)
            val grades = linkedMapOf<Int, String>()
            val tracks = linkedMapOf<Int, List<CurriculumTrack>>()
            val groups = linkedMapOf<String, List<CurriculumBook>>()
            val publishedGrades = root.optJSONArray("grades")
            if (publishedGrades != null) {
                publishedGrades.readObjects { array, i -> array.getJSONObject(i) }.forEach { grade ->
                    val id = grade.getInt("id")
                    grades[id] = grade.getString("name")
                    tracks[id] = grade.getJSONArray("tracks").readObjects { array, i ->
                        val track = array.getJSONObject(i)
                        val key = track.getString("id").ifBlank { null }
                        groups[CurriculumScope(id, key).key] = track.getJSONArray("books").readObjects { list, j ->
                            val book = list.getJSONObject(j)
                            val chapters = book.getJSONArray("chapters").readObjects { bookChapters, k ->
                                val chapter = bookChapters.getJSONObject(k)
                                CurriculumChapter(chapter.getString("name"),
                                    chapter.getJSONArray("topics").readObjects { topics, t -> topics.getString(t) })
                            }
                            CurriculumBook(book.getString("id"), book.getString("name"), chapters)
                        }
                        CurriculumTrack(key, track.getString("name"))
                    }
                }
                return CurriculumBank(groups, grades, tracks, root.getLong("revision"))
            }

            root.keys().asSequence().forEach { key ->
                val scope = CurriculumScope.fromKey(key)
                if (scope != null) {
                    grades[scope.grade] = CurriculumScope.defaultGrades[scope.grade] ?: scope.grade.toString()
                    val label = Track.entries.firstOrNull { it.name == scope.trackId }?.label ?: "مشترک"
                    tracks[scope.grade] = tracks[scope.grade].orEmpty() + CurriculumTrack(scope.trackId, label)
                    groups[key] = root.getJSONArray(key).readObjects { books, i ->
                        val book = books.getJSONArray(i)
                        val chapters = book.getJSONArray(2).readObjects { list, j ->
                            val chapter = list.getJSONArray(j)
                            CurriculumChapter(chapter.getString(0),
                                chapter.getJSONArray(1).readObjects { topics, k -> topics.getString(k) })
                        }
                        CurriculumBook(book.getString(0), book.getString(1), chapters)
                    }
                }
            }
            return CurriculumBank(groups, grades.toSortedMap(), tracks, null)
        }

        private fun <T> JSONArray.readObjects(read: (JSONArray, Int) -> T): List<T> =
            List(length()) { index -> read(this, index) }
    }
}