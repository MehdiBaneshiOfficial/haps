package com.haps.app.domain

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CurriculumScope(val grade: Int, val track: Track?) {
    val key get() = if (grade == 9) "9" else "$grade:" + track?.name.orEmpty()
    val gradeLabel get() = grades[grade].orEmpty()

    companion object {
        val grades = linkedMapOf(9 to "نهم", 10 to "دهم", 11 to "یازدهم", 12 to "دوازدهم")

        fun fromKey(key: String?): CurriculumScope? {
            val encoded = key ?: return null
            val grade = encoded.substringBefore(':').toIntOrNull() ?: return null
            if (grade == 9) return CurriculumScope(9, null)
            if (grade !in 10..12) return null
            val track = Track.entries.firstOrNull { it.name == encoded.substringAfter(':', "") } ?: return null
            return CurriculumScope(grade, track)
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

class CurriculumBank private constructor(private val groups: Map<String, List<CurriculumBook>>) {
    val subjectIds = groups.values.flatten().map { it.id }.toSet()

    fun books(scope: CurriculumScope?) = scope?.let { groups[it.key] }.orEmpty()
    fun book(scope: CurriculumScope?, id: String?) = books(scope).firstOrNull { it.id == id }

    companion object {
        @Volatile private var cached: CurriculumBank? = null

        fun load(context: Context): CurriculumBank = cached ?: synchronized(this) {
            cached ?: runCatching {
                context.assets.open("curriculum.json").bufferedReader(Charsets.UTF_8).use { read(it.readText()) }
            }.getOrElse { CurriculumBank(emptyMap()) }.also { cached = it }
        }

        internal fun read(content: String): CurriculumBank {
            val root = JSONObject(content)
            return CurriculumBank(root.keys().asSequence().associateWith { key ->
                root.getJSONArray(key).readObjects { books, i ->
                    val book = books.getJSONArray(i)
                    val chapters = book.getJSONArray(2).readObjects { list, j ->
                        val chapter = list.getJSONArray(j)
                        CurriculumChapter(chapter.getString(0), chapter.getJSONArray(1).readObjects { topics, k ->
                            topics.getString(k)
                        })
                    }
                    CurriculumBook(book.getString(0), book.getString(1), chapters)
                }
            })
        }

        private fun <T> JSONArray.readObjects(read: (JSONArray, Int) -> T): List<T> =
            List(length()) { index -> read(this, index) }
    }
}